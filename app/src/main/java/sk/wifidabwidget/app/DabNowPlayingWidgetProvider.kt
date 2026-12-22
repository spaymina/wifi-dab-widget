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
                // 1. Chýba povolenie -> statický režim s textom
                views.setViewVisibility(R.id.static_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_flipper, View.GONE)
                views.setViewVisibility(R.id.iv_status_icon, View.GONE)
                views.setViewVisibility(R.id.layout_permission_warning, View.VISIBLE)

            } else if (!isDabPlaying || (currentStation.isBlank() && currentTitle.isBlank())) {
                // 2. Rádio je vypnuté alebo ešte neprišli texty -> statický režim s veľkou ikonou (červená/zelená)
                views.setViewVisibility(R.id.static_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_flipper, View.GONE)
                views.setViewVisibility(R.id.iv_status_icon, View.VISIBLE)
                views.setViewVisibility(R.id.layout_permission_warning, View.GONE)

                val tintColor = if (isDabPlaying) {
                    Color.parseColor("#166534") // Tmavozelená (zapnuté, načítava sa)
                } else {
                    Color.parseColor("#991B1B") // Tmavočervená (vypnuté)
                }
                views.setInt(R.id.iv_status_icon, "setColorFilter", tintColor)

            } else {
                // 3. Hrá stanica a máme texty -> zapneme otáčací ViewFlipper
                views.setViewVisibility(R.id.static_container, View.GONE)
                views.setViewVisibility(R.id.widget_flipper, View.VISIBLE)

                // Nastavenie 1. strany (logo stanice alebo zelená ikona)
                if (currentLogo != null) {
                    views.setViewVisibility(R.id.iv_station_logo, View.VISIBLE)
                    views.setViewVisibility(R.id.iv_flipper_fallback_icon, View.GONE)
                    views.setImageViewBitmap(R.id.iv_station_logo, currentLogo)
                } else {
                    views.setViewVisibility(R.id.iv_station_logo, View.GONE)
                    views.setViewVisibility(R.id.iv_flipper_fallback_icon, View.VISIBLE)
                    views.setInt(R.id.iv_flipper_fallback_icon, "setColorFilter", Color.parseColor("#166534"))
                }

                // Formátovanie textov (nahradenie pomlčiek a podčiarkovníkov pre pekné zalamovanie slov)
                val formattedStation = currentStation
                    .replace("_", " ")
                    .replace("-", " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()

                val formattedTitle = currentTitle
                    .replace("_", " ")
                    .replace(" - ", "\n")
                    .replace("-", " ")
                    .replace(Regex("[ \\t]+"), " ")
                    .trim()

                // Nastavenie 2. strany (názov stanice a relácie/skladby)
                if (formattedStation.isBlank()) {
                    views.setViewVisibility(R.id.tv_station_name, View.GONE)
                } else {
                    views.setViewVisibility(R.id.tv_station_name, View.VISIBLE)
                    views.setTextViewText(R.id.tv_station_name, formattedStation)
                }

                if (formattedTitle.isBlank()) {
                    views.setViewVisibility(R.id.tv_song_title, View.GONE)
                } else {
                    views.setViewVisibility(R.id.tv_song_title, View.VISIBLE)
                    views.setTextViewText(R.id.tv_song_title, formattedTitle)
                }
            }

            // Kliknutie na celý widget (otvorí nastavenia povolení alebo spustí DAB-Z)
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
