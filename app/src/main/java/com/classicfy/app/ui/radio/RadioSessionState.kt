package com.classicfy.app.ui.radio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.allMockPerformances
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.search.MusicEra
import com.classicfy.app.ui.screen.search.mockWorks

internal enum class RadioRecommendationMode {
    INTERPRETATION_SIMILARITY,
    SAME_COMPOSER,
    SAME_ERA
}

internal data class RadioRecommendation(
    val performanceId: String,
    val seedReason: String? = null
)

internal fun interface RadioRecommendationProvider {
    fun recommendationsFor(seed: PerformanceItem, mode: RadioRecommendationMode): List<RadioRecommendation>
}

internal object MockRadioRecommendationProvider : RadioRecommendationProvider {
    // Similarity is a deterministic development queue until interpretation embeddings are available.
    override fun recommendationsFor(
        seed: PerformanceItem,
        mode: RadioRecommendationMode
    ): List<RadioRecommendation> = demoRadioRecommendations(
        seed, mode, allMockPerformances(), mockWorks.associate { it.id to it.era }
    )
}

internal fun demoRadioRecommendations(
    seed: PerformanceItem,
    mode: RadioRecommendationMode,
    performances: List<PerformanceItem>,
    eraByWorkId: Map<String, MusicEra?>
): List<RadioRecommendation> {
    val seedEra = eraByWorkId[seed.workId]
    return performances.asSequence()
        .filter { it.id != seed.id && it.workId != seed.workId && it.audioAssetPath != null }
        .filter { candidate ->
            when (mode) {
                RadioRecommendationMode.INTERPRETATION_SIMILARITY -> true
                RadioRecommendationMode.SAME_COMPOSER -> candidate.composer == seed.composer
                RadioRecommendationMode.SAME_ERA -> seedEra != null &&
                    eraByWorkId[candidate.workId] == seedEra
            }
        }
        .distinctBy { it.workId }
        .map { RadioRecommendation(performanceId = it.id) }
        .toList()
}

internal class RadioSessionState(
    private val recommendationProvider: RadioRecommendationProvider
) {
    var seedPerformanceId by mutableStateOf<String?>(null)
        private set
    var recommendationMode by mutableStateOf(RadioRecommendationMode.INTERPRETATION_SIMILARITY)
        private set
    // The visible queue is the Seed followed by the active mode's original recommendation order.
    var queue by mutableStateOf<List<RadioRecommendation>>(emptyList())
        private set
    var isActive by mutableStateOf(false)
        private set
    var queueGeneration by mutableIntStateOf(0)
        private set
    var recommendationCount by mutableIntStateOf(0)
        private set
    private val recommendationsByMode = mutableMapOf<RadioRecommendationMode, List<RadioRecommendation>>()
    private val completedPerformanceIds = mutableSetOf<String>()

    val queuePerformanceIds: List<String>
        get() = queue.map { it.performanceId }

    fun previousForManual(currentPerformanceId: String?): String? {
        if (!isActive || currentPerformanceId == null) return null
        val index = queue.indexOfFirst { it.performanceId == currentPerformanceId }
        return if (index > 0) queue[index - 1].performanceId else null
    }

    fun nextForManual(currentPerformanceId: String?): String? {
        if (!isActive || currentPerformanceId == null) return null
        val index = queue.indexOfFirst { it.performanceId == currentPerformanceId }
        return queue.getOrNull(if (index >= 0) index + 1 else 1)?.performanceId
    }

    fun nextAfter(completedPerformanceId: String): String? {
        if (!isActive || !belongsToSession(completedPerformanceId)) return null
        val index = queuePerformanceIds.indexOf(completedPerformanceId)
        val following = if (index >= 0) queuePerformanceIds.drop(index + 1)
            else queuePerformanceIds.drop(1)
        return following.firstOrNull { it !in completedPerformanceIds }
    }

    fun start(seedId: String) {
        val seed = mockPerformanceById(seedId) ?: return
        recommendationsByMode.clear()
        completedPerformanceIds.clear()
        val candidates = candidatesFor(seed, recommendationMode)
        recommendationsByMode[recommendationMode] = candidates
        seedPerformanceId = seed.id
        queue = listOf(RadioRecommendation(seed.id)) + candidates
        recommendationCount = candidates.size
        isActive = true
        queueGeneration++
    }

    fun applyMode(mode: RadioRecommendationMode): Boolean {
        if (!isActive || mode == recommendationMode) return false
        val seed = seedPerformanceId?.let(::mockPerformanceById) ?: return false
        val candidates = recommendationsByMode.getOrPut(mode) { candidatesFor(seed, mode) }
        recommendationMode = mode
        queue = listOf(RadioRecommendation(seed.id)) + candidates
        recommendationCount = candidates.size
        queueGeneration++
        return true
    }

    fun completeAndNext(performanceId: String): String? {
        if (!isActive || !belongsToSession(performanceId)) return null
        completedPerformanceIds += performanceId
        return nextAfter(performanceId)
    }

    private fun belongsToSession(performanceId: String): Boolean =
        performanceId == seedPerformanceId || recommendationsByMode.values.any { recommendations ->
            recommendations.any { it.performanceId == performanceId }
        }

    private fun candidatesFor(
        seed: PerformanceItem,
        mode: RadioRecommendationMode
    ): List<RadioRecommendation> = recommendationProvider.recommendationsFor(seed, mode)
        .filter { candidate ->
            val performance = mockPerformanceById(candidate.performanceId)
            performance != null && performance.id != seed.id && performance.workId != seed.workId
        }
        .distinctBy { it.performanceId }

    fun clear() {
        seedPerformanceId = null
        recommendationMode = RadioRecommendationMode.INTERPRETATION_SIMILARITY
        queue = emptyList()
        recommendationCount = 0
        recommendationsByMode.clear()
        completedPerformanceIds.clear()
        isActive = false
    }
}
