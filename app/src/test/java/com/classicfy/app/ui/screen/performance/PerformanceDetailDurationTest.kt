package com.classicfy.app.ui.screen.performance

import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceDetailDurationTest {
    @Test
    fun anotherTracksPlaybackDurationIsNeverShownOnDetail() {
        assertEquals(72_000, durationForDetail("B", "A", 230_000, 72_000))
        assertEquals(81_000, durationForDetail("B", "B", 81_000, 72_000))
        assertEquals(72_000, durationForDetail("B", null, 0, 72_000))
        assertEquals(0, durationForDetail("B", "A", 230_000, null))
    }
}
