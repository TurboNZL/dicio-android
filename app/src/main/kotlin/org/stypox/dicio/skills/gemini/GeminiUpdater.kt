package org.stypox.dicio.skills.gemini

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Self-updater: downloads the latest APK published by the GitHub Actions workflow as the
 * `gemini-latest` release. It is signed with the same key, so Android installs it in place and
 * keeps all app data (voice models, settings).
 */
object GeminiUpdater {
    private const val RELEASE_URL =
        "https://api.github.com/repos/TurboNZL/turbodroid-auto/releases/tags/gemini-latest"

    class Latest(val commit: String, val apkUrl: String)

    private val client = OkHttpClient.Builder()
        .callTimeout(5, TimeUnit.MINUTES)
        .build()

    suspend fun fetchLatest(): Latest = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(RELEASE_URL)
            .header("Accept", "application/vnd.github+json").build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string() ?: ""
            if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
            val json = JSONObject(text)
            val commit = Regex("[0-9a-f]{40}").find(json.optString("body"))?.value ?: ""
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?: throw IOException("No APK in the release")
            Latest(commit, apk.getString("browser_download_url"))
        }
    }

    suspend fun download(context: Context, url: String): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "turbodroid-auto.apk")
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download HTTP ${response.code}")
            response.body!!.byteStream().use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        }
        file
    }

    /** @return false if the user first has to allow installing from this app */
    fun install(context: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
