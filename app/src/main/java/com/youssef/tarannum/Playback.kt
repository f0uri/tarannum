package com.youssef.tarannum

import android.content.Context
import androidx.compose.runtime.getValue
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

/**
 * One player for the whole app, so a song keeps playing while he reads another list.
 *
 * It walks the streams it was given in order: when one fails it says which one and why, and
 * tries the next, so nothing fails silently and the screen always names the step it reached.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object Playback {
    var current: Track? by mutableStateOf(null)
        private set
    var playing: Boolean by mutableStateOf(false)
        private set
    /** The last failure, in ExoPlayer's own words, or what YouTube answered instead of a stream. */
    var problem: String? by mutableStateOf(null)
        private set
    /** The stream being tried: the client that produced it and the format. */
    var status: String? by mutableStateOf(null)
        private set
    /** One line per step: what each client answered, and what each stream did. */
    var attempts: List<String> by mutableStateOf(emptyList())
        private set

    private var player: ExoPlayer? = null
    private var candidates: List<InnerTube.Candidate> = emptyList()
    private var index = 0
    private val tried = ArrayList<String>()

    fun player(context: Context): ExoPlayer {
        player?.let { return it }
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
                if (playbackState == Player.STATE_READY) problem = null
            }

            override fun onPlayerError(error: PlaybackException) {
                val line = (status ?: "stream") + " → " + error.errorCodeName +
                    (error.message?.let { ": " + it } ?: "")
                tried += line
                attempts = attempts + line
                problem = error.errorCodeName + (error.message?.let { ": " + it } ?: "")
                if (index + 1 < candidates.size) load(index + 1)
            }
        })
        player = created
        return created
    }

    fun start(context: Context, track: Track, resolution: InnerTube.Resolution) {
        player(context)
        current = track
        candidates = resolution.candidates
        tried.clear()
        attempts = resolution.log
        problem = null
        status = null
        if (candidates.isEmpty()) {
            problem = resolution.refusal ?: "ما لقيتش رابط تشغيل"
            return
        }
        load(0)
    }

    /** Back to the first stream, for the retry button. */
    fun retry(context: Context) {
        if (candidates.isEmpty()) {
            problem = problem ?: "ما كاين حتى رابط للتجريب"
            return
        }
        player(context)
        problem = null
        tried.clear()
        load(0)
    }

    private fun load(at: Int) {
        val exo = player ?: return
        val candidate = candidates.getOrNull(at) ?: return
        index = at
        status = candidate.client + " · " + candidate.label
        val source = OkHttpDataSource.Factory(InnerTube.http)
            .setDefaultRequestProperties(mapOf("User-Agent" to candidate.userAgent))
        exo.setMediaSource(DefaultMediaSourceFactory(source).createMediaSource(MediaItem.fromUri(candidate.url)))
        exo.prepare()
        exo.play()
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
}
