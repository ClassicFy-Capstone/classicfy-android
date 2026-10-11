package com.classicfy.app.ui.radio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.allMockPerformances
import com.classicfy.app.ui.screen.performance.mockPerformanceById

internal data class RadioRecommendation(
    val performanceId: String,
    val seedReason: String? = null
)

internal fun interface RadioRecommendationProvider {
    fun recommendationsFor(seed: PerformanceItem): List<RadioRecommendation>
}

internal object MockRadioRecommendationProvider : RadioRecommendationProvider {
    override fun recommendationsFor(seed: PerformanceItem): List<RadioRecommendation> =
        allMockPerformances()
            .asSequence()
            .filter { it.workId != seed.workId && it.audioAssetPath != null }
            .distinctBy { it.workId }
            .map { RadioRecommendation(performanceId = it.id) }
            .toList()
}

internal class RadioSessionState(
    private val recommendationProvider: RadioRecommendationProvider
) {
    var seedPerformanceId by mutableStateOf<String?>(null)
        private set
    var currentPerformanceId by mutableStateOf<String?>(null)
        private set
    var recommendations by mutableStateOf<List<RadioRecommendation>>(emptyList())
        private set
    var isActive by mutableStateOf(false)
        private set
    var queueGeneration by mutableIntStateOf(0)
        private set

    val queuePerformanceIds: List<String>
        get() = recommendations.map { it.performanceId }

    fun nextAfter(completedPerformanceId: String): String? {
        if (!isActive || currentPerformanceId != completedPerformanceId) return null
        val orderedIds = listOfNotNull(seedPerformanceId) + queuePerformanceIds
        val index = orderedIds.indexOf(completedPerformanceId)
        return if (index >= 0) orderedIds.getOrNull(index + 1) else null
    }

    fun start(seedId: String) {
        val seed = mockPerformanceById(seedId) ?: return
        val candidates = recommendationProvider.recommendationsFor(seed)
            .filter { candidate ->
                mockPerformanceById(candidate.performanceId)?.workId?.let { it != seed.workId } == true
            }
            .distinctBy { it.performanceId }
        seedPerformanceId = seed.id
        currentPerformanceId = seed.id
        recommendations = candidates
        isActive = true
        queueGeneration++
    }

    fun select(performanceId: String) {
        if (isActive && (performanceId == seedPerformanceId || performanceId in queuePerformanceIds)) {
            currentPerformanceId = performanceId
        }
    }

    fun syncPlaybackId(performanceId: String?) {
        if (isActive) {
            currentPerformanceId = performanceId?.takeIf {
                it == seedPerformanceId || it in queuePerformanceIds
            }
        }
    }

    fun clear() {
        seedPerformanceId = null
        currentPerformanceId = null
        recommendations = emptyList()
        isActive = false
    }
}
