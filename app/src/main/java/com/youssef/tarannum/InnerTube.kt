package com.youssef.tarannum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** One search result: a song. */
data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val duration: String,
    val art: String?
)

/** YouTube refused to play something, with the words it gave. */
class PlaybackRefused(message: String) : Exception(message)

/**
 * YouTube Music's own InnerTube API, the way the site calls it.
 *
 * Reading: the site's WEB_REMIX client, anonymous, with the visitor ID the front page hands out.
 * Playing: the player endpoint asked as a client that still answers with plain stream URLs, so
 * no signature deobfuscation and no PO token are needed here.
 */
object InnerTube {
    private const val ORIGIN = "https://music.youtube.com"
    private const val WATCH = "https://www.youtube.com"
    private const val CONSENT = "SOCS=CAISAiAD"
    private const val SONGS = "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"
    private const val FALLBACK_VERSION = "1.20261213.16.00"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    /** The desktop user agent the site itself uses, for reading and for cover art. */
    const val webUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var visitor: String? = null

    @Volatile
    private var version: String = FALLBACK_VERSION

    /**
     * A visitor ID, read from the front page the first time and kept: the player endpoint wants
     * one, and it is the same identity the search asks as.
     */
    fun visitorData(fresh: Boolean = false): String {
        val kept = visitor
        if (kept != null && !fresh) return kept
        val request = Request.Builder()
            .url("$ORIGIN/")
            .header("User-Agent", webUserAgent)
            .header("Cookie", CONSENT)
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(body)?.groupValues?.get(1)?.let { visitor = it }
            Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(body)?.groupValues?.get(1)?.let { version = it }
        }
        return visitor ?: throw PlaybackRefused("ما قدرتش نتواصل مع يوتيوب")
    }

    /** The first page of songs for a query, in the order the site lists them. */
    fun search(query: String): List<Track> {
        val visitorId = visitorData()
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", version)
                    put("platform", "DESKTOP")
                    put("originalUrl", ORIGIN)
                    put("visitorData", visitorId)
                    put("hl", "ar")
                    put("gl", "MA")
                })
            })
            put("query", query)
            put("params", SONGS)
        }
        val headers = mapOf(
            "User-Agent" to webUserAgent,
            "Origin" to ORIGIN,
            "X-Origin" to ORIGIN,
            "Referer" to "$ORIGIN/",
            "X-YouTube-Client-Name" to "67",
            "X-YouTube-Client-Version" to version,
            "X-Goog-Visitor-Id" to visitorId,
            "Cookie" to CONSENT
        )
        return songs(post("$ORIGIN/youtubei/v1/search?prettyPrint=false", body, headers))
    }

    /** A playable audio URL, and the client it was resolved for (its user agent matters). */
    data class Audio(val url: String, val userAgent: String)

    private data class Client(
        val name: String,
        val id: String,
        val clientVersion: String,
        val userAgent: String,
        val make: String,
        val model: String,
        val os: String,
        val osVersion: String
    )

    // The clients that answer with plain URLs. Mirrors yt-dlp's client definitions.
    private val VISIONOS = Client(
        "VISIONOS", "101", "1.02",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
        "Apple", "RealityDevice17,1", "visionOS", "26.5.23O471"
    )
    private val ANDROID_VR = Client(
        "ANDROID_VR", "28", "1.73.21",
        "com.google.android.apps.youtube.vr.oculus/1.73.21 (Linux; U; Android 12; GB) gzip",
        "Oculus", "Quest 3", "Android", "12"
    )
    private val IOS_PRODUCER = Client(
        "IOS_PRODUCER", "92", "0.147.945",
        "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        "Apple", "iPhone16,2", "iPhone", "18.3.2.22D82"
    )

    /**
     * The audio stream of a song: AAC in MP4 first, which every phone decodes, then Opus, then
     * the HLS manifest as a last resort.
     */
    fun audio(videoId: String): Audio {
        var reason = "ما لقيتش رابط التشغيل"
        for (client in listOf(VISIONOS, ANDROID_VR, IOS_PRODUCER)) {
            val visitorId = visitorData()
            val body = buildJsonObject {
                put("context", buildJsonObject {
                    put("client", buildJsonObject {
                        put("clientName", client.name)
                        put("clientVersion", client.clientVersion)
                        put("deviceMake", client.make)
                        put("deviceModel", client.model)
                        put("userAgent", client.userAgent)
                        put("osName", client.os)
                        put("osVersion", client.osVersion)
                        put("hl", "en")
                        put("gl", "US")
                        put("visitorData", visitorId)
                    })
                })
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }
            val headers = mapOf(
                "User-Agent" to client.userAgent,
                "X-YouTube-Client-Name" to client.id,
                "X-YouTube-Client-Version" to client.clientVersion,
                "X-Goog-Visitor-Id" to visitorId,
                "Origin" to WATCH
            )
            val root = post("$WATCH/youtubei/v1/player?prettyPrint=false", body, headers)
            val status = (root["playabilityStatus"] as? JsonObject)
            if (status?.get("status").text() != "OK") {
                reason = status?.get("reason").text() ?: status?.get("status").text() ?: reason
                continue
            }
            val streaming = root["streamingData"] as? JsonObject
            val formats = streaming?.get("adaptiveFormats") as? JsonArray ?: JsonArray(emptyList())
            val audio = formats.mapNotNull { it as? JsonObject }
                .filter { it["mimeType"].text()?.startsWith("audio/") == true }
            for (itag in listOf("140", "251", "139")) {
                val match = audio.firstOrNull { it["itag"].text() == itag && it["url"] != null }
                val url = match?.get("url").text()
                if (url != null) return Audio(url, client.userAgent)
            }
            val hls = streaming?.get("hlsManifestUrl").text()
            if (hls != null) return Audio(hls, client.userAgent)
        }
        throw PlaybackRefused(reason)
    }

    private fun post(url: String, body: JsonObject, headers: Map<String, String>): JsonObject {
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_TYPE))
        headers.forEach { (name, value) -> builder.header(name, value) }
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw PlaybackRefused("يوتيوب رفض الطلب (${response.code})")
            }
            return json.parseToJsonElement(text) as? JsonObject
                ?: throw PlaybackRefused("جواب يوتيوب ما كانش مقروء")
        }
    }

    /** Every `musicResponsiveListItemRenderer` in the answer, as songs. */
    internal fun songs(root: JsonObject): List<Track> {
        val found = ArrayList<Track>()
        for (item in renderers(root, "musicResponsiveListItemRenderer")) {
            val columns = item["flexColumns"] as? JsonArray ?: continue
            val texts = columns.mapNotNull { column ->
                val renderer = (column as? JsonObject)?.get("musicResponsiveListItemFlexColumnRenderer") as? JsonObject
                val runs = (renderer?.get("text") as? JsonObject)?.get("runs") as? JsonArray
                runs?.joinToString(" ") { (it as? JsonObject)?.get("text").text().orEmpty() }
            }
            if (texts.size < 2) continue
            val id = videoIdOf(item) ?: continue
            val title = texts[0].trim()
            if (title.isEmpty()) continue
            val parts = texts[1].split("•").map { it.trim() }.filter { it.isNotEmpty() }
            val duration = parts.lastOrNull { it.matches(Regex("^\\d+:\\d\\d$")) }.orEmpty()
            val artist = parts.firstOrNull { it != duration }.orEmpty()
            found += Track(id, title, artist, duration, artworkOf(item))
        }
        return found
    }

    private fun videoIdOf(item: JsonObject): String? {
        (item["playlistItemData"] as? JsonObject)?.get("videoId").text()?.let { return it }
        val overlay = ((item["overlay"] as? JsonObject)
            ?.get("musicItemThumbnailOverlayRenderer") as? JsonObject)
        val play = (overlay?.get("content") as? JsonObject)?.get("musicPlayButtonRenderer") as? JsonObject
        (play?.get("playNavigationEndpoint") as? JsonObject)?.let { endpoint ->
            (endpoint.get("watchEndpoint") as? JsonObject)?.get("videoId").text()?.let { return it }
        }
        val navigation = (item["navigationEndpoint"] as? JsonObject)?.get("watchEndpoint") as? JsonObject
        return navigation?.get("videoId").text()
    }

    private fun artworkOf(item: JsonObject): String? {
        val renderer = (item["thumbnail"] as? JsonObject)?.get("musicThumbnailRenderer") as? JsonObject
        val thumbnails = (renderer?.get("thumbnail") as? JsonObject)?.get("thumbnails") as? JsonArray
        return thumbnails?.mapNotNull { (it as? JsonObject)?.get("url").text() }?.lastOrNull()
    }

    /** Every object stored under `key`, wherever it sits in the tree. */
    private fun renderers(root: JsonObject, key: String): List<JsonObject> {
        val found = ArrayList<JsonObject>()
        fun walk(value: JsonElement) {
            when (value) {
                is JsonObject -> {
                    (value[key] as? JsonObject)?.let { found += it }
                    value.values.forEach { walk(it) }
                }
                is JsonArray -> value.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)
        return found
    }
}

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.content
