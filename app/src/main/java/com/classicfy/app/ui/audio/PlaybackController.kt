package com.classicfy.app.ui.audio

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.ui.screen.performance.audioAssetPathFor
import java.io.File
import java.io.FileInputStream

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
        val assetPath = audioAssetPathFor(performanceId) ?: return
        if (this.performanceId == performanceId && player != null) {
            resume()
            return
        }

        val created = createPlayer(assetPath) ?: return
        releasePlayer()
        this.performanceId = null
        isPlaying = false
        isPaused = false
        positionMs = 0
        durationMs = 0
        completed = false

        player = created
        this.performanceId = performanceId
        startedFromTaste = fromTaste
        try {
            durationMs = created.duration.coerceAtLeast(0)
            listenForCompletion(created, performanceId)
            created.setOnErrorListener { failed, _, _ ->
                if (player === failed) release()
                true
            }
            created.start()
            isPlaying = true
            isPaused = false
        } catch (_: Exception) {
            release()
        }
    }

    fun resume() {
        val active = player ?: run {
            performanceId?.let { play(it, startedFromTaste) }
            return
        }
        if (isPlaying) return
        val id = performanceId ?: return
        try {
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
        } catch (_: Exception) {
            release()
        }
    }

    fun pause() {
        val active = player ?: return
        if (!isPlaying) return
        try {
            active.pause()
            positionMs = active.currentPosition.coerceAtLeast(0)
            isPlaying = false
            isPaused = true
        } catch (_: Exception) {
            release()
        }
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
        try {
            active.seekTo(clamped)
            positionMs = clamped
            if (clamped < durationMs) completed = false
        } catch (_: Exception) {
            release()
        }
    }

    fun refreshPosition() {
        if (isPlaying) {
            try {
                positionMs = player?.currentPosition?.coerceAtLeast(0) ?: 0
            } catch (_: Exception) {
                release()
            }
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

    private fun createPlayer(assetPath: String): MediaPlayer? {
        val created = runCatching { MediaPlayer() }.getOrNull() ?: return null
        return try {
            val descriptor = runCatching { appContext.assets.openFd(assetPath) }.getOrNull()
            if (descriptor != null) {
                descriptor.use {
                    created.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                    created.prepare()
                }
            } else {
                // Compressed APK assets cannot be opened as file descriptors.
                val temporary = File.createTempFile("classicfy_demo_", ".wav", appContext.cacheDir)
                try {
                    appContext.assets.open(assetPath).use { input ->
                        temporary.outputStream().use { output -> input.copyTo(output) }
                    }
                    FileInputStream(temporary).use { input ->
                        created.setDataSource(input.fd)
                        created.prepare()
                    }
                } finally {
                    temporary.delete()
                }
            }
            created
        } catch (_: Exception) {
            runCatching { created.release() }
            null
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
    val canSkipPrevious: Boolean,
    val canSkipNext: Boolean,
    val onSkipPrevious: () -> Unit,
    val onSkipNext: () -> Unit,
    val onOpenDetail: () -> Unit,
    val onOpenQueue: () -> Unit
)

internal val LocalMiniPlayerHost = compositionLocalOf<MiniPlayerHost?> { null }
