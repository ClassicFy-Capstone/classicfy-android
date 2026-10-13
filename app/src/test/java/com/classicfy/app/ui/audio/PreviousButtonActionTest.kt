package com.classicfy.app.ui.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviousButtonActionTest {
    @Test
    fun thresholdUsesActualPositionWithoutClickCount() {
        assertEquals(
            PreviousButtonAction.PlayPrevious("A"),
            previousButtonAction("B", true, 2_999, "A")
        )
        assertEquals(
            PreviousButtonAction.RestartCurrent,
            previousButtonAction("B", true, 3_000, "A")
        )
        assertEquals(
            PreviousButtonAction.PlayPrevious("A"),
            previousButtonAction("B", true, 0, "A")
        )
    }

    @Test
    fun firstAndOffListTracksCanRestartButHaveNoPreviousCandidate() {
        assertEquals(
            PreviousButtonAction.Disabled,
            previousButtonAction("seed", true, 2_999, null)
        )
        assertEquals(
            PreviousButtonAction.RestartCurrent,
            previousButtonAction("seed", true, 3_000, null)
        )
        assertEquals(
            PreviousButtonAction.RestartCurrent,
            previousButtonAction("off_list", true, 60_000, null)
        )
        assertEquals(
            PreviousButtonAction.Disabled,
            previousButtonAction("off_list", true, 0, null)
        )
    }

    @Test
    fun playbackMustBeControllable() {
        assertEquals(
            PreviousButtonAction.Disabled,
            previousButtonAction(null, false, 60_000, "A")
        )
        assertEquals(
            PreviousButtonAction.Disabled,
            previousButtonAction("B", false, 60_000, "A")
        )
    }
}
