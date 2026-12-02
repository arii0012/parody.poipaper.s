package com.codewall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.appwidget.AppWidgetManager
import android.content.ComponentName

class PoiPaperWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_TICK && intent.action != Intent.ACTION_DATE_CHANGED &&
            intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val manager = AppWidgetManager.getInstance(context)
        val providers = listOf(
            PoiPaperClockWidget::class.java,
            PoiPaperMediaWidget::class.java,
            PoiPaperBatteryWidget::class.java,
            PoiPaperTextWidget::class.java,
            PoiPaperWallpaperWidget::class.java
        )
        providers.forEach { provider ->
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            if (ids.isNotEmpty()) {
                when (provider) {
                    PoiPaperClockWidget::class.java -> PoiPaperClockWidget().onUpdate(context, manager, ids)
                    PoiPaperMediaWidget::class.java -> PoiPaperMediaWidget().onUpdate(context, manager, ids)
                    PoiPaperBatteryWidget::class.java -> PoiPaperBatteryWidget().onUpdate(context, manager, ids)
                    PoiPaperTextWidget::class.java -> PoiPaperTextWidget().onUpdate(context, manager, ids)
                    PoiPaperWallpaperWidget::class.java -> PoiPaperWallpaperWidget().onUpdate(context, manager, ids)
                }
            }
        }
    }
}
