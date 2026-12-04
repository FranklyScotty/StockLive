package com.example.stocklive

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant

private fun alarm(context: Context) = PendingIntent.getBroadcast(
    context, 0, Intent(context, ScheduleReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)

fun scheduleNext(context: Context) {
    val manager = context.getSystemService(AlarmManager::class.java)
    val time = nextChange(Instant.now()).toEpochMilli()
    // Only an exact alarm is allowed to start the service from the background.
    if (manager.canScheduleExactAlarms())
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(context))
    else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(context))
}

fun cancelSchedule(context: Context) =
    context.getSystemService(AlarmManager::class.java).cancel(alarm(context))

/** Runs at each show/hide time, and after a reboot or app update, which both drop alarms. */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", false)) return
        scheduleNext(context)
        val service = Intent(context, QuoteService::class.java)
        // Crypto never closes, so a list with crypto stays up.
        val crypto = parseSymbols(prefs.getString("symbols", "")!!).any { it.endsWith("-USD") }
        if (crypto || isShowTime(Instant.now())) {
            try {
                context.startForegroundService(service)
            } catch (e: IllegalStateException) {
                android.util.Log.w("StockLive", "Android refused a background start", e)
            }
        } else context.stopService(service)
    }
}
