package com.classicfy.app.ui.screen.search

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.theme.CompactUiSizes
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.catalog.CatalogErrorContent
import com.classicfy.app.ui.catalog.CatalogSearchController
import com.classicfy.app.ui.catalog.KoreanCatalogQuery
import com.classicfy.app.ui.catalog.catalogErrorMessage
import kotlinx.coroutines.launch

@Composable
internal fun WorkSearchScreen(
    onWorkClick: (String) -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    onMyTabClick: () -> Unit,
    modifier: Modifier = Modifier,
    works: List<Work> = emptyList(),
    catalogWorks: List<Work> = emptyList(),
    recentWorkIds: List<String> = emptyList(),
    recentCoverPerformanceIds: Map<String, String> = emptyMap(),
    onRecentWorkClick: (String) -> Unit = {},
    previewPerformances: Map<String, PerformanceItem> = emptyMap(),
    onPerformanceClick: (String, String) -> Unit = { _, _ -> },
    /**
     * Backend search. When given, submitted searches go to the Backend (Korean names converted)
     * and [works] only feeds the typing suggestions; without it the local list is filtered.
     */
    remoteSearch: CatalogSearchController? = null,
    /** Typing suggestions from the caller (server mode); null derives them from [works]. */
    suggestionTerms: List<String>? = null
) {
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var submittedQuery by rememberSaveable { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val submitSearch = {
        keyboardController?.hide()
        focusManager.clearFocus()
        query = query.copy(selection = TextRange(query.text.length))
        submittedQuery = query.text.trim().takeIf { it.isNotEmpty() }
    }
    val searchTerm = (submittedQuery ?: query.text).trim()
    val remoteState = remoteSearch?.state
    // A Backend answer is shown only for the query on screen; anything older is ignored.
    val remoteResultsForQuery = remoteState?.takeIf { it.query != null && it.query == submittedQuery }
    val localMatches = remember(searchTerm, works, remoteSearch) {
        if (remoteSearch != null) emptyList() else works.filter { it.matchesSearch(searchTerm) }
    }
    val matchingWorks = if (remoteSearch != null) remoteResultsForQuery?.works.orEmpty() else localMatches
    val scope = rememberCoroutineScope()
    LaunchedEffect(remoteSearch, submittedQuery) {
        val search = remoteSearch ?: return@LaunchedEffect
        val submitted = submittedQuery
        if (submitted == null) search.clear() else search.search(submitted)
    }
    val allSuggestions = remember(works, remoteSearch, suggestionTerms) {
        ((suggestionTerms ?: works.flatMap(Work::searchTerms)) +
            if (remoteSearch != null) KoreanCatalogQuery.suggestionTerms else emptyList())
            .distinctBy { it.lowercase() }
    }
    val suggestions = remember(query.text, allSuggestions) {
        val term = query.text.trim()
        if (term.isEmpty()) emptyList() else allSuggestions
            .filter { it.contains(term, ignoreCase = true) }
            .sortedBy { suggestion ->
                when {
                    suggestion.equals(term, ignoreCase = true) -> 0
                    suggestion.startsWith(term, ignoreCase = true) -> 1
                    else -> 2
                }
            }
            .take(6)
    }
    val isTyping = !query.text.isBlank() && submittedQuery == null
    val showPreview = query.text.isBlank() && submittedQuery == null
    val hasSubmittedResults = submittedQuery != null && matchingWorks.isNotEmpty()
    val remotePending = remoteSearch != null && submittedQuery != null && matchingWorks.isEmpty() &&
        (remoteResultsForQuery == null || remoteResultsForQuery.loading)
    val remoteFailed = remoteSearch != null && submittedQuery != null && matchingWorks.isEmpty() &&
        remoteResultsForQuery?.error != null
    val listState = rememberLazyListState()
    val nearListEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearListEnd, remoteResultsForQuery?.works?.size, remoteResultsForQuery?.error) {
        val results = remoteResultsForQuery ?: return@LaunchedEffect
        if (nearListEnd && hasSubmittedResults && results.hasMore && !results.loading &&
            results.error == null) {
            scope.launch { remoteSearch?.loadMore() }
        }
    }
    val onQueryChange: (TextFieldValue) -> Unit = {
        if (it.text != query.text) submittedQuery = null
        query = it
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // The search route extends into the navigation-bar area; IME padding
            // leaves the field and results usable while the keyboard is open.
            .imePadding()
    ) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasSubmittedResults) {
                IconButton(
                    onClick = {
                        query = TextFieldValue("")
                        submittedQuery = null
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                    modifier = Modifier.size(48.dp).testTag("search_results_back_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.work_search_back_to_initial),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            } else {
                // The official PNG has transparent margins; enlarge it inside its 48dp slot.
                Box(Modifier.size(48.dp).clipToBounds(),
                    contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.classicfy_logo),
                        contentDescription = null,
                        modifier = Modifier.size(66.dp).testTag("search_home_logo"),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            WorkSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = submitSearch,
                modifier = Modifier.weight(1f)
            )
        }
        if (isTyping || submittedQuery != null) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        if (isTyping) R.string.work_search_suggestions_title
                        else R.string.work_search_results_title
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp, lineHeight = 24.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("work_search_content_list"),
            state = listState,
            contentPadding = if (showPreview) PaddingValues(top = 24.dp, bottom = 16.dp)
                else PaddingValues(horizontal = 24.dp, vertical = if (isTyping) 8.dp else 16.dp)
        ) {
            if (showPreview) {
                item(key = "search_preview") {
                    WorkSearchPreviewSections(catalogWorks, recentWorkIds,
                        recentCoverPerformanceIds, onRecentWorkClick, onPerformanceClick,
                        previewPerformances)
                }
            } else if (isTyping) {
                if (suggestions.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.work_search_no_suggestions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp)
                        )
                    }
                } else {
                    items(suggestions, key = { it }) { suggestion ->
                        WorkSuggestionRow(
                            suggestion = suggestion,
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                query = TextFieldValue(
                                    text = suggestion,
                                    selection = TextRange(suggestion.length)
                                )
                                submittedQuery = suggestion
                            }
                        )
                    }
                }
            } else if (hasSubmittedResults) {
                items(matchingWorks, key = { it.id }) { work ->
                    WorkSearchRow(
                        work = work,
                        onClick = {
                            query = query.copy(selection = TextRange(query.text.length))
                            onWorkClick(work.id)
                        }
                    )
                }
                remoteResultsForQuery?.let { results ->
                    if (results.loading) {
                        item(key = "search_more_loading") { SearchLoadingRow() }
                    } else if (results.error != null) {
                        item(key = "search_more_error") {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                CatalogErrorContent(catalogErrorMessage(results.error)) {
                                    scope.launch { remoteSearch?.retry() }
                                }
                            }
                        }
                    }
                }
            } else if (remotePending) {
                item(key = "search_loading") { SearchLoadingRow(Modifier.padding(top = 48.dp)) }
            } else if (remoteFailed) {
                item(key = "search_error") {
                    Column(Modifier.fillMaxWidth().padding(top = 72.dp)
                        .testTag("work_search_error"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CatalogErrorContent(
                            catalogErrorMessage(requireNotNull(remoteResultsForQuery?.error))
                        ) { scope.launch { remoteSearch?.retry() } }
                    }
                }
            } else if (submittedQuery != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.work_search_no_results_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = CompactUiSizes.sectionTitle, lineHeight = 22.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.work_search_no_results_body),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = CompactUiSizes.performer, lineHeight = 19.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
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
private fun SearchLoadingRow(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("work_search_loading"),
        contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
private fun WorkSearchField(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier
) {
    val placeholder = stringResource(R.string.work_search_placeholder)

    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .height(48.dp)
            .testTag("work_search_field"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = CompactUiSizes.searchText, lineHeight = 17.sp
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CompactUiSizes.searchVisualHeight)
                        .background(MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(14.dp))
                        .testTag("work_search_field_visual")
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
                        if (query.text.isEmpty()) {
                            Text(
                                text = placeholder,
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
private fun WorkSuggestionRow(
    suggestion: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = suggestion,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = CompactUiSizes.listWork, lineHeight = 20.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp).rotate(45f)
        )
    }
}

@Composable
private fun WorkSearchRow(
    work: Work,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatWorkDisplayTitle(work.composer, work.title),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = CompactUiSizes.performer, lineHeight = 19.sp, letterSpacing = 0.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            // Long titles may use two lines; short ones stay one line and the row keeps its 48dp minimum.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
    )
}
