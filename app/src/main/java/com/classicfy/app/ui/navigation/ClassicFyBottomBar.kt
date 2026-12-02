package com.classicfy.app.ui.navigation

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.audio.LocalMiniPlayerHost
import com.classicfy.app.ui.audio.MiniPlayerHost
import com.classicfy.app.ui.screen.performance.mockPerformanceById

enum class ClassicFyBottomDestination {
    SEARCH,
    TASTE,
    MY
}

private val outlinedHomeIcon = ImageVector.Builder(
    name = "OutlinedHome",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ) {
        moveTo(3f, 11f)
        lineTo(12f, 3.5f)
        lineTo(21f, 11f)
        moveTo(5.5f, 9f)
        lineTo(5.5f, 20f)
        lineTo(18.5f, 20f)
        lineTo(18.5f, 9f)
        moveTo(9.5f, 20f)
        lineTo(9.5f, 13.5f)
        lineTo(14.5f, 13.5f)
        lineTo(14.5f, 20f)
    }
}.build()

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
        Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(60.dp).testTag("bottom_bar_content"),
                verticalAlignment = Alignment.CenterVertically) {
                BottomDestinationItem(stringResource(R.string.bottom_home),
                    rememberVectorPainter(outlinedHomeIcon),
                    activeDestination == ClassicFyBottomDestination.SEARCH, true, onSearchClick,
                    Modifier.weight(1f))
                BottomDestinationItem(stringResource(R.string.bottom_taste),
                    painterResource(R.drawable.ic_taste),
                    activeDestination == ClassicFyBottomDestination.TASTE, onTasteClick != null,
                    { onTasteClick?.invoke() }, Modifier.weight(1f))
                BottomDestinationItem(stringResource(R.string.bottom_my),
                    painterResource(R.drawable.ic_person),
                    activeDestination == ClassicFyBottomDestination.MY, onMyClick != null,
                    { onMyClick?.invoke() }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BottomDestinationItem(
    label: String,
    icon: Painter,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.height(60.dp).selectable(selected = selected, enabled = enabled,
        onClick = onClick).testTag("bottom_destination_$label"),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, contentDescription = null, Modifier.size(21.dp), tint = color)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp, lineHeight = 12.sp), color = color, maxLines = 1)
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
                text = formatWorkDisplayTitle(performance.composer, performance.work),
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
