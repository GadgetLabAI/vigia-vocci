package ai.gadgetlab.vigia

import android.content.Context

/** Ajustes y el último rastro de actividad. Todo se queda en el móvil. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("vigia", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Segundos entre avisos. */
    var intervalSec: Int
        get() = sp.getInt("interval", 30)
        set(v) = sp.edit().putInt("interval", v).apply()

    /** Segundos hasta el primer aviso. 0 = se usa el intervalo. */
    var graceSec: Int
        get() = sp.getInt("grace", 60)
        set(v) = sp.edit().putInt("grace", v).apply()

    /** Notificación en cada aviso, para que llegue al reloj. */
    var alertNotification: Boolean
        get() = sp.getBoolean("alert_notification", true)
        set(v) = sp.edit().putBoolean("alert_notification", v).apply()

    var lastStart: Long
        get() = sp.getLong("last_start", 0)
        set(v) = sp.edit().putLong("last_start", v).apply()

    var lastDurationSec: Long
        get() = sp.getLong("last_duration", 0)
        set(v) = sp.edit().putLong("last_duration", v).apply()

    /** Título de Vocci que no conocemos (por si cambian el texto de la notificación). */
    var unknownTitle: String?
        get() = sp.getString("unknown_title", null)
        set(v) = sp.edit().putString("unknown_title", v).apply()

    var lastHeadlessNotice: Long
        get() = sp.getLong("last_headless_notice", 0)
        set(v) = sp.edit().putLong("last_headless_notice", v).apply()
}
