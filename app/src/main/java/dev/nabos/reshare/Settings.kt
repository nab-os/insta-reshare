package dev.nabos.reshare

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** What to put in the message next to the media. */
enum class Extra(val label: String) {
    NOTHING("Nothing"),
    LINK("Instagram link"),
    CAPTION("Author, caption and link"),
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** App/screen to send to, or null to show the share sheet every time. */
    var target: ComponentName?
        get() = prefs.getString("target", null)?.let(ComponentName::unflattenFromString)
        set(value) = prefs.edit().putString("target", value?.flattenToString()).apply()

    var extra: Extra
        get() = prefs.getString("extra", null)?.let { runCatching { Extra.valueOf(it) }.getOrNull() }
            ?: Extra.NOTHING
        set(value) = prefs.edit().putString("extra", value.name).apply()

    /** WhatsApp only: international number whose chat opens directly (digits, country code first). */
    var whatsappNumber: String
        get() = prefs.getString("whatsapp_number", "").orEmpty()
        set(value) = prefs.edit().putString("whatsapp_number", value.filter(Char::isDigit)).apply()
}

/** An activity that accepts shared videos, e.g. "WhatsApp" or "Signal". */
data class Target(val component: ComponentName, val label: String)

object Targets {
    val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    fun list(context: Context): List<Target> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_SEND).setType("video/mp4")
        return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val app = info.activityInfo.applicationInfo.loadLabel(pm).toString()
                val screen = info.loadLabel(pm).toString()
                Target(
                    ComponentName(info.activityInfo.packageName, info.activityInfo.name),
                    if (screen == app) app else "$app — $screen",
                )
            }
            .distinctBy { it.component }
            .sortedBy { it.label.lowercase() }
    }
}
