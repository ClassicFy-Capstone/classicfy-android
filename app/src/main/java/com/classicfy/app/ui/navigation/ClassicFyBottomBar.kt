package com.classicfy.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.classicfy.app.R
import com.classicfy.app.ui.audio.LocalMiniPlayerHost
import com.classicfy.app.ui.audio.MiniPlayerHost
import com.classicfy.app.ui.screen.performance.mockPerformanceById

enum class ClassicFyBottomDestination {
    SEARCH,
    TASTE,
    MY
}

@Composable
fun ClassicFyBottomBar(
    activeDestination: ClassicFyBottomDestination,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    onTasteClick: (() -> Unit)? = null,
    onMyClick: (() -> Unit)? = null
) {
    val miniPlayerHost = LocalMiniPlayerHost.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        if (miniPlayerHost != null && miniPlayerHost.controller.performanceId != null &&
            (miniPlayerHost.controller.isPlaying || miniPlayerHost.controller.isPaused ||
                miniPlayerHost.hasRadioSession) &&
            (!miniPlayerHost.isOnPlayingDetail || miniPlayerHost.hasRadioSession)
        ) {
            MiniPlayer(miniPlayerHost)
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        )
        NavigationBar(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            // Insets are applied above while the surface paints through them.
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            val itemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.surface,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NavigationBarItem(
                selected = activeDestination == ClassicFyBottomDestination.SEARCH,
                onClick = onSearchClick,
                icon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                label = {
                    Text(stringResource(R.string.bottom_search), style = MaterialTheme.typography.labelMedium)
                },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeDestination == ClassicFyBottomDestination.TASTE,
                onClick = { onTasteClick?.invoke() },
                enabled = onTasteClick != null,
                icon = {
                    Icon(painterResource(R.drawable.ic_taste), contentDescription = null)
                },
                label = {
                    Text(stringResource(R.string.bottom_taste), style = MaterialTheme.typography.labelMedium)
                },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeDestination == ClassicFyBottomDestination.MY,
                onClick = { onMyClick?.invoke() },
                enabled = onMyClick != null,
                icon = {
                    Icon(painterResource(R.drawable.ic_person), contentDescription = null)
                },
                label = {
                    Text(stringResource(R.string.bottom_my), style = MaterialTheme.typography.labelMedium)
                },
                colors = itemColors
            )
        }
    }
}

@Composable
private fun MiniPlayer(host: MiniPlayerHost) {
    val controller = host.controller
    val performance = controller.performanceId?.let(::mockPerformanceById) ?: return
    val skipButtonColors = IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
        disabledContentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clickable(onClick = host.onOpenDetail)
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = "${performance.composer}: ${performance.work}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = performance.performer,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        IconButton(
            onClick = host.onSkipPrevious,
            enabled = host.canSkipPrevious,
            modifier = Modifier.size(40.dp),
            colors = skipButtonColors
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = "이전 곡"
            )
        }
        IconButton(
            onClick = { if (controller.isPlaying) controller.pause() else controller.resume() },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (controller.isPlaying) R.drawable.ic_pause_rounded
                    else R.drawable.ic_play_rounded
                ),
                contentDescription = if (controller.isPlaying) "일시정지" else "재생",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        IconButton(
            onClick = host.onSkipNext,
            enabled = host.canSkipNext,
            modifier = Modifier.size(40.dp),
            colors = skipButtonColors
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = "다음 곡"
            )
        }
        if (host.hasRadioSession) {
            IconButton(onClick = host.onOpenQueue, modifier = Modifier.size(40.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_queue),
                    contentDescription = stringResource(R.string.radio_open_queue),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
