package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.ui.component.YouTubeHighlightMetadata
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup

internal data class AbComparison(
    val eraGroup: TasteEraGroup,
    val workId: String,
    val composer: String,
    val workTitle: String,
    val performanceAId: String,
    val performanceBId: String,
    val videoA: YouTubeHighlightMetadata,
    val videoB: YouTubeHighlightMetadata
) {
    val videoAId: String get() = videoA.videoId
    val videoBId: String get() = videoB.videoId
}

internal enum class AbSide { A, B }

/** Listening is counted only after the IFrame player reports PLAYING. */
internal data class AbComparisonAttempt(
    val playedA: Boolean = false,
    val playedB: Boolean = false,
    val selected: AbSide? = null
) {
    val canComplete: Boolean get() = playedA && playedB && selected != null
    fun playbackStarted(side: AbSide): AbComparisonAttempt = when (side) {
        AbSide.A -> copy(playedA = true)
        AbSide.B -> copy(playedB = true)
    }
    fun select(side: AbSide): AbComparisonAttempt = copy(selected = side)
    fun selectedPerformanceId(comparison: AbComparison): String? =
        if (!canComplete) null else when (selected) {
            AbSide.A -> comparison.performanceAId
            AbSide.B -> comparison.performanceBId
            null -> null
        }
}

/** UNSURE is resolved once by TasteSessionState, not by this explicit-choice mapping. */
internal fun comparisonEraFor(choice: InitialEraChoice): TasteEraGroup? = when (choice) {
    InitialEraChoice.BAROQUE -> TasteEraGroup.BAROQUE
    InitialEraChoice.CLASSICAL -> TasteEraGroup.CLASSICAL
    InitialEraChoice.ROMANTIC_IMPRESSIONIST -> TasteEraGroup.ROMANTIC_IMPRESSIONIST
    else -> null
}

private data class SelectedPerformance(
    val performanceId: String,
    val sourcePerfId: String,
    val videoId: String,
    val startSeconds: Double,
    val endSeconds: Double
)

/** The current A/B questions (same IDs as the Backend's COLD_START_QUESTIONS), A then B. */
private val configuredPairs = mapOf(
    TasteEraGroup.BAROQUE to (
        SelectedPerformance("performance_2686", "02686", "p1CGz7iSK5g", 52.9479, 82.1667) to
            SelectedPerformance("performance_2689", "02689", "2MhEtQLDM90", 31.582, 49.3776)
    ),
    TasteEraGroup.CLASSICAL to (
        SelectedPerformance("performance_6523", "06523", "6gg0w7YtrPI", 385.9249, 416.48) to
            SelectedPerformance("performance_6539", "06539", "vlEOE07m9HY", 347.4074, 371.3239)
    ),
    TasteEraGroup.ROMANTIC_IMPRESSIONIST to (
        SelectedPerformance("performance_1391", "01391", "yCX2S-DbS24", 33.6046, 46.0226) to
            SelectedPerformance("performance_1392", "01392", "u8tMlDJ9Klo", 37.1198, 51.32)
    )
)

/**
 * Options of the A/B questions served before the current ones (Backend PREVIOUS_QUESTIONS). They are
 * never shown or submitted again; an existing record may still report one as its selection.
 */
private val previousOptionIds = mapOf(
    TasteEraGroup.BAROQUE to setOf("performance_2075", "performance_2077"),
    TasteEraGroup.CLASSICAL to setOf("performance_5753", "performance_5755"),
    TasteEraGroup.ROMANTIC_IMPRESSIONIST to setOf("performance_206", "performance_220")
)

/** True for a previous (restore-only) A/B option of [eraGroup]. */
internal fun isPreviousAbOption(eraGroup: TasteEraGroup, performanceId: String): Boolean =
    performanceId in previousOptionIds[eraGroup].orEmpty()

private fun verifiedMetadata(
    selected: SelectedPerformance,
    catalog: AteppServiceCatalog
): YouTubeHighlightMetadata? {
    val video = catalog.metadataFor(selected.performanceId) ?: return null
    if (video.performanceId != selected.performanceId ||
        video.ateppPerfId != selected.sourcePerfId ||
        video.videoId != selected.videoId ||
        video.startSeconds != selected.startSeconds ||
        video.endSeconds != selected.endSeconds ||
        video.matchStatus != "matched_auto"
    ) return null
    return video
}

internal fun comparisonFor(eraGroup: TasteEraGroup?, catalog: AteppServiceCatalog?): AbComparison? {
    val group = eraGroup ?: return null
    val service = catalog ?: return null
    val (aConfig, bConfig) = configuredPairs[group] ?: return null
    if (aConfig.performanceId == bConfig.performanceId || aConfig.videoId == bConfig.videoId) return null
    val a = service.performanceByAndroidId(aConfig.performanceId) ?: return null
    val b = service.performanceByAndroidId(bConfig.performanceId) ?: return null
    if (a.workId != b.workId ||
        service.works.find { it.id == a.workId }?.tasteEraGroup != group
    ) return null
    val videoA = verifiedMetadata(aConfig, service) ?: return null
    val videoB = verifiedMetadata(bConfig, service) ?: return null
    return AbComparison(group, a.workId, a.composer, a.work, a.id, b.id, videoA, videoB)
}
