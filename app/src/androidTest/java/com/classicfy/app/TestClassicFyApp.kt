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
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.dto.RecommendedPerformanceDto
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

/** The default address keeps its fixed user; any other address is its own (second) test user. */
internal fun uiTestUserId(email: String): String =
    if (email == UI_TEST_EMAIL) UI_TEST_USER
    else java.util.UUID.nameUUIDFromBytes(email.toByteArray()).toString()

private fun serverError(): Nothing =
    throw HttpException(Response.error<Any>(500, """{"detail":"fake failure"}""".toResponseBody()))

private class UiTestAuthGateway : AuthGateway {
    private var counter = 0
    private fun session(email: String): AuthSession {
        counter++
        return AuthSession(
            AuthUser(uiTestUserId(email), email), "fake-ui-access-$counter", "fake-ui-refresh-$counter",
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
    private fun profile(binding: SessionBinding) = UserProfileDto(binding.userId, nickname, listOf(0, 0, 0),
        if (binding.userId == UI_TEST_USER) UiTestProfile.eraKeyword else UiTestProfile.otherUserEraKeyword)
    override suspend fun health(): HealthResponseDto = error("not used in UI tests")
    override suspend fun compositions(
        query: String?, eraGroup: EraGroupDto?, limit: Int?, offset: Int?, binding: SessionBinding?
    ): CompositionPageDto {
        if (query.isNullOrBlank()) UiTestApiCalls.catalogListPages.incrementAndGet()
        return UiTestCatalog.compositions(query, eraGroup, limit ?: 20, offset ?: 0)
    }
    override suspend fun composition(compositionId: String, binding: SessionBinding?): CompositionDto =
        UiTestCatalog.composition(compositionId)
    override suspend fun compositionPerformances(compositionId: String, binding: SessionBinding?): PerformanceListDto =
        UiTestCatalog.performances(compositionId)
    override suspend fun compositionRecommendations(compositionId: String, binding: SessionBinding?) =
        UiTestCatalog.recommendations(compositionId)
    override suspend fun performance(performanceId: String, binding: SessionBinding?): PerformanceDetailDto =
        UiTestCatalog.performance(performanceId)
    override suspend fun initializeMyProfile(binding: SessionBinding) = profile(binding)
    override suspend fun myProfile(binding: SessionBinding): UserProfileDto {
        UiTestApiCalls.profileGets.incrementAndGet()
        // Read the answer when the request arrives; a delay only makes it arrive late.
        val answer = profile(binding)
        val fail = UiTestProfile.failProfileGets
        kotlinx.coroutines.delay(UiTestProfile.profileGetDelayMs)
        if (fail) serverError()
        return answer
    }
    override suspend fun updateMyNickname(body: NicknameUpdateDto, binding: SessionBinding): UserProfileDto {
        nickname = body.nickname
        return profile(binding)
    }

    // In-memory likes and Cold Start with the Backend's rules, for the UI flows only.
    // Per user: the default user starts from UiTestProfile, any other user starts empty.
    // `embedded`: eras with a user_era_embedding row. As in the Backend, a liked era keeps its row
    // (taken as already computed) and an incomplete era loses it with its last like, in the same call.
    private class UserData(val likes: LinkedHashMap<String, String>, val completed: MutableSet<EraGroupDto>,
                           val selected: MutableMap<EraGroupDto, String>, val embedded: MutableSet<EraGroupDto>)
    private val users = HashMap<String, UserData>()
    private fun data(binding: SessionBinding): UserData = users.getOrPut(binding.userId) {
        if (binding.userId == UI_TEST_USER) UserData(
            linkedMapOf<String, String>().apply {
                UiTestProfile.likedAtStart.forEachIndexed { i, id -> put(id, Instant.ofEpochSecond(1_800_000_000L + i).toString()) }
            }, UiTestProfile.completedEras.toMutableSet(), UiTestProfile.selected.toMutableMap(),
            (UiTestProfile.completedEras + UiTestProfile.likedAtStart.mapNotNull { UiTestCatalog.eraOf(it) }).toMutableSet())
        else UserData(linkedMapOf(), UiTestProfile.otherUserCompletedEras.toMutableSet(), mutableMapOf(),
            UiTestProfile.otherUserCompletedEras.toMutableSet())
    }
    private val questions = mapOf(
        EraGroupDto.BAROQUE to Triple("composition_555", "performance_2686", "performance_2689"),
        EraGroupDto.CLASSICAL_TRANSITION to Triple("composition_1190", "performance_6523", "performance_6539"),
        EraGroupDto.ROMANTIC_IMPRESSIONIST to Triple("composition_274", "performance_1391", "performance_1392")
    )
    private fun eraOf(performanceId: String): EraGroupDto? = UiTestCatalog.eraOf(performanceId)

    override suspend fun putLike(performanceId: String, binding: SessionBinding): LikeMutationDto = synchronized(this) {
        val likes = data(binding).likes
        val changed = performanceId !in likes
        if (changed) likes[performanceId] = Instant.now().toString()
        eraOf(performanceId)?.let { data(binding).embedded.add(it) }
        LikeMutationDto(performanceId, true, changed, likes[performanceId])
    }
    override suspend fun deleteLike(performanceId: String, binding: SessionBinding) = synchronized(this) {
        val user = data(binding)
        val deleted = user.likes.remove(performanceId) != null
        val era = eraOf(performanceId)
        if (deleted && era != null && era !in user.completed && user.likes.keys.none { eraOf(it) == era }) {
            // Backend: the row and the era's keywords go in the delete's own transaction.
            user.embedded.remove(era)
            if (binding.userId == UI_TEST_USER) UiTestProfile.eraKeyword = UiTestProfile.eraKeyword?.let { rows ->
                rows.mapIndexed { i, row -> if (i == era.ordinal) listOf(null, null, null) else row }
            }
        }
        LikeMutationDto(performanceId, false, deleted, null)
    }
    override suspend fun myLikes(binding: SessionBinding): LikeListDto = synchronized(this) {
        val items = data(binding).likes.entries.reversed().mapNotNull { (id, at) -> UiTestCatalog.liked(id, at) }
        LikeListDto(items, items.size)
    }
    override suspend fun coldStartStatus(binding: SessionBinding): ColdStartStatusDto {
        UiTestApiCalls.coldStartGets.incrementAndGet()
        // Read the answer when the request arrives; a delay only makes it arrive late.
        val answer = coldStartAnswer(binding)
        val fail = UiTestProfile.failColdStartGets
        kotlinx.coroutines.delay(UiTestProfile.coldStartGetDelayMs)
        if (fail) serverError()
        return answer
    }
    private fun coldStartAnswer(binding: SessionBinding) = synchronized(this) {
        val user = data(binding)
        val (likes, completed, selected) = Triple(user.likes, user.completed, user.selected)
        ColdStartStatusDto(
        questions.map { (era, q) ->
            val blocked = likes.keys.any { eraOf(it) == era } || era in user.embedded
            ColdStartEraDto(era, era in completed, era !in completed && !blocked, era in user.embedded,
                if (era in completed) "already_completed" else if (blocked) "personalization_exists" else null,
                ColdStartQuestionDto(q.first, listOf(ColdStartOptionDto("A", q.second), ColdStartOptionDto("B", q.third))),
                selected[era]?.takeIf { era in completed })
        }
    ) }
    override suspend fun submitColdStartSelection(
        eraGroup: String, body: ColdStartSelectionDto, binding: SessionBinding
    ): ColdStartSelectionResultDto = synchronized(this) {
        val era = EraGroupDto.entries.first { it.wire == eraGroup }
        val user = data(binding)
        val added = user.completed.add(era)
        if (added) {
            user.selected[era] = body.performanceID
            user.embedded.add(era)
        }
        ColdStartSelectionResultDto(era, true, added)
    }
}

/** Requests the fake Backend received, for tests that count them. */
internal object UiTestApiCalls {
    /** `GET /compositions` pages without `q` (the whole-list load of the typing suggestions). */
    val catalogListPages = java.util.concurrent.atomic.AtomicInteger()
    /** `GET /users/me` calls (the initialize call is not counted). */
    val profileGets = java.util.concurrent.atomic.AtomicInteger()
    /** `GET /users/me/cold-start` calls. */
    val coldStartGets = java.util.concurrent.atomic.AtomicInteger()
    /** `GET /performances/{id}` calls, by ID. */
    val performanceGets: MutableMap<String, Int> = java.util.concurrent.ConcurrentHashMap()
}

/** What the fake Backend answers for the profile and Cold Start; tests set it and reset it after. */
internal object UiTestProfile {
    @Volatile var eraKeyword: List<List<String?>>? = null
    /** Eras already completed when a session's fake Backend is created. */
    @Volatile var completedEras: Set<EraGroupDto> = emptySet()
    /** The completed eras' selectedPerformanceID. */
    @Volatile var selected: Map<EraGroupDto, String> = emptyMap()
    /** Likes already stored when a session's fake Backend is created, oldest first. */
    @Volatile var likedAtStart: List<String> = emptyList()
    /** Per-performance features and keywords the fake Backend sends (likes and detail). */
    @Volatile var analyses: Map<String, Pair<PerformanceFeaturesDto, PerformanceKeywordsDto>> = emptyMap()
    /** eraKeyword of any user other than the default one. */
    @Volatile var otherUserEraKeyword: List<List<String?>>? = null
    /** Eras any other user has completed (without a known selection). */
    @Volatile var otherUserCompletedEras: Set<EraGroupDto> = emptySet()
    /** `GET /users/me` waits this long before answering, or fails. */
    @Volatile var profileGetDelayMs: Long = 0
    @Volatile var failProfileGets: Boolean = false
    /** `GET /performances/{id}` fails for these IDs. */
    @Volatile var failPerformanceIds: Set<String> = emptySet()
    /** `GET /users/me/cold-start` waits this long before answering, or fails. */
    @Volatile var coldStartGetDelayMs: Long = 0
    @Volatile var failColdStartGets: Boolean = false
    fun reset() {
        coldStartGetDelayMs = 0
        failColdStartGets = false
        UiTestApiCalls.coldStartGets.set(0)
        otherUserEraKeyword = null
        otherUserCompletedEras = emptySet()
        profileGetDelayMs = 0
        failProfileGets = false
        failPerformanceIds = emptySet()
        eraKeyword = null
        completedEras = emptySet()
        selected = emptyMap()
        likedAtStart = emptyList()
        analyses = emptyMap()
        UiTestApiCalls.profileGets.set(0)
        UiTestApiCalls.performanceGets.clear()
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

    /**
     * The Backend knows every work's era; the bundled CSV only marks the current A/B works. The works of
     * the previous A/B questions keep their era here so earlier selections and likes stay in their era.
     */
    private val previousAbWorkEras = mapOf("composition_397" to EraGroupDto.BAROQUE,
        "composition_1155" to EraGroupDto.CLASSICAL_TRANSITION, "composition_76" to EraGroupDto.ROMANTIC_IMPRESSIONIST)

    private fun Work.toDto() = CompositionDto(id, title, "composer_test", composer,
        when (tasteEraGroup) {
            TasteEraGroup.BAROQUE -> EraGroupDto.BAROQUE
            TasteEraGroup.CLASSICAL -> EraGroupDto.CLASSICAL_TRANSITION
            TasteEraGroup.ROMANTIC_IMPRESSIONIST -> EraGroupDto.ROMANTIC_IMPRESSIONIST
            else -> previousAbWorkEras[id]
        },
        catalog.performancesFor(id).size)

    private fun summary(item: PerformanceItem): PerformanceSummaryDto {
        val video = catalog.metadataFor(item.id)
        return PerformanceSummaryDto(item.id, "artist_test", item.performer, item.albumTitle, null,
            video?.videoId, video?.startSeconds, video?.endSeconds, item.trackDurationSeconds,
            features = UiTestProfile.analyses[item.id]?.first, keywords = UiTestProfile.analyses[item.id]?.second)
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
            "artist_test", item.performer, era, createdAt,
            UiTestProfile.analyses[performanceId]?.first, UiTestProfile.analyses[performanceId]?.second)
    }

    fun composition(id: String): CompositionDto =
        catalog.catalogWorks.firstOrNull { it.id == id }?.toDto() ?: notFound()

    fun performances(id: String): PerformanceListDto {
        if (catalog.catalogWorks.none { it.id == id }) notFound()
        val items = catalog.performancesFor(id).map(::summary)
        return PerformanceListDto(id, items, items.size)
    }

    /** UI fixture only: ranks follow the bundled catalog order (not a model of anyone's taste). */
    fun recommendations(id: String): RecommendationResponseDto {
        val items = performances(id).items.mapIndexed { index, s ->
            RecommendedPerformanceDto(s.performanceID, s.artistID, s.artistName, s.albumName, s.eraGroup,
                s.youtubeVideoID, s.clipStartSeconds, s.clipEndSeconds, s.fullDurationSeconds,
                index + 1, 0.9 - index * 0.01, features = s.features, keywords = s.keywords)
        }
        return RecommendationResponseDto(id, items.firstOrNull()?.eraGroup,
            if (items.isEmpty()) "unavailable" else "personalized",
            if (items.isEmpty()) "no_rankable_candidates" else null,
            "unknown", items.size, items.size, items)
    }

    fun performance(id: String): PerformanceDetailDto {
        UiTestApiCalls.performanceGets.merge(id, 1, Int::plus)
        if (id in UiTestProfile.failPerformanceIds) serverError()
        val item = catalog.performanceByAndroidId(id) ?: notFound()
        val s = summary(item)
        return PerformanceDetailDto(s.performanceID, item.ateppPerfId, item.workId, item.work,
            "composer_test", item.composer, s.artistID, s.artistName, s.albumName, null, s.youtubeVideoID,
            s.clipStartSeconds, s.clipEndSeconds, s.fullDurationSeconds, null, null,
            UiTestProfile.analyses[id]?.first, UiTestProfile.analyses[id]?.second)
    }
}
