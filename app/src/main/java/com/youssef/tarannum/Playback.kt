package com.youssef.tarannum

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * One player for the whole app, so a song keeps playing while he reads another list.
 *
 * The stream URL is asked for at the moment of the tap, as the site does: it is tied to the
 * visitor ID and expires.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object Playback {
    var current: Track? by mutableStateOf(null)
        private set
    var playing: Boolean by mutableStateOf(false)
        private set

    private var player: ExoPlayer? = null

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
        })
        player = created
        return created
    }

    fun start(context: Context, track: Track, audio: InnerTube.Audio) {
        val exo = player(context)
        val source = OkHttpDataSource.Factory(InnerTube.http)
            .setDefaultRequestProperties(mapOf("User-Agent" to audio.userAgent))
        exo.setMediaSource(DefaultMediaSourceFactory(source).createMediaSource(MediaItem.fromUri(audio.url)))
        current = track
        exo.prepare()
        exo.play()
    }

    fun toggle(context: Context) {
        val exo = player(context)
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun positionMs(): Long = player?.currentPosition ?: 0L

    fun durationMs(): Long = player?.duration?.takeIf { it > 0L } ?: 0L
}
