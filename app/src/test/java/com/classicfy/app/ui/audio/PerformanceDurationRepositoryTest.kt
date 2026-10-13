package com.classicfy.app.ui.audio

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerformanceDurationRepositoryTest {
    @Test
    fun readsDurationFromWavDataAndByteRate() {
        assertEquals(2_000, readWavDurationMs(ByteArrayInputStream(wavHeader(4_000, 2_000))))
    }

    @Test
    fun ignoresPaddedChunksAndRejectsMissingOrInvalidMetadata() {
        assertEquals(2_000, readWavDurationMs(ByteArrayInputStream(wavHeader(4_000, 2_000, true))))
        assertNull(readWavDurationMs(ByteArrayInputStream(wavHeader(4_000, 0))))
        assertNull(readWavDurationMs(ByteArrayInputStream(wavHeader(0, 2_000))))
        assertNull(readWavDurationMs(ByteArrayInputStream(byteArrayOf())))
    }

    private fun wavHeader(dataBytes: Int, byteRate: Int, oddJunk: Boolean = false): ByteArray =
        ByteArrayOutputStream().apply {
            write("RIFF".toByteArray())
            uint32(0)
            write("WAVE".toByteArray())
            if (oddJunk) {
                write("JUNK".toByteArray())
                uint32(1)
                write(byteArrayOf(7, 0))
            }
            write("fmt ".toByteArray())
            uint32(16)
            uint16(1)
            uint16(2)
            uint32(1_000)
            uint32(byteRate)
            uint16(2)
            uint16(8)
            write("data".toByteArray())
            uint32(dataBytes)
        }.toByteArray()

    private fun ByteArrayOutputStream.uint16(value: Int) {
        write(value and 0xff)
        write(value ushr 8 and 0xff)
    }

    private fun ByteArrayOutputStream.uint32(value: Int) {
        repeat(4) { index -> write(value ushr (index * 8) and 0xff) }
    }
}
