package com.classicfy.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.classicfy.app.R
import com.classicfy.app.data.auth.AuthErrorKind
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.session.AppGate
import com.classicfy.app.session.ClassicFyAppSession
import com.classicfy.app.session.SignInOutcome
import com.classicfy.app.session.SignUpOutcome
import com.classicfy.app.ui.screen.login.LoginScreen
import com.classicfy.app.ui.screen.signup.SignUpCompleteScreen
import com.classicfy.app.ui.screen.signup.SignUpScreen
import com.classicfy.app.ui.screen.splash.SplashScreen
import com.classicfy.app.ui.theme.ClassicFyPrimaryButton
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Root of the UI. Shows the service screens only for [AppGate.Ready]; every other gate shows the
 * entry screens (splash, login, sign-up, configuration error, retry). [AppGate] is recomputed from
 * the live session on every recomposition, so a profile of a previous user or session is never
 * shown while its flows are still being cleared.
 *
 * @param testHomeShortcut test injection only: when set, the login screen offers a shortcut that
 *   runs it (it must sign in through [session]) and then opens home instead of the cold start.
 *   The app never passes it, so production has no way around sign-in.
 */
@Composable
fun ClassicFyApp(
    session: ClassicFyAppSession,
    unsureEraIndex: (Int) -> Int = { Random.Default.nextInt(it) },
    testHomeShortcut: (suspend () -> Boolean)? = null
) {
    LaunchedEffect(session) { session.start() }
    // Subscriptions only: any change recomposes and re-evaluates the gate below.
    val restoreFinished by session.restoreFinished.collectAsState()
    val authState = session.auth?.state?.collectAsState()
    val profileState = session.profile?.state?.collectAsState()
    @Suppress("UNUSED_VARIABLE") val observed = Triple(restoreFinished, authState?.value, profileState?.value)
    val gate = session.gate()

    // Survives entry-screen changes; sign-in, sign-up and sign-out are not tied to one screen.
    val scope = rememberCoroutineScope()
    var startAtHome by remember { mutableStateOf(false) }

    LaunchedEffect(gate is AppGate.PreparingProfile, session.auth?.currentGeneration()) {
        if (gate is AppGate.PreparingProfile) session.requestProfile()
    }

    when (gate) {
        is AppGate.Ready -> key(gate.user.id, gate.generation) {
            ClassicFyServiceApp(
                account = gate,
                startAtHome = startAtHome,
                onUpdateNickname = session::updateNickname,
                onRefreshProfile = session::refreshProfile,
                onSignOut = {
                    startAtHome = false
                    scope.launch { session.signOut() }
                },
                unsureEraIndex = unsureEraIndex,
                catalog = session.catalog,
                taste = session.taste
            )
        }
        else -> ClassicFyEntry(
            session = session,
            gate = gate,
            launch = { block -> scope.launch { block() } },
            testHomeShortcut = testHomeShortcut?.let { shortcut ->
                suspend {
                    val entered = shortcut()
                    if (entered) startAtHome = true
                    entered
                }
            }
        )
    }
}

@Composable
private fun ClassicFyEntry(
    session: ClassicFyAppSession,
    gate: AppGate,
    launch: (suspend () -> Unit) -> Unit,
    testHomeShortcut: (suspend () -> Boolean)?
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        when (gate) {
            AppGate.ConfigurationError -> EntryMessage(
                title = R.string.auth_config_error_title,
                message = R.string.auth_config_error_message,
                modifier = modifier
            )
            AppGate.Starting, AppGate.PreparingProfile, is AppGate.Ready -> SplashScreen(modifier = modifier)
            AppGate.RestoreFailed -> EntryMessage(
                title = R.string.auth_restore_failed,
                message = R.string.auth_error_network,
                primary = R.string.auth_retry to { launch { session.retryRestore() } },
                secondary = R.string.auth_use_other_account to { launch { session.signOut() } },
                modifier = modifier
            )
            is AppGate.ProfileFailed -> EntryMessage(
                title = R.string.profile_failed_title,
                message = R.string.profile_failed_message,
                primary = R.string.auth_retry to { session.requestProfile() },
                secondary = R.string.my_logout to { launch { session.signOut() } },
                modifier = modifier
            )
            AppGate.SignedOut -> SignedOutFlow(session, launch, testHomeShortcut, modifier)
        }
    }
}

/** Login, sign-up and the email-confirmation notice. A new back stack each time the user is signed out. */
@Composable
private fun SignedOutFlow(
    session: ClassicFyAppSession,
    launch: (suspend () -> Unit) -> Unit,
    testHomeShortcut: (suspend () -> Boolean)?,
    modifier: Modifier
) {
    val navController = rememberNavController()
    val cleanupIncomplete by session.cleanupIncomplete.collectAsState()
    NavHost(navController = navController, startDestination = ClassicFyDestination.LOGIN, modifier = modifier) {
        composable(ClassicFyDestination.LOGIN) {
            var submitting by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<Int?>(null) }
            LoginScreen(
                onLoginClick = { email, password ->
                    if (!submitting) {
                        submitting = true
                        error = null
                        launch {
                            val outcome = session.signIn(email, password)
                            submitting = false
                            if (outcome is SignInOutcome.Failed) error = authErrorMessage(outcome.reason)
                        }
                    }
                },
                isSubmitting = submitting,
                errorMessage = error?.let { stringResource(it) },
                noticeMessage = if (cleanupIncomplete) stringResource(R.string.logout_cleanup_incomplete) else null,
                noticeActionLabel = stringResource(R.string.logout_cleanup_retry),
                onNoticeAction = { launch { session.signOut() } },
                onSignUpClick = {
                    navController.navigate(ClassicFyDestination.SIGN_UP) { launchSingleTop = true }
                },
                showDebugHomeShortcut = testHomeShortcut != null,
                onDebugHomeClick = {
                    if (testHomeShortcut != null && !submitting) {
                        submitting = true
                        launch {
                            testHomeShortcut()
                            submitting = false
                        }
                    }
                }
            )
        }
        composable(ClassicFyDestination.SIGN_UP) {
            var submitting by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<Int?>(null) }
            SignUpScreen(
                onSignUpClick = { email, password, nickname ->
                    if (!submitting) {
                        submitting = true
                        error = null
                        launch {
                            val outcome = session.signUp(email, password, nickname)
                            submitting = false
                            when (outcome) {
                                // The gate moves on to the profile and the service by itself.
                                SignUpOutcome.SignedIn -> Unit
                                SignUpOutcome.ConfirmationRequired ->
                                    navController.navigate(ClassicFyDestination.signUpComplete(nickname.trim())) {
                                        popUpTo(ClassicFyDestination.LOGIN) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                is SignUpOutcome.Failed -> error = signUpErrorMessage(outcome.reason)
                            }
                        }
                    }
                },
                isSubmitting = submitting,
                errorMessage = error?.let { stringResource(it) }
            )
        }
        composable(
            route = ClassicFyDestination.SIGN_UP_COMPLETE,
            arguments = listOf(navArgument("nickname") { type = NavType.StringType })
        ) { backStackEntry ->
            SignUpCompleteScreen(
                nickname = backStackEntry.arguments?.getString("nickname").orEmpty(),
                confirmationRequired = true,
                onStartClick = { navController.popBackStack(ClassicFyDestination.LOGIN, false) }
            )
        }
    }
}

@Composable
private fun EntryMessage(
    @StringRes title: Int,
    @StringRes message: Int,
    modifier: Modifier = Modifier,
    primary: Pair<Int, () -> Unit>? = null,
    secondary: Pair<Int, () -> Unit>? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (primary != null) {
            ClassicFyPrimaryButton(
                onClick = primary.second,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(primary.first), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (secondary != null) {
            TextButton(onClick = secondary.second) {
                Text(stringResource(secondary.first), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Safe, fixed wording per error category; server text is never shown. */
@StringRes
internal fun authErrorMessage(reason: AuthErrorKind): Int = when (reason) {
    AuthErrorKind.INVALID_CREDENTIALS -> R.string.login_invalid_credentials
    AuthErrorKind.EMAIL_CONFIRMATION_REQUIRED -> R.string.auth_error_email_unconfirmed
    AuthErrorKind.NETWORK, AuthErrorKind.TIMEOUT, AuthErrorKind.SERVER -> R.string.auth_error_network
    AuthErrorKind.RATE_LIMITED -> R.string.auth_error_rate_limited
    AuthErrorKind.CONFIGURATION -> R.string.auth_config_error_title
    else -> R.string.auth_error_generic
}

@StringRes
internal fun signUpErrorMessage(reason: AuthErrorKind): Int = when (reason) {
    AuthErrorKind.WEAK_PASSWORD -> R.string.auth_error_weak_password
    AuthErrorKind.REQUEST_REJECTED, AuthErrorKind.INVALID_CREDENTIALS -> R.string.auth_error_sign_up_rejected
    else -> authErrorMessage(reason)
}

@StringRes
internal fun nicknameErrorMessage(error: ApiError): Int = when (error) {
    is ApiError.Validation -> R.string.account_nickname_invalid
    else -> R.string.account_nickname_save_failed
}
