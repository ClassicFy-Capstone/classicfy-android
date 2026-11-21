package com.classicfy.app.ui.taste

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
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

/** Resolves a stable performance ID through its work; unknown IDs and unclassified works stay null. */
internal fun tasteEraGroupForPerformance(performanceId: String): TasteEraGroup? {
    val workId = mockPerformanceById(performanceId)?.workId ?: return null
    return mockWorks.find { it.id == workId }?.tasteEraGroup
}

/**
 * One in-session source for favorites and completed A/B preferences.
 * A/B playback and tentative selection remain local to the future comparison screen.
 */
internal class TasteSessionState(
    favoriteIds: Set<String> = emptySet(),
    addedAtById: Map<String, Long> = emptyMap(),
    abRecords: Map<TasteEraGroup, AbPreferenceRecord> = emptyMap(),
    coldStart: ColdStartRecord? = null,
    pendingUnsureEra: TasteEraGroup? = null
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

    val isColdStartCompleted: Boolean get() = coldStartRecord != null
    val initialEraChoice: InitialEraChoice? get() = coldStartRecord?.selectedOption

    /** Draw once for the current Cold Start; the Saver keeps the draw across recreation. */
    fun assignUnsureEra(nextIndex: (Int) -> Int = { Random.Default.nextInt(it) }): TasteEraGroup {
        pendingUnsureEra?.let { return it }
        val choices = TasteEraGroup.activeEntries
        val index = nextIndex(choices.size)
        require(index in choices.indices) { "Invalid Cold Start era draw: $index" }
        return choices[index].also { pendingUnsureEra = it }
    }

    fun addFavorite(performanceId: String, nowMs: Long = System.currentTimeMillis()) {
        if (performanceId in favoritePerformanceIds) return
        requireNotNull(performanceResolver(performanceId)) { "Unknown performance: $performanceId" }
        val addedAt = maxOf(nowMs, (favoriteAddedAtById.values.maxOrNull() ?: 0L) + 1L)
        favoriteAddedAtById = favoriteAddedAtById + (performanceId to addedAt)
        favoritePerformanceIds = favoritePerformanceIds + performanceId
    }

    fun removeFavorite(performanceId: String) {
        favoritePerformanceIds = favoritePerformanceIds - performanceId
    }

    fun restoreFavorite(performanceId: String) {
        if (performanceId in favoritePerformanceIds) return
        requireNotNull(performanceResolver(performanceId)) { "Unknown performance: $performanceId" }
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

    fun favoritesFor(eraGroup: TasteEraGroup): Set<String> =
        favoritePerformanceIds.filterTo(mutableSetOf()) {
            eraResolver(it) == eraGroup
        }

    /** The selected side of each A/B comparison and favorites are one deduplicated input set.
     * Historical group labels never classify a performance: its work metadata does. */
    fun analysisPerformanceIdsFor(eraGroup: TasteEraGroup): Set<String> =
        (completedAbByEra.values.map { it.performanceId } + favoritePerformanceIds)
            .filterTo(linkedSetOf()) { eraResolver(it) == eraGroup }

    fun hasTaste(eraGroup: TasteEraGroup): Boolean =
        analysisPerformanceIdsFor(eraGroup).isNotEmpty()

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
                    "unsureEra" to (state.pendingUnsureEra?.name ?: "")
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
                TasteSessionState(
                    favorites, added, abRecords,
                    if (option != null && coldEra != null && coldId != null) {
                        ColdStartRecord(
                            InitialEraChoice.valueOf(option),
                            AbPreferenceRecord(TasteEraGroup.valueOf(coldEra), coldId)
                        )
                    } else null,
                    pendingUnsureEra
                )
            }
        )
    }
}
