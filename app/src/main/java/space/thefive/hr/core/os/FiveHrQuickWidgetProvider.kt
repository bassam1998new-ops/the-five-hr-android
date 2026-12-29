package space.thefive.hr.core.os

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import space.thefive.hr.MainActivity
import space.thefive.hr.R

/**
 * Privacy-safe Home Screen AppWidget (`#2902`) offering one-tap Check-in and Ask Dina
 * launch actions. Stores and displays zero PII or HR record contents on the launcher.
 */
class FiveHrQuickWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_five_hr_quick)
            views.setOnClickPendingIntent(
                R.id.widget_checkin_cta,
                buildAreaPendingIntent(context, "attendance", REQ_CHECKIN),
            )
            views.setOnClickPendingIntent(
                R.id.widget_dina_cta,
                buildAreaPendingIntent(context, "dina", REQ_DINA),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildAreaPendingIntent(
        context: Context,
        area: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_PUSH_AREA, area)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val REQ_CHECKIN = 4101
        const val REQ_DINA = 4102
    }
}
