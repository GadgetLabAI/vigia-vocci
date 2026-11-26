package ai.gadgetlab.vigia

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Lee solo las notificaciones de la app de Vocci. Las demás ni se miran. */
class VocciListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val pulseExpiry = Runnable { evaluate() }

    // Segundo modo de Vocci: un latido por minuto mientras graba (ver Vocci.kt).
    private var pulseFirst = 0L
    private var pulseLast = 0L
    private var pulseCount = 0

    // Vocci en segundo plano: la abrimos nosotros (si hay permiso) para que vuelva a avisar de las grabaciones.
    private val backHome = Runnable {
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) { }
    }
    private var lastAutoOpen = 0L
    private var openAttempts = 0
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Al desbloquear: si Vocci sigue en segundo plano, se abre a la vista del usuario.
            if (Prefs(this@VocciListener).enabled && System.currentTimeMillis() - pulseLast < HEADLESS_RECENT_MS) openVocci(force = true)
        }
    }

    override fun onListenerConnected() {
        current = this
        Guard.setConnected(true)
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        evaluate(fromScan = true)
    }

    override fun onListenerDisconnected() {
        current = null
        Guard.setConnected(false)
        try { unregisterReceiver(unlockReceiver) } catch (_: IllegalArgumentException) { }
        resetPulses()
        Guard.onStopped(this)
        requestRebind(ComponentName(this, VocciListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Vocci.isFrom(sbn.packageName)) return
        if (Vocci.isPulse(sbn)) { onPulse(); onHeadless() }
        evaluate()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (Vocci.isFrom(sbn.packageName)) evaluate()
    }

    private fun onPulse() {
        val now = System.currentTimeMillis()
        if (now - pulseLast < PULSE_REPEAT_MS) return // la misma notificación, actualizada
        if (now - pulseLast > PULSE_GAP_MS) { pulseFirst = now; pulseCount = 0 }
        if (now - pulseLast > HEADLESS_RECENT_MS) openAttempts = 0 // episodio nuevo
        pulseCount++
        pulseLast = now
        handler.removeCallbacks(pulseExpiry)
        handler.postDelayed(pulseExpiry, PULSE_GAP_MS + 2000)
    }

    /** Vocci está en segundo plano y no dirá cuándo graba el anillo: abrirla o, si no se puede, pedirlo. */
    private fun onHeadless() {
        if (!Prefs(this).enabled) return
        val opened = openVocci(force = false)
        // Sin permiso para abrirla, o si ya la hemos abierto y sigue igual: aviso al usuario.
        if (!Settings.canDrawOverlays(this) || (!opened && openAttempts >= 1) || openAttempts >= 2) Guard.noticeHeadless(this)
    }

    private fun openVocci(force: Boolean): Boolean {
        if (!Settings.canDrawOverlays(this)) return false
        val now = System.currentTimeMillis()
        if (!force && now - lastAutoOpen < AUTO_OPEN_EVERY_MS) return false
        val launch = packageManager.getLaunchIntentForPackage(Vocci.PACKAGE) ?: return false
        return try {
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            lastAutoOpen = now
            openAttempts++
            // A Vocci le basta con arrancar: a los pocos segundos se devuelve al usuario a la pantalla de inicio,
            // para que no se la encuentre abierta sin haberla pedido.
            handler.removeCallbacks(backHome)
            handler.postDelayed(backHome, BACK_HOME_MS)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resetPulses() {
        pulseFirst = 0; pulseLast = 0; pulseCount = 0
        handler.removeCallbacks(pulseExpiry)
    }

    fun evaluate(fromScan: Boolean = false) {
        val prefs = Prefs(this)
        val live = try {
            activeNotifications?.filter { Vocci.isLive(it) }.orEmpty()
        } catch (_: Exception) {
            return
        }
        var recording: StatusBarNotification? = null
        for (sbn in live) {
            val title = Vocci.title(sbn)
            when (Vocci.classify(title)) {
                Vocci.Kind.RECORDING -> {
                    recording = sbn
                    // «Taking notes» solo sale con Vocci abierta: si vuelve a quedarse en segundo plano
                    // (reinicio, actualización), el aviso de «abre Vocci» debe salir al primer latido.
                    if (prefs.lastHeadlessNotice != 0L) prefs.lastHeadlessNotice = 0
                    Guard.clearHeadless(this)
                    openAttempts = 0
                }
                Vocci.Kind.UNKNOWN -> prefs.unknownTitle = title
                Vocci.Kind.OTHER -> if (Vocci.isAfterRecording(title)) resetPulses() // ya está sincronizando o subiendo
            }
        }
        val now = System.currentTimeMillis()
        // Con un solo latido no avisamos: puede ser una sincronización suelta. Con dos seguidos, graba.
        val pulsing = PULSE_MEANS_RECORDING && pulseCount >= 2 && now - pulseLast <= PULSE_GAP_MS
        if (!prefs.enabled || (recording == null && !pulsing)) {
            Guard.onStopped(this)
            return
        }
        val since = when {
            recording == null -> pulseFirst
            fromScan -> recording.postTime.coerceIn(now - 8L * 3600_000, now)
            else -> now
        }
        Guard.onRecording(this, since)
    }

    companion object {
        @Volatile var current: VocciListener? = null
        // 18/11/2026: desactivado. En el móvil de Álvaro los latidos salieron cada minuto de 9:22 a 9:35
        // sin que el anillo grabara (es el «LegacyScanWake» de Vocci, no la grabación) y dio falsas alarmas.
        // Mientras no sepamos distinguirlo, un latido solo sirve para pedir que se abra la app de Vocci.
        private const val PULSE_MEANS_RECORDING = false
        private const val HEADLESS_RECENT_MS = 150_000L
        private const val AUTO_OPEN_EVERY_MS = 120_000L
        private const val BACK_HOME_MS = 4_000L
        private const val PULSE_GAP_MS = 90_000L   // los latidos llegan cada ~60 s
        private const val PULSE_REPEAT_MS = 20_000L
    }
}

class MuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Guard.mute(context)
}
