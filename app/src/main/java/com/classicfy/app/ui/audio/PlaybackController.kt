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
    private var sessionId = 0L
    private var completed = false

    val activeSessionId: Long get() = sessionId
    var onNaturalCompletion: ((String, Long) -> Unit)? = null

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
        completed = false

        // The prototype's single audio source can be replaced here later.
        val created = MediaPlayer.create(appContext, R.raw.test_performance) ?: return
        player = created
        this.performanceId = performanceId
        startedFromTaste = fromTaste
        durationMs = created.duration.coerceAtLeast(0)
        listenForCompletion(created, performanceId)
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
        val id = performanceId ?: return
        if (completed || (durationMs > 0 && positionMs >= durationMs)) {
            active.seekTo(0)
            positionMs = 0
        }
        sessionId++
        listenForCompletion(active, id)
        active.start()
        completed = false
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
        completed = false
    }

    fun seekTo(targetMs: Int) {
        val active = player ?: return
        val clamped = targetMs.coerceIn(0, durationMs)
        active.seekTo(clamped)
        positionMs = clamped
        if (clamped < durationMs) completed = false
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
        completed = false
    }

    private fun releasePlayer() {
        val previous = player
        player = null
        sessionId++
        previous?.let {
            runCatching { it.setOnCompletionListener(null) }
            runCatching { it.setOnErrorListener(null) }
            runCatching { it.release() }
        }
    }

    private fun listenForCompletion(active: MediaPlayer, id: String) {
        val listeningSessionId = sessionId
        active.setOnCompletionListener { finished ->
            if (player === finished && sessionId == listeningSessionId &&
                performanceId == id && isPlaying
            ) {
                isPlaying = false
                isPaused = false
                positionMs = durationMs
                completed = true
                onNaturalCompletion?.invoke(id, listeningSessionId)
            }
        }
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
