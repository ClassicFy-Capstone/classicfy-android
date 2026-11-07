package com.classicfy.app.ui.navigation

import android.content.pm.ApplicationInfo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.classicfy.app.R
import com.classicfy.app.ui.audio.LocalMiniPlayerHost
import com.classicfy.app.ui.audio.MiniPlayerHost
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.audio.PerformanceDurationRepository
import com.classicfy.app.ui.audio.PreviousButtonAction
import com.classicfy.app.ui.audio.previousButtonAction
import com.classicfy.app.ui.radio.MockRadioRecommendationProvider
import com.classicfy.app.ui.radio.RadioSessionState
import com.classicfy.app.ui.screen.coldstart.AbComparisonScreen
import com.classicfy.app.ui.screen.coldstart.ColdStartCompleteScreen
import com.classicfy.app.ui.screen.coldstart.EraSelectionScreen
import com.classicfy.app.ui.screen.coldstart.comparisonFor
import com.classicfy.app.ui.screen.login.LoginScreen
import com.classicfy.app.ui.screen.login.MOCK_LOGIN_PASSWORD
import com.classicfy.app.ui.screen.my.MyPageScreen
import com.classicfy.app.ui.screen.my.AccountManagementScreen
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.performance.PerformanceDetailScreen
import com.classicfy.app.ui.screen.performance.mockTastePerformances
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.screen.radio.RadioQueueScreen
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.performance.audioAssetPathFor
import com.classicfy.app.ui.screen.search.WorkSearchScreen
import com.classicfy.app.ui.screen.signup.SignUpScreen
import com.classicfy.app.ui.screen.signup.SignUpCompleteScreen
import com.classicfy.app.ui.screen.splash.SplashScreen
import com.classicfy.app.ui.screen.taste.TastePerformanceListScreen
import com.classicfy.app.ui.screen.taste.debugTasteExamples
import kotlinx.coroutines.delay

@Composable
fun ClassicFyApp() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val playbackController = remember(context) { PlaybackController(context) }
    val durationRepository = remember(context) { PerformanceDurationRepository(context) }
    val radioSession = remember { RadioSessionState(MockRadioRecommendationProvider) }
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
    val isOnPlayingDetail = currentBackStackEntry?.destination?.route ==
        ClassicFyDestination.PERFORMANCE_DETAIL &&
        currentBackStackEntry?.arguments?.getString("performanceId") == playbackController.performanceId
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
        isOnPlayingDetail = isOnPlayingDetail,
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
                if (!isOnPlayingDetail) {
                    navController.navigate(
                        ClassicFyDestination.performanceDetail(id, playbackController.startedFromTaste)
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
    val initialNickname = stringResource(R.string.my_mock_nickname)
    val initialId = stringResource(R.string.my_mock_id)
    var savedNickname by rememberSaveable { mutableStateOf(initialNickname) }
    var savedId by rememberSaveable { mutableStateOf(initialId) }
    var currentMockPassword by remember { mutableStateOf(MOCK_LOGIN_PASSWORD) }
    val tasteSession = rememberSaveable(saver = TasteSessionState.Saver) { TasteSessionState() }
    val favoritePerformanceIds = tasteSession.favoritePerformanceIds
    val favoriteAddedAtById = tasteSession.favoriteAddedAtById
    val tastePerformances = mockTastePerformances(favoritePerformanceIds)
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val debugExamples = debugTasteExamples(
        favoritePerformanceIds,
        isDebuggable,
        favoriteAddedAtById.keys
    )
    val toggleFavorite: (String) -> Unit = tasteSession::toggleFavorite

    CompositionLocalProvider(LocalMiniPlayerHost provides miniPlayerHost) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        val bottomContentPadding = innerPadding.calculateBottomPadding()
        NavHost(
            navController = navController,
            startDestination = ClassicFyDestination.SPLASH,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp
                )
        ) {
            composable(ClassicFyDestination.SPLASH) {
                SplashScreen(modifier = Modifier.padding(bottom = bottomContentPadding))
                LaunchedEffect(Unit) {
                    delay(1_000L)
                    navController.navigate(ClassicFyDestination.LOGIN) {
                        popUpTo(ClassicFyDestination.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            composable(ClassicFyDestination.LOGIN) {
                LoginScreen(
                    onLoginClick = {
                        navController.navigate(
                            if (tasteSession.isColdStartCompleted) ClassicFyDestination.WORK_SEARCH
                            else ClassicFyDestination.COLD_START_ERA
                        ) { launchSingleTop = true }
                    },
                    onSignUpClick = {
                        navController.navigate(ClassicFyDestination.SIGN_UP) {
                            launchSingleTop = true
                        }
                    },
                    validPassword = currentMockPassword,
                    showDebugHomeShortcut = isDebuggable,
                    onDebugHomeClick = {
                        if (isDebuggable) {
                            navController.navigate(ClassicFyDestination.WORK_SEARCH) {
                                launchSingleTop = true
                            }
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(ClassicFyDestination.SIGN_UP) {
                SignUpScreen(
                    onSignUpClick = { nickname ->
                        navController.navigate(ClassicFyDestination.signUpComplete(nickname)) {
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(
                route = ClassicFyDestination.SIGN_UP_COMPLETE,
                arguments = listOf(navArgument("nickname") { type = NavType.StringType })
            ) { backStackEntry ->
                SignUpCompleteScreen(
                    nickname = requireNotNull(backStackEntry.arguments?.getString("nickname")),
                    onStartClick = {
                        navController.popBackStack(ClassicFyDestination.LOGIN, false)
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(ClassicFyDestination.COLD_START_ERA) {
                EraSelectionScreen(
                    onComplete = { choice ->
                        navController.navigate(
                            ClassicFyDestination.abComparison(
                                AbEntrySource.INITIAL, choice,
                                runCatching { TasteEraGroup.valueOf(choice.name) }.getOrNull()
                            )
                        ) { launchSingleTop = true }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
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
                    // UNSURE has no default work until a real pair is configured.
                    val era = runCatching {
                        TasteEraGroup.valueOf(backStackEntry.arguments?.getString("eraGroup").orEmpty())
                    }.getOrNull()
                    val validTarget = if (source == AbEntrySource.MY) {
                        choice.name == era?.name
                    } else {
                        choice == InitialEraChoice.UNSURE || choice.name == era?.name
                    }
                    val pair = if (validTarget) comparisonFor(era) else null
                    val alreadyCompleted = (era != null && era in tasteSession.completedAbByEra) ||
                        (source == AbEntrySource.INITIAL && tasteSession.isColdStartCompleted) ||
                        (source == AbEntrySource.MY && era != null && tasteSession.hasTaste(era))
                    AbComparisonScreen(
                        choice = choice,
                        comparison = pair,
                        alreadyCompleted = alreadyCompleted,
                        onBackClick = { navController.popBackStack() },
                        onPlaybackStarted = { playbackController.pause() },
                        onComplete = { selectedId ->
                            if (era != null && pair != null &&
                                selectedId in setOf(pair.performanceAId, pair.performanceBId) &&
                                era !in tasteSession.completedAbByEra
                            ) {
                                if (source == AbEntrySource.INITIAL &&
                                    !tasteSession.isColdStartCompleted
                                ) {
                                    tasteSession.completeColdStart(choice, era, selectedId)
                                    navController.navigate(ClassicFyDestination.COLD_START_COMPLETE) {
                                        popUpTo(ClassicFyDestination.LOGIN) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                } else if (source == AbEntrySource.MY && !tasteSession.hasTaste(era)) {
                                    tasteSession.recordCompletedAb(era, selectedId)
                                    navController.popBackStack(ClassicFyDestination.MY_PAGE, false)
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
                        navController.navigate(ClassicFyDestination.WORK_SEARCH) {
                            popUpTo(ClassicFyDestination.COLD_START_COMPLETE) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(ClassicFyDestination.WORK_SEARCH) {
                WorkSearchScreen(
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = openTaste,
                    onMyTabClick = openMyPage,
                    onWorkClick = { workId ->
                        navController.navigate(ClassicFyDestination.performanceSelection(workId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                route = ClassicFyDestination.PERFORMANCE_SELECTION,
                arguments = listOf(navArgument("workId") { type = NavType.StringType })
            ) { backStackEntry ->
                PerformanceSelectionScreen(
                    workId = requireNotNull(backStackEntry.arguments?.getString("workId")),
                    playbackController = playbackController,
                    onBackClick = { navController.popBackStack() },
                    onPerformanceClick = { performanceId ->
                        navController.navigate(ClassicFyDestination.performanceDetail(performanceId)) {
                            launchSingleTop = true
                        }
                    },
                    onDirectPlay = { id -> playDirect(id, false) },
                    favoriteIds = favoritePerformanceIds,
                    onFavoriteToggle = toggleFavorite,
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = openTaste,
                    onMyTabClick = openMyPage
                )
            }
            composable(ClassicFyDestination.TASTE) {
                TastePerformanceListScreen(
                    performances = tastePerformances,
                    examplePerformances = debugExamples,
                    addedAtById = favoriteAddedAtById,
                    onPerformanceClick = { performanceId ->
                        navController.navigate(
                            ClassicFyDestination.performanceDetail(performanceId, fromTaste = true)
                        ) { launchSingleTop = true }
                    },
                    onRemoveFavorite = tasteSession::removeFavorite,
                    onRestoreFavorite = tasteSession::restoreFavorite,
                    onAddFavorite = { id -> tasteSession.addFavorite(id) },
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = {},
                    onMyTabClick = openMyPage
                )
            }
            composable(ClassicFyDestination.MY_PAGE) {
                MyPageScreen(
                    savedNickname = savedNickname,
                    savedId = savedId,
                    hasTasteForEra = tasteSession::hasTaste,
                    onCreateTaste = { era ->
                        if (!tasteSession.hasTaste(era)) {
                            navController.navigate(ClassicFyDestination.myAbComparison(era)) {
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
                        savedNickname = initialNickname
                        savedId = initialId
                        tasteSession.clearForLogout()
                        navController.navigate(ClassicFyDestination.LOGIN) {
                            popUpTo(ClassicFyDestination.LOGIN) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onSearchTabClick = openEmptyWorkSearch,
                    onTasteTabClick = openTaste
                )
            }
            composable(ClassicFyDestination.ACCOUNT_MANAGEMENT) {
                AccountManagementScreen(
                    savedNickname = savedNickname,
                    savedId = savedId,
                    onBackClick = { navController.popBackStack() },
                    onSaveClick = { nickname, password ->
                        savedNickname = nickname
                        if (password != null) currentMockPassword = password
                        navController.popBackStack()
                    },
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }
            composable(
                route = ClassicFyDestination.PERFORMANCE_DETAIL,
                arguments = listOf(
                    navArgument("performanceId") { type = NavType.StringType },
                    navArgument("tasteContext") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val performanceId = requireNotNull(backStackEntry.arguments?.getString("performanceId"))
                val openedFromTaste = backStackEntry.arguments?.getBoolean("tasteContext") == true ||
                    navController.previousBackStackEntry?.destination?.route ==
                        ClassicFyDestination.TASTE
                PerformanceDetailScreen(
                    performanceId = performanceId,
                    playbackController = playbackController,
                    durationRepository = durationRepository,
                    openedFromTaste = openedFromTaste,
                    isFavorite = performanceId in favoritePerformanceIds,
                    showUndoOnRemoval = openedFromTaste,
                    onFavoriteToggle = { toggleFavorite(performanceId) },
                    onRestoreFavorite = {
                        tasteSession.restoreFavorite(performanceId)
                    },
                    onDirectPlay = { playDirect(performanceId, openedFromTaste) },
                    onBackClick = { navController.popBackStack() },
                    onSearchClick = openEmptyWorkSearch,
                    activeBottomDestination = if (openedFromTaste) {
                        ClassicFyBottomDestination.TASTE
                    } else {
                        ClassicFyBottomDestination.SEARCH
                    },
                    onTasteClick = if (openedFromTaste) {
                        {
                            if (!navController.popBackStack(ClassicFyDestination.TASTE, false)) {
                                openTaste()
                            }
                            Unit
                        }
                    } else {
                        openTaste
                    },
                    onMyClick = openMyPage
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
                        navController.navigate(ClassicFyDestination.performanceDetail(id, fromTaste)) {
                            launchSingleTop = true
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
