package ai.gadgetlab.vigia

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class GuardState(
    val connected: Boolean = false,
    val recordingSince: Long? = null,
    val muted: Boolean = false,
)

/** El vigía: mientras el anillo graba, mantiene el cronómetro y da los avisos. Todo en el hilo principal. */
object Guard {
    private const val CH_STATUS = "estado"
    private const val CH_ALERT = "avisos2" // «avisos» era silencioso y el reloj no vibraba
    private val PATTERN = longArrayOf(0, 170, 130, 170, 130, 420)
    private const val ID_STATUS = 1
    private const val ID_ALERT = 2
    private const val ID_HEADLESS = 3
    private const val MAX_MS = 8L * 60 * 60 * 1000 // el anillo graba 8 h como mucho

    private val _state = MutableStateFlow(GuardState())
    val state: StateFlow<GuardState> = _state

    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var app: Context? = null
    private val tick = Runnable { onTick() }

    fun setConnected(connected: Boolean) {
        _state.value = _state.value.copy(connected = connected)
    }

    fun onRecording(context: Context, since: Long) {
        if (_state.value.recordingSince != null) return
        val ctx = context.applicationContext
        app = ctx
        val prefs = Prefs(ctx)
        _state.value = _state.value.copy(recordingSince = since, muted = false)
        prefs.lastStart = since
        prefs.lastDurationSec = 0
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vigia:grabando").apply { acquire(MAX_MS) }
        ensureChannels(ctx)
        showStatus(ctx)
        val first = (if (prefs.graceSec > 0) prefs.graceSec else prefs.intervalSec) * 1000L
        val already = System.currentTimeMillis() - since
        handler.postDelayed(tick, (first - already).coerceAtLeast(1000))
    }

    fun onStopped(context: Context) {
        val since = _state.value.recordingSince ?: return
        val ctx = context.applicationContext
        handler.removeCallbacks(tick)
        Prefs(ctx).lastDurationSec = (System.currentTimeMillis() - since) / 1000
        _state.value = _state.value.copy(recordingSince = null, muted = false)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancel(ID_STATUS)
        nm.cancel(ID_ALERT)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    fun mute(context: Context) {
        if (_state.value.recordingSince == null) return
        val ctx = context.applicationContext
        handler.removeCallbacks(tick)
        _state.value = _state.value.copy(muted = true)
        ctx.getSystemService(NotificationManager::class.java).cancel(ID_ALERT)
        showStatus(ctx)
    }

    private fun onTick() {
        val ctx = app ?: return
        val since = _state.value.recordingSince ?: return
        if (_state.value.muted) return
        val elapsed = System.currentTimeMillis() - since
        if (elapsed > MAX_MS) { onStopped(ctx); return }
        val prefs = Prefs(ctx)
        vibrate(ctx)
        if (prefs.alertNotification) showAlert(ctx, elapsed, prefs.intervalSec)
        handler.postDelayed(tick, prefs.intervalSec * 1000L)
    }

    /**
     * Vocci está en segundo plano sin haberse abierto (ver Vocci.kt): en ese estado no dice cuándo
     * graba el anillo, así que la Vigía está ciega. Pedimos que se abra la app con un aviso que
     * se mantiene mientras dure ese estado: cada latido (uno por minuto) lo renueva y, cuando los
     * latidos paran porque Vocci ya está abierta, caduca solo. Vibra como mucho una vez cada 3 horas.
     */
    fun noticeHeadless(context: Context) {
        val ctx = context.applicationContext
        val prefs = Prefs(ctx)
        if (!prefs.enabled) return
        val now = System.currentTimeMillis()
        val alert = now - prefs.lastHeadlessNotice >= 3 * 3600_000L
        if (alert) prefs.lastHeadlessNotice = now
        ensureChannels(ctx)
        val launch = ctx.packageManager.getLaunchIntentForPackage(Vocci.PACKAGE)
        val open = if (launch != null) PendingIntent.getActivity(
            ctx, 2, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        ) else openApp(ctx)
        val b = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_ring)
            .setColor(ctx.getColor(R.color.orange))
            .setContentTitle(ctx.getString(R.string.headless_title))
            .setContentText(ctx.getString(R.string.headless_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(ctx.getString(R.string.headless_text)))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSilent(!alert)
            .setAutoCancel(true)
            .setTimeoutAfter(150_000)
            .setContentIntent(open)
        notifySafely(ctx, ID_HEADLESS, b)
    }

    fun clearHeadless(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID_HEADLESS)
    }

    fun vibrate(context: Context) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        val effect = VibrationEffect.createWaveform(PATTERN, -1)
        // Uso «alarma»: vibra aunque el móvil esté en silencio y aunque la app esté en segundo plano.
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("avisos")
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, ctx.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW)
                .apply { description = ctx.getString(R.string.channel_status_desc); setShowBadge(false) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, ctx.getString(R.string.channel_alert), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    description = ctx.getString(R.string.channel_alert_desc)
                    setSound(null, null)
                    // Con vibración en el canal, para que el reloj trate el aviso como una alerta y vibre.
                    // En el móvil manda la nuestra (uso «alarma»), que tiene prioridad sobre la del canal.
                    enableVibration(true)
                    vibrationPattern = PATTERN
                    setShowBadge(false)
                }
        )
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun muteIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, MuteReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun showStatus(ctx: Context) {
        val s = _state.value
        val since = s.recordingSince ?: return
        val b = NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_ring)
            .setColor(ctx.getColor(R.color.orange))
            .setContentTitle(ctx.getString(R.string.notif_recording_title))
            .setContentText(ctx.getString(if (s.muted) R.string.notif_muted_text else R.string.notif_recording_text))
            .setWhen(since).setShowWhen(true).setUsesChronometer(true)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx))
        if (!s.muted) b.addAction(0, ctx.getString(R.string.action_mute), muteIntent(ctx))
        notifySafely(ctx, ID_STATUS, b)
    }

    private fun showAlert(ctx: Context, elapsedMs: Long, intervalSec: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancel(ID_ALERT) // nueva cada vez, para que el reloj vuelva a avisar
        val b = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_ring)
            .setColor(ctx.getColor(R.color.orange))
            .setContentTitle(ctx.getString(R.string.alert_title))
            .setContentText(ctx.getString(R.string.alert_text, Fmt.words(ctx, elapsedMs)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(intervalSec * 1000L + 5000)
            .setContentIntent(openApp(ctx))
            .addAction(0, ctx.getString(R.string.action_mute), muteIntent(ctx))
        notifySafely(ctx, ID_ALERT, b)
    }

    private fun notifySafely(ctx: Context, id: Int, b: NotificationCompat.Builder) {
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(id, b.build())
        } catch (_: SecurityException) {
            // sin permiso de notificaciones: se queda solo con la vibración
        }
    }
}

object Fmt {
    /** 04:12 o 1:04:12 */
    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    /** «45 s», «4 min», «1 h 12 min» */
    fun words(ctx: Context, ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60
        return when {
            h > 0 -> ctx.getString(R.string.dur_h_min, h, m)
            m > 0 -> ctx.getString(R.string.dur_min, m)
            else -> ctx.getString(R.string.dur_s, s)
        }
    }
}
