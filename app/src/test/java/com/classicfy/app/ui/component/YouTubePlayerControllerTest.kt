package com.classicfy.app.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubePlayerControllerTest {
    @Test fun blockedPlaybackDoesNotCountAsPlayingAndRecoversOnRealPlayingEvent() {
        val controller = YouTubePlayerController()

        controller.onPlayerEvent("ready")
        controller.onPlayerEvent("autoplay_blocked")
        assertTrue(controller.isReady)
        assertTrue(controller.autoplayBlocked)
        assertFalse(controller.isPlaying)
        assertTrue(controller.status.contains("영상 안의 재생 버튼"))

        controller.onPlayerEvent("state:1")
        assertFalse(controller.autoplayBlocked)
        assertTrue(controller.isPlaying)
    }
    @Test fun iframeFailureDisablesPlaybackAndRecoversOnlyAfterARealPlayerEvent() {
        val controller = YouTubePlayerController()
        controller.onPlayerEvent("ready")
        controller.onPlayerEvent("state:1")
        controller.onPlayerEvent("error:150")
        assertFalse(controller.isReady)
        assertFalse(controller.isPlaying)
        assertTrue(requireNotNull(controller.failureMessage).contains("임베드"))
        controller.onPlayerEvent("state:2")
        assertTrue(requireNotNull(controller.failureMessage).contains("임베드"))
        assertTrue(controller.status.contains("임베드"))
        controller.onPlayerEvent("ready")
        assertTrue(controller.isReady)
        assertEquals(null, controller.failureMessage)
        controller.onPlayerEvent("error:unknown")
        assertFalse(controller.isReady)
        assertTrue(requireNotNull(controller.failureMessage).contains("unknown"))
        controller.onPlayerEvent("state:1")
        assertTrue(controller.isReady)
        assertTrue(controller.isPlaying)
        assertEquals(null, controller.failureMessage)
    }
    @Test fun startedAtUpdatesPositionBeforePlayingState() {
        val controller = YouTubePlayerController()
        controller.onPlayerEvent("time:0")
        controller.onPlayerEvent("started_at:15.203")
        controller.onPlayerEvent("state:1")
        assertEquals(15.203f, controller.currentTimeSeconds)
        assertTrue(controller.isPlaying)
    }
    @Test fun originalVideoDurationAcceptsOnlyPositiveFiniteValues() {
        val controller = YouTubePlayerController()
        controller.onPlayerEvent("duration:270.5")
        assertEquals(270.5f, controller.durationSeconds)
        controller.onPlayerEvent("duration:0")
        controller.onPlayerEvent("duration:NaN")
        assertEquals(270.5f, controller.durationSeconds)
        controller.onPlayerEvent("error:150")
        assertEquals(0f, controller.durationSeconds)
    }
    @Test fun originalVideoTimeUsesMinutesAndSeconds() {
        assertEquals("0:00", formatFullVideoTime(0f))
        assertEquals("1:24", formatFullVideoTime(84f))
        assertEquals("4:30", formatFullVideoTime(270f))
    }
}
