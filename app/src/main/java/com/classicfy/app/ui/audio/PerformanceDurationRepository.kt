package com.classicfy.app.ui.audio

import android.content.Context
import com.classicfy.app.ui.screen.performance.audioAssetPathFor
import java.io.DataInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PerformanceDurationRepository(context: Context) {
    private val assets = context.applicationContext.assets
    private val durationCache = ConcurrentHashMap<String, Int>()

    suspend fun durationMsFor(performanceId: String): Int? = withContext(Dispatchers.IO) {
        val assetPath = audioAssetPathFor(performanceId) ?: return@withContext null
        durationCache[performanceId]?.let { return@withContext it.takeIf { duration -> duration > 0 } }
        val duration = runCatching {
            assets.open(assetPath).use(::readWavDurationMs)
        }.getOrNull()
        durationCache.putIfAbsent(performanceId, duration ?: -1)
        duration
    }
}

internal fun readWavDurationMs(input: InputStream): Int? = runCatching {
    val stream = DataInputStream(input)
    val header = ByteArray(12)
    stream.readFully(header)
    if (!header.matchesAscii(0, "RIFF") || !header.matchesAscii(8, "WAVE")) return@runCatching null

    var byteRate: Long? = null
    var dataSize: Long? = null
    repeat(64) {
        val chunkHeader = ByteArray(8)
        stream.readFully(chunkHeader)
        val chunkSize = chunkHeader.uint32Le(4)
        when {
            chunkHeader.matchesAscii(0, "fmt ") && chunkSize >= 16 -> {
                val format = ByteArray(16)
                stream.readFully(format)
                byteRate = format.uint32Le(8).takeIf { it > 0 }
                skipFully(stream, chunkSize - 16 + chunkSize % 2)
            }
            chunkHeader.matchesAscii(0, "data") -> {
                dataSize = chunkSize
                if (byteRate != null) return@runCatching wavDurationMs(dataSize, byteRate)
                skipFully(stream, chunkSize + chunkSize % 2)
            }
            else -> skipFully(stream, chunkSize + chunkSize % 2)
        }
        if (byteRate != null && dataSize != null) return@runCatching wavDurationMs(dataSize, byteRate)
    }
    null
}.getOrNull()

private fun wavDurationMs(dataSize: Long?, byteRate: Long?): Int? {
    val bytes = dataSize ?: return null
    val rate = byteRate ?: return null
    if (bytes <= 0 || rate <= 0) return null
    return (bytes * 1_000 / rate).takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt()
}

private fun ByteArray.matchesAscii(offset: Int, value: String): Boolean =
    value.indices.all { this[offset + it].toInt() == value[it].code }

private fun ByteArray.uint32Le(offset: Int): Long =
    (0..3).fold(0L) { result, index ->
        result or ((this[offset + index].toLong() and 0xff) shl (index * 8))
    }

private fun skipFully(stream: InputStream, bytes: Long) {
    var remaining = bytes
    while (remaining > 0) {
        val skipped = stream.skip(remaining)
        if (skipped > 0) remaining -= skipped
        else if (stream.read() == -1) error("Incomplete WAV chunk")
        else remaining--
    }
}
