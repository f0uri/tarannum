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

/** One card on the home screen: a song, an album or a playlist. */
data class Card(
    val title: String,
    val subtitle: String,
    val art: String?,
    val videoId: String?,
    val browseId: String?
)

/** One horizontal row of cards. */
data class Shelf(val title: String, val cards: List<Card>)

/** A mood or genre on the explore page: its name and the params that open it. */
data class Category(val title: String, val params: String)

/** A page of results and the token that asks for the next one. */
data class Page(val tracks: List<Track>, val continuation: String?)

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
    fun search(query: String): Page {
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
        val root = post("$ORIGIN/youtubei/v1/search?prettyPrint=false", body, headers)
        return Page(songs(root), nextToken(root, "nextContinuationData"))
    }

    /** The next page of the same search. */
    fun searchMore(continuation: String): Page {
        val root = post("$ORIGIN/youtubei/v1/search?prettyPrint=false", continuationBody(continuation), webHeaders(visitorData()))
        return Page(songs(root), nextToken(root, "nextContinuationData"))
    }

    /**
     * The radio of a song: the queue YouTube builds around it, fifty tracks at a time and
     * endless after that, with no account.
     */
    fun radio(videoId: String): Page {
        val visitorId = visitorData()
        val body = buildJsonObject {
            put("context", context(visitorId))
            put("playlistId", "RDAMVM" + videoId)
            put("isAudioOnly", true)
        }
        val root = post("$ORIGIN/youtubei/v1/next?prettyPrint=false", body, webHeaders(visitorId))
        return Page(queueTracks(root), nextToken(root, "nextRadioContinuationData"))
    }

    /** More of a radio already playing. */
    fun radioMore(continuation: String): Page {
        val root = post("$ORIGIN/youtubei/v1/next?prettyPrint=false", continuationBody(continuation), webHeaders(visitorData()))
        return Page(queueTracks(root), nextToken(root, "nextRadioContinuationData"))
    }

    /** The moods and genres the explore page offers, each with the params that opens it. */
    fun categories(): List<Category> {
        val visitorId = visitorData()
        val body = buildJsonObject {
            put("context", context(visitorId))
            put("browseId", "FEmusic_moods_and_genres")
        }
        val root = post("$ORIGIN/youtubei/v1/browse?prettyPrint=false", body, webHeaders(visitorId))
        val found = ArrayList<Category>()
        for (button in renderers(root, "musicNavigationButtonRenderer")) {
            val title = runs(button["buttonText"] as? JsonObject)
            val params = ((button["clickCommand"] as? JsonObject)
                ?.get("browseEndpoint") as? JsonObject)?.get("params").text()
            if (title.isNotEmpty() && params != null) found += Category(title, params)
        }
        return found
    }

    /** One mood or genre page: its shelves. */
    fun category(params: String): List<Shelf> {
        val visitorId = visitorData()
        val body = buildJsonObject {
            put("context", context(visitorId))
            put("browseId", "FEmusic_moods_and_genres_category")
            put("params", params)
        }
        val root = post("$ORIGIN/youtubei/v1/browse?prettyPrint=false", body, webHeaders(visitorId))
        return shelvesOf(root)
    }

    /** One stream to try: the URL, and the user agent it was resolved for. */
    data class Candidate(val client: String, val label: String, val url: String, val userAgent: String)

    /** Every stream worth trying, in order, and one line per client saying what it answered. */
    data class Resolution(val candidates: List<Candidate>, val log: List<String>, val refusal: String?)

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
     * Every audio stream a song offers, in the order worth trying: each client in turn, AAC in
     * MP4 before Opus, and the HLS manifest last. The log says what each client answered, so a
     * refusal is read off the screen instead of guessed at.
     */
    fun resolve(videoId: String): Resolution {
        val candidates = ArrayList<Candidate>()
        val log = ArrayList<String>()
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
            val root = try {
                post("$WATCH/youtubei/v1/player?prettyPrint=false", body, headers)
            } catch (error: Exception) {
                log += client.name + ": " + (error.message ?: "طلب ما مشاش")
                continue
            }
            val status = root["playabilityStatus"] as? JsonObject
            if (status?.get("status").text() != "OK") {
                val state = status?.get("status").text() ?: "بلا جواب"
                val reason = status?.get("reason").text()
                log += client.name + ": " + state + (if (reason != null) " (" + reason + ")" else "")
                continue
            }
            val streaming = root["streamingData"] as? JsonObject
            val formats = streaming?.get("adaptiveFormats") as? JsonArray ?: JsonArray(emptyList())
            val audio = formats.mapNotNull { it as? JsonObject }
                .filter { it["mimeType"].text()?.startsWith("audio/") == true }
            var found = 0
            for (itag in listOf("140" to "AAC", "251" to "Opus", "139" to "AAC-low")) {
                val match = audio.firstOrNull { it["itag"].text() == itag.first && it["url"] != null }
                val url = match?.get("url").text() ?: continue
                candidates += Candidate(client.name, itag.first + " " + itag.second, url, client.userAgent)
                found++
            }
            val hls = streaming?.get("hlsManifestUrl").text()
            if (hls != null) {
                candidates += Candidate(client.name, "HLS", hls, client.userAgent)
                found++
            }
            log += client.name + ": OK" + (if (found == 0) " بلا صيغة صوت" else "")
        }
        return Resolution(candidates, log, if (candidates.isEmpty()) log.lastOrNull() else null)
    }

    /** The home screen: the shelves the site shows a visitor who is not signed in. */
    fun home(): List<Shelf> {
        val shelves = ArrayList<Shelf>()
        val seen = HashSet<String>()
        // Home shows a different second shelf on every ask, so three asks are worth more than
        // one; explore adds the rows home does not carry.
        for (browseId in listOf("FEmusic_home", "FEmusic_home", "FEmusic_home", "FEmusic_explore")) {
            val root = try {
                browse(browseId)
            } catch (error: Exception) {
                continue
            }
            for (shelf in shelvesOf(root)) {
                if (shelf.cards.isEmpty()) continue
                if (!seen.add(shelf.title)) continue
                shelves += shelf
            }
        }
        return shelves
    }

    /** The songs of a playlist or album page, in the order the page lists them. */
    fun songsOf(browseId: String): List<Track> = songs(browse(browseId))

    private fun context(visitorId: String): JsonObject = buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", "WEB_REMIX")
            put("clientVersion", version)
            put("platform", "DESKTOP")
            put("originalUrl", ORIGIN)
            put("visitorData", visitorId)
            put("hl", "ar")
            put("gl", "MA")
        })
    }

    private fun webHeaders(visitorId: String): Map<String, String> = mapOf(
        "User-Agent" to webUserAgent,
        "Origin" to ORIGIN,
        "X-Origin" to ORIGIN,
        "Referer" to "$ORIGIN/",
        "X-YouTube-Client-Name" to "67",
        "X-YouTube-Client-Version" to version,
        "X-Goog-Visitor-Id" to visitorId,
        "Cookie" to CONSENT
    )

    private fun continuationBody(continuation: String): JsonObject = buildJsonObject {
        put("context", context(visitorData()))
        put("continuation", continuation)
    }

    /** The queue a radio or playlist panel came back with. */
    private fun queueTracks(root: JsonObject): List<Track> {
        val found = ArrayList<Track>()
        for (item in renderers(root, "playlistPanelVideoRenderer")) {
            val track = queueTrack(item) ?: continue
            found += track
        }
        if (found.isNotEmpty()) return found
        // A playlist panel that wraps its items.
        for (wrapper in renderers(root, "playlistPanelVideoWrapperRenderer")) {
            for (item in renderers(wrapper, "playlistPanelVideoRenderer")) {
                val track = queueTrack(item) ?: continue
                found += track
            }
        }
        return found
    }

    private fun queueTrack(item: JsonObject): Track? {
        val id = item["videoId"].text() ?: return null
        val title = runs(item["title"] as? JsonObject)
        if (title.isEmpty()) return null
        val artist = runs(item["longBylineText"] as? JsonObject)
            .ifEmpty { runs(item["shortBylineText"] as? JsonObject) }
        val duration = runs(item["lengthText"] as? JsonObject)
        val thumbnails = (item["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray
        val art = thumbnails?.mapNotNull { (it as? JsonObject)?.get("url").text() }?.lastOrNull()
        return Track(id, title, artist, duration, art)
    }

    /** For the unit tests: the queue a panel answer carries. */
    internal fun queueTracksForTest(root: JsonObject): List<Track> = queueTracks(root)

    /** The first token of `key` anywhere in an answer. */
    internal fun nextToken(root: JsonObject, key: String): String? {
        for (block in renderers(root, key)) {
            block["continuation"].text()?.let { return it }
        }
        return null
    }

    private fun browse(browseId: String): JsonObject {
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
            put("browseId", browseId)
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
        return post("$ORIGIN/youtubei/v1/browse?prettyPrint=false", body, headers)
    }

    /** Every carousel on a browse page, as a titled row of cards. */
    internal fun shelvesOf(root: JsonObject): List<Shelf> {
        val shelves = ArrayList<Shelf>()
        for (shelf in renderers(root, "musicCarouselShelfRenderer")) {
            val header = (shelf["header"] as? JsonObject)
                ?.get("musicCarouselShelfBasicHeaderRenderer") as? JsonObject
            val title = runs(header?.get("title") as? JsonObject).ifEmpty { "مختارات" }
            val cards = ArrayList<Card>()
            val items = shelf["contents"] as? JsonArray ?: JsonArray(emptyList())
            for (item in items) {
                val object0 = item as? JsonObject ?: continue
                val two = object0["musicTwoRowItemRenderer"] as? JsonObject
                if (two != null) {
                    cardOf(two)?.let { cards += it }
                    continue
                }
                val row = object0["musicResponsiveListItemRenderer"] as? JsonObject
                if (row != null) {
                    songs(object0).firstOrNull()?.let { song ->
                        cards += Card(song.title, song.artist, song.art, song.videoId, null)
                    }
                }
            }
            shelves += Shelf(title, cards)
        }
        return shelves
    }

    private fun cardOf(two: JsonObject): Card? {
        val title = runs(two["title"] as? JsonObject)
        if (title.isEmpty()) return null
        val renderer = (two["thumbnailRenderer"] as? JsonObject)?.get("musicThumbnailRenderer") as? JsonObject
        val thumbnails = (renderer?.get("thumbnail") as? JsonObject)?.get("thumbnails") as? JsonArray
        val art = thumbnails?.mapNotNull { (it as? JsonObject)?.get("url").text() }?.lastOrNull()
        val navigation = two["navigationEndpoint"] as? JsonObject
        val videoId = (navigation?.get("watchEndpoint") as? JsonObject)?.get("videoId").text()
        val browseId = (navigation?.get("browseEndpoint") as? JsonObject)?.get("browseId").text()
        return Card(title, runs(two["subtitle"] as? JsonObject), art, videoId, browseId)
    }

    private fun runs(text: JsonObject?): String =
        (text?.get("runs") as? JsonArray)
            ?.joinToString(" ") { (it as? JsonObject)?.get("text").text().orEmpty() }
            ?.trim()
            .orEmpty()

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
