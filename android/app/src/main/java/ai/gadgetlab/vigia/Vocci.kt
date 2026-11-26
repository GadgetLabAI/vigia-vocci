package ai.gadgetlab.vigia

import android.app.Notification
import android.service.notification.StatusBarNotification

/**
 * Lo que sabemos de la app de Vocci (comprobado con adb el 17 y el 18/11/2026).
 *
 * Tiene dos formas de avisar de que el anillo graba:
 * 1. Normal: notificación fija «Taking notes» en el canal `odin_live_status_v2` mientras dura.
 * 2. Si el sistema la ha relanzado y el usuario no la ha abierto: una notificación
 *    «Standing by for your ring» en el canal `legacy-ring-sync` que sale unos 6 s y se quita,
 *    una vez por minuto mientras graba. Aquí la tratamos como un latido.
 */
object Vocci {
    const val PACKAGE = "com.gygeslabs.odinclient"
    private const val LIVE_CHANNEL_PREFIX = "odin_live_status"
    private const val PULSE_CHANNEL = "legacy-ring-sync"
    private const val PULSE_TEXT = "standing by for your ring"
    private val RECORDING = listOf("taking notes")
    private val NOT_RECORDING = listOf("keep your ring nearby", "uploading", "writing it up", "syncing", "transcript ready")

    enum class Kind { RECORDING, OTHER, UNKNOWN }

    /** Solo en la versión de pruebas: `adb shell cmd notification post` hace de app de Vocci en el emulador. */
    private const val TEST_PACKAGE = "com.android.shell"

    private fun isTest(sbn: StatusBarNotification) = BuildConfig.DEBUG && sbn.packageName == TEST_PACKAGE

    fun isFrom(pkg: String): Boolean = pkg == PACKAGE || (BuildConfig.DEBUG && pkg == TEST_PACKAGE)

    fun title(sbn: StatusBarNotification): String =
        sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()

    private fun text(sbn: StatusBarNotification): String =
        sbn.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

    /** Latido del segundo modo. Por canal o por texto; el título («Vocci») es demasiado genérico. */
    fun isPulse(sbn: StatusBarNotification): Boolean {
        val byText = text(sbn).lowercase().contains(PULSE_TEXT)
        return (sbn.packageName == PACKAGE && (sbn.notification.channelId == PULSE_CHANNEL || byText)) ||
            (isTest(sbn) && byText)
    }

    fun isLive(sbn: StatusBarNotification): Boolean =
        !isPulse(sbn) && (
            (sbn.packageName == PACKAGE && (sbn.notification.channelId ?: "").startsWith(LIVE_CHANNEL_PREFIX)) ||
                isTest(sbn)
            )

    fun classify(title: String): Kind {
        val t = title.lowercase()
        return when {
            RECORDING.any { t.contains(it) } -> Kind.RECORDING
            t.isEmpty() || NOT_RECORDING.any { t.contains(it) } -> Kind.OTHER
            else -> Kind.UNKNOWN
        }
    }

    /** «Keep your ring nearby», «Uploading»…: la grabación ha terminado seguro. */
    fun isAfterRecording(title: String): Boolean {
        val t = title.lowercase()
        return NOT_RECORDING.any { t.contains(it) }
    }
}
