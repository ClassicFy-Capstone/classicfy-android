package com.classicfy.app.ui.screen.radio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.radio.RadioRecommendation
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.mockPerformanceById

@Composable
internal fun RadioQueueScreen(
    seedPerformance: PerformanceItem?,
    currentPerformanceId: String?,
    recommendations: List<RadioRecommendation>,
    queueGeneration: Int,
    favoriteIds: Set<String>,
    onBackClick: () -> Unit,
    onQueueItemClick: (String) -> Unit,
    onFavoriteToggle: (String) -> Unit,
    onStartNewRadio: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    activeBottomDestination: ClassicFyBottomDestination,
    onSearchClick: () -> Unit,
    onTasteClick: () -> Unit,
    onMyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val performances = (listOfNotNull(seedPerformance) +
        recommendations.mapNotNull { mockPerformanceById(it.performanceId) })
        .distinctBy { it.id }
    val listState = rememberLazyListState()
    var displayedGeneration by rememberSaveable { mutableIntStateOf(queueGeneration) }
    LaunchedEffect(queueGeneration) {
        if (displayedGeneration != queueGeneration) {
            listState.scrollToItem(0)
            displayedGeneration = queueGeneration
        }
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
                    contentDescription = stringResource(R.string.radio_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.radio_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, top = 12.dp, end = 16.dp, bottom = 24.dp)
        ) {
            if (performances.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.radio_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                items(performances, key = { it.id }) { performance ->
                    RadioPerformanceRow(
                        performance = performance,
                        isCurrent = performance.id == currentPerformanceId,
                        isFavorite = performance.id in favoriteIds,
                        onSelect = { onQueueItemClick(performance.id) },
                        onFavoriteToggle = { onFavoriteToggle(performance.id) },
                        onStartNewRadio = { onStartNewRadio(performance.id) },
                        onOpenDetail = { onOpenDetail(performance.id) }
                    )
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                }
                if (recommendations.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.radio_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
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
}

@Composable
private fun RadioPerformanceRow(
    performance: PerformanceItem,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onStartNewRadio: () -> Unit,
    onOpenDetail: () -> Unit
) {
    var menuExpanded by remember(performance.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 72.dp)
                .clickable(onClick = onSelect)
                .padding(vertical = 14.dp)
        ) {
            Text(
                text = "${performance.composer}: ${performance.work}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = performance.performer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onFavoriteToggle) {
            Icon(
                painter = painterResource(
                    if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_taste
                ),
                contentDescription = stringResource(
                    if (isFavorite) R.string.performance_remove_favorite
                    else R.string.performance_add_favorite
                ),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_vert),
                    contentDescription = stringResource(R.string.radio_more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                RadioMenuItem(text = stringResource(R.string.radio_start_new)) {
                    menuExpanded = false
                    onStartNewRadio()
                }
                RadioMenuItem(text = stringResource(R.string.radio_view_detail)) {
                    menuExpanded = false
                    onOpenDetail()
                }
            }
        }
    }
}

@Composable
private fun RadioMenuItem(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}
