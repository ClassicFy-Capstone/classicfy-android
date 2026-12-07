package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.atepp.AteppPerformance
import com.classicfy.app.ui.component.YouTubeHighlightMetadata
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.MusicEra
import com.classicfy.app.ui.screen.search.mockWorks

/** The current Cold Start (A/B) works. Other source compositions retain their existing era. */
private val coldStartEraByWorkId = mapOf(
    "composition_555" to MusicEra.BAROQUE,
    "composition_1190" to MusicEra.CLASSICAL,
    "composition_274" to MusicEra.ROMANTIC
)

/** A separate record of the two ranges checked for the initial service release. */
internal object AteppReviewedHighlights {
    private data class Range(val videoId: String, val start: Double, val end: Double)
    private val ranges = mapOf(
        "03104" to Range("-w2XgZpMMwc", 14.8329, 43.4766),
        "03108" to Range("5U-SCt8XP5c", 14.9674, 41.3867)
    )

    fun contains(performance: AteppPerformance): Boolean {
        if (performance.compositionId != "655") return false
        val expected = ranges[performance.perfId] ?: return false
        return performance.youtube.videoId == expected.videoId &&
            performance.youtube.startSeconds == expected.start &&
            performance.youtube.endSeconds == expected.end
    }

    /**
     * The same review record for a Backend performance: it only counts while the Backend still
     * reports the exact reviewed video and range for that performance of `composition_655`.
     */
    fun containsBackend(
        performanceId: String, compositionId: String, videoId: String?, start: Double?, end: Double?
    ): Boolean {
        if (compositionId != AteppIds.androidWorkId("655")) return false
        val number = AteppIds.sourcePerformanceNumber(performanceId) ?: return false
        val expected = ranges.entries.firstOrNull { it.key.toInt() == number }?.value ?: return false
        return videoId == expected.videoId && start == expected.start && end == expected.end
    }
}

internal enum class AteppPlaybackState {
    SERVICE_REVIEWED, AUTO_CANDIDATE, REVIEW_REQUIRED, UNAVAILABLE, INVALID_METADATA
}

internal data class AteppPlaybackOption(
    val state: AteppPlaybackState,
    val metadata: YouTubeHighlightMetadata?
)

/** Keeps the complete source catalog while exposing playable matches to service screens. */
internal class AteppServiceCatalog(private val source: AteppCatalog) {
    private val mockById = mockWorks.associateBy(Work::id)
    val catalogPerformances: List<AteppPerformance> = source.performances
    private val playbackById = source.performances.associate { performance ->
        performance.androidPerformanceId to playbackOption(performance)
    }
    private val servicePerformances = source.performances.filter { performance ->
        playbackById[performance.androidPerformanceId]?.metadata != null
    }
    private val featureTagIndex = AteppFeatureTagIndex(servicePerformances)
    private val serviceWorkIds = servicePerformances.mapTo(HashSet()) { it.androidWorkId }
    private val allCatalogWorks: List<Work> = source.compositions.map { composition ->
        val existing = mockById[composition.androidWorkId]
        val aliases = composition.titleVariants.filter { it != composition.title }
        existing?.copy(composer = composition.composer, title = composition.title,
            era = coldStartEraByWorkId[composition.androidWorkId] ?: existing.era,
            listenCount = null,
            searchAliases = (listOf(existing.composer, existing.title) + aliases).distinct())
            ?: Work(composition.androidWorkId, composition.composer, composition.title,
                listenCount = null, era = coldStartEraByWorkId[composition.androidWorkId],
                searchAliases = aliases)
    }
    val catalogWorks: List<Work> = allCatalogWorks.filter { it.id in serviceWorkIds }
    private val catalogWorkIds = catalogWorks.mapTo(HashSet()) { it.id }
    private val catalogById = allCatalogWorks.associateBy(Work::id)
    val works: List<Work> = mockWorks.map { catalogById[it.id] ?: it } +
        allCatalogWorks.filter { it.id !in mockById }

    private val byAndroidId = servicePerformances.associateBy(AteppPerformance::androidPerformanceId)
    private val itemsByWorkId = servicePerformances.groupBy(AteppPerformance::androidWorkId)
        .mapValues { (_, performances) -> performances.map(::toItem) }

    fun isCatalogWork(workId: String): Boolean = workId in catalogWorkIds
    fun nextWork(workId: String): Work? = catalogWorks.indexOfFirst { it.id == workId }
        .takeIf { it >= 0 }?.let { catalogWorks.getOrNull(it + 1) }
    fun performancesFor(workId: String): List<PerformanceItem> = itemsByWorkId[workId].orEmpty()
    fun performanceByAndroidId(id: String): PerformanceItem? = byAndroidId[id]?.let(::toItem)
    fun playbackFor(id: String): AteppPlaybackOption? = playbackById[id]
    fun metadataFor(id: String): YouTubeHighlightMetadata? = playbackFor(id)?.metadata
    fun featureTagsFor(id: String): List<AteppFeatureTag> = featureTagIndex.tagsFor(id)

    private fun playbackOption(performance: AteppPerformance): AteppPlaybackOption {
        val youtube = performance.youtube
        if (youtube.matchStatus == "review_required") {
            return AteppPlaybackOption(AteppPlaybackState.REVIEW_REQUIRED, null)
        }
        if (youtube.matchStatus != "matched_auto") {
            return AteppPlaybackOption(AteppPlaybackState.UNAVAILABLE, null)
        }
        val start = youtube.startSeconds
        val end = youtube.endSeconds
        val videoId = youtube.videoId
        if (videoId == null || start == null || end == null ||
            !start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) {
            return AteppPlaybackOption(AteppPlaybackState.INVALID_METADATA, null)
        }
        val state = if (AteppReviewedHighlights.contains(performance))
            AteppPlaybackState.SERVICE_REVIEWED else AteppPlaybackState.AUTO_CANDIDATE
        return AteppPlaybackOption(state, YouTubeHighlightMetadata(
            performanceId = performance.androidPerformanceId,
            videoId = videoId,
            startSeconds = start,
            endSeconds = end,
            ateppPerfId = performance.perfId,
            matchStatus = youtube.matchStatus,
            humanVerified = youtube.humanVerified
        ))
    }

    private fun toItem(performance: AteppPerformance) = PerformanceItem(
        id = performance.androidPerformanceId,
        workId = performance.androidWorkId,
        composer = catalogById[performance.androidWorkId]?.composer ?: performance.composer,
        work = catalogById[performance.androidWorkId]?.title ?: performance.track,
        performer = performance.artist,
        ateppPerfId = performance.perfId,
        albumTitle = performance.displayMetadata?.albumTitle,
        trackDurationSeconds = performance.displayMetadata?.trackDurationSeconds
    )
}
