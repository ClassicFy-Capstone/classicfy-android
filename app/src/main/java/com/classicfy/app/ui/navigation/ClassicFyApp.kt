package com.classicfy.app.ui.navigation

import android.content.pm.ApplicationInfo
import android.util.Log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.classicfy.app.R
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.CatalogRepository
import com.classicfy.app.data.repository.TasteRepository
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.data.taste.PerformanceAnalysisCache
import com.classicfy.app.data.taste.PerformanceAnalysisLookup
import com.classicfy.app.data.taste.UserEraKeywords
import com.classicfy.app.ui.catalog.CatalogErrorView
import com.classicfy.app.ui.catalog.CatalogLoadingView
import com.classicfy.app.data.repository.UserRepository
import com.classicfy.app.ui.catalog.CatalogSearchController
import com.classicfy.app.ui.catalog.RemoteWorkPerformances
import com.classicfy.app.ui.catalog.WorkPerformancesCache
import com.classicfy.app.ui.catalog.asWorkCatalogSource
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.session.AppGate
import com.classicfy.app.ui.audio.LocalMiniPlayerHost
import com.classicfy.app.ui.audio.MiniPlayerHost
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.audio.PreviousButtonAction
import com.classicfy.app.ui.audio.previousButtonAction
import com.classicfy.app.ui.radio.MockRadioRecommendationProvider
import com.classicfy.app.ui.radio.RadioSessionState
import com.classicfy.app.ui.screen.coldstart.AbComparisonScreen
import com.classicfy.app.ui.screen.coldstart.ColdStartCompleteScreen
import com.classicfy.app.ui.screen.coldstart.EraSelectionScreen
import com.classicfy.app.ui.screen.coldstart.comparisonFor
import com.classicfy.app.ui.screen.coldstart.comparisonEraFor
import com.classicfy.app.ui.screen.my.MyPageScreen
import com.classicfy.app.ui.screen.my.AccountManagementScreen
import com.classicfy.app.ui.screen.my.EraTasteDetailScreen
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.performance.RecommendationTabs
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.taste.FavoriteDetail
import com.classicfy.app.ui.taste.toEraGroupDto
import com.classicfy.app.ui.taste.toTasteEraGroup
import com.classicfy.app.ui.catalog.UNKNOWN_ARTIST
import com.classicfy.app.ui.catalog.CatalogSuggestionSource
import com.classicfy.app.ui.catalog.serverSuggestionTerms
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteAnalysisStatus
import com.classicfy.app.ui.taste.completedChoiceTasteAnalysisFor
import com.classicfy.app.ui.taste.abPerformanceAnalyses
import com.classicfy.app.ui.taste.RecentTasteChange
import com.classicfy.app.ui.taste.realTasteAnalysisFor
import com.classicfy.app.ui.taste.refreshProfileAfterTasteChange
import com.classicfy.app.ui.taste.serverEraKeywords
import com.classicfy.app.ui.screen.radio.RadioQueueScreen
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.performance.audioAssetPathFor
import com.classicfy.app.ui.screen.search.WorkSearchScreen
import com.classicfy.app.ui.screen.search.allHomeCuratedTracks
import com.classicfy.app.ui.screen.taste.TastePerformanceListScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * The signed-in part of the app. It exists only while [account] is the current, profile-ready
 * session: ClassicFyApp composes it under a key of user and session generation, so every piece of
 * per-user state below (Nav back stack, taste, browsing, radio, playback, saveable values) starts
 * fresh for another account or another sign-in, and is dropped as soon as the session ends.
 */
@Composable
internal fun ClassicFyServiceApp(
    account: AppGate.Ready,
    startAtHome: Boolean,
    onUpdateNickname: suspend (String) -> ApiResult<*>,
    onSignOut: () -> Unit,
    unsureEraIndex: (Int) -> Int,
    /** Reads the profile again (its eraKeyword); called once per entry to MY with a server session. */
    onRefreshProfile: suspend () -> Unit = {},
    /** Session-bound Backend catalog; null only without configuration (never in a Ready app). */
    catalog: CatalogRepository? = null,
    /**
     * Session-bound likes and Cold Start. With it the server is the source of truth for favorites
     * and Cold Start; null only without configuration, where the earlier in-memory behavior stays.
     */
    taste: TasteRepository? = null
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val serviceCatalog = remember(context) {
        runCatching { AteppServiceCatalog(AteppCatalogAssets.load(context)) }
            .onFailure { Log.e("ClassicFy", "ATEPP catalog asset could not be loaded", it) }
            .getOrNull()
    }
    val searchableWorks = remember(serviceCatalog) { serviceCatalog?.catalogWorks.orEmpty() }
    // Works received from the Backend in this account's session. They replace the bundled entry
    // of the same ID, so the Backend title and eraGroup are what the screens and taste use.
    val remoteWorks = remember { mutableStateMapOf<String, Work>() }
    val remoteWorkCache = remember { WorkPerformancesCache() }
    // Performances and videos the Backend returned in this session (also ones not in the CSV).
    val remotePerformances = remember { mutableStateMapOf<String, PerformanceItem>() }
    val remoteVideoIds = remember { mutableStateMapOf<String, String>() }
    val workSource = remember(catalog) { catalog?.asWorkCatalogSource() }
    val catalogSearch = remember(catalog) {
        catalog?.let { repository ->
            CatalogSearchController(
                fetch = { q, offset, limit -> repository.compositions(q, limit = limit, offset = offset) },
                onWorksLoaded = { works -> works.forEach { remoteWorks[it.id] = it } }
            )
        }
    }
    // Backend work list for the typing suggestions, loaded once on the first home visit.
    val suggestionSource = remember(catalog) {
        catalog?.let { repository ->
            CatalogSuggestionSource(fetch = { offset, limit ->
                repository.compositions(limit = limit, offset = offset)
            })
        }
    }
    val bundledSelectionWorks = remember(serviceCatalog) { serviceCatalog?.works ?: mockWorks }
    val selectionWorks by remember(bundledSelectionWorks) {
        derivedStateOf {
            if (remoteWorks.isEmpty()) bundledSelectionWorks else {
                val bundledIds = bundledSelectionWorks.mapTo(HashSet()) { it.id }
                bundledSelectionWorks.map { remoteWorks[it.id] ?: it } +
                    remoteWorks.values.filter { it.id !in bundledIds }
            }
        }
    }
    val homePreviewPerformances = remember(serviceCatalog) {
        allHomeCuratedTracks.mapNotNull { track ->
            serviceCatalog?.performanceByAndroidId(track.performanceId)
                ?.takeIf { it.workId == track.workId }
                ?.let { track.performanceId to it }
        }.toMap()
    }
    val resolvePerformance = { id: String ->
        if (AteppIds.isBackendPerformanceId(id))
            remotePerformances[id] ?: serviceCatalog?.performanceByAndroidId(id)
        else mockPerformanceById(id)
    }
    val playbackController = remember(context) { PlaybackController(context) }
    val radioSession = remember { RadioSessionState(MockRadioRecommendationProvider) }
    val browseSession = rememberSaveable(saver = WorkBrowseSession.Saver) { WorkBrowseSession() }
    val playAndConfirm: (String, Boolean) -> Boolean = { id, fromTaste ->
        val attempt = runCatching { playbackController.play(id, fromTaste) }
        if (attempt.isFailure) playbackController.release()
        attempt.isSuccess &&
            playbackController.performanceId == id && playbackController.isPlaying
    }
    val playDirect: (String, Boolean) -> Unit = { id, fromTaste ->
        val resumingSameTrack = playbackController.performanceId == id &&
            (playbackController.isPlaying || playbackController.isPaused)
        if (playAndConfirm(id, fromTaste)) {
            if (!resumingSameTrack || !radioSession.isActive) radioSession.start(id)
        }
    }
    val playFromQueue: (String, Boolean) -> Unit = { id, fromTaste ->
        if (radioSession.isActive &&
            (id == radioSession.seedPerformanceId || id in radioSession.queuePerformanceIds)
        ) {
            playAndConfirm(id, fromTaste)
        }
    }
    val startNewRadio: (String, Boolean) -> Unit = { id, fromTaste ->
        if (radioSession.isActive) {
            if (playAndConfirm(id, fromTaste)) radioSession.start(id)
        }
    }
    DisposableEffect(playbackController, radioSession) {
        playbackController.onNaturalCompletion = { completedId, sessionId ->
            if (playbackController.activeSessionId == sessionId &&
                playbackController.performanceId == completedId &&
                radioSession.isActive
            ) {
                val nextId = radioSession.completeAndNext(completedId)
                nextId?.let {
                    playFromQueue(it, playbackController.startedFromTaste)
                }
            }
        }
        onDispose {
            playbackController.onNaturalCompletion = null
            playbackController.release()
        }
    }
    LaunchedEffect(playbackController, playbackController.isPlaying) {
        while (playbackController.isPlaying) {
            playbackController.refreshPosition()
            delay(500L)
        }
    }
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val manualQueueTarget: (Boolean) -> String? = { previous ->
        if (!radioSession.isActive) null else {
            val currentId = playbackController.performanceId
            val target = if (previous) radioSession.previousForManual(currentId)
                else radioSession.nextForManual(currentId)
            target?.takeIf { audioAssetPathFor(it) != null }
        }
    }
    val previousAction = {
        previousButtonAction(
            currentPerformanceId = playbackController.performanceId,
            canSeek = playbackController.canSeek,
            positionMs = playbackController.positionMs,
            previousPerformanceId = manualQueueTarget(true)
        )
    }
    val miniPlayerHost = MiniPlayerHost(
        controller = playbackController,
        isOnPlayingDetail = false,
        hasRadioSession = radioSession.isActive,
        canSkipPrevious = previousAction() != PreviousButtonAction.Disabled,
        canSkipNext = manualQueueTarget(false) != null,
        onSkipPrevious = {
            playbackController.refreshPosition()
            when (val action = previousAction()) {
                PreviousButtonAction.Disabled -> Unit
                PreviousButtonAction.RestartCurrent -> {
                    if (playbackController.isPlaying || playbackController.isPaused) {
                        playbackController.seekTo(0)
                    } else {
                        playbackController.resume()
                    }
                }
                is PreviousButtonAction.PlayPrevious -> {
                    playFromQueue(action.performanceId, playbackController.startedFromTaste)
                }
            }
        },
        onSkipNext = {
            manualQueueTarget(false)?.let { playFromQueue(it, playbackController.startedFromTaste) }
        },
        onOpenDetail = {
            playbackController.performanceId?.let { id ->
                mockPerformanceById(id)?.let { item ->
                    browseSession.start(item.workId, PerformanceEntrySource.BACK_STACK,
                        selectedPerformanceId = id)
                    navController.navigate(
                        ClassicFyDestination.performanceSelection(item.workId, selectedPerformanceId = id)
                    ) { launchSingleTop = true }
                }
            }
        },
        onOpenQueue = {
            if (radioSession.isActive &&
                currentBackStackEntry?.destination?.route != ClassicFyDestination.RADIO_QUEUE
            ) {
                navController.navigate(
                    ClassicFyDestination.radioQueue(playbackController.startedFromTaste)
                ) { launchSingleTop = true }
            }
        }
    )
    val layoutDirection = LocalLayoutDirection.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val openEmptyWorkSearch: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        navController.navigate(ClassicFyDestination.WORK_SEARCH) {
            popUpTo(ClassicFyDestination.WORK_SEARCH) { inclusive = true }
            launchSingleTop = true
        }
    }
    val openTaste: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        navController.navigate(ClassicFyDestination.TASTE) {
            popUpTo(ClassicFyDestination.WORK_SEARCH) { inclusive = false }
            launchSingleTop = true
        }
    }
    val openMyPage: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        navController.navigate(ClassicFyDestination.MY_PAGE) {
            popUpTo(ClassicFyDestination.WORK_SEARCH) { inclusive = false }
            launchSingleTop = true
        }
    }
    // Shown values come from the validated account only; a null nickname is never replaced
    // by a default that would look like a saved one.
    val savedNickname = account.profile.nickname ?: stringResource(R.string.my_nickname_unset)
    val savedId = account.user.email.orEmpty()
    val tasteSession = rememberSaveable(saver = TasteSessionState.Saver) { TasteSessionState() }
    tasteSession.performanceResolver = resolvePerformance
    tasteSession.eraResolver = { id ->
        resolvePerformance(id)?.workId?.let { workId ->
            selectionWorks.find { it.id == workId }?.tasteEraGroup
        }
    }
    // The server's likes and Cold Start state are read once per signed-in app (again after an
    // activity recreation, since they are not saved). A failure shows retry, never an empty taste.
    var tasteLoadError by remember { mutableStateOf<ApiError?>(null) }
    var tasteLoadAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(taste, tasteLoadAttempt) {
        if (taste == null || tasteSession.serverLoaded) return@LaunchedEffect
        tasteLoadError = null
        when (val result = loadTasteSnapshot(taste)) {
            is ApiResult.Success -> tasteSession.applyServerSnapshot(result.data.likes, result.data.coldStart)
            is ApiResult.Failure -> tasteLoadError = result.error
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val favoritePerformanceIds = tasteSession.favoritePerformanceIds
    val favoriteAddedAtById = tasteSession.favoriteAddedAtById
    // Rankings depend on likes and Cold Start: after a change a work is requested again when reopened.
    LaunchedEffect(favoritePerformanceIds, tasteSession.coldStartByEra) { remoteWorkCache.clear() }
    val tastePerformances = favoritePerformanceIds.mapNotNull { id ->
        tasteSession.favoriteDetails[id]?.let { detail ->
            PerformanceItem(id, detail.workId, detail.composer, detail.work, detail.performer,
                analysis = detail.analysis)
        } ?: if (taste == null) serviceCatalog?.performanceByAndroidId(id)
            else resolvePerformance(id)
    }
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    // The Backend's per-era keywords of this account (GET /users/me eraKeyword), shown as given.
    val userEraKeywords = remember(account.profile.eraKeyword) { UserEraKeywords.from(account.profile.eraKeyword) }
    // The last accepted A/B submit or like change: MY reads the profile a few more times (bounded)
    // so the keywords the Backend computes afterwards show without leaving and re-entering MY.
    // Held by this signed-in app only, so another account never inherits it.
    var recentTasteChange by remember { mutableStateOf<RecentTasteChange?>(null) }
    val latestEraKeyword by rememberUpdatedState(account.profile.eraKeyword)
    val lastProfileReadAtMs = remember { AtomicLong(0L) }
    val markTasteChanged = {
        recentTasteChange = RecentTasteChange(System.currentTimeMillis(), latestEraKeyword)
    }
    val refreshProfileTracked: suspend () -> Unit = {
        try { onRefreshProfile() } finally { lastProfileReadAtMs.set(System.currentTimeMillis()) }
    }
    // Own analyses of the A/B selections that the like list does not carry, read through a cache of
    // this signed-in app only (another account or sign-in starts with an empty one).
    val analysisCache = remember(catalog) { catalog?.let { PerformanceAnalysisCache(it::performance) } }
    val abAnalyses = remember { mutableStateMapOf<String, PerformanceAnalysis?>() }
    val analysisOf = { id: String ->
        tasteSession.favoriteDetails[id]?.analysis ?: abAnalyses[id] ?: remotePerformances[id]?.analysis
    }
    val eraTasteStates = TasteEraGroup.activeEntries.associateWith { era ->
        val ids = tasteSession.analysisPerformanceIdsFor(era)
        if (taste == null) EraTasteUiState(era, ids, completedChoiceTasteAnalysisFor(era, tasteSession))
        // Real input shows the Backend's keywords once computed, else pending; never a demo result.
        else tasteSession.hasTaste(era).let { hasInput ->
            val keywords = serverEraKeywords(userEraKeywords, era, hasInput)
            EraTasteUiState(era, ids,
                result = keywords?.let { realTasteAnalysisFor(era, it, ids, analysisOf) },
                hasInput = hasInput,
                canStartAb = tasteSession.canStartAb(era),
                serverKeywords = keywords)
        }
    }
    /** Optimistic like change; the server's answer (or the earlier state on failure) wins. */
    val changeLike: (String, Boolean) -> Unit = { id, liked ->
        if (taste == null) {
            if (liked) tasteSession.restoreFavorite(id) else tasteSession.removeFavorite(id)
        } else if (!AteppIds.isBackendPerformanceId(id)) {
            // Local demo IDs (e.g. the mock radio queue) do not exist on the Backend.
            scope.launch { snackbarHostState.showSnackbar("이 연주는 좋아요를 저장할 수 없어요.") }
        } else {
            resolvePerformance(id)?.let { item ->
                tasteSession.rememberDetail(id, FavoriteDetail(item.workId, item.composer, item.work,
                    item.performer, tasteSession.eraResolver(id), item.analysis))
            }
            if (tasteSession.beginLikeChange(id, liked)) scope.launch {
                var sent = liked
                var result = taste.setLiked(id, sent)
                // "Undo" pressed while this request was still running is sent after its answer, so the
                // Backend ends in the state the user chose (one request at a time, in order).
                while (true) {
                    val answered = (result as? ApiResult.Success)?.data ?: break
                    markTasteChanged()
                    val next = tasteSession.nextQueuedLike(id, answered) ?: break
                    sent = next
                    result = taste.setLiked(id, sent)
                }
                tasteSession.finishLikeChange(id, (result as? ApiResult.Success)?.data)
                when (result) {
                    is ApiResult.Failure -> snackbarHostState.showSnackbar(likeErrorMessage(sent, result.error))
                    is ApiResult.Success -> if (result.data.isLiked && id !in tasteSession.favoriteDetails) {
                        // Liked outside any loaded list: take its titles from the like list.
                        (taste.likes() as? ApiResult.Success)?.data?.items
                            ?.firstOrNull { it.performanceID == id }?.let { item ->
                                tasteSession.rememberDetail(id, FavoriteDetail(item.compositionID,
                                    item.composerName.orEmpty(), item.compositionTitle.orEmpty(),
                                    item.artistName ?: UNKNOWN_ARTIST,
                                    item.eraGroup.toTasteEraGroup(),
                                    PerformanceAnalysis.from(item.features, item.keywords)))
                            }
                    } else if (!result.data.isLiked) tasteSession.eraToRecheckAfterUnlike(id)?.let {
                        // The era's last like is gone: read the Backend's Cold Start state once.
                        // A failure keeps the current state; nothing is retried.
                        val readFrom = tasteSession.coldStartByEra
                        (taste.coldStartStatus() as? ApiResult.Success)?.let { status ->
                            tasteSession.applyColdStartStatusIfCurrent(readFrom, status.data)
                        }
                    }
                }
            }
        }
    }
    /** "Undo" of a removed like: queued behind the removal's request while that one is running. */
    val restoreLike: (String) -> Unit = { id ->
        if (!tasteSession.queueLikeChange(id, true)) changeLike(id, true)
    }
    val toggleFavorite: (String) -> Unit = { id -> changeLike(id, id !in tasteSession.favoritePerformanceIds) }

    CompositionLocalProvider(LocalMiniPlayerHost provides miniPlayerHost) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val bottomContentPadding = innerPadding.calculateBottomPadding()
        if (taste != null && !tasteSession.serverLoaded) {
            val error = tasteLoadError
            if (error == null) CatalogLoadingView(Modifier.padding(innerPadding).testTag("taste_loading"))
            else CatalogErrorView(tasteLoadErrorMessage(error), onRetry = { tasteLoadAttempt++ },
                modifier = Modifier.padding(innerPadding).testTag("taste_load_error"))
        } else {
        // Decided once: a start destination that changes later would rebuild the graph and drop the
        // back stack (that reset is what used to jump from the Cold Start completion to home).
        val startDestination = rememberSaveable {
            val coldStartFirst = if (taste == null) !tasteSession.isColdStartCompleted
                else tasteSession.shouldStartInitialColdStart
            if (startAtHome || !coldStartFirst) ClassicFyDestination.WORK_SEARCH
            else ClassicFyDestination.COLD_START_ERA
        }
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp
                )
        ) {
            composable(ClassicFyDestination.COLD_START_ERA) {
                val startableEras = if (taste == null) TasteEraGroup.activeEntries
                    else tasteSession.startableEras()
                EraSelectionScreen(
                    onComplete = { choice ->
                        if (choice != InitialEraChoice.UNSURE || startableEras.isNotEmpty()) {
                            navController.navigate(
                                ClassicFyDestination.abComparison(
                                    AbEntrySource.INITIAL, choice,
                                    if (choice == InitialEraChoice.UNSURE)
                                        tasteSession.assignUnsureEra(startableEras, unsureEraIndex)
                                    else comparisonEraFor(choice)
                                )
                            ) { launchSingleTop = true }
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding),
                    enabledChoices = startableEras.mapTo(mutableSetOf()) { InitialEraChoice.valueOf(it.name) }
                        .apply { if (startableEras.isNotEmpty()) add(InitialEraChoice.UNSURE) }
                )
            }
            composable(
                route = ClassicFyDestination.AB_COMPARISON,
                arguments = listOf(
                    navArgument("source") { type = NavType.StringType },
                    navArgument("choice") { type = NavType.StringType },
                    navArgument("eraGroup") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val source = runCatching {
                    AbEntrySource.valueOf(backStackEntry.arguments?.getString("source").orEmpty())
                }.getOrNull()
                val choice = runCatching {
                    InitialEraChoice.valueOf(backStackEntry.arguments?.getString("choice").orEmpty())
                }.getOrNull()
                if (source != null && choice != null) {
                    val era = runCatching {
                        TasteEraGroup.valueOf(backStackEntry.arguments?.getString("eraGroup").orEmpty())
                    }.getOrNull()
                    val validTarget = if (source == AbEntrySource.MY) {
                        choice.name == era?.name
                    } else {
                        era != null && if (choice == InitialEraChoice.UNSURE)
                            tasteSession.pendingUnsureEra == era else comparisonEraFor(choice) == era
                    }
                    val pair = if (validTarget) comparisonFor(era, serviceCatalog) else null
                    val alreadyCompleted = if (taste != null) era != null && tasteSession.isAbCompleted(era)
                        else (era != null && era in tasteSession.completedAbByEra) ||
                            (source == AbEntrySource.INITIAL && tasteSession.isColdStartCompleted) ||
                            (source == AbEntrySource.MY && era != null && tasteSession.hasTaste(era))
                    var submitting by remember { mutableStateOf(false) }
                    var submitMessage by remember { mutableStateOf<String?>(null) }
                    AbComparisonScreen(
                        choice = choice,
                        comparison = pair,
                        alreadyCompleted = alreadyCompleted,
                        isSubmitting = submitting,
                        message = submitMessage,
                        canSubmit = taste == null || (era != null && tasteSession.canStartAb(era)),
                        onBackClick = { navController.popBackStack() },
                        onPlaybackStarted = { playbackController.pause() },
                        onComplete = { selectedId ->
                            val eraDto = era?.toEraGroupDto()
                            if (taste != null) {
                                if (era != null && eraDto != null && pair != null && !submitting &&
                                    selectedId in setOf(pair.performanceAId, pair.performanceBId)
                                ) {
                                    submitting = true
                                    submitMessage = null
                                    scope.launch {
                                        val result = taste.submitColdStart(eraDto, selectedId)
                                        submitting = false
                                        when (result) {
                                            is ApiResult.Success -> {
                                                // 200 changed:false means it was completed before;
                                                // this selection was not stored, so it is not recorded.
                                                tasteSession.recordServerColdStart(era,
                                                    selectedId.takeIf { result.data.changed },
                                                    choice.takeIf { source == AbEntrySource.INITIAL })
                                                if (result.data.changed) markTasteChanged()
                                                if (navController.currentBackStackEntry?.id == backStackEntry.id) {
                                                    if (source == AbEntrySource.INITIAL) {
                                                        navController.navigate(ClassicFyDestination.COLD_START_COMPLETE) {
                                                            popUpTo(navController.graph.id) { inclusive = false }
                                                            launchSingleTop = true
                                                        }
                                                    } else if (!navController.popBackStack(
                                                            ClassicFyDestination.MY_PAGE, inclusive = false)) {
                                                        openMyPage()
                                                    }
                                                }
                                            }
                                            is ApiResult.Failure -> {
                                                submitMessage = coldStartErrorMessage(result.error)
                                                if (result.error is ApiError.Conflict) {
                                                    (taste.coldStartStatus() as? ApiResult.Success)?.let {
                                                        tasteSession.applyColdStartStatus(it.data)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (era != null && pair != null &&
                                selectedId in setOf(pair.performanceAId, pair.performanceBId) &&
                                era !in tasteSession.completedAbByEra
                            ) {
                                if (source == AbEntrySource.INITIAL &&
                                    !tasteSession.isColdStartCompleted
                                ) {
                                    tasteSession.completeColdStart(choice, era, selectedId)
                                    navController.navigate(ClassicFyDestination.COLD_START_COMPLETE) {
                                        popUpTo(navController.graph.id) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                } else if (source == AbEntrySource.MY && !tasteSession.hasTaste(era)) {
                                    tasteSession.recordCompletedAb(era, selectedId)
                                    navController.navigate(ClassicFyDestination.myAbComplete(era)) {
                                        popUpTo(ClassicFyDestination.MY_PAGE) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                }
                            }
                        },
                        modifier = Modifier.padding(bottom = bottomContentPadding)
                    )
                }
            }
            composable(ClassicFyDestination.COLD_START_COMPLETE) {
                ColdStartCompleteScreen(
                    onContinue = {
                        // STEP M-2: the user picks a work at home; no work is opened for them.
                        navController.navigate(ClassicFyDestination.WORK_SEARCH) {
                            popUpTo(ClassicFyDestination.COLD_START_COMPLETE) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding),
                    buttonLabel = "홈으로 가기"
                )
            }
            composable(
                route = ClassicFyDestination.MY_AB_COMPLETE,
                arguments = listOf(navArgument("eraGroup") { type = NavType.StringType })
            ) { backStackEntry ->
                val era = runCatching {
                    TasteEraGroup.valueOf(backStackEntry.arguments?.getString("eraGroup").orEmpty())
                }.getOrNull()?.takeIf { it in tasteSession.completedAbByEra }
                ColdStartCompleteScreen(
                    onContinue = {
                        val firstWork = serviceCatalog?.catalogWorks
                            ?.firstOrNull { it.tasteEraGroup == era }
                        if (era != null && firstWork != null) {
                            browseSession.start(firstWork.id, PerformanceEntrySource.MY_AB, era)
                        }
                        navController.navigate(
                            if (era != null && firstWork != null)
                                ClassicFyDestination.performanceSelection(firstWork.id,
                                    eraGroup = era, entrySource = PerformanceEntrySource.MY_AB)
                            else ClassicFyDestination.MY_PAGE
                        ) {
                            popUpTo(ClassicFyDestination.MY_AB_COMPLETE) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(ClassicFyDestination.WORK_SEARCH) {
                // The service scope, not this screen's: leaving home does not cancel the load.
                LaunchedEffect(suggestionSource) { suggestionSource?.start(scope) }
                val backendSuggestionWorks = suggestionSource?.works
                WorkSearchScreen(
                    works = searchableWorks,
                    remoteSearch = catalogSearch,
                    suggestionTerms = if (suggestionSource == null) null else remember(backendSuggestionWorks) {
                        serverSuggestionTerms(backendSuggestionWorks, searchableWorks)
                    },
                    catalogWorks = serviceCatalog?.catalogWorks.orEmpty(),
                    previewPerformances = homePreviewPerformances,
                    recentWorkIds = browseSession.trail.recentWorkIds,
                    recentCoverPerformanceIds = browseSession.trail.recentWorkIds.mapNotNull {
                        workId -> browseSession.coverPerformanceFor(workId)?.let { workId to it }
                    }.toMap(),
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = openTaste,
                    onMyTabClick = openMyPage,
                    onRecentWorkClick = { workId ->
                        browseSession.select(workId)?.let { selectedWorkId ->
                            browseSession.useGeneralEntryForContinuation()
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            navController.navigate(ClassicFyDestination.performanceSelection(
                                selectedWorkId, eraGroup = browseSession.eraGroup,
                                entrySource = browseSession.entrySource,
                                depth = browseSession.trail.cursor
                            )) { launchSingleTop = true }
                        }
                    },
                    onWorkClick = { workId ->
                        browseSession.start(workId, PerformanceEntrySource.SEARCH)
                        navController.navigate(ClassicFyDestination.performanceSelection(
                            workId, entrySource = PerformanceEntrySource.SEARCH
                        )) {
                            launchSingleTop = true
                        }
                    },
                    onPerformanceClick = { workId, performanceId ->
                        if (serviceCatalog?.performanceByAndroidId(performanceId)?.workId == workId) {
                            browseSession.start(workId, PerformanceEntrySource.HOME_PERFORMANCE,
                                selectedPerformanceId = performanceId)
                            navController.navigate(ClassicFyDestination.performanceSelection(
                                workId, selectedPerformanceId = performanceId,
                                entrySource = PerformanceEntrySource.HOME_PERFORMANCE
                            )) { launchSingleTop = true }
                        }
                    }
                )
            }
            composable(
                route = ClassicFyDestination.PERFORMANCE_SELECTION,
                arguments = listOf(
                    navArgument("workId") { type = NavType.StringType },
                    navArgument("selectedPerformanceId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("eraGroup") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("entrySource") {
                        type = NavType.StringType
                        defaultValue = PerformanceEntrySource.BACK_STACK.name
                    },
                    navArgument("depth") {
                        type = NavType.IntType
                        defaultValue = 0
                    }
                )
            ) { backStackEntry ->
                val entryEra = runCatching {
                    TasteEraGroup.valueOf(backStackEntry.arguments?.getString("eraGroup").orEmpty())
                }.getOrNull()
                val entrySource = runCatching {
                    PerformanceEntrySource.valueOf(
                        backStackEntry.arguments?.getString("entrySource").orEmpty()
                    )
                }.getOrDefault(PerformanceEntrySource.BACK_STACK)
                val workId = requireNotNull(backStackEntry.arguments?.getString("workId"))
                val initialPerformanceId = backStackEntry.arguments?.getString("selectedPerformanceId")
                    ?.takeIf { it.isNotBlank() }
                LaunchedEffect(backStackEntry.id) {
                    if (browseSession.trail.currentWorkId != workId) {
                        browseSession.start(workId, entrySource, entryEra, initialPerformanceId)
                    }
                }
                val leaveBrowsing: (String) -> Unit = { destination ->
                    navController.navigate(destination) {
                        popUpTo(navController.graph.id) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                val replaceCurrentWork: (String) -> Unit = { targetWorkId ->
                    navController.navigate(ClassicFyDestination.performanceSelection(
                        targetWorkId, eraGroup = browseSession.eraGroup,
                        selectedPerformanceId = browseSession.homeSelectionFor(targetWorkId),
                        entrySource = browseSession.sourceFor(targetWorkId),
                        depth = browseSession.trail.cursor
                    )) {
                        // Only the current work occupies the Nav back stack. The five-work
                        // trail and per-work snapshots live in browseSession above NavHost.
                        popUpTo(ClassicFyDestination.PERFORMANCE_SELECTION) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                val goToPrevious: () -> Unit = {
                    browseSession.previous()?.let(replaceCurrentWork)
                }
                val activeTrail = browseSession.trail.takeIf { it.currentWorkId == workId }
                val showSelection: @Composable (List<Work>, RecommendationTabs?, String?) -> Unit =
                    { screenWorks, remoteTabs, screenInitialId ->
                    PerformanceSelectionScreen(
                        works = screenWorks,
                        serviceCatalog = serviceCatalog,
                        serviceOnly = true,
                        workId = workId,
                        playbackController = playbackController,
                        onBackClick = {
                            if (activeTrail?.previousWorkId != null) {
                                goToPrevious()
                            } else if (entrySource == PerformanceEntrySource.COLD_START) {
                                leaveBrowsing(ClassicFyDestination.WORK_SEARCH)
                            } else {
                                navController.popBackStack()
                            }
                        },
                        onWorkClick = { nextWorkId ->
                            browseSession.next(nextWorkId)?.let(replaceCurrentWork)
                        },
                        canGoPrevious = activeTrail?.previousWorkId != null,
                        forwardWorkId = activeTrail?.forwardWorkId,
                        onPreviousWorkClick = goToPrevious,
                        restoredState = browseSession.snapshotFor(workId),
                        onScreenStateChange = { browseSession.saveSnapshot(workId, it) },
                        onDirectPlay = { id -> playDirect(id, false) },
                        favoriteIds = favoritePerformanceIds,
                        onFavoriteToggle = toggleFavorite,
                        onSearchTabClick = { leaveBrowsing(ClassicFyDestination.WORK_SEARCH) },
                        onTasteTabClick = { leaveBrowsing(ClassicFyDestination.TASTE) },
                        onMyTabClick = { leaveBrowsing(ClassicFyDestination.MY_PAGE) },
                        initialPerformanceId = screenInitialId,
                        homePerformanceEntry = entrySource == PerformanceEntrySource.HOME_PERFORMANCE,
                        browsingEra = entryEra,
                        browseSequence = if (entrySource == PerformanceEntrySource.COLD_START &&
                            browseSession.entrySource == PerformanceEntrySource.COLD_START)
                            demoColdStartWorkIds(entryEra, isDebuggable, serviceCatalog) else null,
                        remoteTabs = remoteTabs
                    )
                    }
                if (workSource != null && AteppIds.isBackendCompositionId(workId)) {
                    // Backend work: detail and performances come from the API, never from the CSV.
                    RemoteWorkPerformances(
                        workId = workId,
                        selectedPerformanceId = initialPerformanceId,
                        source = workSource,
                        cache = remoteWorkCache,
                        sourcePerfId = { id -> serviceCatalog?.performanceByAndroidId(id)?.ateppPerfId },
                        onWorkLoaded = { remoteWorks[it.id] = it },
                        modifier = Modifier.padding(bottom = bottomContentPadding)
                    ) { loaded ->
                        LaunchedEffect(loaded) {
                            loaded.tabs.all.forEach { rec ->
                                remotePerformances[rec.performance.id] = rec.performance
                                rec.videoId?.let { remoteVideoIds[rec.performance.id] = it }
                            }
                        }
                        showSelection(listOf(loaded.work) + selectionWorks.filter { it.id != workId },
                            loaded.tabs, loaded.selectedPerformanceId)
                    }
                } else {
                    // Mock works (and builds without a catalog connection) keep the local data.
                    showSelection(selectionWorks, null, initialPerformanceId)
                }
            }
            composable(ClassicFyDestination.TASTE) {
                TastePerformanceListScreen(
                    performances = tastePerformances,
                    addedAtById = favoriteAddedAtById,
                    onRemoveFavorite = { id -> changeLike(id, false) },
                    onRestoreFavorite = restoreLike,
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = {},
                    onMyTabClick = openMyPage,
                    videoIdForPerformance = { id ->
                        serviceCatalog?.metadataFor(id)?.videoId ?: remoteVideoIds[id]
                    },
                    appAudioPlaying = playbackController.isPlaying,
                    onVideoPlaybackStarted = { playbackController.pause() },
                    onPerformanceExpand = { id ->
                        // Only when opened, and only for a performance without bundled video data.
                        if (catalog != null && serviceCatalog?.metadataFor(id) == null &&
                            id !in remoteVideoIds && AteppIds.isBackendPerformanceId(id)
                        ) scope.launch {
                            (catalog.performance(id) as? ApiResult.Success)?.data
                                ?.takeIf { it.performanceID == id }?.youtubeVideoID
                                ?.takeIf(String::isNotBlank)?.let { remoteVideoIds[id] = it }
                        }
                    }
                )
            }
            composable(ClassicFyDestination.MY_PAGE) {
                // Keywords are computed by the Backend after likes and Cold Start: read them again
                // once per entry to MY (not on recomposition, no polling or retry).
                if (taste != null) LaunchedEffect(Unit) { refreshProfileTracked() }
                // After a recent change only: a few more reads, cancelled when MY is left.
                val taskChange = recentTasteChange
                if (taste != null && taskChange != null) LaunchedEffect(taskChange) {
                    val observed = refreshProfileAfterTasteChange(
                        change = taskChange,
                        now = System::currentTimeMillis,
                        wait = { delay(it) },
                        currentKeywords = { latestEraKeyword },
                        lastReadAtMs = lastProfileReadAtMs::get,
                        read = refreshProfileTracked
                    )
                    if (observed && recentTasteChange === taskChange) recentTasteChange = null
                }
                MyPageScreen(
                    savedNickname = savedNickname,
                    savedId = savedId,
                    eraStates = eraTasteStates,
                    onCreateTaste = { era ->
                        if (eraTasteStates[era]?.let {
                                it.status == TasteAnalysisStatus.EMPTY && it.canStartAb } == true) {
                            navController.navigate(ClassicFyDestination.myAbComparison(era)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onTasteDetail = { era ->
                        if (eraTasteStates[era]?.status in listOf(
                                TasteAnalysisStatus.MOCK_READY, TasteAnalysisStatus.REAL_READY
                            )) {
                            navController.navigate(ClassicFyDestination.eraTasteDetail(era)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onProfileClick = {
                        navController.navigate(ClassicFyDestination.ACCOUNT_MANAGEMENT) {
                            launchSingleTop = true
                        }
                    },
                    onLogoutClick = {
                        playbackController.release()
                        radioSession.clear()
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        tasteSession.clearForLogout()
                        browseSession.clearForLogout()
                        // Closes this whole subtree (and its back stack) before the call suspends.
                        onSignOut()
                    },
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = openTaste
                )
            }
            composable(
                route = ClassicFyDestination.ERA_TASTE_DETAIL,
                arguments = listOf(navArgument("eraGroup") { type = NavType.StringType })
            ) { backStackEntry ->
                val era = runCatching {
                    TasteEraGroup.valueOf(backStackEntry.arguments?.getString("eraGroup").orEmpty())
                }.getOrNull()?.takeIf { it in TasteEraGroup.activeEntries }
                if (era != null) {
                    val state = requireNotNull(eraTasteStates[era])
                    // The A/B selections' own features: once per change of selections or likes,
                    // answered from the likes or the session cache before any request.
                    if (analysisCache != null) {
                        LaunchedEffect(analysisCache, tasteSession.completedAbByEra, favoritePerformanceIds) {
                            val records = tasteSession.completedAbByEra
                            tasteSession.abPerformanceAnalyses(analysisCache).forEach { (abEra, lookup) ->
                                val id = records[abEra]?.performanceId
                                if (id != null && lookup is PerformanceAnalysisLookup.Found) {
                                    abAnalyses[id] = lookup.analysis
                                }
                            }
                        }
                    }
                    EraTasteDetailScreen(
                        nickname = savedNickname,
                        eraGroup = era,
                        state = state,
                        performances = state.resultPerformanceIds.mapNotNull { id ->
                            tasteSession.favoriteDetails[id]?.let { detail ->
                                PerformanceItem(id, detail.workId, detail.composer, detail.work,
                                    detail.performer, analysis = detail.analysis)
                            } ?: resolvePerformance(id)
                        },
                        onBackClick = { navController.popBackStack() },
                        onSearchTabClick = openEmptyWorkSearch,
                        onTasteTabClick = openTaste,
                        onMyTabClick = openMyPage
                    )
                }
            }
            composable(ClassicFyDestination.ACCOUNT_MANAGEMENT) {
                var saving by remember { mutableStateOf(false) }
                var saveError by remember { mutableStateOf<Int?>(null) }
                AccountManagementScreen(
                    savedNickname = account.profile.nickname.orEmpty(),
                    savedId = savedId,
                    onBackClick = { navController.popBackStack() },
                    onSaveClick = { nickname, _ ->
                        if (UserRepository.normalizeNickname(nickname) == null) {
                            saveError = R.string.account_nickname_invalid
                        } else if (!saving) {
                            saving = true
                            saveError = null
                            scope.launch {
                                val result = onUpdateNickname(nickname)
                                saving = false
                                // On failure the previous profile stays; nothing claims success.
                                if (result is ApiResult.Success) navController.popBackStack()
                                else saveError = nicknameErrorMessage((result as ApiResult.Failure).error)
                            }
                        }
                    },
                    isSaving = saving,
                    errorMessage = saveError?.let { stringResource(it) },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(
                route = ClassicFyDestination.RADIO_QUEUE,
                arguments = listOf(navArgument("tasteContext") {
                    type = NavType.BoolType
                    defaultValue = false
                })
            ) { backStackEntry ->
                val fromTaste = backStackEntry.arguments?.getBoolean("tasteContext") == true
                RadioQueueScreen(
                    seedPerformance = radioSession.seedPerformanceId?.let(::mockPerformanceById),
                    currentPerformanceId = playbackController.performanceId,
                    queue = radioSession.queue,
                    recommendationCount = radioSession.recommendationCount,
                    recommendationMode = radioSession.recommendationMode,
                    queueGeneration = radioSession.queueGeneration,
                    favoriteIds = favoritePerformanceIds,
                    onBackClick = { navController.popBackStack() },
                    onQueueItemClick = { id -> playFromQueue(id, fromTaste) },
                    onFavoriteToggle = toggleFavorite,
                    onRecommendationModeApply = { mode ->
                        radioSession.applyMode(mode)
                    },
                    onStartNewRadio = { id -> startNewRadio(id, fromTaste) },
                    onOpenDetail = { id ->
                        mockPerformanceById(id)?.let { item ->
                            browseSession.start(item.workId, PerformanceEntrySource.BACK_STACK,
                                selectedPerformanceId = id)
                            navController.navigate(ClassicFyDestination.performanceSelection(
                                item.workId, selectedPerformanceId = id
                            )) { launchSingleTop = true }
                        }
                    },
                    activeBottomDestination = if (fromTaste) ClassicFyBottomDestination.TASTE
                        else ClassicFyBottomDestination.SEARCH,
                    onSearchClick = openEmptyWorkSearch,
                    onTasteClick = openTaste,
                    onMyClick = openMyPage
                )
            }
            composable(ClassicFyDestination.DETAIL) {
                NavigationPlaceholder(
                    onAction = { navController.popBackStack() },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
        }
        }
    }
    }
}

// Temporary content for checking navigation until product screens are added.
@Composable
private fun NavigationPlaceholder(
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "Detail placeholder")
        Button(onClick = onAction) {
            Text(text = "Back")
        }
    }
}
