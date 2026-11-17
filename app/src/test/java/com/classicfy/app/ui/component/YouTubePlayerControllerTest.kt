package com.classicfy.app.ui.component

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
}
