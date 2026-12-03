package com.example.stocklive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DateFormat
import java.util.Date

class QuoteService : Service() {
    private val thread = HandlerThread("quotes").apply { start() }
    private val handler by lazy { Handler(thread.looper) }
    @Volatile private var stopped = false

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            val seconds = getSharedPreferences("settings", MODE_PRIVATE).getInt("seconds", 60)
            handler.removeCallbacks(this)
            if (!stopped) handler.postDelayed(this, seconds * 1000L)
        }
    }
    // Delayed posts stall while the phone sleeps, so refresh as soon as the screen wakes.
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = kick()
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Live prices", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            })
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, ID, build("Loading prices…", "", null), type)
        kick()
        return START_STICKY
    }

    private fun kick() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    // shortcut: unofficial Yahoo endpoint, no key; swap for a keyed API if it starts refusing.
    private fun fetch(symbol: String): Pair<Double, Double> {
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/" +
            URLEncoder.encode(symbol, "UTF-8") + "?interval=1d&range=1d")
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            val meta = JSONObject(connection.inputStream.bufferedReader().readText())
                .getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta")
            return meta.getDouble("regularMarketPrice") to meta.getDouble("chartPreviousClose")
        } finally {
            connection.disconnect()
        }
    }

    private fun refresh() {
        val symbols = parseSymbols(getSharedPreferences("settings", MODE_PRIVATE).getString("symbols", "")!!)
        val body = StringBuilder()
        var title = ""
        var chip: String? = null
        var failed = 0
        for (symbol in symbols) {
            val row = try {
                val (price, previous) = fetch(symbol)
                if (chip == null) chip = "%.2f".format(price)
                line(symbol, price, previous)
            } catch (e: Exception) {
                failed++
                "$symbol  unavailable"
            }
            // The first row is the title, so it is not repeated in the body.
            if (title.isEmpty()) title = row else body.appendLine(row)
        }
        if (stopped) return
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        body.append("${if (failed == 0) "Updated" else "Checked"} $time")
        getSystemService(NotificationManager::class.java)
            .notify(ID, build(title.ifEmpty { "No symbols set" }, body, chip))
    }

    private fun build(title: String, body: CharSequence, chip: String?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, QuoteService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stock)
            .setColor(getColor(android.R.color.system_accent1_600))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
            .build()
    }

    override fun onDestroy() {
        stopped = true
        unregisterReceiver(screenOn)
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
        // An in-flight refresh may have re-posted just before the flag was seen.
        getSystemService(NotificationManager::class.java).cancel(ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL = "prices"
        const val ID = 1
        const val STOP = "stop"
    }
}
