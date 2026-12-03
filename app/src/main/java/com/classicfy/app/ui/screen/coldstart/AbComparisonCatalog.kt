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

private val configuredPairs = mapOf(
    TasteEraGroup.BAROQUE to (
        SelectedPerformance("performance_2075", "02075", "Th8hYK-E7io", 295.2031, 330.6333) to
            SelectedPerformance("performance_2077", "02077", "O2JpZCaipIU", 286.8372, 318.0352)
    ),
    TasteEraGroup.CLASSICAL to (
        SelectedPerformance("performance_5753", "05753", "s36kwRwMIrE", 452.6815, 488.3696) to
            SelectedPerformance("performance_5755", "05755", "ahkIj0Z38Mk", 428.3159, 463.2450)
    ),
    TasteEraGroup.ROMANTIC_IMPRESSIONIST to (
        SelectedPerformance("performance_206", "00206", "tnnJUe4r6uo", 6.9174, 22.4518) to
            SelectedPerformance("performance_220", "00220", "g5MQyldBHvw", 7.8529, 25.8249)
    )
)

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
