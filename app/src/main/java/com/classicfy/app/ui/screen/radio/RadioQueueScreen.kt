package com.classicfy.app.ui.screen.radio

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.radio.RadioRecommendation
import com.classicfy.app.ui.radio.RadioRecommendationMode
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.mockPerformanceById

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadioQueueScreen(
    seedPerformance: PerformanceItem?,
    currentPerformanceId: String?,
    queue: List<RadioRecommendation>,
    recommendationCount: Int,
    recommendationMode: RadioRecommendationMode,
    queueGeneration: Int,
    favoriteIds: Set<String>,
    onBackClick: () -> Unit,
    onQueueItemClick: (String) -> Unit,
    onFavoriteToggle: (String) -> Unit,
    onRecommendationModeApply: (RadioRecommendationMode) -> Unit,
    onStartNewRadio: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    activeBottomDestination: ClassicFyBottomDestination,
    onSearchClick: () -> Unit,
    onTasteClick: () -> Unit,
    onMyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val performances = (listOfNotNull(seedPerformance) +
        queue.mapNotNull { mockPerformanceById(it.performanceId) }).distinctBy { it.id }
    val listState = rememberLazyListState()
    var displayedGeneration by rememberSaveable { mutableIntStateOf(queueGeneration) }
    LaunchedEffect(queueGeneration) {
        if (displayedGeneration != queueGeneration) {
            val itemCount = performances.size + if (recommendationCount == 0) 1 else 0
            listState.scrollToItem(listState.firstVisibleItemIndex.coerceAtMost((itemCount - 1).coerceAtLeast(0)))
            displayedGeneration = queueGeneration
        }
    }
    var showModeSheet by rememberSaveable { mutableStateOf(false) }
    var pendingMode by rememberSaveable { mutableStateOf(recommendationMode) }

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
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Row(
                modifier = Modifier.clickable {
                    pendingMode = recommendationMode
                    showModeSheet = true
                }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.radio_mode_selector),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = radioModeLabel(recommendationMode),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).rotate(90f)
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 16.dp, bottom = 24.dp)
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
                if (recommendationCount == 0) {
                    item {
                        RadioNoRecommendations()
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
    if (showModeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)
            ) {
                Text(
                    text = stringResource(R.string.radio_mode_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                RadioRecommendationMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clickable { pendingMode = mode }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = radioModeLabel(mode),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (pendingMode == mode) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = radioModeDescription(mode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (mode == RadioRecommendationMode.INTERPRETATION_SIMILARITY) {
                                Text(
                                    text = stringResource(R.string.radio_mode_mock_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (pendingMode == mode) {
                            Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showModeSheet = false }) {
                        Text(stringResource(R.string.radio_mode_cancel))
                    }
                    TextButton(onClick = {
                        onRecommendationModeApply(pendingMode)
                        showModeSheet = false
                    }) {
                        Text(stringResource(R.string.radio_mode_apply), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioNoRecommendations() {
    Column(modifier = Modifier.padding(vertical = 24.dp)) {
        Text(
            text = stringResource(R.string.radio_mode_no_results),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.radio_mode_try_another),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun radioModeLabel(mode: RadioRecommendationMode): String = stringResource(
    when (mode) {
        RadioRecommendationMode.INTERPRETATION_SIMILARITY -> R.string.radio_mode_similarity
        RadioRecommendationMode.SAME_COMPOSER -> R.string.radio_mode_composer
        RadioRecommendationMode.SAME_ERA -> R.string.radio_mode_era
    }
)

@Composable
private fun radioModeDescription(mode: RadioRecommendationMode): String = stringResource(
    when (mode) {
        RadioRecommendationMode.INTERPRETATION_SIMILARITY -> R.string.radio_mode_similarity_description
        RadioRecommendationMode.SAME_COMPOSER -> R.string.radio_mode_composer_description
        RadioRecommendationMode.SAME_ERA -> R.string.radio_mode_era_description
    }
)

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
                text = formatWorkDisplayTitle(performance.composer, performance.work),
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
