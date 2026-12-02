package com.classicfy.app.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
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
import kotlin.math.ceil

internal fun highlightSeekSeconds(start: Double, end: Double, fraction: Float): Float =
    (start + (end - start) * fraction.coerceIn(0f, 1f)).toFloat()

internal fun highlightProgress(start: Double, end: Double, current: Float): Float =
    if (end <= start) 0f else ((current.toDouble() - start) / (end - start)).coerceIn(0.0, 1.0).toFloat()

internal fun formatHighlightRemaining(start: Double, end: Double, current: Float, segmentEnded: Boolean): String {
    val remaining = if (segmentEnded || end <= start) 0 else
        ceil(end - (current.takeIf { it.isFinite() }?.toDouble() ?: start)
            .coerceIn(start, end)).toInt().coerceAtLeast(0)
    return "-${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')}"
}

/** One controller per performance keeps both the highlight state and the IFrame independent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouTubeHighlightControls(
    startSeconds: Double?,
    endSeconds: Double?,
    controller: YouTubePlayerController,
    enabled: Boolean,
    tagPrefix: String,
    onPlayRequest: () -> Unit,
    modifier: Modifier = Modifier,
    showUnavailable: Boolean = false,
    compactThumb: Boolean = false
) {
    val validRange = startSeconds != null && endSeconds != null && endSeconds > startSeconds
    if (!validRange && !showUnavailable) {
        Text("이 영상에는 하이라이트 구간이 없습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    var dragging by remember(controller) { mutableStateOf(false) }
    var dragFraction by remember(controller) { mutableFloatStateOf(0f) }
    var pendingSeek by remember(controller) { mutableStateOf<Float?>(null) }
    var highlightRequested by remember(controller) { mutableStateOf(false) }
    var recoveryIssued by remember(controller) { mutableStateOf(false) }
    val sliderInteractionSource = remember { MutableInteractionSource() }
    val sliderEnabled = validRange && controller.isReady && enabled
    LaunchedEffect(pendingSeek) {
        if (pendingSeek != null) {
            delay(600)
            pendingSeek = null
        }
    }
    LaunchedEffect(controller.currentTimeSeconds, controller.isPlaying, highlightRequested) {
        if (highlightRequested && validRange) {
            val start = requireNotNull(startSeconds)
            val end = requireNotNull(endSeconds)
            if (controller.isPlaying && controller.currentTimeSeconds.toDouble() < start && !recoveryIssued) {
                recoveryIssued = true
                controller.playSegment(start, end)
            } else if (controller.currentTimeSeconds.toDouble() > start + .5 &&
                controller.currentTimeSeconds.toDouble() <= end) {
                highlightRequested = false
            }
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("하이라이트 구간", style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 11.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.fillMaxWidth().testTag("${tagPrefix}_playback_state")
            .semantics { stateDescription = controller.status },
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (!validRange) return@TextButton
                    controller.onHighlightButtonClick()
                    val start = requireNotNull(startSeconds)
                    val end = requireNotNull(endSeconds)
                    if (controller.isPlaying) {
                        highlightRequested = false
                        controller.pause()
                    } else {
                        onPlayRequest()
                        if (controller.currentTimeSeconds.toDouble() < start ||
                            controller.currentTimeSeconds.toDouble() >= end || controller.segmentEnded) {
                            highlightRequested = true
                            recoveryIssued = false
                            controller.playSegment(start, end)
                        } else {
                            highlightRequested = false
                            controller.resume()
                        }
                    }
                },
                enabled = validRange && controller.isReady && enabled,
                modifier = Modifier.width(48.dp).testTag("${tagPrefix}_toggle")
            ) {
                Text(if (controller.isPlaying) "Ⅱ" else "▶",
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (validRange) 1f else .35f))
            }
            val displayedTime = when {
                !validRange -> 0f
                dragging -> highlightSeekSeconds(requireNotNull(startSeconds), requireNotNull(endSeconds), dragFraction)
                pendingSeek != null -> requireNotNull(pendingSeek)
                else -> controller.currentTimeSeconds
            }
            Slider(
                value = if (validRange) highlightProgress(requireNotNull(startSeconds),
                    requireNotNull(endSeconds), displayedTime) else 0f,
                onValueChange = { dragging = true; dragFraction = it },
                onValueChangeFinished = {
                    if (validRange) {
                        val start = requireNotNull(startSeconds)
                        val end = requireNotNull(endSeconds)
                        pendingSeek = highlightSeekSeconds(start, end, dragFraction)
                        controller.seekTo(requireNotNull(pendingSeek), start, end)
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
                        // Keep Material3's measured thumb and Slider gesture area unchanged.
                        modifier = if (compactThumb) Modifier.graphicsLayer { scaleY = 16f / 44f }
                            else Modifier
                    )
                }
            )
            Text(if (validRange) formatHighlightRemaining(requireNotNull(startSeconds),
                requireNotNull(endSeconds), displayedTime,
                controller.segmentEnded && !dragging && pendingSeek == null) else "--:--",
                Modifier.padding(start = 8.dp).testTag("${tagPrefix}_remaining"),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!validRange) Text("구간 정보 준비 중", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        controller.failureMessage?.let { message ->
            Text(message, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("${tagPrefix}_error"))
        }
        if (controller.autoplayBlocked) Text(
            "자동 재생이 제한되었습니다. 영상 안의 ▶를 누르면 하이라이트 구간으로 이동합니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("${tagPrefix}_autoplay_guidance")
        )
    }
}
