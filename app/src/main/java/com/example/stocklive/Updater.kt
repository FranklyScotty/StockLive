package com.example.stocklive

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val LATEST = "https://api.github.com/repos/FranklyScotty/StockLive/releases/latest"

private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
    connectTimeout = 10000
    readTimeout = 30000
    setRequestProperty("User-Agent", "StockLive")
    if (responseCode != 200) throw java.io.IOException("server said $responseCode")
}

/** Blocking. Returns a message for the user. Android itself rejects an APK signed with a different key. */
fun update(context: Context): String {
    val release = JSONObject(open(LATEST).inputStream.bufferedReader().use { it.readText() })
    val tag = release.getString("tag_name")
    val current = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    if (!isNewer(tag, current)) return "You have the latest version ($current)"
    val assets = release.getJSONArray("assets")
    val url = (0 until assets.length()).map { assets.getJSONObject(it).getString("browser_download_url") }
        .first { it.startsWith("https://") && it.endsWith(".apk") }

    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setAppPackageName(context.packageName)
    val id = installer.createSession(params)
    try {
        installer.openSession(id).use { session ->
            session.openWrite("app.apk", 0, -1).use { out ->
                open(url).inputStream.use { it.copyTo(out) }
                session.fsync(out)
            }
            val result = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(result.intentSender)
        }
    } catch (e: Exception) {
        installer.abandonSession(id)
        throw e
    }
    return "Installing $tag…"
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let {
                    context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> Toast.makeText(context, "Update not installed: " +
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), Toast.LENGTH_LONG).show()
        }
    }
}
