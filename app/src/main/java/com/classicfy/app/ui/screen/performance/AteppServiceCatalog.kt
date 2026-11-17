package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.atepp.AteppPerformance
import com.classicfy.app.ui.component.YouTubeHighlightMetadata
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks

/** Manual service release approval, distinct from the source CSV's humanVerified flag. */
internal object AteppServiceAllowlist {
    const val workId = "debussy_clair_de_lune"

    private data class ReviewedHighlight(val videoId: String, val start: Double, val end: Double)
    private data class ApprovedWork(
        val compositionId: String,
        val performances: Map<String, ReviewedHighlight>
    )
    private val approvedWorks = mapOf(
        workId to ApprovedWork("655", linkedMapOf(
            "03104" to ReviewedHighlight("-w2XgZpMMwc", 14.8329, 43.4766),
            "03108" to ReviewedHighlight("5U-SCt8XP5c", 14.9674, 41.3867)
        ))
    )

    val workIds: Set<String> get() = approvedWorks.keys
    fun supports(androidWorkId: String): Boolean = androidWorkId in approvedWorks

    fun visible(catalog: AteppCatalog, androidWorkId: String): List<AteppPerformance> {
        val approved = approvedWorks[androidWorkId] ?: return emptyList()
        if (AteppIds.compositionId(androidWorkId) != approved.compositionId) return emptyList()
        return approved.performances.mapNotNull { (id, expected) ->
            catalog.performanceBySourceId(id)?.takeIf { performance ->
                performance.compositionId == approved.compositionId &&
                    performance.youtube.matchStatus == "matched_auto" &&
                    performance.youtube.videoId == expected.videoId &&
                    performance.youtube.startSeconds == expected.start &&
                    performance.youtube.endSeconds == expected.end &&
                    performance.youtube.url != null
            }
        }
    }
}

/** Bridges the full private Catalog to recordings approved for initial UI release. */
internal class AteppServiceCatalog(private val source: AteppCatalog) {
    private val visibleByWorkId = AteppServiceAllowlist.workIds.associateWith { workId ->
        AteppServiceAllowlist.visible(source, workId)
    }
    val visiblePerformances: List<AteppPerformance> = visibleByWorkId.values.flatten()
    private val byAndroidId = visiblePerformances.associateBy { it.androidPerformanceId }

    val works: List<Work> = mockWorks.map { work ->
        val first = visibleByWorkId[work.id]?.firstOrNull()
        if (first != null) work.copy(composer = first.composer, title = first.track, listenCount = null)
        else work
    }

    fun performancesFor(workId: String): List<PerformanceItem> =
        visibleByWorkId[workId].orEmpty().map(::toItem)

    fun performanceByAndroidId(id: String): PerformanceItem? = byAndroidId[id]?.let(::toItem)

    fun metadataFor(id: String): YouTubeHighlightMetadata? {
        val performance = byAndroidId[id] ?: return null
        val youtube = performance.youtube
        return YouTubeHighlightMetadata(
            performanceId = performance.androidPerformanceId,
            videoId = requireNotNull(youtube.videoId),
            startSeconds = youtube.startSeconds,
            endSeconds = youtube.endSeconds,
            ateppPerfId = performance.perfId,
            matchStatus = youtube.matchStatus,
            humanVerified = youtube.humanVerified
        )
    }

    private fun toItem(performance: AteppPerformance) = PerformanceItem(
        id = performance.androidPerformanceId,
        workId = performance.androidWorkId,
        composer = performance.composer,
        work = performance.track,
        performer = performance.artist,
        ateppPerfId = performance.perfId
    )
}
