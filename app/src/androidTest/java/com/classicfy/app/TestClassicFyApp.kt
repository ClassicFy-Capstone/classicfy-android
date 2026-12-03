package com.classicfy.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.classicfy.app.data.auth.AuthErrorKind
import com.classicfy.app.data.auth.AuthGateway
import com.classicfy.app.data.auth.AuthResult
import com.classicfy.app.data.auth.AuthSession
import com.classicfy.app.data.auth.AuthUser
import com.classicfy.app.data.auth.SignUpOutcome
import com.classicfy.app.data.auth.session.SessionClear
import com.classicfy.app.data.auth.session.SessionLoad
import com.classicfy.app.data.auth.session.SessionSave
import com.classicfy.app.data.auth.session.SessionStore
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.HealthResponseDto
import com.classicfy.app.data.remote.dto.NicknameUpdateDto
import com.classicfy.app.data.remote.dto.UserProfileDto
import com.classicfy.app.data.remote.dto.ColdStartEraDto
import com.classicfy.app.data.remote.dto.ColdStartOptionDto
import com.classicfy.app.data.remote.dto.ColdStartQuestionDto
import com.classicfy.app.data.remote.dto.ColdStartSelectionDto
import com.classicfy.app.data.remote.dto.ColdStartSelectionResultDto
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikeMutationDto
import com.classicfy.app.data.remote.dto.LikedPerformanceDto
import java.time.Instant
import com.classicfy.app.session.ClassicFyAppSession
import com.classicfy.app.session.SignInOutcome
import com.classicfy.app.ui.navigation.ClassicFyApp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.taste.TasteEraGroup
import kotlinx.coroutines.CoroutineScope
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.random.Random

/** Any well-formed address signs in to this fake account in UI tests. */
const val UI_TEST_EMAIL = "listener@example.test"
const val UI_TEST_PASSWORD = "fake-ui-password"

/**
 * ClassicFyApp with explicitly injected fake auth (STEP 6). It replaces the earlier mock login:
 * fakes of the existing AuthGateway, SessionStore and ClassicFyApi drive the real coordinators, so
 * the app's own sign-in, profile and gate logic still runs. The login screen's home shortcut is
 * only offered because this test passes it; the app itself never does.
 */
@Composable
fun TestClassicFyApp(unsureEraIndex: (Int) -> Int = { Random.Default.nextInt(it) }) {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val session = remember { fakeAppSession(scope) }
    DisposableEffect(Unit) { onDispose { scope.cancel() } }
    ClassicFyApp(
        session = session,
        unsureEraIndex = unsureEraIndex,
        testHomeShortcut = { session.signIn(UI_TEST_EMAIL, UI_TEST_PASSWORD) is SignInOutcome.Success }
    )
}

/** The same fake-backed session as [TestClassicFyApp], for tests that launch the real MainActivity. */
fun fakeAppSession(scope: CoroutineScope): ClassicFyAppSession =
    ClassicFyAppSession.forTesting(UiTestAuthGateway(), MemorySessionStore(), UiTestProfileApi(), scope)

private const val UI_TEST_USER = "aaaaaaaa-1111-4111-8111-111111111111"

private class UiTestAuthGateway : AuthGateway {
    private var counter = 0
    private fun session(email: String): AuthSession {
        counter++
        return AuthSession(
            AuthUser(UI_TEST_USER, email), "fake-ui-access-$counter", "fake-ui-refresh-$counter",
            System.currentTimeMillis() / 1000 + 3600
        )
    }
    override suspend fun signUp(email: String, password: String): AuthResult<SignUpOutcome> =
        AuthResult.Success(SignUpOutcome.ConfirmationRequired)
    override suspend fun signIn(email: String, password: String): AuthResult<AuthSession> =
        AuthResult.Success(session(email))
    override suspend fun refresh(refreshToken: String): AuthResult<AuthSession> =
        AuthResult.Success(session(UI_TEST_EMAIL))
    override suspend fun fetchUser(accessToken: String): AuthResult<AuthUser> =
        AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
    override suspend fun signOut(session: AuthSession): AuthResult<Unit> = AuthResult.Success(Unit)
}

private class MemorySessionStore : SessionStore {
    @Volatile private var stored: AuthSession? = null
    override fun load(): SessionLoad = stored?.let { SessionLoad.Loaded(it) } ?: SessionLoad.None
    override fun save(session: AuthSession): SessionSave {
        stored = session
        return SessionSave.Saved
    }
    override fun clear(): SessionClear {
        stored = null
        return SessionClear.Cleared
    }
}

private class UiTestProfileApi : ClassicFyApi {
    @Volatile private var nickname: String? = "클래식팬"
    private fun profile(binding: SessionBinding) = UserProfileDto(binding.userId, nickname, listOf(0, 0, 0), null)
    override suspend fun health(): HealthResponseDto = error("not used in UI tests")
    override suspend fun compositions(
        query: String?, eraGroup: EraGroupDto?, limit: Int?, offset: Int?, binding: SessionBinding?
    ): CompositionPageDto = UiTestCatalog.compositions(query, eraGroup, limit ?: 20, offset ?: 0)
    override suspend fun composition(compositionId: String, binding: SessionBinding?): CompositionDto =
        UiTestCatalog.composition(compositionId)
    override suspend fun compositionPerformances(compositionId: String, binding: SessionBinding?): PerformanceListDto =
        UiTestCatalog.performances(compositionId)
    override suspend fun performance(performanceId: String, binding: SessionBinding?): PerformanceDetailDto =
        UiTestCatalog.performance(performanceId)
    override suspend fun initializeMyProfile(binding: SessionBinding) = profile(binding)
    override suspend fun myProfile(binding: SessionBinding) = profile(binding)
    override suspend fun updateMyNickname(body: NicknameUpdateDto, binding: SessionBinding): UserProfileDto {
        nickname = body.nickname
        return profile(binding)
    }

    // In-memory likes and Cold Start with the Backend's rules, for the UI flows only.
    private val likes = linkedMapOf<String, String>()
    private val completed = mutableSetOf<EraGroupDto>()
    private val questions = mapOf(
        EraGroupDto.BAROQUE to Triple("composition_397", "performance_2075", "performance_2077"),
        EraGroupDto.CLASSICAL_TRANSITION to Triple("composition_1155", "performance_5753", "performance_5755"),
        EraGroupDto.ROMANTIC_IMPRESSIONIST to Triple("composition_76", "performance_206", "performance_220")
    )
    private fun eraOf(performanceId: String): EraGroupDto? = UiTestCatalog.eraOf(performanceId)

    override suspend fun putLike(performanceId: String, binding: SessionBinding): LikeMutationDto = synchronized(this) {
        val changed = performanceId !in likes
        if (changed) likes[performanceId] = Instant.now().toString()
        LikeMutationDto(performanceId, true, changed, likes[performanceId])
    }
    override suspend fun deleteLike(performanceId: String, binding: SessionBinding) = synchronized(this) {
        LikeMutationDto(performanceId, false, likes.remove(performanceId) != null, null)
    }
    override suspend fun myLikes(binding: SessionBinding): LikeListDto = synchronized(this) {
        val items = likes.entries.reversed().mapNotNull { (id, at) -> UiTestCatalog.liked(id, at) }
        LikeListDto(items, items.size)
    }
    override suspend fun coldStartStatus(binding: SessionBinding) = synchronized(this) { ColdStartStatusDto(
        questions.map { (era, q) ->
            val blocked = likes.keys.any { eraOf(it) == era }
            ColdStartEraDto(era, era in completed, era !in completed && !blocked, era in completed,
                if (era in completed) "already_completed" else if (blocked) "personalization_exists" else null,
                ColdStartQuestionDto(q.first, listOf(ColdStartOptionDto("A", q.second), ColdStartOptionDto("B", q.third))))
        }
    ) }
    override suspend fun submitColdStartSelection(
        eraGroup: String, body: ColdStartSelectionDto, binding: SessionBinding
    ): ColdStartSelectionResultDto = synchronized(this) {
        val era = EraGroupDto.entries.first { it.wire == eraGroup }
        ColdStartSelectionResultDto(era, true, completed.add(era))
    }
}

/**
 * Fake Backend catalog for UI tests, answered from the bundled CSV in the Backend's shape and IDs.
 * Only the UI tests use it; the app itself never falls back to the CSV.
 */
private object UiTestCatalog {
    private val catalog by lazy {
        AteppServiceCatalog(AteppCatalogAssets.load(InstrumentationRegistry.getInstrumentation().targetContext))
    }

    private fun notFound(): Nothing =
        throw HttpException(Response.error<Any>(404, """{"detail":"Not found"}""".toResponseBody()))

    private fun Work.toDto() = CompositionDto(id, title, "composer_test", composer,
        when (tasteEraGroup) {
            TasteEraGroup.BAROQUE -> EraGroupDto.BAROQUE
            TasteEraGroup.CLASSICAL -> EraGroupDto.CLASSICAL_TRANSITION
            TasteEraGroup.ROMANTIC_IMPRESSIONIST -> EraGroupDto.ROMANTIC_IMPRESSIONIST
            else -> null
        },
        catalog.performancesFor(id).size)

    private fun summary(item: PerformanceItem): PerformanceSummaryDto {
        val video = catalog.metadataFor(item.id)
        return PerformanceSummaryDto(item.id, "artist_test", item.performer, item.albumTitle, null,
            video?.videoId, video?.startSeconds, video?.endSeconds, item.trackDurationSeconds)
    }

    fun compositions(query: String?, era: EraGroupDto?, limit: Int, offset: Int): CompositionPageDto {
        val term = query?.trim()?.lowercase().orEmpty()
        val matches = catalog.catalogWorks.map { it.toDto() }.filter { dto ->
            (term.isEmpty() || dto.title.orEmpty().lowercase().contains(term) ||
                dto.composerName.orEmpty().lowercase().contains(term)) && (era == null || dto.eraGroup == era)
        }
        return CompositionPageDto(matches.drop(offset).take(limit), matches.size, limit, offset)
    }

    fun eraOf(performanceId: String): EraGroupDto? =
        catalog.performanceByAndroidId(performanceId)?.workId?.let { workId ->
            catalog.catalogWorks.firstOrNull { it.id == workId }?.toDto()?.eraGroup
        }

    fun liked(performanceId: String, createdAt: String): LikedPerformanceDto? {
        val item = catalog.performanceByAndroidId(performanceId) ?: return null
        val era = eraOf(performanceId) ?: return null
        return LikedPerformanceDto(performanceId, item.workId, item.work, "composer_test", item.composer,
            "artist_test", item.performer, era, createdAt)
    }

    fun composition(id: String): CompositionDto =
        catalog.catalogWorks.firstOrNull { it.id == id }?.toDto() ?: notFound()

    fun performances(id: String): PerformanceListDto {
        if (catalog.catalogWorks.none { it.id == id }) notFound()
        val items = catalog.performancesFor(id).map(::summary)
        return PerformanceListDto(id, items, items.size)
    }

    fun performance(id: String): PerformanceDetailDto {
        val item = catalog.performanceByAndroidId(id) ?: notFound()
        val s = summary(item)
        return PerformanceDetailDto(s.performanceID, item.ateppPerfId, item.workId, item.work,
            "composer_test", item.composer, s.artistID, s.artistName, s.albumName, null, s.youtubeVideoID,
            s.clipStartSeconds, s.clipEndSeconds, s.fullDurationSeconds, null, null)
    }
}
