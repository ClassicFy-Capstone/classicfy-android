package com.classicfy.app.ui.screen.taste

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.catalog.KoreanCatalogQuery
import com.classicfy.app.ui.theme.CompactUiSizes
import com.classicfy.app.ui.component.FavoriteRemovalNotice
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView
import com.classicfy.app.ui.component.YouTubeFullVideoControls
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.performance.PerformanceItem
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * A liked performance matches when the trimmed [term] is found in its composer, work or performer.
 * A Korean name the catalog search already knows (KoreanCatalogQuery) is also looked up by its
 * English form; text without a known alias is only matched as typed. Only the given (liked)
 * performances are ever searched.
 */
internal fun PerformanceItem.matchesTasteQuery(term: String): Boolean {
    val typed = term.trim()
    if (typed.isEmpty()) return true
    val converted = KoreanCatalogQuery.toBackendQuery(typed)
        ?.takeIf { !it.equals(typed, ignoreCase = true) }
    return matchesText(typed) || (converted != null && matchesText(converted))
}

private fun PerformanceItem.matchesText(text: String): Boolean =
    composer.contains(text, ignoreCase = true) ||
        work.contains(text, ignoreCase = true) ||
        performer.contains(text, ignoreCase = true) ||
        withoutAccents(text).let { plain ->
            withoutAccents(composer).contains(plain, ignoreCase = true) ||
                withoutAccents(work).contains(plain, ignoreCase = true) ||
                withoutAccents(performer).contains(plain, ignoreCase = true)
        }

private val combiningMarks = Regex("\\p{Mn}+")

/** Letters without combining accent marks ("Hélène" -> "Helene"); used for comparing only, never shown. */
internal fun withoutAccents(text: String): String =
    Normalizer.normalize(Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, ""),
        Normalizer.Form.NFC)

private enum class TasteSortCriterion { ADDED_DATE, COMPOSER, WORK_TITLE }
private enum class TasteSortDirection { ASCENDING, DESCENDING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TastePerformanceListScreen(
    performances: List<PerformanceItem>,
    addedAtById: Map<String, Long>,
    onRemoveFavorite: (String) -> Unit,
    onRestoreFavorite: (String) -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    onMyTabClick: () -> Unit,
    videoIdForPerformance: (String) -> String? = { null },
    appAudioPlaying: Boolean = false,
    onVideoPlaybackStarted: (YouTubePlayerController) -> Unit = {},
    modifier: Modifier = Modifier,
    /** A row was opened; lets the caller look up playback data it does not have yet. */
    onPerformanceExpand: (String) -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingRemovedId by rememberSaveable { mutableStateOf<String?>(null) }
    var sortCriterion by rememberSaveable { mutableStateOf(TasteSortCriterion.ADDED_DATE) }
    var sortDirection by rememberSaveable { mutableStateOf(TasteSortDirection.DESCENDING) }
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    var expandedPerformanceId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val expandedVideoId = expandedPerformanceId?.let(videoIdForPerformance)
    val videoController = remember(expandedPerformanceId, expandedVideoId) {
        if (expandedVideoId == null) null else YouTubePlayerController()
    }
    DisposableEffect(videoController) { onDispose { videoController?.stop() } }
    LaunchedEffect(appAudioPlaying, videoController) {
        if (appAudioPlaying) videoController?.pause()
    }
    val filteredPerformances = remember(query, performances) {
        val term = query.trim()
        if (term.isEmpty()) performances else performances.filter { it.matchesTasteQuery(term) }
    }
    LaunchedEffect(expandedPerformanceId, filteredPerformances) {
        if (expandedPerformanceId != null &&
            filteredPerformances.none { it.id == expandedPerformanceId }) {
            videoController?.stop()
            expandedPerformanceId = null
        }
    }
    val sortedPerformances = remember(filteredPerformances, addedAtById, sortCriterion, sortDirection) {
        val collator = Collator.getInstance(Locale.KOREAN)
        val ascending: Comparator<PerformanceItem> = when (sortCriterion) {
            TasteSortCriterion.ADDED_DATE ->
                compareBy<PerformanceItem>({ addedAtById[it.id] ?: 0L }, { it.id })
            TasteSortCriterion.COMPOSER -> Comparator { first, second ->
                val composerOrder = collator.compare(first.composer, second.composer)
                val workOrder = if (composerOrder == 0) collator.compare(first.work, second.work)
                else composerOrder
                if (workOrder == 0) first.id.compareTo(second.id) else workOrder
            }
            TasteSortCriterion.WORK_TITLE -> Comparator { first, second ->
                val workOrder = collator.compare(first.work, second.work)
                val composerOrder = if (workOrder == 0) collator.compare(first.composer, second.composer)
                else workOrder
                if (composerOrder == 0) first.id.compareTo(second.id) else composerOrder
            }
        }
        filteredPerformances.sortedWith(
            if (sortDirection == TasteSortDirection.ASCENDING) ascending else ascending.reversed()
        )
    }
    val sortLabelRes = when (sortCriterion) {
        TasteSortCriterion.ADDED_DATE -> if (sortDirection == TasteSortDirection.DESCENDING) {
            R.string.taste_sort_recent
        } else R.string.taste_sort_oldest
        TasteSortCriterion.COMPOSER -> if (sortDirection == TasteSortDirection.ASCENDING) {
            R.string.taste_sort_composer_ascending
        } else R.string.taste_sort_composer_descending
        TasteSortCriterion.WORK_TITLE -> if (sortDirection == TasteSortDirection.ASCENDING) {
            R.string.taste_sort_work_ascending
        } else R.string.taste_sort_work_descending
    }
    val undoRemoval = {
        pendingRemovedId?.let(onRestoreFavorite)
        pendingRemovedId = null
    }
    // A failed unlike is rolled back and the row comes back: the removal notice no longer applies.
    LaunchedEffect(pendingRemovedId, performances) {
        val removed = pendingRemovedId
        if (removed != null && performances.any { it.id == removed }) pendingRemovedId = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        TasteSearchField(
            query = query,
            onQueryChange = { newQuery ->
                query = newQuery
                if (expandedPerformanceId != null && performances.none { item ->
                        item.id == expandedPerformanceId &&
                            item.matchesTasteQuery(newQuery.trim())
                    }) {
                    videoController?.stop()
                    expandedPerformanceId = null
                }
            },
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp)
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .testTag("taste_count_sort_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.taste_performance_count, filteredPerformances.size),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = CompactUiSizes.auxiliary, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (filteredPerformances.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { showSortSheet = true },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(sortLabelRes),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = CompactUiSizes.auxiliary, lineHeight = 16.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).rotate(90f)
                    )
                }
            }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = 24.dp, top = 4.dp, end = 24.dp, bottom = 24.dp)
        ) {
            if (filteredPerformances.isEmpty()) {
                item {
                    Text(
                        text = stringResource(
                            if (performances.isEmpty()) R.string.taste_empty
                            else R.string.taste_no_results
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            } else {
                items(sortedPerformances, key = { it.id }) { performance ->
                    Column {
                        TastePerformanceRow(
                            performance = performance,
                            expanded = expandedPerformanceId == performance.id,
                            onClick = {
                                videoController?.stop()
                                expandedPerformanceId =
                                    if (expandedPerformanceId == performance.id) null
                                    else performance.id.also(onPerformanceExpand)
                            },
                            onFavoriteClick = {
                                if (expandedPerformanceId == performance.id) {
                                    videoController?.stop()
                                    expandedPerformanceId = null
                                }
                                onRemoveFavorite(performance.id)
                                pendingRemovedId = performance.id
                            }
                        )
                        if (expandedPerformanceId == performance.id) {
                            TasteFullVideoPlayback(
                                performance = performance,
                                videoId = expandedVideoId,
                                controller = videoController,
                                onPlaybackStarted = onVideoPlaybackStarted
                            )
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                    }
                }
            }
        }
        ClassicFyBottomBar(
            activeDestination = ClassicFyBottomDestination.TASTE,
            onSearchClick = { videoController?.stop(); onSearchTabClick() },
            onTasteClick = onTasteTabClick,
            onMyClick = { videoController?.stop(); onMyTabClick() }
        )
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.taste_sort_criterion),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp,
                        lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(8.dp))
                listOf(
                    TasteSortCriterion.ADDED_DATE to R.string.taste_sort_added_date,
                    TasteSortCriterion.COMPOSER to R.string.taste_sort_composer,
                    TasteSortCriterion.WORK_TITLE to R.string.taste_sort_work
                ).forEach { (criterion, labelRes) ->
                    TasteSortOption(
                        label = stringResource(labelRes),
                        selected = sortCriterion == criterion,
                        onClick = {
                            if (sortCriterion != criterion) {
                                sortCriterion = criterion
                                sortDirection = if (criterion == TasteSortCriterion.ADDED_DATE) {
                                    TasteSortDirection.DESCENDING
                                } else TasteSortDirection.ASCENDING
                            }
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.taste_sort_direction),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp,
                        lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(8.dp))
                val directions = when (sortCriterion) {
                    TasteSortCriterion.ADDED_DATE -> listOf(
                        TasteSortDirection.DESCENDING to R.string.taste_sort_recent,
                        TasteSortDirection.ASCENDING to R.string.taste_sort_oldest
                    )
                    else -> listOf(
                        TasteSortDirection.ASCENDING to R.string.taste_sort_ascending,
                        TasteSortDirection.DESCENDING to R.string.taste_sort_descending
                    )
                }
                directions.forEach { (direction, labelRes) ->
                    TasteSortOption(
                        label = stringResource(labelRes),
                        selected = sortDirection == direction,
                        onClick = {
                            sortDirection = direction
                            showSortSheet = false
                        }
                    )
                }
            }
        }
    }

    if (pendingRemovedId != null) {
        FavoriteRemovalNotice(
            onUndo = undoRemoval,
            onConfirm = { pendingRemovedId = null }
        )
    }
}

@Composable
private fun TasteSortOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp,
                lineHeight = 18.sp),
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Text(text = "✓", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun TasteSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier
) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .height(48.dp)
            .testTag("taste_search"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = CompactUiSizes.searchText, lineHeight = 17.sp
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .height(CompactUiSizes.searchVisualHeight)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
                        .testTag("taste_search_visual")
                        .padding(horizontal = CompactUiSizes.searchHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(CompactUiSizes.searchIcon)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.taste_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = CompactUiSizes.searchText, lineHeight = 17.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            }
        }
    )
}

@Composable
private fun TastePerformanceRow(
    performance: PerformanceItem,
    expanded: Boolean,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .testTag("taste_row_${performance.id}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatWorkDisplayTitle(performance.composer, performance.work),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = CompactUiSizes.performer, lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = performance.performer,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = CompactUiSizes.album, lineHeight = 17.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onFavoriteClick,
            modifier = Modifier.testTag("taste_remove_${performance.id}")) {
            Icon(
                painter = painterResource(R.drawable.ic_favorite_filled),
                contentDescription = stringResource(R.string.performance_remove_favorite),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = if (expanded) "연주 접기" else "연주 펼치기",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(20.dp)
                .rotate(if (expanded) 270f else 90f)
                .testTag("taste_chevron_${performance.id}")
        )
    }
}

@Composable
private fun TasteFullVideoPlayback(
    performance: PerformanceItem,
    videoId: String?,
    controller: YouTubePlayerController?,
    onPlaybackStarted: (YouTubePlayerController) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp)
            .testTag("taste_expanded_${performance.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (videoId != null && controller != null) {
            YouTubePlayerView(
                videoId = videoId,
                controller = controller,
                modifier = Modifier
                    .testTag("taste_full_player_${performance.id}")
                    .semantics { stateDescription = controller.status },
                onPlaybackStarted = { onPlaybackStarted(controller) }
            )
            YouTubeFullVideoControls(
                controller = controller,
                tagPrefix = "taste_full_${performance.id}",
                modifier = Modifier.padding(top = 4.dp)
            )
            controller.failureMessage?.let { failure ->
                Text(failure, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Text("현재 이 연주는 재생할 수 없습니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
