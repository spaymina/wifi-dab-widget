package sk.wifidabwidget.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Build
import android.widget.RemoteViews
import java.io.DataOutputStream
import kotlin.concurrent.thread

class WifiDabWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_SET_WIFI = "sk.wifidabwidget.app.ACTION_SET_WIFI"
        const val ACTION_SET_DAB = "sk.wifidabwidget.app.ACTION_SET_DAB"
        const val EXTRA_STATE = "extra_state"

        const val DAB_PACKAGE_NAME = "com.zoulou.dab"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidget(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return

        if (action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WifiDabWidgetProvider::class.java))
            updateWidget(context, manager, ids)
            return
        }

        if (action == ACTION_SET_WIFI || action == ACTION_SET_DAB) {
            val pending = goAsync()
            thread {
                try {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, WifiDabWidgetProvider::class.java))
                    val enable = intent.getBooleanExtra(EXTRA_STATE, false)

                    when (action) {
                        ACTION_SET_WIFI -> {
                            setWifiState(context, enable)
                            updateWidget(context, manager, ids, forcedWifiState = enable)
                        }
                        ACTION_SET_DAB -> {
                            setDabState(context, enable)
                            updateWidget(context, manager, ids, forcedDabState = enable)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { pending.finish() } catch (_: Exception) { }
                }
            }
        }
    }

    private fun setWifiState(context: Context, enable: Boolean) {
        val cmd = if (enable) "svc wifi enable" else "svc wifi disable"
        val rootSuccess = runRootCommands(cmd)

        if (!rootSuccess) {
            try {
                @Suppress("DEPRECATION")
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wifiManager.isWifiEnabled = enable
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun setDabState(context: Context, enable: Boolean) {
        if (enable) {
            // Veľká ikona hneď zozelenie ešte pred načítaním stanice
            DabNowPlayingWidgetProvider.isDabPlaying = true
            DabNowPlayingWidgetProvider.updateAllWidgets(context)

            val launchIntent = context.packageManager.getLaunchIntentForPackage(DAB_PACKAGE_NAME)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                runRootCommands("monkey -p $DAB_PACKAGE_NAME -c android.intent.category.LAUNCHER 1")
            }
        } else {
            val exitIntent = Intent("com.zoulou.dab.ACTION_EXIT").apply {
                setPackage(DAB_PACKAGE_NAME)
            }
            context.sendBroadcast(exitIntent)

            runRootCommands(
                "am force-stop com.zoulou.dab",
                "am force-stop com.zoulou.dabz"
            )

            // Reset do čistej tmavočervenej ikony bez textov
            DabNowPlayingWidgetProvider.isDabPlaying = false
            DabNowPlayingWidgetProvider.currentStation = ""
            DabNowPlayingWidgetProvider.currentTitle = ""
            DabNowPlayingWidgetProvider.currentLogo = null
            DabNowPlayingWidgetProvider.updateAllWidgets(context)
        }
    }
    
    private fun runRootCommands(vararg commands: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            DataOutputStream(process.outputStream).use { os ->
                for (cmd in commands) {
                    os.writeBytes("$cmd\n")
                }
                os.writeBytes("exit\n")
                os.flush()
            }
            process.waitFor() == 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun isWifiEnabled(context: Context): Boolean {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiManager.isWifiEnabled
        } catch (_: Exception) {
            false
        }
    }

    private fun isDabRunning(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "pidof $DAB_PACKAGE_NAME"))
            val output = process.inputStream.bufferedReader().readText().trim()
            process.waitFor()
            output.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        forcedWifiState: Boolean? = null,
        forcedDabState: Boolean? = null
    ) {
        if (ids.isEmpty()) return

        val wifiOn = forcedWifiState ?: isWifiEnabled(context)
        val dabOn = forcedDabState ?: isDabRunning()

        val views = RemoteViews(context.packageName, R.layout.widget_wifi_dab)

        val activeOnColor = Color.parseColor("#B338BDF8")   // Jemná modrá (70 %)
        val activeOffColor = Color.parseColor("#B3F87171")  // Jemná červená (70 %)
        val inactiveColor = Color.parseColor("#66FFFFFF")   // Jemná tlmená biela (40 %) - NEZNEVIDITEĽNÍ IKONU!

        views.setInt(R.id.btn_wifi_on, "setColorFilter", if (wifiOn) activeOnColor else inactiveColor)
        views.setInt(R.id.btn_wifi_off, "setColorFilter", if (!wifiOn) activeOffColor else inactiveColor)

        views.setInt(R.id.btn_dab_on, "setColorFilter", if (dabOn) activeOnColor else inactiveColor)
        views.setInt(R.id.btn_dab_off, "setColorFilter", if (!dabOn) activeOffColor else inactiveColor)

        views.setOnClickPendingIntent(R.id.btn_wifi_on, createStateIntent(context, 1, ACTION_SET_WIFI, true))
        views.setOnClickPendingIntent(R.id.btn_wifi_off, createStateIntent(context, 2, ACTION_SET_WIFI, false))
        views.setOnClickPendingIntent(R.id.btn_dab_on, createStateIntent(context, 3, ACTION_SET_DAB, true))
        views.setOnClickPendingIntent(R.id.btn_dab_off, createStateIntent(context, 4, ACTION_SET_DAB, false))

        manager.updateAppWidget(ids, views)
    }

    private fun createStateIntent(context: Context, requestCode: Int, actionName: String, state: Boolean): PendingIntent {
        val intent = Intent(context, WifiDabWidgetProvider::class.java).apply {
            action = actionName
            putExtra(EXTRA_STATE, state)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}
