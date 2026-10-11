package com.classicfy.app.ui.audio

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.R

class PlaybackController(context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null

    var performanceId by mutableStateOf<String?>(null)
        private set
    var startedFromTaste by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isPaused by mutableStateOf(false)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var durationMs by mutableIntStateOf(0)
        private set
    val canSeek: Boolean get() = player != null

    fun play(performanceId: String, fromTaste: Boolean) {
        if (this.performanceId == performanceId && player != null) {
            resume()
            return
        }

        releasePlayer()
        this.performanceId = null
        isPlaying = false
        isPaused = false
        positionMs = 0
        durationMs = 0

        // The prototype's single audio source can be replaced here later.
        val created = MediaPlayer.create(appContext, R.raw.test_performance) ?: return
        player = created
        this.performanceId = performanceId
        startedFromTaste = fromTaste
        durationMs = created.duration.coerceAtLeast(0)
        created.setOnCompletionListener { completed ->
            if (player === completed) {
                isPlaying = false
                isPaused = false
                positionMs = durationMs
            }
        }
        created.setOnErrorListener { failed, _, _ ->
            if (player === failed) release()
            true
        }
        created.start()
        isPlaying = true
        isPaused = false
    }

    fun resume() {
        val active = player ?: run {
            performanceId?.let { play(it, startedFromTaste) }
            return
        }
        if (isPlaying) return
        if (durationMs > 0 && positionMs >= durationMs) {
            active.seekTo(0)
            positionMs = 0
        }
        active.start()
        isPlaying = true
        isPaused = false
    }

    fun pause() {
        val active = player ?: return
        if (!isPlaying) return
        active.pause()
        positionMs = active.currentPosition.coerceAtLeast(0)
        isPlaying = false
        isPaused = true
    }

    fun stop() {
        if (performanceId == null) return
        releasePlayer()
        performanceId = null
        positionMs = 0
        durationMs = 0
        isPlaying = false
        isPaused = false
    }

    fun seekTo(targetMs: Int) {
        val active = player ?: return
        val clamped = targetMs.coerceIn(0, durationMs)
        active.seekTo(clamped)
        positionMs = clamped
    }

    fun refreshPosition() {
        if (isPlaying) {
            positionMs = player?.currentPosition?.coerceAtLeast(0) ?: 0
        }
    }

    fun release() {
        releasePlayer()
        performanceId = null
        isPlaying = false
        isPaused = false
        positionMs = 0
        durationMs = 0
    }

    private fun releasePlayer() {
        player?.setOnCompletionListener(null)
        player?.setOnErrorListener(null)
        player?.release()
        player = null
    }
}

internal class MiniPlayerHost(
    val controller: PlaybackController,
    val isOnPlayingDetail: Boolean,
    val hasRadioSession: Boolean,
    val onOpenDetail: () -> Unit,
    val onOpenQueue: () -> Unit
)

internal val LocalMiniPlayerHost = compositionLocalOf<MiniPlayerHost?> { null }
