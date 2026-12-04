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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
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
import java.time.Instant
import java.util.Date

private class Quote(val price: Double, val previous: Double, val closes: List<Double>, val stale: Boolean = false)

class QuoteService : Service() {
    private val thread = HandlerThread("quotes").apply { start() }
    private val handler by lazy { Handler(thread.looper) }
    @Volatile private var stopped = false
    // Set once prices were fetched after the close; no more requests until the market reopens.
    // Only touched on the handler thread.
    private var awaitingTrades = false
    private var haveClosingPrices = false

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            val seconds = getSharedPreferences("settings", MODE_PRIVATE).getInt("seconds", 60)
            handler.removeCallbacks(this)
            // Right after the open, retry quickly until today's first trades arrive.
            if (!stopped) handler.postDelayed(this, (if (awaitingTrades) minOf(seconds, 15) else seconds) * 1000L)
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
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, ID, build("Loading prices…", "", null, null, R.drawable.ic_stock), type)
        // Start / update always fetches once, even when closed, so new settings show.
        handler.post { haveClosingPrices = false }
        kick()
        return START_STICKY
    }

    private fun kick() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    // shortcut: unofficial Yahoo endpoint, no key; swap for a keyed API if it starts refusing.
    private fun fetch(symbol: String): Quote {
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/" +
            URLEncoder.encode(symbol, "UTF-8") + "?interval=5m&range=1d")
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            val result = JSONObject(connection.inputStream.bufferedReader().readText())
                .getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val meta = result.getJSONObject("meta")
            // Gaps come back as null, and there are no closes at all before the first trade.
            val array = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).optJSONArray("close")
            val closes = (0 until (array?.length() ?: 0)).map { array!!.optDouble(it) }.filterNot { it.isNaN() }
            val price = meta.getDouble("regularMarketPrice")
            val lastTrade = Instant.ofEpochSecond(meta.getLong("regularMarketTime"))
            // Nothing traded yet today: show no change and no chart rather than yesterday's.
            if (!symbol.endsWith("-USD") && isStale(lastTrade, Instant.now()))
                return Quote(price, price, emptyList(), stale = true)
            return Quote(price, meta.getDouble("chartPreviousClose"), closes)
        } finally {
            connection.disconnect()
        }
    }

    private fun chart(quote: Quote): Bitmap? {
        val heights = chartHeights(quote.closes, quote.previous)
        if (heights.size < 2) return null
        val width = 256f
        val height = 192f
        val pad = 8f
        val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.GRAY
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawLine(pad, height / 2, width - pad, height / 2, paint)
        val path = Path()
        heights.forEachIndexed { i, h ->
            val x = pad + i * (width - 2 * pad) / (heights.size - 1)
            val y = pad + h * (height - 2 * pad)
            // The line begins on the middle (starting price) line.
            if (i == 0) path.moveTo(x, height / 2)
            path.lineTo(x, y)
        }
        paint.pathEffect = null
        paint.strokeWidth = 7f
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = getColor(
            if (quote.price < quote.previous) android.R.color.holo_red_light else android.R.color.holo_green_dark)
        canvas.drawPath(path, paint)
        return bitmap
    }

    private fun refresh() {
        val symbols = parseSymbols(getSharedPreferences("settings", MODE_PRIVATE).getString("symbols", "")!!)
        val body = StringBuilder()
        val open = isMarketOpen(symbols, Instant.now())
        if (!open && haveClosingPrices) return
        var title = ""
        var chip: String? = null
        var graph: Bitmap? = null
        val mode = getSharedPreferences("settings", MODE_PRIVATE).getString("mode", "percent")!!
        var failed = 0
        var icon = R.drawable.ic_stock
        awaitingTrades = false
        for (symbol in symbols) {
            val row = try {
                val quote = fetch(symbol)
                if (quote.stale) awaitingTrades = true
                if (chip == null) {
                    chip = chipText(quote.price, quote.previous, mode)
                    icon = when {
                        quote.price > quote.previous -> R.drawable.ic_up
                        quote.price < quote.previous -> R.drawable.ic_down
                        else -> R.drawable.ic_stock
                    }
                }
                // The chart is for the first symbol, the one in the title.
                if (title.isEmpty()) graph = chart(quote)
                line(symbol, quote.price, quote.previous, mode)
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
        if (!open) body.append(" · Market closed")
        haveClosingPrices = !open && failed == 0
        getSystemService(NotificationManager::class.java)
            .notify(ID, build(title.ifEmpty { "No symbols set" }, body, chip, graph, icon))
    }

    private fun build(title: String, body: CharSequence, chip: String?, graph: Bitmap?, icon: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(icon)
            .setColor(getColor(android.R.color.system_accent1_600))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setLargeIcon(graph)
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
    }
}
