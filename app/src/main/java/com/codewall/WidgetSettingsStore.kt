package com.codewall

import android.content.Context
import android.content.SharedPreferences

/**
 * Per-widget settings. Every launcher widget is isolated by its appWidgetId.
 * The small preference records are intentionally kept out of the wallpaper preferences.
 */
data class PoiWidgetSettings(
    val title: String,
    val subtitle: String,
    val background: Int,
    val foreground: Int,
    val accent: Int,
    val backgroundAlpha: Int,
    val cornerRadiusDp: Int,
    val showDate: Boolean,
    val autoSync: Boolean
)

object WidgetSettingsStore {
    private const val FILE = "poipaper_system_widgets"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(id: Int, field: String) = "widget_${id}_$field"

    fun read(context: Context, id: Int, defaultTitle: String): PoiWidgetSettings {
        val p = prefs(context)
        return PoiWidgetSettings(
            title = p.getString(key(id, "title"), defaultTitle) ?: defaultTitle,
            subtitle = p.getString(key(id, "subtitle"), "PoiPaper Studio") ?: "PoiPaper Studio",
            background = p.getInt(key(id, "background"), 0xCC101827.toInt()),
            foreground = p.getInt(key(id, "foreground"), 0xFFF4F7FF.toInt()),
            accent = p.getInt(key(id, "accent"), 0xFF52F5C5.toInt()),
            backgroundAlpha = p.getInt(key(id, "alpha"), 80).coerceIn(0, 100),
            cornerRadiusDp = p.getInt(key(id, "radius"), 20).coerceIn(0, 36),
            showDate = p.getBoolean(key(id, "show_date"), true),
            autoSync = p.getBoolean(key(id, "auto_sync"), true)
        )
    }

    fun write(context: Context, id: Int, settings: PoiWidgetSettings) {
        prefs(context).edit()
            .putString(key(id, "title"), settings.title.take(80))
            .putString(key(id, "subtitle"), settings.subtitle.take(120))
            .putInt(key(id, "background"), settings.background)
            .putInt(key(id, "foreground"), settings.foreground)
            .putInt(key(id, "accent"), settings.accent)
            .putInt(key(id, "alpha"), settings.backgroundAlpha.coerceIn(0, 100))
            .putInt(key(id, "radius"), settings.cornerRadiusDp.coerceIn(0, 36))
            .putBoolean(key(id, "show_date"), settings.showDate)
            .putBoolean(key(id, "auto_sync"), settings.autoSync)
            .apply()
    }

    fun delete(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { id ->
            listOf("title", "subtitle", "background", "foreground", "accent", "alpha", "radius", "show_date", "auto_sync")
                .forEach { edit.remove(key(id, it)) }
        }
        edit.apply()
    }
}
