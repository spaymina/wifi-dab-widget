package sk.wifidabwidget.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews

class DabNowPlayingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        private const val DABZ_PACKAGE = "com.zoulou.dab"

        var currentStation: String = "DAB-Z"
        var currentTitle: String = "Offline / Pozastavené"
        var currentLogo: Bitmap? = null

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, DabNowPlayingWidgetProvider::class.java)
            val ids = appWidgetManager.getAppWidgetIds(componentName)
            for (id in ids) {
                updateWidget(context, appWidgetManager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_dab_now_playing)
            val hasPermission = isNotificationServiceEnabled(context)

            if (!hasPermission) {
                views.setTextViewText(R.id.tv_station_name, "Povoliť prístup")
                views.setTextViewText(R.id.tv_song_title, "Klikni pre nastavenie")
            } else {
                views.setTextViewText(R.id.tv_station_name, currentStation)
                if (currentTitle.isBlank()) {
                    views.setViewVisibility(R.id.tv_song_title, View.GONE)
                } else {
                    views.setViewVisibility(R.id.tv_song_title, View.VISIBLE)
                    views.setTextViewText(R.id.tv_song_title, currentTitle)
                }
            }

            if (currentLogo != null) {
                views.setImageViewBitmap(R.id.iv_station_logo, currentLogo)
            } else {
                views.setImageViewResource(
                    R.id.iv_station_logo,
                    android.R.drawable.ic_media_play
                )
            }

            // Tap action: open permission settings if needed, otherwise bring DAB-Z to front
            val clickIntent = if (!hasPermission) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            } else {
                context.packageManager.getLaunchIntentForPackage(DABZ_PACKAGE)
                    ?: Intent(Settings.ACTION_SETTINGS)
            }
            clickIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

            val pendingIntent = PendingIntent.getActivity(
                context,
                101,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun isNotificationServiceEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            )
            return flat != null && flat.contains(context.packageName)
        }
    }
}
