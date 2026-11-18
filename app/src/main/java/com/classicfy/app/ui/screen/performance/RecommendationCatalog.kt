package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.taste.TasteEraGroup

internal enum class RecommendationCategory { MY_STYLE, DIFFERENT_STYLE }
internal enum class RecommendationSort { NEAR, FAR }

/** Fixed demonstration scores. These are not AI output or a measure of the user's actual taste. */
internal object MockSimilarityScores {
    private val byWork = mapOf(
        "bach_goldberg" to listOf(.92f, .83f, .24f, .12f),
        "bach_cello_suites" to listOf(.88f, .79f, .31f, .18f),
        "beethoven_moonlight" to listOf(.91f, .75f, .28f, .14f),
        "beethoven_symphony_5" to listOf(.86f, .77f, .33f, .20f),
        "chopin_nocturne" to listOf(.94f, .81f, .26f, .16f),
        "mozart_requiem" to listOf(.87f, .73f, .29f, .11f),
        "vivaldi_four_seasons" to listOf(.89f, .76f, .35f, .17f),
        "rachmaninoff_piano_concerto_2" to listOf(.93f, .82f, .30f, .13f),
        "tchaikovsky_swan_lake" to listOf(.90f, .78f, .27f, .15f),
        "chopin_etude_op10_no2" to listOf(.80f, .20f),
        "liszt_feux_follets_s139_no5" to listOf(.80f, .20f),
        "beethoven_sonata_op109_movement1" to listOf(.50f)
    )

    fun score(performance: PerformanceItem): Float? {
        val index = when {
            performance.id.startsWith("asap_") -> when (performance.id) {
                "asap_Hebert03M", "asap_Huang16M", "asap_MaslovV02M" -> 0
                "asap_JeonH02M", "asap_LiuY06M" -> 1
                else -> -1
            }
            else -> performance.id.substringAfterLast('_').toIntOrNull() ?: -1
        }
        return byWork[performance.workId]?.getOrNull(index)
    }
}

internal data class PerformanceRecommendation(
    val performance: PerformanceItem,
    val similarityScore: Float?,
    val category: RecommendationCategory?,
    val videoId: String?,
    val highlightStartSeconds: Double?,
    val highlightEndSeconds: Double?,
    val playbackState: AteppPlaybackState? = null
)

internal data class RecommendationTabs(
    val all: List<PerformanceRecommendation>,
    val myStyle: List<PerformanceRecommendation>,
    val differentStyle: List<PerformanceRecommendation>
)

internal fun recommendationsFor(
    work: Work,
    serviceCatalog: AteppServiceCatalog? = null
): RecommendationTabs {
    if (AteppIds.compositionId(work.id) != null) {
        val all = serviceCatalog?.performancesFor(work.id).orEmpty().map { item ->
            val playback = serviceCatalog?.playbackFor(item.id)
            val video = playback?.metadata
            PerformanceRecommendation(item, null, null, video?.videoId,
                video?.startSeconds, video?.endSeconds, playback?.state)
        }
        return RecommendationTabs(all, emptyList(), emptyList())
    }
    val unique = mockPerformancesFor(work).distinctBy { it.id }
    val sorted = unique.mapIndexed { index, item ->
        val video = videoForRecommendation(item)
        Triple(index, item, video)
    }.map { (index, item, video) ->
        index to PerformanceRecommendation(
            item, requireNotNull(MockSimilarityScores.score(item)) {
                "A fixed demonstration similarity score is required for ${item.id}"
            }, null,
            video?.videoId, video?.startSeconds, video?.endSeconds
        )
    }.sortedWith(compareByDescending<Pair<Int, PerformanceRecommendation>> { it.second.similarityScore }.thenBy { it.first })
        .map { it.second }
    val myIds = sorted.take(2).map { it.performance.id }.toSet()
    val differentIds = sorted.asReversed().filter { it.performance.id !in myIds }
        .take(2).map { it.performance.id }.toSet()
    val all = sorted.map { recommendation ->
        recommendation.copy(category = when (recommendation.performance.id) {
            in myIds -> RecommendationCategory.MY_STYLE
            in differentIds -> RecommendationCategory.DIFFERENT_STYLE
            else -> null
        })
    }
    return RecommendationTabs(
        all = all,
        myStyle = all.filter { it.category == RecommendationCategory.MY_STYLE },
        differentStyle = all.asReversed().filter { it.category == RecommendationCategory.DIFFERENT_STYLE }
    )
}

/** Catalog order is the deterministic mock browsing order until work ranking is connected. */
internal fun nextCatalogWork(currentId: String, eraGroup: TasteEraGroup?): Work? {
    val candidates = mockWorks.filter { eraGroup == null || it.tasteEraGroup == eraGroup }
    val index = candidates.indexOfFirst { it.id == currentId }
    return candidates.getOrNull(index + 1)
}

internal fun firstCatalogWork(eraGroup: TasteEraGroup?): Work? =
    mockWorks.firstOrNull { eraGroup == null || it.tasteEraGroup == eraGroup }
