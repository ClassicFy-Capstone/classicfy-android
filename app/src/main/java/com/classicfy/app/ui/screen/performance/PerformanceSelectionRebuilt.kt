package com.classicfy.app.ui.screen.performance

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.classicfy.app.R
import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView
import com.classicfy.app.ui.component.YouTubeHighlightControls
import com.classicfy.app.ui.theme.CompactUiSizes
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.taste.TasteEraGroup
import kotlinx.coroutines.flow.collect

internal val AlbumMarqueeOffset = SemanticsPropertyKey<Float>("AlbumMarqueeOffset")
internal val AlbumMarqueeOverflow = SemanticsPropertyKey<Float>("AlbumMarqueeOverflow")

internal fun Work.performanceHeaderTitle(): String = formatWorkDisplayTitle(composer, title)

/** Catalog order supplies UI demo alternatives; no personal similarity is inferred. */
internal fun homePerformanceRecommendations(
    all: List<PerformanceRecommendation>, selectedId: String
): List<Pair<String, PerformanceRecommendation>> {
    val selected = all.firstOrNull { it.performance.id == selectedId } ?: return emptyList()
    val others = all.filter { it.performance.id != selectedId }.take(3)
    return listOf("선택한 연주" to selected) + others.mapIndexed { index, item ->
        (if (index == 0) "내 스타일 1" else "다른 스타일 $index") to item
    }
}

/** Uses the five demo works first, then resumes service catalog order without revisiting them. */
internal fun nextSequencedServiceWork(
    workId: String,
    sequence: List<String>,
    catalog: AteppServiceCatalog?
): Work? {
    val index = sequence.indexOf(workId)
    if (index >= 0 && index < sequence.lastIndex) {
        val nextId = sequence[index + 1]
        return catalog?.catalogWorks?.firstOrNull { it.id == nextId }
    }
    var next = catalog?.nextWork(workId)
    while (next != null && next.id in sequence) {
        next = catalog?.nextWork(next.id)
    }
    return next
}

/** Temporary catalog-order labels for service works until ranking supplies real categories. */
internal fun generalPerformanceRecommendations(
    all: List<PerformanceRecommendation>, workId: String
): List<Pair<String, PerformanceRecommendation>> = all.asSequence()
    .filter { it.performance.workId == workId }
    .distinctBy { it.performance.id }
    .take(4)
    .mapIndexed { index, item ->
        (if (index < 2) "내 스타일 ${index + 1}" else "다른 스타일 ${index - 1}") to item
    }.toList()

/** Search and Cold Start share this screen; only the optional work browsing scope differs. */
@Composable
internal fun PerformanceSelectionScreen(
    workId: String,
    playbackController: PlaybackController,
    onBackClick: () -> Unit,
    onWorkClick: (String) -> Unit,
    onDirectPlay: (String) -> Unit,
    favoriteIds: Set<String>,
    onFavoriteToggle: (String) -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    onMyTabClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialPerformanceId: String? = null,
    homePerformanceEntry: Boolean = false,
    browsingEra: TasteEraGroup? = null,
    works: List<Work> = mockWorks,
    serviceCatalog: AteppServiceCatalog? = null,
    serviceOnly: Boolean = false,
    canGoPrevious: Boolean = false,
    forwardWorkId: String? = null,
    onPreviousWorkClick: () -> Unit = {},
    restoredState: PerformanceScreenSnapshot? = null,
    onScreenStateChange: (PerformanceScreenSnapshot) -> Unit = {},
    browseSequence: List<String>? = null,
    /** Backend performances of this work; when given, the bundled catalog is not used for the list. */
    remoteTabs: RecommendationTabs? = null
) {
    val work = works.find { it.id == workId } ?: return
    val isServiceWork = AteppIds.compositionId(work.id) != null
    val isPlainListing = isServiceWork || serviceOnly
    val isHomePerformance = homePerformanceEntry && initialPerformanceId != null &&
        if (remoteTabs != null) remoteTabs.all.any { it.performance.id == initialPerformanceId }
        else serviceCatalog?.performanceByAndroidId(initialPerformanceId)?.workId == workId
    val tabs = remember(workId, serviceCatalog, serviceOnly, initialPerformanceId, remoteTabs) {
        if (remoteTabs != null) remoteTabs
        else if (serviceOnly && !isServiceWork) {
            val demoAudio = mockPerformancesFor(work).filter {
                it.id == initialPerformanceId && it.audioAssetPath != null
            }.map { PerformanceRecommendation(it, null, null, null, null, null) }
            RecommendationTabs(demoAudio, emptyList(), emptyList())
        } else recommendationsFor(work, serviceCatalog)
    }
    // Backend ranking when the work came from the API; the bundled catalog keeps its old listing.
    val personalization = tabs.personalization
    val rankedSort = personalization?.personalized == true
    val recommendations = if (personalization != null) {
        personalizedStyleGroups(tabs.all, initialPerformanceId.takeIf { isHomePerformance })
    } else if (isHomePerformance) {
        homePerformanceRecommendations(tabs.all, requireNotNull(initialPerformanceId))
    } else if (isPlainListing) {
        generalPerformanceRecommendations(tabs.all, workId)
    } else {
        tabs.myStyle.mapIndexed { index, item -> "내 스타일 ${index + 1}" to item } +
            tabs.differentStyle.mapIndexed { index, item -> "다른 스타일 ${index + 1}" to item }
    }
    val initialInTabs = recommendations.any { it.second.performance.id == initialPerformanceId }
    val restoredSelectedId = restoredState?.selectedPerformanceId?.takeIf { id ->
        recommendations.any { it.second.performance.id == id }
    }
    var selectedId by rememberSaveable(workId) {
        mutableStateOf(restoredSelectedId ?: initialPerformanceId?.takeIf { initialInTabs }
            ?: recommendations.firstOrNull()?.second?.performance?.id)
    }
    var allMode by rememberSaveable(workId) {
        mutableStateOf(restoredState?.allMode ?: false)
    }
    var expandedId by rememberSaveable(workId) {
        mutableStateOf(restoredState?.expandedPerformanceId?.takeIf { id ->
            tabs.all.any { it.performance.id == id }
        })
    }
    var sort by rememberSaveable(workId) {
        mutableStateOf(restoredState?.sort ?: RecommendationSort.NEAR)
    }
    val contentScroll = rememberSaveable(workId, saver = ScrollState.Saver) {
        ScrollState(restoredState?.contentScroll ?: 0)
    }
    val listScroll = rememberSaveable(workId, saver = LazyListState.Saver) {
        LazyListState(restoredState?.listIndex ?: 0, restoredState?.listOffset ?: 0)
    }
    val tabScroll = rememberSaveable(workId, saver = ScrollState.Saver) {
        ScrollState(restoredState?.tabScroll ?: 0)
    }
    val currentOnScreenStateChange by rememberUpdatedState(onScreenStateChange)
    val currentSnapshot = {
        PerformanceScreenSnapshot(selectedId, allMode, expandedId, sort,
            contentScroll.value, listScroll.firstVisibleItemIndex,
            listScroll.firstVisibleItemScrollOffset, tabScroll.value)
    }
    LaunchedEffect(workId) {
        snapshotFlow { currentSnapshot() }.collect { currentOnScreenStateChange(it) }
    }
    val selected = recommendations.firstOrNull { it.second.performance.id == selectedId }?.second
        ?: recommendations.firstOrNull()?.second
    val sortedAll = if (personalization != null) sortedByRank(tabs.all, sort)
        else if (isPlainListing || sort == RecommendationSort.NEAR) tabs.all
        else tabs.all.asReversed()
    // Without style buttons (not personalized) the Backend list is the screen itself.
    val showAll = allMode || (personalization != null && recommendations.isEmpty())
    // A keyed list would follow its first item to the other end after a sort change; once the new
    // order is laid out it starts again from the top. A restored sort keeps its saved position.
    var sortChangedByUser by remember(workId) { mutableStateOf(false) }
    LaunchedEffect(sort) { if (sortChangedByUser) listScroll.scrollToItem(0) }
    var activeVideoController by remember(workId) { mutableStateOf<YouTubePlayerController?>(null) }
    val onVideoPlaybackStarted: (YouTubePlayerController) -> Unit = { started ->
        if (activeVideoController !== started) activeVideoController?.stop()
        activeVideoController = started
    }
    val chooseWork: (Work) -> Unit = {
        onScreenStateChange(currentSnapshot())
        activeVideoController?.stop()
        playbackController.pause()
        onWorkClick(it.id)
    }
    val catalogNext = if (browseSequence != null)
        nextSequencedServiceWork(workId, browseSequence, serviceCatalog)
    else if (serviceOnly) serviceCatalog?.nextWork(workId)
    else if (isServiceWork && browsingEra == null)
        works.getOrNull(works.indexOfFirst { it.id == workId } + 1)
    else nextCatalogWork(workId, browsingEra)
    val next = forwardWorkId?.let { id -> works.firstOrNull { it.id == id } } ?: catalogNext
    val goPrevious = {
        onScreenStateChange(currentSnapshot())
        activeVideoController?.stop()
        playbackController.pause()
        onPreviousWorkClick()
    }
    val goBack = {
        if (allMode) {
            allMode = false
            expandedId = null
        } else {
            onScreenStateChange(currentSnapshot())
            activeVideoController?.stop()
            playbackController.pause()
            onBackClick()
        }
    }
    val leaveViaTab: (() -> Unit) -> Unit = { destination ->
        onScreenStateChange(currentSnapshot())
        activeVideoController?.stop()
        playbackController.pause()
        destination()
    }
    BackHandler(onBack = goBack)

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .then(if (isPlainListing && showAll) Modifier
                    else Modifier.verticalScroll(contentScroll))
                .padding(bottom = if (isPlainListing) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isPlainListing) 4.dp else 12.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth()
                    .testTag("performance_work_header_background")
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 24.dp)
                    .padding(top = if (isPlainListing) 16.dp else 22.dp, bottom = 9.dp)) {
                    Text(work.performanceHeaderTitle(), style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = CompactUiSizes.performanceWorkTitle, lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("performance_work_header"))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Spacer(Modifier.height(10.dp))
                    Text("연주 목록", style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = CompactUiSizes.pageTitle, lineHeight = 22.sp),
                        color = MaterialTheme.colorScheme.onBackground)
                }
            }
            if (isPlainListing && !isHomePerformance) {
                if (recommendations.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(tabScroll)
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        recommendations.forEach { (label, recommendation) ->
                            SelectionTab(label,
                                !allMode && selectedId == recommendation.performance.id) {
                                selectedId = recommendation.performance.id
                                allMode = false
                                expandedId = null
                                playbackController.pause()
                            }
                        }
                        SelectionTab("전체 보기", allMode) {
                            allMode = true
                            expandedId = null
                            playbackController.pause()
                        }
                    }
                    if (allMode && personalization == null) PersonalizedSortControl(
                        enabled = false, near = true, onClick = {},
                        modifier = Modifier.align(Alignment.End).padding(end = 24.dp))
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(tabScroll)
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recommendations.forEach { (label, recommendation) ->
                        SelectionTab(label, !allMode && selectedId == recommendation.performance.id) {
                            selectedId = recommendation.performance.id
                            expandedId = null
                            allMode = false
                            playbackController.pause()
                        }
                    }
                    SelectionTab("전체 보기", allMode) {
                        allMode = true
                        expandedId = null
                        playbackController.pause()
                    }
                }
            }
            if (!isPlainListing || recommendations.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(horizontal = 24.dp)
                    .testTag("performance_tabs_divider"), thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
            }
            if (showAll && isPlainListing) {
                // Sort control and list share one column so the parent's 4dp gap does not sit between them.
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    if (rankedSort) {
                        PersonalizedSortControl(enabled = true,
                            near = sort == RecommendationSort.NEAR,
                            onClick = {
                                sort = if (sort == RecommendationSort.NEAR)
                                    RecommendationSort.FAR else RecommendationSort.NEAR
                                sortChangedByUser = true
                            },
                            demo = false,
                            modifier = Modifier.align(Alignment.End).padding(end = 24.dp))
                    }
                    if (sortedAll.isEmpty()) {
                        Text("이 작품의 연주가 없습니다.", Modifier.padding(horizontal = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag("atepp_performance_list"),
                            state = listScroll,
                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 4.dp)
                        ) {
                            itemsIndexed(sortedAll, key = { _, item -> item.performance.id }) { index, recommendation ->
                                // The first row sits right under the sort control, so it has no top padding.
                                Column(Modifier.fillMaxWidth()
                                    .padding(top = if (index == 0) 0.dp else 2.dp, bottom = 2.dp)) {
                                    PerformerHeader(recommendation, favoriteIds, onFavoriteToggle,
                                        featureTags = recommendation.performance.analysis.keywordTags(),
                                        favoriteEnabled = !serviceOnly || isServiceWork,
                                        expanded = expandedId == recommendation.performance.id,
                                        onExpand = {
                                            expandedId = if (expandedId == recommendation.performance.id) null
                                                else recommendation.performance.id
                                            if (!isHomePerformance && recommendations.any {
                                                    it.second.performance.id == recommendation.performance.id
                                                }) selectedId = recommendation.performance.id
                                            playbackController.pause()
                                        })
                                    if (expandedId == recommendation.performance.id) {
                                        Spacer(Modifier.height(6.dp))
                                        PerformancePlayback(recommendation, playbackController,
                                            onDirectPlay, onVideoPlaybackStarted,
                                            highlightTopSpacing = 5.dp)
                                    }
                                    HorizontalDivider(Modifier.padding(top = 4.dp),
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                                }
                            }
                        }
                    }
                }
            } else if (allMode) {
                Column(Modifier.padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sortedAll.isEmpty()) {
                        Text("이 작품의 연주가 없습니다.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        PersonalizedSortControl(enabled = true,
                            near = sort == RecommendationSort.NEAR,
                            onClick = { sort = if (sort == RecommendationSort.NEAR)
                                RecommendationSort.FAR else RecommendationSort.NEAR },
                            modifier = Modifier.align(Alignment.End))
                    }
                    sortedAll.forEach { recommendation ->
                        key(recommendation.performance.id) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                PerformerHeader(recommendation, favoriteIds, onFavoriteToggle,
                                    featureTags = recommendation.performance.analysis.keywordTags(),
                                    favoriteEnabled = !serviceOnly || isServiceWork,
                                    expanded = expandedId == recommendation.performance.id,
                                    onExpand = {
                                        expandedId = if (expandedId == recommendation.performance.id) null
                                            else recommendation.performance.id
                                        playbackController.pause()
                                    })
                                if (expandedId == recommendation.performance.id) {
                                    Spacer(Modifier.height(6.dp))
                                    PerformancePlayback(recommendation, playbackController,
                                        onDirectPlay, onVideoPlaybackStarted,
                                        highlightTopSpacing = 5.dp)
                                }
                                HorizontalDivider(
                                    Modifier.padding(top = 4.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = .35f)
                                )
                            }
                        }
                    }
                }
            } else if (selected != null) {
                Column(Modifier.padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PerformerHeader(selected, favoriteIds, onFavoriteToggle,
                        featureTags = selected.performance.analysis.keywordTags(),
                        favoriteEnabled = !serviceOnly || isServiceWork)
                    key(selected.performance.id) {
                        PerformancePlayback(selected, playbackController, onDirectPlay, onVideoPlaybackStarted)
                    }
                }
            } else {
                Text("이 작품의 연주가 없습니다.", Modifier.padding(horizontal = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.fillMaxWidth().testTag("next_work_footer")) {
            HorizontalDivider(thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = goPrevious,
                    enabled = canGoPrevious,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("previous_work_button"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("이전 작품으로 넘어가기", style = MaterialTheme.typography.labelMedium,
                        color = if (canGoPrevious) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center)
                }
                TextButton(
                    onClick = { next?.let(chooseWork) },
                    enabled = next != null,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("next_work_button"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("다음 작품으로 넘어가기", style = MaterialTheme.typography.labelMedium,
                        color = if (next != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center)
                }
            }
            if (next == null) Text("준비된 작품을 모두 둘러봤어요.",
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            ClassicFyBottomBar(
                activeDestination = ClassicFyBottomDestination.SEARCH,
                onSearchClick = { leaveViaTab(onSearchTabClick) },
                onTasteClick = { leaveViaTab(onTasteTabClick) },
                onMyClick = { leaveViaTab(onMyTabClick) }
            )
        }
    }
}

@Composable
private fun SelectionTab(label: String, selected: Boolean,
                         modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val visualHeight = if (LocalDensity.current.fontScale > 1.3f) 38.dp else 28.dp
    Box(modifier.height(48.dp).testTag("selection_tab_touch_$label")
        .clip(shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Box(Modifier.height(visualHeight).testTag("selection_tab_visual_$label").clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = .35f), shape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PerformerHeader(
    recommendation: PerformanceRecommendation,
    favoriteIds: Set<String>,
    onFavoriteToggle: (String) -> Unit,
    featureTags: List<PerformanceKeywordTag> = emptyList(),
    favoriteEnabled: Boolean = true,
    expanded: Boolean? = null,
    onExpand: () -> Unit = {}
) {
    val performance = recommendation.performance
    val albumTitle = performance.albumTitle
    val trackLength = performance.trackDurationSeconds?.let(::formatTrackDuration)
    val info: @Composable (Modifier) -> Unit = { infoModifier ->
        Column(infoModifier.then(if (expanded != null) Modifier.clickable(onClick = onExpand) else Modifier)) {
            if (expanded != false) Text("연주자", style = MaterialTheme.typography.bodySmall.copy(
                fontSize = CompactUiSizes.time, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(performance.performer, style = MaterialTheme.typography.titleMedium.copy(
                fontSize = CompactUiSizes.performer, lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (albumTitle != null && trackLength != null) {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top) {
                    if (expanded == false) {
                        Text(albumTitle, modifier = Modifier.weight(1f)
                            .testTag("album_summary_" + performance.id),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = CompactUiSizes.album, lineHeight = 17.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        ScrollingAlbumTitle(albumTitle, performance.id, Modifier.weight(1f))
                    }
                    Text(trackLength, style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = CompactUiSizes.time, lineHeight = 16.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.testTag("track_length_" + performance.id))
                }
            }
            if (expanded == null && featureTags.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp)
                    .testTag("performance_feature_tags_${performance.id}")) {
                    FlowRow(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        featureTags.forEach { tag ->
                            Text(tag.label,
                                modifier = Modifier.testTag("feature_tag_${performance.id}_${tag.axis.name}"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = CompactUiSizes.featureTag),
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            recommendation.playbackState?.let { state ->
                if (state != AteppPlaybackState.SERVICE_REVIEWED &&
                    state != AteppPlaybackState.AUTO_CANDIDATE) {
                    Text("현재 이 연주는 재생할 수 없습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        if (favoriteEnabled) {
            val isFavorite = performance.id in favoriteIds
            IconButton(onClick = { onFavoriteToggle(performance.id) },
                modifier = Modifier.size(48.dp).testTag("favorite_" + performance.id)) {
                Icon(painterResource(if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_taste),
                    stringResource(if (isFavorite) R.string.performance_remove_favorite
                        else R.string.performance_add_favorite),
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (expanded != null) {
            IconButton(onClick = onExpand,
                modifier = Modifier.size(48.dp).testTag("expand_" + performance.id)) {
                Icon(painterResource(R.drawable.ic_chevron_right),
                    if (expanded) "연주 정보 접기" else "연주 정보 펼치기",
                    Modifier.size(20.dp).rotate(if (expanded) 90f else 0f),
                    tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (expanded == true && featureTags.isNotEmpty()) {
        // Same pieces as the row below, laid out so the keywords sit ExpandedTagsGap under the
        // text block itself (not under the row's 64dp minimum height), as on the work detail screen.
        ExpandedHeaderWithTags(
            info = info,
            buttons = buttons,
            tags = {
                FlowRow(Modifier.fillMaxWidth()
                    .testTag("performance_feature_tags_${performance.id}"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    featureTags.forEach { tag ->
                        Text(tag.label,
                            modifier = Modifier.testTag("feature_tag_${performance.id}_${tag.axis.name}"),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = CompactUiSizes.featureTag),
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("performer_summary_${performance.id}")
        )
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()
            .then(if (expanded != null) Modifier.heightIn(min = 64.dp) else Modifier)
            .testTag("performer_summary_${performance.id}"),
            verticalAlignment = Alignment.CenterVertically) {
            info(Modifier.weight(1f))
            buttons()
        }
    }
}

private val ExpandedTagsGap = 8.dp
private val ExpandedHeaderMinHeight = 64.dp

/**
 * The expanded performance header: text block and buttons positioned exactly as in a centered
 * 64dp-minimum row, with the keywords placed [ExpandedTagsGap] below the text block's own bottom.
 * Measured, so it follows multi-line names, long album titles and font scale.
 */
@Composable
private fun ExpandedHeaderWithTags(
    info: @Composable (Modifier) -> Unit,
    buttons: @Composable () -> Unit,
    tags: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Layout(
        content = {
            info(Modifier.layoutId("info"))
            Row(Modifier.layoutId("buttons"), verticalAlignment = Alignment.CenterVertically) { buttons() }
            Box(Modifier.layoutId("tags")) { tags() }
        },
        modifier = modifier
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val buttonsPlaceable = measurables.first { it.layoutId == "buttons" }
            .measure(Constraints(maxWidth = width))
        val infoWidth = (width - buttonsPlaceable.width).coerceAtLeast(0)
        val infoPlaceable = measurables.first { it.layoutId == "info" }
            .measure(Constraints(minWidth = infoWidth, maxWidth = infoWidth))
        val tagsPlaceable = measurables.first { it.layoutId == "tags" }
            .measure(Constraints(minWidth = width, maxWidth = width))
        val rowHeight = maxOf(ExpandedHeaderMinHeight.roundToPx(), infoPlaceable.height,
            buttonsPlaceable.height)
        val infoY = (rowHeight - infoPlaceable.height) / 2
        val tagsY = infoY + infoPlaceable.height + ExpandedTagsGap.roundToPx()
        layout(width, tagsY + tagsPlaceable.height) {
            infoPlaceable.place(0, infoY)
            buttonsPlaceable.place(width - buttonsPlaceable.width, (rowHeight - buttonsPlaceable.height) / 2)
            tagsPlaceable.place(0, tagsY)
        }
    }
}

@Composable
private fun PersonalizedSortControl(
    enabled: Boolean,
    near: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fixed demonstration scores (mock works); false for the Backend ranking. */
    demo: Boolean = true
) {
    val label = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("내 스타일과") }
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
            append(if (near) " 가까운 순" else " 먼 순")
        }
    }
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    TextButton(onClick = onClick, enabled = enabled,
        // The Backend-ranked control is 32dp tall with its text centered; Material still gives the
        // button its 48dp touch target (the hit area extends past the layout, not the layout itself).
        modifier = modifier.height(if (demo) 40.dp else 32.dp).testTag("personalized_sort_control"),
        colors = ButtonDefaults.textButtonColors(disabledContentColor = color),
        contentPadding = PaddingValues(horizontal = 2.dp)) {
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = CompactUiSizes.auxiliary, lineHeight = 16.sp),
                    maxLines = 1, color = color)
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                    modifier = Modifier.size(14.dp).rotate(90f), tint = color)
            }
            if (enabled && demo) Text("데모 정렬",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = color)
        }
    }
}

private fun formatTrackDuration(seconds: Double): String {
    val rounded = seconds.roundToInt()
    return "${rounded / 60}:${(rounded % 60).toString().padStart(2, '0')}"
}

@Composable
private fun ScrollingAlbumTitle(title: String, performanceId: String, modifier: Modifier) {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val offset = remember(performanceId, title) { Animatable(0f) }
    var viewportWidth by remember(performanceId, title) { mutableFloatStateOf(0f) }
    var contentWidth by remember(performanceId, title) { mutableFloatStateOf(0f) }
    var visible by remember(performanceId, title) { mutableStateOf(false) }
    val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(performanceId, title, viewportWidth, contentWidth, visible, animationsEnabled) {
        offset.snapTo(0f)
        val overflow = contentWidth - viewportWidth
        if (overflow <= 1f || !visible || !animationsEnabled) return@LaunchedEffect
        val duration = ((overflow / density) * 40f).roundToInt().coerceIn(2000, 30000)
        while (true) {
            delay(1200)
            offset.animateTo(overflow, animationSpec = tween(duration, easing = LinearEasing))
            delay(1200)
            offset.snapTo(0f)
        }
    }
    Box(modifier.clipToBounds().testTag("album_marquee_$performanceId")
        .semantics {
            this[AlbumMarqueeOffset] = offset.value
            this[AlbumMarqueeOverflow] = (contentWidth - viewportWidth).coerceAtLeast(0f)
        }
        .onGloballyPositioned {
            viewportWidth = it.size.width.toFloat()
            val bounds = it.boundsInWindow()
            visible = bounds.bottom > 0f && bounds.top < view.height
        }, contentAlignment = Alignment.CenterStart) {
        Text(title, modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true)
            .onGloballyPositioned { contentWidth = it.size.width.toFloat() }
            .graphicsLayer { translationX = -offset.value }
            .testTag("album_summary_$performanceId"),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = CompactUiSizes.album, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun PerformancePlayback(
    recommendation: PerformanceRecommendation,
    playbackController: PlaybackController,
    onDirectPlay: (String) -> Unit,
    onVideoPlaybackStarted: (YouTubePlayerController) -> Unit,
    highlightTopSpacing: Dp = 4.dp
) {
    val performance = recommendation.performance
    val videoId = recommendation.videoId
    val controller = remember(performance.id, videoId) { YouTubePlayerController() }
    DisposableEffect(controller) { onDispose { controller.stop() } }
    var visibleHeight by remember(controller) { mutableFloatStateOf(0f) }
    val minVisible = with(LocalDensity.current) { 100.dp.toPx() }
    LaunchedEffect(visibleHeight, controller.isReady) {
        if (visibleHeight < minVisible) controller.pause()
    }
    LaunchedEffect(playbackController.isPlaying) {
        if (playbackController.isPlaying) controller.pause()
    }
    if (videoId != null) {
        YouTubePlayerView(videoId, controller,
            modifier = Modifier.testTag("youtube_player").onGloballyPositioned {
                visibleHeight = it.boundsInWindow().height
            },
            onPlaybackStarted = {
                if (visibleHeight < minVisible) controller.pause() else {
                    onVideoPlaybackStarted(controller)
                    playbackController.pause()
                }
            })
        YouTubeHighlightControls(
            startSeconds = recommendation.highlightStartSeconds,
            endSeconds = recommendation.highlightEndSeconds,
            controller = controller,
            enabled = visibleHeight >= minVisible,
            tagPrefix = "highlight",
            onPlayRequest = { playbackController.pause() },
            modifier = Modifier.padding(top = highlightTopSpacing),
            compactThumb = true
        )
        if (controller.failureMessage != null) {
            Text("다른 연주를 선택해 주세요.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Text("현재 이 연주는 재생할 수 없습니다.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (performance.audioAssetPath != null) {
        val playing = playbackController.performanceId == performance.id && playbackController.isPlaying
        TextButton(onClick = {
            controller.stop()
            if (playing) playbackController.pause() else onDirectPlay(performance.id)
        }) { Text(if (playing) "일시정지" else "재생") }
    }
}
