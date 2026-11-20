package com.classicfy.app.ui.screen.performance

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.classicfy.app.R
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView
import com.classicfy.app.ui.component.YouTubeHighlightControls
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.screen.search.matchesSearch
import com.classicfy.app.ui.taste.TasteEraGroup

internal val AlbumMarqueeOffset = SemanticsPropertyKey<Float>("AlbumMarqueeOffset")
internal val AlbumMarqueeOverflow = SemanticsPropertyKey<Float>("AlbumMarqueeOverflow")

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
    browsingEra: TasteEraGroup? = null,
    works: List<Work> = mockWorks,
    serviceCatalog: AteppServiceCatalog? = null,
    serviceOnly: Boolean = false
) {
    val work = works.find { it.id == workId } ?: return
    val isServiceWork = AteppIds.compositionId(work.id) != null
    val isPlainListing = isServiceWork || serviceOnly
    val tabs = remember(workId, serviceCatalog, serviceOnly, initialPerformanceId) {
        if (serviceOnly && !isServiceWork) {
            val demoAudio = mockPerformancesFor(work).filter {
                it.id == initialPerformanceId && it.audioAssetPath != null
            }.map { PerformanceRecommendation(it, null, null, null, null, null) }
            RecommendationTabs(demoAudio, emptyList(), emptyList())
        } else recommendationsFor(work, serviceCatalog)
    }
    val recommendations = if (isPlainListing) {
        tabs.all.map { "선택한 연주" to it }
    } else {
        tabs.myStyle.mapIndexed { index, item -> "내 스타일 ${index + 1}" to item } +
            tabs.differentStyle.mapIndexed { index, item -> "다른 스타일 ${index + 1}" to item }
    }
    val initialInTabs = recommendations.any { it.second.performance.id == initialPerformanceId }
    var selectedId by rememberSaveable(workId) {
        mutableStateOf(initialPerformanceId?.takeIf { initialInTabs }
            ?: recommendations.firstOrNull()?.second?.performance?.id)
    }
    var allMode by rememberSaveable(workId) {
        mutableStateOf(false)
    }
    var expandedId by rememberSaveable(workId) {
        mutableStateOf<String?>(null)
    }
    var sort by rememberSaveable(workId) { mutableStateOf(RecommendationSort.NEAR) }
    val selected = recommendations.firstOrNull { it.second.performance.id == selectedId }?.second
        ?: recommendations.firstOrNull()?.second
    val sortedAll = if (isPlainListing || sort == RecommendationSort.NEAR) tabs.all
        else tabs.all.asReversed()
    var activeVideoController by remember(workId) { mutableStateOf<YouTubePlayerController?>(null) }
    val onVideoPlaybackStarted: (YouTubePlayerController) -> Unit = { started ->
        if (activeVideoController !== started) activeVideoController?.stop()
        activeVideoController = started
    }
    var query by rememberSaveable { mutableStateOf("") }
    val searchActive = query.isNotBlank()
    val browseWorks = if (serviceOnly) serviceCatalog?.catalogWorks.orEmpty() else works
    val suggestions = remember(query, browseWorks) {
        val term = query.trim()
        if (term.isEmpty()) emptyList() else browseWorks.filter { it.matchesSearch(term) }.take(3)
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val chooseWork: (Work) -> Unit = {
        query = ""
        focusManager.clearFocus()
        keyboard?.hide()
        playbackController.pause()
        onWorkClick(it.id)
    }
    val next = if (serviceOnly) serviceCatalog?.nextWork(workId)
    else if (isServiceWork && browsingEra == null)
        works.getOrNull(works.indexOfFirst { it.id == workId } + 1)
    else nextCatalogWork(workId, browsingEra)
    val goBack = {
        if (allMode) {
            allMode = false
            expandedId = null
        } else {
            onBackClick()
        }
    }
    BackHandler(onBack = goBack)

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = goBack, modifier = Modifier.padding(start = 12.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.performance_back),
                    tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).height(48.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { suggestions.firstOrNull()?.let(chooseWork) }),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { field ->
                    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_search), null,
                            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text(stringResource(R.string.work_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            field()
                        }
                    }
                }
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .then(if (isPlainListing && allMode) Modifier
                    else Modifier.verticalScroll(rememberScrollState()))
                .padding(top = if (isPlainListing) 8.dp else 20.dp,
                    bottom = if (isPlainListing) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isPlainListing) 4.dp else 12.dp)
        ) {
            if (searchActive) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))) {
                    if (suggestions.isEmpty()) Text("검색 결과가 없습니다.",
                        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else suggestions.forEach { suggestion ->
                        Text("${suggestion.composer}: ${suggestion.title}",
                            Modifier.fillMaxWidth().clickable { chooseWork(suggestion) }.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(work.title, style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground)
                Text(work.composer, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!isPlainListing) Spacer(Modifier.height(8.dp))
                Text("연주 목록", style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp, lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onBackground)
            }
            if (isPlainListing) {
                if (recommendations.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val scrollable = maxWidth < 348.dp || LocalDensity.current.fontScale > 1.3f
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState())
                                else Modifier)
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = if (scrollable) Arrangement.spacedBy(8.dp)
                            else Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            SelectionTab("선택한 연주", !allMode) {
                                allMode = false
                                expandedId = null
                                playbackController.pause()
                            }
                            SelectionTab("전체 보기", allMode) {
                                allMode = true
                                expandedId = null
                                playbackController.pause()
                            }
                        }
                        if (allMode) {
                            PersonalizedSortControl(enabled = false, near = true, onClick = {})
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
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
            if (allMode && isPlainListing) {
                if (sortedAll.isEmpty()) {
                    Text("이 작품의 연주가 없습니다.", Modifier.padding(horizontal = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("atepp_performance_list"),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 4.dp)
                    ) {
                        items(sortedAll, key = { it.performance.id }) { recommendation ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                PerformerHeader(recommendation, favoriteIds, onFavoriteToggle,
                                    favoriteEnabled = !serviceOnly || isServiceWork,
                                    expanded = expandedId == recommendation.performance.id,
                                    onExpand = {
                                        expandedId = if (expandedId == recommendation.performance.id) null
                                            else recommendation.performance.id
                                        selectedId = recommendation.performance.id
                                        playbackController.pause()
                                    })
                                if (expandedId == recommendation.performance.id) {
                                    Spacer(Modifier.height(6.dp))
                                    PerformancePlayback(recommendation, playbackController,
                                        onDirectPlay, onVideoPlaybackStarted)
                                }
                                HorizontalDivider(Modifier.padding(top = 4.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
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
                                        onDirectPlay, onVideoPlaybackStarted)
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
        if (!searchActive) {
            Column(Modifier.fillMaxWidth().testTag("next_work_footer")) {
                HorizontalDivider(thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                TextButton(
                    onClick = { next?.let(chooseWork) },
                    enabled = next != null,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("next_work_button"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("다음 작품으로 넘어가기", style = MaterialTheme.typography.labelMedium,
                        color = if (next != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (next == null) Text("준비된 작품을 모두 둘러봤어요.",
                    Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ClassicFyBottomBar(
                activeDestination = ClassicFyBottomDestination.SEARCH,
                onSearchClick = onSearchTabClick,
                onTasteClick = onTasteTabClick,
                onMyClick = onMyTabClick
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
    favoriteEnabled: Boolean = true,
    expanded: Boolean? = null,
    onExpand: () -> Unit = {}
) {
    val performance = recommendation.performance
    val albumTitle = performance.albumTitle
    val trackLength = performance.trackDurationSeconds?.let(::formatTrackDuration)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (expanded != null) Modifier.clickable(onClick = onExpand) else Modifier)) {
            if (expanded != false) Text("연주자", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(performance.performer, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (albumTitle != null && trackLength != null) {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top) {
                    if (expanded == false) {
                        Text(albumTitle, modifier = Modifier.weight(1f)
                            .testTag("album_summary_" + performance.id),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        ScrollingAlbumTitle(albumTitle, performance.id, Modifier.weight(1f))
                    }
                    Text(trackLength, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.testTag("track_length_" + performance.id))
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
}

@Composable
private fun PersonalizedSortControl(
    enabled: Boolean,
    near: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("내 스타일과") }
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
            append(if (near) " 가까운 순" else " 먼 순")
        }
    }
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    TextButton(onClick = onClick, enabled = enabled,
        modifier = modifier.height(48.dp).testTag("personalized_sort_control"),
        colors = ButtonDefaults.textButtonColors(disabledContentColor = color),
        contentPadding = PaddingValues(horizontal = 2.dp)) {
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    maxLines = 1, color = color)
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                    modifier = Modifier.size(14.dp).rotate(90f), tint = color)
            }
            if (enabled) Text("데모 정렬",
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
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun PerformancePlayback(
    recommendation: PerformanceRecommendation,
    playbackController: PlaybackController,
    onDirectPlay: (String) -> Unit,
    onVideoPlaybackStarted: (YouTubePlayerController) -> Unit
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
            modifier = Modifier.padding(top = 4.dp)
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
