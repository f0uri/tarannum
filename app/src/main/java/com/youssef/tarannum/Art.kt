package com.youssef.tarannum

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import okhttp3.Request

/** Cover art: fetched once over the same client as everything else, and kept in memory. */
object Art {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun cached(url: String): ImageBitmap? = cache.get(url)

    fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        val request = Request.Builder().url(url).header("User-Agent", InnerTube.webUserAgent).build()
        InnerTube.http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bytes = response.body?.bytes() ?: return null
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val image = bitmap.asImageBitmap()
            cache.put(url, image)
            return image
        }
    }
}
