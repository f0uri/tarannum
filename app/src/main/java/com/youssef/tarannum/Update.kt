package com.youssef.tarannum

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The update check, against this repository's own releases.
 *
 * It is silent when the app opens: a check that announces itself on every launch is noise. A
 * newer tag turns the row green with an install action, and the install happens from inside the
 * app because there is no store in the middle.
 */
object Update {

    /** The repository this app updates itself from. Change it with the name. */
    const val REPO = "f0uri/tarannum"

    private const val LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest"

    data class Info(val version: String, val apkUrl: String)

    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** The newest published release, or null when it cannot be read. */
    fun latest(): Info? = try {
        val request = Request.Builder()
            .url(LATEST)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.content.orEmpty().removePrefix("v")
            val apk = (root["assets"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("browser_download_url")?.jsonPrimitive?.content }
                ?.firstOrNull { it.endsWith(".apk") }
                .orEmpty()
            if (tag.isEmpty() || apk.isEmpty()) null else Info(tag, apk)
        }
    } catch (error: Exception) {
        null
    }

    /** Downloads the APK into the cache, reporting whole percent as it goes. */
    fun download(context: Context, url: String, onProgress: (Int) -> Unit): File? = try {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            val total = body.contentLength()
            val file = File(context.cacheDir, "tarannum-update.apk")
            file.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var written = 0L
                var lastPercent = -1
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
            file
        }
    } catch (error: Exception) {
        null
    }

    /** Hands the downloaded file to the system installer. */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
