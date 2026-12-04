package com.example.stocklive

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.DynamicColors
import com.google.android.material.textfield.TextInputEditText
import java.time.Instant

class MainActivity : AppCompatActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startTicker() else toast("Allow notifications to show prices")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        findViewById<TextInputEditText>(R.id.symbols).setText(prefs.getString("symbols", "AAPL, MSFT, SPY"))
        findViewById<MaterialButtonToggleGroup>(R.id.interval).check(
            when (prefs.getInt("seconds", 60)) { 15 -> R.id.s15; 300 -> R.id.s300; else -> R.id.s60 })

        findViewById<MaterialButtonToggleGroup>(R.id.mode).check(
            when (prefs.getString("mode", "percent")) { "dollar" -> R.id.dollar; "total" -> R.id.total; else -> R.id.percent })

        findViewById<android.view.View>(R.id.start).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(this).areNotificationsEnabled())
                askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else startTicker()
        }
        findViewById<android.view.View>(R.id.stop).setOnClickListener {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
            cancelSchedule(this)
            stopService(Intent(this, QuoteService::class.java))
        }
        findViewById<android.view.View>(R.id.update).setOnClickListener { checkForUpdate(it) }
    }

    private fun checkForUpdate(button: android.view.View) {
        button.isEnabled = false
        toast("Checking…")
        kotlin.concurrent.thread {
            val message = try {
                update(applicationContext)
            } catch (e: Exception) {
                "Update failed: ${e.message}"
            }
            runOnUiThread {
                button.isEnabled = true
                toast(message)
            }
        }
    }

    private fun startTicker() {
        val symbols = parseSymbols(findViewById<TextInputEditText>(R.id.symbols).text.toString())
        if (symbols.isEmpty()) return toast("Enter at least one symbol")
        val seconds = when (findViewById<MaterialButtonToggleGroup>(R.id.interval).checkedButtonId) {
            R.id.s15 -> 15; R.id.s300 -> 300; else -> 60
        }
        val mode = when (findViewById<MaterialButtonToggleGroup>(R.id.mode).checkedButtonId) {
            R.id.dollar -> "dollar"; R.id.total -> "total"; else -> "percent"
        }
        getSharedPreferences("settings", MODE_PRIVATE).edit()
            .putString("mode", mode)
            .putBoolean("enabled", true)
            .putString("symbols", symbols.joinToString(", ")).putInt("seconds", seconds).apply()
        scheduleNext(this)
        val service = Intent(this, QuoteService::class.java)
        // Crypto never closes, so it starts at any hour.
        if (isShowTime(Instant.now()) || symbols.any { it.endsWith("-USD") }) startForegroundService(service)
        else {
            stopService(service)
            toast("Live notifications will start at market open")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
