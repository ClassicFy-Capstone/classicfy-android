package com.classicfy.app.ui.screen.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.audio.PerformanceDurationRepository
import com.classicfy.app.ui.component.FavoriteRemovalNotice
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import java.util.Locale

@Composable
fun PerformanceDetailScreen(
    performanceId: String,
    playbackController: PlaybackController,
    durationRepository: PerformanceDurationRepository,
    openedFromTaste: Boolean,
    isFavorite: Boolean,
    showUndoOnRemoval: Boolean,
    onFavoriteToggle: () -> Unit,
    onRestoreFavorite: () -> Unit,
    onDirectPlay: () -> Unit,
    onBackClick: () -> Unit,
    onSearchClick: () -> Unit,
    activeBottomDestination: ClassicFyBottomDestination,
    onTasteClick: () -> Unit,
    onMyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val performance = remember(performanceId) {
        requireNotNull(mockPerformanceById(performanceId))
    }
    var metadataDurationMs by remember(performanceId) { mutableStateOf<Int?>(null) }
    LaunchedEffect(performanceId, durationRepository) {
        metadataDurationMs = durationRepository.durationMsFor(performanceId)
    }
    var showRemovalNotice by rememberSaveable(performanceId, showUndoOnRemoval) {
        mutableStateOf(false)
    }
    val undoRemoval = {
        onRestoreFavorite()
        showRemovalNotice = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick, modifier = Modifier.padding(start = 12.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.performance_detail_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.performance_detail_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 24.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${performance.composer}: ${performance.work}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = performance.performer,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        onFavoriteToggle()
                        if (isFavorite && showUndoOnRemoval) {
                            showRemovalNotice = true
                        }
                    }) {
                        Icon(
                            painter = painterResource(
                                if (isFavorite) R.drawable.ic_favorite_filled
                                else R.drawable.ic_taste
                            ),
                            contentDescription = stringResource(
                                if (isFavorite) R.string.performance_remove_favorite
                                else R.string.performance_add_favorite
                            ),
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                PerformancePlaybackSection(
                    performanceId = performanceId,
                    isCurrentPerformance = playbackController.performanceId == performanceId,
                    isPlaying = playbackController.isPlaying,
                    canSeek = playbackController.canSeek,
                    positionMs = playbackController.positionMs,
                    durationMs = durationForDetail(
                        performanceId,
                        playbackController.performanceId,
                        playbackController.durationMs,
                        metadataDurationMs
                    ),
                    onPlay = onDirectPlay,
                    onPause = playbackController::pause,
                    onSeek = { positionMs ->
                        if (playbackController.performanceId == performanceId) {
                            playbackController.seekTo(positionMs)
                        }
                    }
                )
                if (performance.rank != null && performance.detailedReason != null) {
                    Spacer(Modifier.height(36.dp))
                    Text(
                        text = stringResource(R.string.performance_reason_rank, performance.rank),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = performance.detailedReason,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp)
                            )
                            .padding(20.dp)
                    )
                }
            }
        }
        ClassicFyBottomBar(
            activeDestination = activeBottomDestination,
            onSearchClick = onSearchClick,
            onTasteClick = onTasteClick,
            onMyClick = onMyClick
        )
    }

    if (showUndoOnRemoval && showRemovalNotice) {
        FavoriteRemovalNotice(
            onUndo = undoRemoval,
            onConfirm = { showRemovalNotice = false }
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PerformancePlaybackSection(
    performanceId: String,
    isCurrentPerformance: Boolean,
    isPlaying: Boolean,
    canSeek: Boolean,
    positionMs: Int,
    durationMs: Int,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onSeek: (Int) -> Unit
) {
    var seekPreviewMs by remember(performanceId, isCurrentPerformance) { mutableStateOf<Int?>(null) }
    val totalMs = durationMs
    val currentMs = if (isCurrentPerformance) seekPreviewMs ?: positionMs else 0
    val isThisPerformancePlaying = isCurrentPerformance && isPlaying
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { if (isThisPerformancePlaying) onPause() else onPlay() },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (isThisPerformancePlaying) R.drawable.ic_pause_rounded
                    else R.drawable.ic_play_rounded
                ),
                contentDescription = if (isThisPerformancePlaying) "일시정지" else "재생",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Slider(
                value = if (totalMs > 0) (currentMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { fraction -> seekPreviewMs = (fraction * totalMs).toInt() },
                onValueChangeFinished = {
                    if (isCurrentPerformance && canSeek) seekPreviewMs?.let(onSeek)
                    seekPreviewMs = null
                },
                enabled = isCurrentPerformance && canSeek && totalMs > 0,
                modifier = Modifier.fillMaxWidth(),
                thumb = {
                    Box(
                        Modifier
                            .size(width = 6.dp, height = 14.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                    )
                },
                track = { sliderState ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                RoundedCornerShape(4.dp)
                            )
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(sliderState.value)
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                        )
                    }
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatPlaybackTime(currentMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (totalMs > 0) formatPlaybackTime(totalMs) else "--:--",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatPlaybackTime(positionMs: Int): String {
    val seconds = positionMs.coerceAtLeast(0) / 1_000
    return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
}

internal fun durationForDetail(
    detailPerformanceId: String,
    playbackPerformanceId: String?,
    playbackDurationMs: Int,
    metadataDurationMs: Int?
): Int = if (detailPerformanceId == playbackPerformanceId && playbackDurationMs > 0) {
    playbackDurationMs
} else {
    metadataDurationMs ?: 0
}
