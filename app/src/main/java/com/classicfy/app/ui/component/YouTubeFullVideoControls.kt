package com.classicfy.app.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.floor

internal fun formatFullVideoTime(seconds: Float): String {
    val whole = floor(seconds.takeIf { it.isFinite() && it >= 0f } ?: 0f).toInt()
    return "${whole / 60}:${(whole % 60).toString().padStart(2, '0')}"
}

/** Controls the original YouTube video; highlight start and end are intentionally absent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouTubeFullVideoControls(
    controller: YouTubePlayerController,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val duration = controller.durationSeconds
    val hasDuration = duration.isFinite() && duration > 0f
    var dragging by remember(controller) { mutableStateOf(false) }
    var dragFraction by remember(controller) { mutableFloatStateOf(0f) }
    var pendingSeek by remember(controller) { mutableStateOf<Float?>(null) }
    val sliderInteractionSource = remember(controller) { MutableInteractionSource() }
    val sliderEnabled = hasDuration && controller.isReady

    LaunchedEffect(pendingSeek) {
        if (pendingSeek != null) {
            delay(600)
            pendingSeek = null
        }
    }

    val displayedTime = when {
        !hasDuration -> 0f
        dragging -> duration * dragFraction
        pendingSeek != null -> requireNotNull(pendingSeek)
        else -> controller.currentTimeSeconds
    }.coerceIn(0f, if (hasDuration) duration else 0f)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("전체 영상", style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 11.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.fillMaxWidth().testTag("${tagPrefix}_playback_state")
            .semantics { stateDescription = controller.status },
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (controller.isPlaying) controller.pause() else {
                        if (hasDuration && (controller.status == "재생 종료" ||
                                controller.currentTimeSeconds >= duration)) {
                            controller.seekToVideo(0f)
                        }
                        controller.resume()
                    }
                },
                enabled = controller.isReady,
                modifier = Modifier.width(48.dp).testTag("${tagPrefix}_toggle")
            ) {
                Text(if (controller.isPlaying) "Ⅱ" else "▶",
                    color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Slider(
                value = if (hasDuration) displayedTime / duration else 0f,
                onValueChange = { dragging = true; dragFraction = it },
                onValueChangeFinished = {
                    if (sliderEnabled) {
                        pendingSeek = duration * dragFraction
                        controller.seekToVideo(requireNotNull(pendingSeek))
                    }
                    dragging = false
                },
                enabled = sliderEnabled,
                modifier = Modifier.weight(1f).testTag("${tagPrefix}_seek"),
                interactionSource = sliderInteractionSource,
                thumb = {
                    SliderDefaults.Thumb(
                        interactionSource = sliderInteractionSource,
                        enabled = sliderEnabled,
                        modifier = Modifier.graphicsLayer { scaleY = 16f / 44f }
                    )
                }
            )
            Spacer(Modifier.width(12.dp))
            Text("${formatFullVideoTime(displayedTime)} / " +
                if (hasDuration) formatFullVideoTime(duration) else "--:--",
                Modifier.testTag("${tagPrefix}_time"),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, softWrap = false)
        }
    }
}
