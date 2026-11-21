package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.ui.component.YouTubeFullVideoControls
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class YouTubeFullVideoControlsLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun verify(widthDp: Int, fontScale: Float) {
        val density = compose.density.density
        val controller = YouTubePlayerController()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                ClassicFyTheme {
                    Box(Modifier.width(widthDp.dp).padding(horizontal = 24.dp)) {
                        YouTubeFullVideoControls(controller, "full_video_layout")
                    }
                }
            }
        }
        val toggle = compose.onNodeWithTag("full_video_layout_toggle")
        val seek = compose.onNodeWithTag("full_video_layout_seek")
        val time = compose.onNodeWithTag("full_video_layout_time")
        val row = compose.onNodeWithTag("full_video_layout_playback_state")

        fun assertLayout(label: String) {
            val buttonBounds = toggle.fetchSemanticsNode().boundsInRoot
            val seekNode = seek.fetchSemanticsNode()
            val seekBounds = seekNode.boundsInRoot
            val timeBounds = time.fetchSemanticsNode().boundsInRoot
            val rowBounds = row.fetchSemanticsNode().boundsInRoot
            assertTrue("$label: button=$buttonBounds seek=$seekBounds time=$timeBounds",
                buttonBounds.right <= seekBounds.left + 1f)
            assertTrue("$label: button=$buttonBounds seek=$seekBounds time=$timeBounds",
                seekBounds.right <= timeBounds.left + 1f)
            assertTrue("$label: time=$timeBounds row=$rowBounds",
                timeBounds.right <= rowBounds.right + 1f)
            assertTrue("$label: button touch width=${buttonBounds.width / density}dp",
                buttonBounds.width / density >= 47.5f)
            assertTrue("$label: seek touch width=${seekBounds.width / density}dp",
                seekBounds.width / density >= 48f)
            assertTrue("$label: seek touch bounds=${seekNode.touchBoundsInRoot}",
                buttonBounds.right <= seekNode.touchBoundsInRoot.left + 1f)
            val textResults = mutableListOf<TextLayoutResult>()
            time.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textResults) }
            val textLayout = textResults.single()
            assertTrue("$label: visible glyph right=${textLayout.getLineRight(0)} measured width=${textLayout.size.width}",
                textLayout.getLineRight(0) <= textLayout.size.width + 0.5f)
            assertEquals("$label: time text is truncated", textLayout.layoutInput.text.length,
                textLayout.getLineEnd(0, visibleEnd = true))
            assertEquals(11.sp, textResults.single().layoutInput.style.fontSize)
        }

        seek.assertIsNotEnabled()
        assertLayout("${widthDp}dp font=$fontScale unknown duration")
        compose.runOnIdle {
            controller.onPlayerEvent("ready")
            controller.onPlayerEvent("duration:270")
        }
        toggle.assertIsEnabled()
        seek.assertIsEnabled()
        assertLayout("${widthDp}dp font=$fontScale short duration")
        compose.runOnIdle { controller.onPlayerEvent("duration:7560") }
        assertLayout("${widthDp}dp font=$fontScale long duration")
    }

    @Test fun pixel9DefaultFont() = verify(412, 1f)

    @Test fun pixel9LargeFont() = verify(412, 1.5f)

    @Test fun narrowDefaultFont() = verify(320, 1f)

    @Test fun narrowLargeFont() = verify(320, 1.5f)
}
