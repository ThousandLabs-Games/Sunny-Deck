package com.thousandlabs.sunnydeck.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.thousandlabs.sunnydeck.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Mises à jour intégrées depuis les versions publiées sur GitHub. */
class Updater {
    var latest by mutableStateOf<String?>(null)
    var progress by mutableStateOf<Float?>(null)
    var ready by mutableStateOf<File?>(null)
    var checked by mutableStateOf(false)
    private var apkUrl: String? = null

    suspend fun check() {
        val result = withContext(Dispatchers.IO) {
            try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                if (conn.responseCode != 200) return@withContext null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name")
                val code = tag.substringAfterLast('.').toIntOrNull() ?: return@withContext null
                if (code <= BuildConfig.VERSION_CODE) return@withContext null
                val assets = json.optJSONArray("assets") ?: return@withContext null
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
                }
                if (url == null) null else tag.removePrefix("v") to url
            } catch (t: Throwable) {
                null
            }
        }
        checked = true
        if (result != null) {
            latest = result.first
            apkUrl = result.second
        }
    }

    suspend fun download(ctx: Context) {
        val url = apkUrl ?: return
        progress = 0f
        val file = withContext(Dispatchers.IO) {
            try {
                val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                val out = File(dir, "SunnyDeck.apk")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val p = done.toFloat() / total
                                withContext(Dispatchers.Main) { progress = p }
                            }
                        }
                    }
                }
                out
            } catch (t: Throwable) {
                null
            }
        }
        progress = null
        if (file == null) {
            Toast.makeText(ctx, "Le téléchargement a échoué. Vérifiez votre connexion.", Toast.LENGTH_LONG).show()
        } else {
            ready = file
        }
    }

    fun install(ctx: Context) {
        val file = ready ?: return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(ctx, "Autorisez Sunny Deck à installer des applis, puis appuyez de nouveau sur Installer.", Toast.LENGTH_LONG).show()
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    companion object {
        private const val API = "https://api.github.com/repos/ThousandLabs-Games/Sunny-Deck/releases/latest"
    }
}
