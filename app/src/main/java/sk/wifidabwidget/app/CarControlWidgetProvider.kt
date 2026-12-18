package sk.carcontrolwidget.app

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

class CarControlWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_SET_WIFI = "sk.carcontrolwidget.app.ACTION_SET_WIFI"
        const val ACTION_SET_DAB = "sk.carcontrolwidget.app.ACTION_SET_DAB"
        const val EXTRA_STATE = "extra_state"

        // Názov balíka pre DAB-Z
        const val DAB_PACKAGE_NAME = "com.zoulou.dab"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidget(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return

        // Okamžitá aktualizácia pri externej zmene WiFi
        if (action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CarControlWidgetProvider::class.java))
            updateWidget(context, manager, ids)
            return
        }

        if (action == ACTION_SET_WIFI || action == ACTION_SET_DAB) {
            val pending = goAsync()
            thread {
                try {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, CarControlWidgetProvider::class.java))
                    val enable = intent.getBooleanExtra(EXTRA_STATE, false)

                    when (action) {
                        ACTION_SET_WIFI -> {
                            setWifiRoot(enable)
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

    private fun setWifiRoot(enable: Boolean) {
        val cmd = if (enable) "svc wifi enable" else "svc wifi disable"
        runRootCommands(cmd)
    }

    private fun setDabState(context: Context, enable: Boolean) {
        if (enable) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(DAB_PACKAGE_NAME)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                runRootCommands("monkey -p $DAB_PACKAGE_NAME -c android.intent.category.LAUNCHER 1")
            }
        } else {
            runRootCommands("am force-stop $DAB_PACKAGE_NAME")
        }
    }

    private fun runRootCommands(vararg commands: String) {
        val process = Runtime.getRuntime().exec("su")
        DataOutputStream(process.outputStream).use { os ->
            for (cmd in commands) {
                os.writeBytes("$cmd\n")
            }
            os.writeBytes("exit\n")
            os.flush()
        }
        process.waitFor()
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
        val wifiOn = forcedWifiState ?: isWifiEnabled(context)
        val dabOn = forcedDabState ?: isDabRunning()

        val views = RemoteViews(context.packageName, R.layout.widget_car_control)

        val onColor = Color.parseColor("#38BDF8")   // Modrá pre aktívne ON
        val offColor = Color.parseColor("#F87171")  // Červená pre aktívne OFF
        val normalColor = Color.WHITE

        // WiFi farby
        views.setTextColor(R.id.btn_wifi_on, if (wifiOn) onColor else normalColor)
        views.setTextColor(R.id.btn_wifi_off, if (!wifiOn) offColor else normalColor)

        // DAB farby
        views.setTextColor(R.id.btn_dab_on, if (dabOn) onColor else normalColor)
        views.setTextColor(R.id.btn_dab_off, if (!dabOn) offColor else normalColor)

        // Click listenery
        views.setOnClickPendingIntent(R.id.btn_wifi_on, createStateIntent(context, 1, ACTION_SET_WIFI, true))
        views.setOnClickPendingIntent(R.id.btn_wifi_off, createStateIntent(context, 2, ACTION_SET_WIFI, false))
        views.setOnClickPendingIntent(R.id.btn_dab_on, createStateIntent(context, 3, ACTION_SET_DAB, true))
        views.setOnClickPendingIntent(R.id.btn_dab_off, createStateIntent(context, 4, ACTION_SET_DAB, false))

        manager.updateAppWidget(ids, views)
    }

    private fun createStateIntent(context: Context, requestCode: Int, actionName: String, state: Boolean): PendingIntent {
        val intent = Intent(context, CarControlWidgetProvider::class.java).apply {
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
