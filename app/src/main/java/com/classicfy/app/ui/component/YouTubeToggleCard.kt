package com.classicfy.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.classicfy.app.R

data class YouTubeHighlightMetadata(
    val performanceId: String,
    val videoId: String,
    val startSeconds: Int,
    val endSeconds: Int
)

/** Shared card shell; each screen supplies its own actions, rank, and navigation. */
@Composable
fun YouTubeToggleCard(
    title: String,
    performer: String,
    interpretationSummary: String?,
    recommendationReason: String?,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    highlight: YouTubeHighlightMetadata?,
    controller: YouTubePlayerController,
    onBeforeHighlightPlay: () -> Unit,
    favoriteAction: @Composable () -> Unit,
    expandedActions: @Composable RowScope.() -> Unit,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (isExpanded) 8.dp else 0.dp)
            .background(
                if (isExpanded) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.background,
                RoundedCornerShape(16.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clickable(onClick = onToggleExpand)
                .padding(start = if (isExpanded) 16.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.size(4.dp))
                Text(performer, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            favoriteAction()
            IconButton(onClick = onToggleExpand) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(
                        if (isExpanded) R.string.performance_collapse else R.string.performance_expand
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp).rotate(if (isExpanded) -90f else 0f)
                )
            }
        }
        if (isExpanded) {
            CardDivider()
            Column(modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 22.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    expandedActions()
                }
                interpretationSummary?.let {
                    Spacer(Modifier.size(12.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                recommendationReason?.let {
                    Spacer(Modifier.size(12.dp))
                    Text("추천 이유 · 예시 데이터", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(it, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (highlight != null) {
                    Spacer(Modifier.size(16.dp))
                    Text("개발용 Mock 영상 · 실제 연주 및 연주자와 일치하지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(8.dp))
                    YouTubePlayerView(videoId = highlight.videoId, controller = controller)
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = {
                            onBeforeHighlightPlay()
                            controller.playSegment(highlight.startSeconds, highlight.endSeconds)
                        },
                        enabled = controller.isReady
                    ) { Text("하이라이트 재생") }
                    Text(controller.status, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Spacer(Modifier.size(16.dp))
                    Text("이 추천에는 YouTube 영상이 없습니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = {}, enabled = false) { Text("하이라이트 재생") }
                }
            }
            CardDivider()
            footer()
        }
    }
    if (!isExpanded) CardDivider()
}

@Composable
private fun CardDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
    )
}
