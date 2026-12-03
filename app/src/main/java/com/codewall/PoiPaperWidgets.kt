package com.codewall

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object PoiWidgetRenderer {
    const val ACTION_PREVIOUS = "com.codewall.widget.MEDIA_PREVIOUS"
    const val ACTION_PLAY = "com.codewall.widget.MEDIA_PLAY"
    const val ACTION_NEXT = "com.codewall.widget.MEDIA_NEXT"
    const val ACTION_WALLPAPER_NEXT = "com.codewall.widget.WALLPAPER_NEXT"
    const val ACTION_WALLPAPER_COLOR = "com.codewall.widget.WALLPAPER_COLOR"
    const val ACTION_WALLPAPER_FLASH = "com.codewall.widget.WALLPAPER_FLASH"

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray, kind: String) {
        ids.forEach { id ->
            val defaults = when (kind) {
                "clock" -> "PoiPaper"
                "media" -> "Now Playing"
                "battery" -> "System Aura"
                "text" -> "Your message"
                else -> "Wallpaper Studio"
            }
            val settings = WidgetSettingsStore.read(context, id, defaults)
            val layout = if (kind == "clock") R.layout.widget_poi_paper_clock else R.layout.widget_poi_paper
            val views = RemoteViews(context.packageName, layout)
            if (kind != "clock") views.setTextViewText(R.id.widget_title, titleFor(context, kind, settings.title))
            views.setTextViewText(R.id.widget_subtitle, subtitleFor(context, kind, settings.subtitle, settings.showDate))
            views.setTextColor(R.id.widget_title, settings.foreground)
            views.setTextColor(R.id.widget_subtitle, settings.accent)
            views.setImageViewBitmap(R.id.widget_background, createBackground(context, manager, id, settings))
            views.setOnClickPendingIntent(R.id.widget_root, activityIntent(context, id))
            when (kind) {
                "media" -> {
                    views.setTextViewText(R.id.widget_action_left, "◀")
                    views.setTextViewText(R.id.widget_action_center, "Ⅱ")
                    views.setTextViewText(R.id.widget_action_right, "▶")
                    views.setOnClickPendingIntent(R.id.widget_action_left, broadcast(context, id, ACTION_PREVIOUS))
                    views.setOnClickPendingIntent(R.id.widget_action_center, broadcast(context, id, ACTION_PLAY))
                    views.setOnClickPendingIntent(R.id.widget_action_right, broadcast(context, id, ACTION_NEXT))
                }
                "wallpaper" -> {
                    views.setTextViewText(R.id.widget_action_left, "✦")
                    views.setTextViewText(R.id.widget_action_center, "◉")
                    views.setTextViewText(R.id.widget_action_right, "⚡")
                    views.setOnClickPendingIntent(R.id.widget_action_left, broadcast(context, id, ACTION_WALLPAPER_NEXT))
                    views.setOnClickPendingIntent(R.id.widget_action_center, broadcast(context, id, ACTION_WALLPAPER_COLOR))
                    views.setOnClickPendingIntent(R.id.widget_action_right, broadcast(context, id, ACTION_WALLPAPER_FLASH))
                }
                else -> {
                    views.setTextViewText(R.id.widget_action_left, "")
                    views.setTextViewText(R.id.widget_action_center, "")
                    views.setTextViewText(R.id.widget_action_right, "")
                }
            }
            manager.updateAppWidget(id, views)
        }
    }

    private fun createBackground(context: Context, manager: AppWidgetManager, id: Int, settings: PoiWidgetSettings): Bitmap {
        val options = manager.getAppWidgetOptions(id)
        val density = context.resources.displayMetrics.density
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180).coerceIn(110, 600)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 70).coerceIn(50, 400)
        val width = (widthDp * density).toInt().coerceAtLeast(1)
        val height = (heightDp * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = (1.5f * density).coerceAtLeast(1f)
        val radius = settings.cornerRadiusDp * density
        val rect = RectF(inset, inset, width - inset, height - inset)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(
                settings.backgroundAlpha * 255 / 100,
                Color.red(settings.background),
                Color.green(settings.background),
                Color.blue(settings.background)
            )
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.25f * density).coerceAtLeast(1f)
            color = settings.accent
            alpha = 190
        }
        canvas.drawRoundRect(rect, radius, radius, border)
        return bitmap
    }

    private fun titleFor(context: Context, kind: String, custom: String): String = when (kind) {
        "clock" -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        "battery" -> {
            val battery = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            if (level >= 0) "$level%  ·  $custom" else custom
        }
        else -> custom
    }

    private fun subtitleFor(context: Context, kind: String, custom: String, showDate: Boolean): String = when (kind) {
        "clock" -> if (showDate) SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()) else custom
        "battery" -> {
            val battery = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            if (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL) "Заряжается" else custom
        }
        "media" -> "Открой PoiPaper для выбора источника медиа"
        else -> custom
    }

    private fun activityIntent(context: Context, id: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun broadcast(context: Context, id: Int, action: String): PendingIntent {
        val intent = Intent(context, PoiPaperWidgetActionReceiver::class.java).setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        return PendingIntent.getBroadcast(context, id * 31 + action.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

abstract class PoiPaperBaseWidget : AppWidgetProvider() {
    protected abstract val kind: String
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PoiWidgetRenderer.update(context, manager, ids, kind)
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        PoiWidgetRenderer.update(context, manager, intArrayOf(id), kind)
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetSettingsStore.delete(context, ids)
    }
}

class PoiPaperClockWidget : PoiPaperBaseWidget() { override val kind = "clock" }
class PoiPaperMediaWidget : PoiPaperBaseWidget() { override val kind = "media" }
class PoiPaperBatteryWidget : PoiPaperBaseWidget() { override val kind = "battery" }
class PoiPaperTextWidget : PoiPaperBaseWidget() { override val kind = "text" }
class PoiPaperWallpaperWidget : PoiPaperBaseWidget() { override val kind = "wallpaper" }

class PoiPaperWidgetActionReceiver : android.content.BroadcastReceiver() {
    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val downTime = android.os.SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(android.view.KeyEvent(downTime, downTime, android.view.KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(android.view.KeyEvent(downTime, android.os.SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, keyCode, 0))
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when (intent.action) {
            PoiWidgetRenderer.ACTION_PREVIOUS -> dispatchMediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            PoiWidgetRenderer.ACTION_PLAY -> dispatchMediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            PoiWidgetRenderer.ACTION_NEXT -> dispatchMediaKey(context, android.view.KeyEvent.KEYCODE_MEDIA_NEXT)
            PoiWidgetRenderer.ACTION_WALLPAPER_NEXT -> {
                val p = Prefs(context)
                p.scene = (p.scene + 1) % Formats.SCENES.size
                p.stamp = System.currentTimeMillis()
            }
            PoiWidgetRenderer.ACTION_WALLPAPER_COLOR -> {
                val p = Prefs(context)
                p.colorInt = (Prefs.PALETTE + Prefs.PALETTE2).random()
                p.stamp = System.currentTimeMillis()
            }
            PoiWidgetRenderer.ACTION_WALLPAPER_FLASH -> {
                val p = Prefs(context)
                p.touch = true
                p.stamp = System.currentTimeMillis()
            }
        }
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val manager = AppWidgetManager.getInstance(context)
            val providers = listOf(
                PoiPaperClockWidget::class.java,
                PoiPaperMediaWidget::class.java,
                PoiPaperBatteryWidget::class.java,
                PoiPaperTextWidget::class.java,
                PoiPaperWallpaperWidget::class.java
            )
            providers.forEach { provider ->
                val component = ComponentName(context, provider)
                val ids = manager.getAppWidgetIds(component)
                if (ids.contains(id)) {
                    val receiver = provider.getDeclaredConstructor().newInstance()
                    receiver.onUpdate(context, manager, ids)
                }
            }
        }
    }
}
