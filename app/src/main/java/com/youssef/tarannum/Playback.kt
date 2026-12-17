package com.youssef.tarannum

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One player for the whole app, playing a queue rather than a single song.
 *
 * The queue is the radio YouTube builds around whatever he tapped: fifty tracks, then more from
 * the same radio as it runs out, so it keeps playing with no account. A stream that fails moves to
 * the next one, and whatever fails is said on screen in the player's own words.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object Playback {
    var queue: List<Track> by mutableStateOf(emptyList())
        private set
    var index: Int by mutableIntStateOf(0)
        private set
    val current: Track?
        get() = queue.getOrNull(index)

    var playing: Boolean by mutableStateOf(false)
        private set
    var problem: String? by mutableStateOf(null)
        private set
    var status: String? by mutableStateOf(null)
        private set
    var attempts: List<String> by mutableStateOf(emptyList())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: ExoPlayer? = null
    private var appContext: Context? = null
    private var candidates: List<InnerTube.Candidate> = emptyList()
    private var candidateIndex = 0
    private var continuation: String? = null
    private var extending = false
    private val tried = ArrayList<String>()

    fun player(context: Context): ExoPlayer {
        player?.let { return it }
        appContext = context.applicationContext
        val created = ExoPlayer.Builder(context.applicationContext).build()
        created.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> problem = null
                    Player.STATE_ENDED -> next(appContext)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val line = (status ?: "stream") + " → " + error.errorCodeName +
                    (error.message?.let { ": " + it } ?: "")
                tried += line
                attempts = attempts + line
                problem = error.errorCodeName + (error.message?.let { ": " + it } ?: "")
                if (candidateIndex + 1 < candidates.size) load(candidateIndex + 1)
            }
        })
        player = created
        return created
    }

    /** Start playing `tracks` at `start`, extending from `continuation` when it runs out. */
    fun play(context: Context, tracks: List<Track>, start: Int = 0, continuation: String? = null) {
        if (tracks.isEmpty()) return
        player(context)
        queue = tracks
        this.continuation = continuation
        index = start.coerceIn(0, tracks.lastIndex)
        tried.clear()
        attempts = emptyList()
        problem = null
        playCurrent()
    }

    fun next(context: Context?) {
        val context = context ?: appContext ?: return
        if (index + 1 < queue.size) {
            index += 1
            playCurrent()
        } else {
            extendThenPlay(context)
        }
    }

    fun previous(context: Context?) {
        if (index > 0) {
            index -= 1
            playCurrent()
        } else {
            player?.seekTo(0)
        }
    }

    fun retry(context: Context?) {
        problem = null
        tried.clear()
        if (candidates.isNotEmpty()) load(0) else playCurrent()
    }

    fun toggle(context: Context) {
        val exo = player(context)
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun seekTo(context: Context, ms: Long) {
        player(context).seekTo(ms)
    }

    fun positionMs(): Long = player?.currentPosition ?: 0L

    fun durationMs(): Long = player?.duration?.takeIf { it > 0L } ?: 0L

    private fun playCurrent() {
        val track = queue.getOrNull(index) ?: return
        problem = null
        status = "كنقلب على الرابط…"
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { InnerTube.resolve(track.videoId) } }
            outcome.onSuccess { resolution ->
                candidates = resolution.candidates
                attempts = resolution.log
                if (candidates.isEmpty()) {
                    status = null
                    problem = resolution.refusal ?: "ما لقيتش رابط تشغيل"
                } else {
                    load(0)
                }
            }.onFailure {
                status = null
                problem = it.message ?: "ما قدرتش نشغّل"
            }
            extendSoon()
        }
    }

    private fun load(at: Int) {
        val exo = player ?: return
        val candidate = candidates.getOrNull(at) ?: return
        candidateIndex = at
        status = candidate.client + " · " + candidate.label
        val source = OkHttpDataSource.Factory(InnerTube.http)
            .setDefaultRequestProperties(mapOf("User-Agent" to candidate.userAgent))
        exo.setMediaSource(DefaultMediaSourceFactory(source).createMediaSource(MediaItem.fromUri(candidate.url)))
        exo.prepare()
        exo.play()
    }

    /** Keep a few tracks ahead of the player so the radio never stops between songs. */
    private fun extendSoon() {
        if (extending) return
        if (queue.size - index > 3) return
        extending = true
        scope.launch {
            val more = withContext(Dispatchers.IO) { runCatching { moreTracks() }.getOrNull() }
            if (more != null && more.tracks.isNotEmpty()) {
                queue = queue + more.tracks
                continuation = more.continuation ?: continuation
            }
            extending = false
        }
    }

    private fun extendThenPlay(context: Context) {
        scope.launch {
            val more = withContext(Dispatchers.IO) { runCatching { moreTracks() }.getOrNull() }
            if (more != null && more.tracks.isNotEmpty()) {
                queue = queue + more.tracks
                continuation = more.continuation ?: continuation
                index += 1
                playCurrent()
            } else {
                status = null
                problem = "السلسلة سالات وما لقيتش زيادة"
            }
        }
    }

    private fun moreTracks(): Page {
        val token = continuation
        if (token != null) {
            val page = InnerTube.radioMore(token)
            if (page.tracks.isNotEmpty()) return page
        }
        val last = queue.lastOrNull() ?: return Page(emptyList(), null)
        return InnerTube.radio(last.videoId)
    }
}
