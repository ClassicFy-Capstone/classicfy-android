package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.component.ClassicFyRadioIndicator
import com.classicfy.app.ui.component.YouTubeHighlightControls
import com.classicfy.app.ui.component.YouTubeHighlightMetadata
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.theme.CompactUiSizes
import kotlinx.coroutines.delay

@Composable
internal fun AbComparisonScreen(
    choice: InitialEraChoice,
    comparison: AbComparison?,
    alreadyCompleted: Boolean,
    onBackClick: () -> Unit,
    onPlaybackStarted: () -> Unit,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** The selection is being saved; the button stays disabled until the server answers. */
    isSubmitting: Boolean = false,
    /** Why the last save failed or why this comparison cannot be saved; null when nothing to say. */
    message: String? = null,
    /** False when the comparison may not be submitted (e.g. the server no longer allows it). */
    canSubmit: Boolean = true
) {
    var attempt by remember(comparison) { mutableStateOf(AbComparisonAttempt()) }
    var activeSide by remember(comparison) { mutableStateOf<AbSide?>(null) }
    val aController = remember(comparison) { YouTubePlayerController() }
    val bController = remember(comparison) { YouTubePlayerController() }
    DisposableEffect(aController, bController) {
        onDispose {
            aController.stop()
            bController.stop()
        }
    }
    LaunchedEffect(activeSide, aController, bController) {
        val peer = when (activeSide) {
            AbSide.A -> bController
            AbSide.B -> aController
            null -> null
        } ?: return@LaunchedEffect
        // evaluateJavascript is asynchronous. Retry until the other IFrame reports PAUSED.
        repeat(20) {
            if (!peer.isPlaying) return@LaunchedEffect
            peer.pause()
            delay(250L)
        }
        if (peer.isPlaying) Log.w("ClassicFyYouTube", "A/B peer did not report PAUSED")
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IconButton(onClick = onBackClick, modifier = Modifier.padding(start = 12.dp, top = 8.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.performance_back),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 24.dp)
        ) {
            Text(
                choice.label(), style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = CompactUiSizes.secondary, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            if (comparison == null) {
                Text(
                    "이 시대의 비교 영상은 준비 중이에요.",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = CompactUiSizes.sectionTitle, lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (choice == InitialEraChoice.UNSURE) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "비교 작품을 불러오지 못했어요.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = CompactUiSizes.secondary, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    formatWorkDisplayTitle(comparison.composer, comparison.workTitle, " · "),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = CompactUiSizes.pageTitle, lineHeight = 24.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "어떤 연주를 더 선호하시나요?",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(16.dp))
                ComparisonVideo(
                    title = "연주 A", video = comparison.videoA,
                    controller = aController, selected = attempt.selected == AbSide.A,
                    tagPrefix = "ab_a_highlight",
                    onPlayRequest = {
                        activeSide = AbSide.A
                        bController.pause()
                    },
                    onPlaybackStarted = {
                        if (activeSide == AbSide.B) {
                            // A late IFrame event must not undo the newer B play request.
                            aController.pause()
                        } else {
                            activeSide = AbSide.A
                            bController.pause()
                            onPlaybackStarted()
                            attempt = attempt.playbackStarted(AbSide.A)
                        }
                    },
                    onSelect = { attempt = attempt.select(AbSide.A) }
                )
                Spacer(Modifier.height(16.dp))
                ComparisonVideo(
                    title = "연주 B", video = comparison.videoB,
                    controller = bController, selected = attempt.selected == AbSide.B,
                    tagPrefix = "ab_b_highlight",
                    onPlayRequest = {
                        activeSide = AbSide.B
                        aController.pause()
                    },
                    onPlaybackStarted = {
                        if (activeSide == AbSide.A) {
                            // B may report PLAYING after A has already been requested.
                            bController.pause()
                        } else {
                            activeSide = AbSide.B
                            aController.pause()
                            onPlaybackStarted()
                            attempt = attempt.playbackStarted(AbSide.B)
                        }
                    },
                    onSelect = { attempt = attempt.select(AbSide.B) }
                )
            }
            if (alreadyCompleted) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "이 시대의 비교는 이미 완료했어요.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = CompactUiSizes.secondary, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (message != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = CompactUiSizes.secondary, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("ab_submit_message")
                )
            }
            Spacer(Modifier.height(20.dp))
            ColdStartCompactButton(
                label = if (isSubmitting) "저장 중…" else "선택 완료",
                onClick = {
                    val pair = comparison ?: return@ColdStartCompactButton
                    attempt.selectedPerformanceId(pair)?.let(onComplete)
                },
                enabled = comparison != null && attempt.canComplete && !alreadyCompleted &&
                    canSubmit && !isSubmitting,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
@Composable
private fun ComparisonVideo(
    title: String,
    video: YouTubeHighlightMetadata,
    controller: YouTubePlayerController,
    selected: Boolean,
    tagPrefix: String,
    onPlayRequest: () -> Unit,
    onPlaybackStarted: () -> Unit,
    onSelect: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("${tagPrefix}_selection_row")
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.testTag("${tagPrefix}_radio")) {
                ClassicFyRadioIndicator(selected, outerSize = 17.dp, innerSize = 8.dp)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                title, style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = CompactUiSizes.performer, lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.height(6.dp))
        YouTubePlayerView(
            videoId = video.videoId, controller = controller,
            modifier = Modifier.testTag("${tagPrefix}_player"),
            onPlaybackStarted = onPlaybackStarted
        )
        Spacer(Modifier.height(4.dp))
        YouTubeHighlightControls(
            startSeconds = video.startSeconds,
            endSeconds = video.endSeconds,
            controller = controller,
            enabled = true,
            tagPrefix = tagPrefix,
            onPlayRequest = onPlayRequest,
            showUnavailable = true,
            compactThumb = true
        )
    }
}
