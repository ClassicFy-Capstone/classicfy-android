package com.classicfy.app.ui.screen.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.classicfy.app.R
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks

@Composable
fun PerformanceSelectionScreen(
    workId: String,
    playbackController: PlaybackController,
    onBackClick: () -> Unit,
    onPerformanceClick: (String) -> Unit,
    onDirectPlay: (String) -> Unit,
    favoriteIds: Set<String>,
    onFavoriteToggle: (String) -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    onMyTabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedWorkId by rememberSaveable(workId) { mutableStateOf(workId) }
    val selectedWork = remember(selectedWorkId) {
        requireNotNull(mockWorks.find { it.id == selectedWorkId })
    }
    val performances = mockPerformancesFor(selectedWork)
    var selectedPerformanceId by rememberSaveable(selectedWorkId) {
        mutableStateOf(performances.firstOrNull()?.id)
    }
    // Keep selection by identity across reordering; fall back safely if a candidate disappears.
    val selected = performances.find { it.id == selectedPerformanceId } ?: performances.firstOrNull()
    LaunchedEffect(selected?.id) { selectedPerformanceId = selected?.id }
    val highlight = selected?.let(::videoForRecommendation)
    val controller = remember(selected?.id, highlight?.videoId) { YouTubePlayerController() }
    DisposableEffect(controller) { onDispose { controller.stop() } }
    var visiblePlayerHeight by remember(controller) { mutableStateOf(0f) }
    val minVisiblePixels = with(LocalDensity.current) { 80.dp.toPx() }
    LaunchedEffect(visiblePlayerHeight, controller.isReady, controller) {
        if (visiblePlayerHeight < minVisiblePixels) controller.pause()
    }
    LaunchedEffect(playbackController.isPlaying, controller.isReady, controller) {
        if (playbackController.isPlaying) controller.pause()
    }
    var quickQuery by rememberSaveable(workId) { mutableStateOf("") }
    val suggestions = remember(quickQuery) {
        val term = quickQuery.trim()
        if (term.isEmpty()) emptyList() else mockWorks.filter {
            it.composer.contains(term, true) || it.title.contains(term, true)
        }.take(3)
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val selectWork: (Work) -> Unit = {
        if (it.id != selectedWorkId) {
            controller.stop()
            selectedWorkId = it.id
        }
        quickQuery = ""
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick, modifier = Modifier.padding(start = 12.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_back),
                    stringResource(R.string.performance_back),
                    tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(8.dp))
            QuickWorkSearchField(quickQuery, { quickQuery = it },
                { suggestions.firstOrNull()?.let(selectWork) }, Modifier.weight(1f))
        }
        // This scroll container retains the single player. Horizontal browsing never owns it.
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (quickQuery.isNotBlank()) {
                Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))) {
                    if (suggestions.isEmpty()) {
                        Text(stringResource(R.string.work_search_no_suggestions),
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else suggestions.forEach { work ->
                        QuickWorkSuggestion(work) { selectWork(work) }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(selectedWork.title, style = MaterialTheme.typography.titleLarge)
                Text(selectedWork.composer, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.performance_recommendations),
                    style = MaterialTheme.typography.titleLarge)
            }
            key(selectedWorkId) {
                PerformanceCarousel(performances, selected?.id) { id ->
                    if (id != selected?.id) {
                        controller.stop()
                        selectedPerformanceId = id
                    }
                }
            }
            if (selected == null) {
                Text("이 작품의 추천 연주가 없습니다.", Modifier.padding(horizontal = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(Modifier.padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(selected.performer, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium)
                        val isFavorite = selected.id in favoriteIds
                        IconButton(onClick = { onFavoriteToggle(selected.id) }) {
                            Icon(painterResource(if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_taste),
                                stringResource(if (isFavorite) R.string.performance_remove_favorite
                                    else R.string.performance_add_favorite),
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (highlight != null) {
                        if (highlight.ateppPerfId == null) {
                            Text("개발용 Mock 영상 · 실제 연주 및 연주자와 일치하지 않습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        key(selected.id, highlight.videoId) {
                            YouTubePlayerView(
                                videoId = highlight.videoId,
                                controller = controller,
                                modifier = Modifier.onGloballyPositioned {
                                    // Clipped bounds measure the video itself, excluding metadata and cards.
                                    visiblePlayerHeight = it.boundsInWindow().height
                                },
                                onPlaybackStarted = {
                                    if (visiblePlayerHeight < minVisiblePixels) controller.pause()
                                    else playbackController.pause()
                                }
                            )
                        }
                        TextButton(
                            onClick = {
                                playbackController.pause()
                                if (highlight.startSeconds != null && highlight.endSeconds != null) {
                                    controller.playSegment(highlight.startSeconds, highlight.endSeconds)
                                } else controller.resume()
                            },
                            enabled = controller.isReady && visiblePlayerHeight >= minVisiblePixels,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Text(if (highlight.startSeconds == null) "영상 재생" else "하이라이트 재생")
                        }
                        Text(controller.status, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("이 연주에는 YouTube 영상이 없습니다.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected.audioAssetPath != null) {
                        val isPlaying = playbackController.performanceId == selected.id && playbackController.isPlaying
                        TextButton(onClick = {
                            controller.stop()
                            if (isPlaying) playbackController.pause() else onDirectPlay(selected.id)
                        }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                            Text(if (isPlaying) "일시정지" else "재생")
                        }
                    }
                    (selected.shortReason ?: selected.detailedReason)?.let { reason ->
                        Text("추천 이유 · 예시 데이터", style = MaterialTheme.typography.titleMedium)
                        Text(reason, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // The existing detail screen renders a ranked explanation or local audio.
                    if ((selected.rank != null && !selected.detailedReason.isNullOrBlank()) ||
                        selected.audioAssetPath != null) {
                        TextButton(onClick = {
                            controller.stop()
                            onPerformanceClick(selected.id)
                        }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                            Text(stringResource(R.string.performance_view_details))
                        }
                    }
                }
            }
        }
        ClassicFyBottomBar(
            activeDestination = ClassicFyBottomDestination.SEARCH,
            onSearchClick = onSearchTabClick,
            onTasteClick = onTasteTabClick,
            onMyClick = onMyTabClick
        )
    }
}

@Composable
internal fun PerformanceCarousel(
    performances: List<PerformanceItem>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    if (performances.isEmpty()) return
    val pagerState = rememberPagerState { performances.size }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = ((maxWidth - 48.dp) * 0.82f).coerceAtMost(280.dp)
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardWidth),
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            key = { performances[it].id },
            verticalAlignment = Alignment.Top
        ) { page ->
            val performance = performances[page]
            val selected = performance.id == selectedId
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.fillMaxWidth().heightIn(min = 80.dp).clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape)
                    .selectable(selected, role = Role.RadioButton) {
                        if (!selected) onSelect(performance.id)
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                performance.rank?.let {
                    Text("${it}순위", style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(performance.performer, style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun QuickWorkSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier
) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .height(48.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp)),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.work_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun QuickWorkSuggestion(work: Work, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "${work.composer}: ${work.title}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "↖",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
