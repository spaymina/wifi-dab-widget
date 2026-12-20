package sk.wifidabwidget.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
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

        var isDabPlaying: Boolean = false
        var currentStation: String = ""
        var currentTitle: String = ""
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
                // Chýba povolenie -> zobrazíme rovno 2. stranu s textom a zastavíme pretáčanie
                views.setDisplayedChild(R.id.widget_flipper, 1)
                views.setBoolean(R.id.widget_flipper, "setAutoStart", false)
                views.setViewVisibility(R.id.tv_station_name, View.VISIBLE)
                views.setViewVisibility(R.id.tv_song_title, View.VISIBLE)
                views.setTextViewText(R.id.tv_station_name, "Povoliť prístup")
                views.setTextViewText(R.id.tv_song_title, "Klikni pre nastavenie")
            } else if (!isDabPlaying || (currentStation.isBlank() && currentTitle.isBlank())) {
                // Rádio je vypnuté alebo ešte neprišli texty -> ukážeme len 1. stranu (veľkú ikonu) bez pretáčania
                views.setDisplayedChild(R.id.widget_flipper, 0)
                views.setBoolean(R.id.widget_flipper, "setAutoStart", false)
            } else {
                // Hrá stanica a máme texty -> zapneme automatické pretáčanie medzi logom a textom
                views.setBoolean(R.id.widget_flipper, "setAutoStart", true)

                if (currentStation.isBlank()) {
                    views.setViewVisibility(R.id.tv_station_name, View.GONE)
                } else {
                    views.setViewVisibility(R.id.tv_station_name, View.VISIBLE)
                    views.setTextViewText(R.id.tv_station_name, currentStation)
                }

                if (currentTitle.isBlank()) {
                    views.setViewVisibility(R.id.tv_song_title, View.GONE)
                } else {
                    views.setViewVisibility(R.id.tv_song_title, View.VISIBLE)
                    views.setTextViewText(R.id.tv_song_title, currentTitle)
                }
            }

            if (currentLogo != null) {
                views.setImageViewBitmap(R.id.iv_station_logo, currentLogo)
                views.setInt(R.id.iv_station_logo, "setColorFilter", Color.TRANSPARENT)
            } else {
                views.setImageViewResource(R.id.iv_station_logo, R.drawable.ic_dab_on)
                val tintColor = if (isDabPlaying) {
                    Color.parseColor("#166534") // Tmavozelená
                } else {
                    Color.parseColor("#991B1B") // Tmavočervená
                }
                views.setInt(R.id.iv_station_logo, "setColorFilter", tintColor)
            }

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
            views.setOnClickPendingIntent(R.id.widget_flipper, pendingIntent)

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
