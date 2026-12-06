package com.classicfy.app.ui.taste

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikeMutationDto
import com.classicfy.app.data.repository.TasteRepository
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.ui.screen.coldstart.isPreviousAbOption
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.search.mockWorks
import kotlin.random.Random

/** Taste groups are distinct from a work's historical MusicEra. Legacy values remain readable
 * by the saved-state Saver; only [activeEntries] may be selected for new records. */
internal enum class TasteEraGroup {
    BAROQUE, CLASSICAL, ROMANTIC_IMPRESSIONIST,
    BAROQUE_CLASSICAL, ROMANTIC, IMPRESSIONIST;

    companion object {
        val activeEntries = listOf(BAROQUE, CLASSICAL, ROMANTIC_IMPRESSIONIST)
    }
}

internal enum class InitialEraChoice {
    BAROQUE, CLASSICAL, ROMANTIC_IMPRESSIONIST, UNSURE,
    BAROQUE_CLASSICAL, ROMANTIC, IMPRESSIONIST;

    companion object {
        val visibleChoices = listOf(BAROQUE, CLASSICAL, ROMANTIC_IMPRESSIONIST, UNSURE)
    }
}

internal data class AbPreferenceRecord(
    val eraGroup: TasteEraGroup,
    val performanceId: String
)

internal data class ColdStartRecord(
    val selectedOption: InitialEraChoice,
    val preference: AbPreferenceRecord
)

/** One era as the Backend's Cold Start status reports it (advisory; the submit re-validates). */
internal data class EraColdStartState(
    val isCompleted: Boolean,
    val canStart: Boolean,
    val hasEmbedding: Boolean
)

/** Display data of a liked performance as the Backend's like list gives it (no playback data). */
internal data class FavoriteDetail(
    val workId: String,
    val composer: String,
    val work: String,
    val performer: String,
    val eraGroup: TasteEraGroup?,
    /** The performance's own features/keywords from the like list; null when the Backend has none. */
    val analysis: PerformanceAnalysis? = null
)

internal fun EraGroupDto.toTasteEraGroup(): TasteEraGroup = when (this) {
    EraGroupDto.BAROQUE -> TasteEraGroup.BAROQUE
    EraGroupDto.CLASSICAL_TRANSITION -> TasteEraGroup.CLASSICAL
    EraGroupDto.ROMANTIC_IMPRESSIONIST -> TasteEraGroup.ROMANTIC_IMPRESSIONIST
}

internal fun TasteEraGroup.toEraGroupDto(): EraGroupDto? = when (this) {
    TasteEraGroup.BAROQUE -> EraGroupDto.BAROQUE
    TasteEraGroup.CLASSICAL -> EraGroupDto.CLASSICAL_TRANSITION
    TasteEraGroup.ROMANTIC_IMPRESSIONIST -> EraGroupDto.ROMANTIC_IMPRESSIONIST
    else -> null
}

/** Resolves a stable performance ID through its work; unknown IDs and unclassified works stay null. */
internal fun tasteEraGroupForPerformance(performanceId: String): TasteEraGroup? {
    val workId = mockPerformanceById(performanceId)?.workId ?: return null
    return mockWorks.find { it.id == workId }?.tasteEraGroup
}

/**
 * One in-session source for favorites and completed A/B preferences.
 * A/B playback and tentative selection remain local to the future comparison screen.
 *
 * With a Backend connection the server is the source of truth: [applyServerSnapshot] replaces the
 * favorites and the per-era Cold Start state, and like changes go through [beginLikeChange] /
 * [finishLikeChange]. That server data is deliberately not part of [Saver]: a recreated state starts
 * with [serverLoaded] false and is loaded again, so a request that was cut off never leaves a guess.
 * The chosen A/B performance is kept for this session only (the Backend does not store it).
 */
internal class TasteSessionState(
    favoriteIds: Set<String> = emptySet(),
    addedAtById: Map<String, Long> = emptyMap(),
    abRecords: Map<TasteEraGroup, AbPreferenceRecord> = emptyMap(),
    coldStart: ColdStartRecord? = null,
    pendingUnsureEra: TasteEraGroup? = null,
    completedInitialEra: TasteEraGroup? = null
) {
    var performanceResolver: (String) -> PerformanceItem? = ::mockPerformanceById
    var eraResolver: (String) -> TasteEraGroup? = ::tasteEraGroupForPerformance

    var favoritePerformanceIds by mutableStateOf(favoriteIds)
        private set
    var favoriteAddedAtById by mutableStateOf(addedAtById)
        private set
    var completedAbByEra by mutableStateOf(abRecords)
        private set
    var coldStartRecord by mutableStateOf(coldStart)
        private set
    var pendingUnsureEra by mutableStateOf(pendingUnsureEra)
        private set
    /** Era of the initial Cold Start that the server confirmed (also when it had been completed before). */
    var completedInitialEra by mutableStateOf(completedInitialEra)
        private set

    var serverLoaded by mutableStateOf(false)
        private set
    var coldStartByEra by mutableStateOf<Map<TasteEraGroup, EraColdStartState>>(emptyMap())
        private set
    var favoriteDetails by mutableStateOf<Map<String, FavoriteDetail>>(emptyMap())
        private set
    /** Performances whose like request is in flight; further taps on them are ignored. */
    var pendingLikeIds by mutableStateOf<Set<String>>(emptySet())
        private set
    private val beforeChange = mutableMapOf<String, Pair<Boolean, Long?>>()
    /** The last state a user asked for while a request for the same performance was in flight. */
    private val queuedLike = mutableMapOf<String, Boolean>()

    val isColdStartCompleted: Boolean get() = coldStartRecord != null
    val initialEraChoice: InitialEraChoice? get() = coldStartRecord?.selectedOption

    /**
     * Draw once for the current Cold Start; the Saver keeps the draw across recreation. Only
     * [choices] (the eras the server lets start) can be drawn; an earlier draw outside them is redrawn.
     */
    fun assignUnsureEra(
        choices: List<TasteEraGroup> = TasteEraGroup.activeEntries,
        nextIndex: (Int) -> Int = { Random.Default.nextInt(it) }
    ): TasteEraGroup {
        pendingUnsureEra?.takeIf { it in choices }?.let { return it }
        require(choices.isNotEmpty()) { "No era can start a Cold Start" }
        val index = nextIndex(choices.size)
        require(index in choices.indices) { "Invalid Cold Start era draw: $index" }
        return choices[index].also { pendingUnsureEra = it }
    }

    fun addFavorite(performanceId: String, nowMs: Long = System.currentTimeMillis()) {
        if (performanceId in favoritePerformanceIds) return
        require(performanceId.isNotBlank()) { "Blank performance ID" }
        val addedAt = maxOf(nowMs, (favoriteAddedAtById.values.maxOrNull() ?: 0L) + 1L)
        favoriteAddedAtById = favoriteAddedAtById + (performanceId to addedAt)
        favoritePerformanceIds = favoritePerformanceIds + performanceId
    }

    fun removeFavorite(performanceId: String) {
        favoritePerformanceIds = favoritePerformanceIds - performanceId
    }

    fun restoreFavorite(performanceId: String) {
        if (performanceId in favoritePerformanceIds) return
        if (performanceId !in favoriteAddedAtById) {
            addFavorite(performanceId)
        } else {
            favoritePerformanceIds = favoritePerformanceIds + performanceId
        }
    }

    fun toggleFavorite(performanceId: String) {
        if (performanceId in favoritePerformanceIds) removeFavorite(performanceId)
        else addFavorite(performanceId)
    }

    /** The Backend's era of a liked performance first; the local resolver for anything else. */
    fun favoriteEra(performanceId: String): TasteEraGroup? =
        favoriteDetails[performanceId]?.eraGroup ?: eraResolver(performanceId)

    fun favoritesFor(eraGroup: TasteEraGroup): Set<String> =
        favoritePerformanceIds.filterTo(mutableSetOf()) {
            favoriteEra(it) == eraGroup
        }

    /** The selected side of each A/B comparison and favorites are one deduplicated input set.
     * Historical group labels never classify a performance: its work metadata does. */
    fun analysisPerformanceIdsFor(eraGroup: TasteEraGroup): Set<String> =
        (completedAbByEra.values.filter { abRecordEra(it) == eraGroup }
            .mapTo(linkedSetOf()) { it.performanceId }) + favoritesFor(eraGroup)

    /**
     * A selection's era comes from its work metadata; a selection whose work is not loaded yet (for
     * example one restored from the server) keeps the active era the server recorded it under.
     */
    private fun abRecordEra(record: AbPreferenceRecord): TasteEraGroup? =
        eraResolver(record.performanceId)
            ?: record.eraGroup.takeIf { it in TasteEraGroup.activeEntries }

    /** Any real taste input: a selection or like here, or a completed era / taste vector on the server. */
    fun hasTaste(eraGroup: TasteEraGroup): Boolean =
        analysisPerformanceIdsFor(eraGroup).isNotEmpty() ||
            coldStartByEra[eraGroup]?.let { it.isCompleted || it.hasEmbedding } == true

    fun isAbCompleted(eraGroup: TasteEraGroup): Boolean =
        coldStartByEra[eraGroup]?.isCompleted == true || eraGroup in completedAbByEra

    /** The server allows A/B for the era and no like made since the last status read blocks it. */
    fun canStartAb(eraGroup: TasteEraGroup): Boolean =
        coldStartByEra[eraGroup]?.canStart == true && !isAbCompleted(eraGroup) &&
            favoritesFor(eraGroup).isEmpty()

    fun startableEras(): List<TasteEraGroup> = TasteEraGroup.activeEntries.filter(::canStartAb)

    /** First screen rule: no era completed yet and at least one era can start. */
    val shouldStartInitialColdStart: Boolean
        get() = serverLoaded && TasteEraGroup.activeEntries.none(::isAbCompleted) && startableEras().isNotEmpty()

    /** Replaces likes and Cold Start state with the server's; pending like requests are forgotten. */
    fun applyServerSnapshot(likes: LikeListDto, coldStart: ColdStartStatusDto) {
        val added = likes.items.associate { item ->
            item.performanceID to (TasteRepository.parseTimestampMillis(item.createdAt) ?: 0L)
        }
        favoriteDetails = likes.items.associate { item ->
            item.performanceID to FavoriteDetail(
                workId = item.compositionID,
                composer = item.composerName.orEmpty(),
                work = item.compositionTitle.orEmpty(),
                performer = item.artistName?.takeIf(String::isNotBlank) ?: "연주자 정보 없음",
                eraGroup = item.eraGroup.toTasteEraGroup(),
                analysis = PerformanceAnalysis.from(item.features, item.keywords)
            )
        }
        favoriteAddedAtById = added
        favoritePerformanceIds = added.keys
        beforeChange.clear()
        queuedLike.clear()
        pendingLikeIds = emptySet()
        applyColdStartStatus(coldStart)
        serverLoaded = true
    }

    /**
     * Takes the server's Cold Start state. A/B records follow it per era: an era the server reports
     * as not completed loses its local record; a completed era with `selectedPerformanceID` takes
     * the server's selection (it replaces a different local one); a completed era without it keeps
     * the local record, because null alone does not mean "no selection" (the Backend leaves it null
     * when it cannot recover the selection). An ID that is neither one of the era's two current
     * options nor one of its previous (restore-only) options is ignored as if it were null.
     */
    fun applyColdStartStatus(status: ColdStartStatusDto) {
        coldStartByEra = status.eras.associate { era ->
            era.eraGroup.toTasteEraGroup() to EraColdStartState(era.isCompleted, era.canStart, era.hasEmbedding)
        }
        var records = completedAbByEra
        status.eras.forEach { era ->
            val group = era.eraGroup.toTasteEraGroup()
            val selected = era.selectedPerformanceID
                ?.takeIf { id ->
                    era.isCompleted && (era.question.options.any { it.performanceID == id } ||
                        isPreviousAbOption(group, id))
                }
            records = when {
                !era.isCompleted -> records - group
                selected != null -> records + (group to AbPreferenceRecord(group, selected))
                else -> records
            }
        }
        if (records != completedAbByEra) completedAbByEra = records
    }

    /**
     * The era whose Cold Start state the Backend may have changed with this confirmed unlike: it drops
     * an incomplete era's taste vector in the same transaction as the era's last like, so the era may
     * start A/B again. Null while likes of the era remain or are in flight, for a completed era (its
     * A/B selection stays) and for an era that can start already.
     */
    fun eraToRecheckAfterUnlike(performanceId: String): TasteEraGroup? {
        val era = favoriteEra(performanceId) ?: return null
        return era.takeIf {
            serverLoaded && performanceId !in favoritePerformanceIds && favoritesFor(era).isEmpty() &&
                pendingLikeIds.none { id -> favoriteEra(id) == era } &&
                !isAbCompleted(era) && coldStartByEra[era]?.canStart != true
        }
    }

    /**
     * Applies a status read that started while the Cold Start state was [readFrom]; when the state
     * changed meanwhile (for example a selection was stored), the newer state wins and this one is dropped.
     */
    fun applyColdStartStatusIfCurrent(readFrom: Map<TasteEraGroup, EraColdStartState>, status: ColdStartStatusDto): Boolean {
        if (coldStartByEra !== readFrom) return false
        applyColdStartStatus(status)
        return true
    }

    /** Remembers display data of a performance (for example one liked outside the like list). */
    fun rememberDetail(performanceId: String, detail: FavoriteDetail) {
        if (performanceId !in favoriteDetails) favoriteDetails = favoriteDetails + (performanceId to detail)
    }

    /**
     * Optimistic like change. Returns false (and changes nothing) while a request for the same
     * performance is in flight or when nothing would change.
     */
    fun beginLikeChange(performanceId: String, liked: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (performanceId in pendingLikeIds || (performanceId in favoritePerformanceIds) == liked) return false
        beforeChange[performanceId] =
            (performanceId in favoritePerformanceIds) to favoriteAddedAtById[performanceId]
        pendingLikeIds = pendingLikeIds + performanceId
        if (liked) {
            val addedAt = maxOf(nowMs, (favoriteAddedAtById.values.maxOrNull() ?: 0L) + 1L)
            favoriteAddedAtById = favoriteAddedAtById + (performanceId to addedAt)
            favoritePerformanceIds = favoritePerformanceIds + performanceId
        } else {
            favoritePerformanceIds = favoritePerformanceIds - performanceId
        }
        return true
    }

    /**
     * "Undo" while the request for [performanceId] is still in flight (the change was refused by
     * [beginLikeChange]): the screen shows the wanted state at once and the caller sends it once the
     * running request is answered ([nextQueuedLike]). False when no request is in flight.
     */
    fun queueLikeChange(performanceId: String, liked: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (performanceId !in pendingLikeIds) return false
        queuedLike[performanceId] = liked
        if (liked && performanceId !in favoritePerformanceIds) {
            if (performanceId !in favoriteAddedAtById) {
                val addedAt = maxOf(nowMs, (favoriteAddedAtById.values.maxOrNull() ?: 0L) + 1L)
                favoriteAddedAtById = favoriteAddedAtById + (performanceId to addedAt)
            }
            favoritePerformanceIds = favoritePerformanceIds + performanceId
        } else if (!liked) {
            favoritePerformanceIds = favoritePerformanceIds - performanceId
        }
        return true
    }

    /**
     * Called with the answer of a request for [performanceId]. When another state was queued and
     * differs from the answered one, the answer becomes the state to fall back to if the next
     * request fails, the change stays in flight and that state is returned to be sent next.
     * Otherwise null: the caller ends the change with [finishLikeChange].
     */
    fun nextQueuedLike(performanceId: String, answered: LikeMutationDto): Boolean? {
        val wanted = queuedLike.remove(performanceId) ?: return null
        if (performanceId !in pendingLikeIds || wanted == answered.isLiked) return null
        beforeChange[performanceId] = answered.isLiked to
            (answered.createdAt?.let(TasteRepository::parseTimestampMillis)
                ?: favoriteAddedAtById[performanceId])
        return wanted
    }

    /**
     * Ends [beginLikeChange]. With the server's answer the like takes the returned `isLiked` (and
     * its time); with null (failure) the state from before the change comes back.
     */
    fun finishLikeChange(performanceId: String, result: LikeMutationDto?) {
        if (performanceId !in pendingLikeIds) return
        queuedLike.remove(performanceId)
        pendingLikeIds = pendingLikeIds - performanceId
        val (wasLiked, wasAddedAt) = beforeChange.remove(performanceId) ?: return
        val liked = result?.isLiked ?: wasLiked
        val addedAt = result?.createdAt?.let(TasteRepository::parseTimestampMillis)
            ?: if (result == null) wasAddedAt else favoriteAddedAtById[performanceId]
        favoritePerformanceIds = if (liked) favoritePerformanceIds + performanceId
            else favoritePerformanceIds - performanceId
        favoriteAddedAtById = if (addedAt != null) favoriteAddedAtById + (performanceId to addedAt)
            else favoriteAddedAtById - performanceId
    }

    /**
     * The server confirmed the era as completed. [performanceId] is the selection this request
     * stored, or null when the era had already been completed before (nothing new was stored).
     * [initialChoice] is set for the first Cold Start.
     */
    fun recordServerColdStart(eraGroup: TasteEraGroup, performanceId: String?, initialChoice: InitialEraChoice?) {
        // A completed era always has its initial taste vector on the server.
        coldStartByEra = coldStartByEra +
            (eraGroup to EraColdStartState(isCompleted = true, canStart = false, hasEmbedding = true))
        if (performanceId != null && eraGroup !in completedAbByEra) {
            completedAbByEra = completedAbByEra + (eraGroup to AbPreferenceRecord(eraGroup, performanceId))
        }
        if (initialChoice != null) {
            completedInitialEra = eraGroup
            if (performanceId != null && coldStartRecord == null) {
                coldStartRecord = ColdStartRecord(initialChoice, AbPreferenceRecord(eraGroup, performanceId))
            }
        }
    }

    fun hasCompletedAbForEra(eraGroup: TasteEraGroup): Boolean =
        completedAbByEra.values.any {
            eraResolver(it.performanceId) == eraGroup
        }

    fun recordCompletedAb(eraGroup: TasteEraGroup, performanceId: String) {
        require(eraGroup in TasteEraGroup.activeEntries) { "Legacy group cannot receive a new A/B record" }
        require(!hasCompletedAbForEra(eraGroup)) { "A/B already completed for $eraGroup" }
        require(eraResolver(performanceId) == eraGroup) {
            "Performance does not belong to $eraGroup"
        }
        completedAbByEra = completedAbByEra +
            (eraGroup to AbPreferenceRecord(eraGroup, performanceId))
    }

    fun completeColdStart(
        selectedOption: InitialEraChoice,
        eraGroup: TasteEraGroup,
        performanceId: String
    ) {
        require(coldStartRecord == null) { "Cold Start already completed" }
        require(eraGroup in TasteEraGroup.activeEntries) { "Legacy group cannot receive a new Cold Start record" }
        require(!hasCompletedAbForEra(eraGroup)) { "A/B already completed for $eraGroup" }
        require(if (selectedOption == InitialEraChoice.UNSURE) {
            pendingUnsureEra == eraGroup
        } else selectedOption.name == eraGroup.name) { "Selected option and era group differ" }
        recordCompletedAb(eraGroup, performanceId)
        coldStartRecord = ColdStartRecord(
            selectedOption, AbPreferenceRecord(eraGroup, performanceId)
        )
    }

    fun clearForLogout() {
        favoritePerformanceIds = emptySet()
        favoriteAddedAtById = emptyMap()
        completedAbByEra = emptyMap()
        coldStartRecord = null
        pendingUnsureEra = null
        completedInitialEra = null
        serverLoaded = false
        coldStartByEra = emptyMap()
        favoriteDetails = emptyMap()
        pendingLikeIds = emptySet()
        beforeChange.clear()
        queuedLike.clear()
    }

    companion object {
        val Saver = mapSaver(
            save = { state ->
                mapOf(
                    "favorites" to ArrayList(state.favoritePerformanceIds),
                    "addedIds" to ArrayList(state.favoriteAddedAtById.keys),
                    "addedTimes" to ArrayList(state.favoriteAddedAtById.values),
                    "abEras" to ArrayList(state.completedAbByEra.keys.map { it.name }),
                    "abIds" to ArrayList(state.completedAbByEra.values.map { it.performanceId }),
                    "coldOption" to (state.coldStartRecord?.selectedOption?.name ?: ""),
                    "coldEra" to (state.coldStartRecord?.preference?.eraGroup?.name ?: ""),
                    "coldId" to (state.coldStartRecord?.preference?.performanceId ?: ""),
                    "unsureEra" to (state.pendingUnsureEra?.name ?: ""),
                    "initialEra" to (state.completedInitialEra?.name ?: "")
                )
            },
            restore = { saved ->
                val favorites = (saved["favorites"] as ArrayList<*>).filterIsInstance<String>().toSet()
                val added = (saved["addedIds"] as ArrayList<*>).filterIsInstance<String>()
                    .zip((saved["addedTimes"] as ArrayList<*>).filterIsInstance<Long>()).toMap()
                val abRecords = (saved["abEras"] as ArrayList<*>).filterIsInstance<String>()
                    .zip((saved["abIds"] as ArrayList<*>).filterIsInstance<String>())
                    .associate { (era, id) ->
                        val group = TasteEraGroup.valueOf(era)
                        group to AbPreferenceRecord(group, id)
                    }
                val option = (saved["coldOption"] as String).takeIf { it.isNotEmpty() }
                val coldEra = (saved["coldEra"] as String).takeIf { it.isNotEmpty() }
                val coldId = (saved["coldId"] as String).takeIf { it.isNotEmpty() }
                val pendingUnsureEra = (saved["unsureEra"] as? String)
                    ?.takeIf(String::isNotEmpty)?.let(TasteEraGroup::valueOf)
                val initialEra = (saved["initialEra"] as? String)
                    ?.takeIf(String::isNotEmpty)?.let(TasteEraGroup::valueOf)
                TasteSessionState(
                    favorites, added, abRecords,
                    if (option != null && coldEra != null && coldId != null) {
                        ColdStartRecord(
                            InitialEraChoice.valueOf(option),
                            AbPreferenceRecord(TasteEraGroup.valueOf(coldEra), coldId)
                        )
                    } else null,
                    pendingUnsureEra,
                    initialEra
                )
            }
        )
    }
}
