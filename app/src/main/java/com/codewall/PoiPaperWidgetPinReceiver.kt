package com.codewall

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PoiPaperWidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val title = intent.getStringExtra("widget_title") ?: "PoiPaper"
        val subtitle = intent.getStringExtra("widget_subtitle") ?: "PoiPaper Studio"
        val background = intent.getIntExtra("widget_background", 0xCC101827.toInt())
        val foreground = intent.getIntExtra("widget_foreground", 0xFFF4F7FF.toInt())
        val accent = intent.getIntExtra("widget_accent", 0xFF52F5C5.toInt())
        val alpha = intent.getIntExtra("widget_alpha", 80)
        val radius = intent.getIntExtra("widget_radius", 20)
        val autoSync = intent.getBooleanExtra("widget_auto_sync", true)
        WidgetSettingsStore.write(context,id,PoiWidgetSettings(title,subtitle,background,foreground,accent,alpha,radius,true,autoSync))
        AppWidgetManager.getInstance(context).notifyAppWidgetViewDataChanged(id, intArrayOf())
        val manager=AppWidgetManager.getInstance(context)
        val provider=manager.getAppWidgetInfo(id)?.provider ?: return
        when (provider.className.substringAfterLast('.')) {
            PoiPaperClockWidget::class.java.simpleName -> PoiPaperClockWidget().onUpdate(context,manager,intArrayOf(id))
            PoiPaperMediaWidget::class.java.simpleName -> PoiPaperMediaWidget().onUpdate(context,manager,intArrayOf(id))
            PoiPaperBatteryWidget::class.java.simpleName -> PoiPaperBatteryWidget().onUpdate(context,manager,intArrayOf(id))
            PoiPaperTextWidget::class.java.simpleName -> PoiPaperTextWidget().onUpdate(context,manager,intArrayOf(id))
            PoiPaperWallpaperWidget::class.java.simpleName -> PoiPaperWallpaperWidget().onUpdate(context,manager,intArrayOf(id))
        }
    }
}
