package com.classicfy.app.ui.catalog

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.ui.screen.performance.AteppPlaybackState
import com.classicfy.app.ui.screen.performance.AteppReviewedHighlights
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.PerformanceRecommendation
import com.classicfy.app.ui.screen.search.MusicEra
import com.classicfy.app.ui.screen.search.Work

/** Backend era groups shown with the app's existing era labels. */
internal fun EraGroupDto.toMusicEra(): MusicEra = when (this) {
    EraGroupDto.BAROQUE -> MusicEra.BAROQUE
    EraGroupDto.CLASSICAL_TRANSITION -> MusicEra.CLASSICAL
    EraGroupDto.ROMANTIC_IMPRESSIONIST -> MusicEra.ROMANTIC
}

/**
 * A Backend composition as a UI work. The era is the Backend's eraGroup. An ID that is not a
 * Backend composition ID gives null: such an item could not be opened without sending a non-Backend
 * ID, so it is left out.
 */
internal fun CompositionDto.toWork(): Work? =
    compositionID.takeIf(AteppIds::isBackendCompositionId)?.let { id ->
        Work(id, composerName.orEmpty(), title.orEmpty(), listenCount = null,
            era = eraGroup?.toMusicEra())
    }

/** Ranges that the YouTube player and highlight controls can use; anything else is not offered. */
private fun validClip(start: Double?, end: Double?): Boolean =
    start != null && end != null && start.isFinite() && end.isFinite() && start >= 0.0 && end > start

/**
 * A Backend performance as a list entry of [work]. Video and clip times come from the Backend.
 * A present video ID only means the Backend has one: playback can still fail in the player, which
 * the screen already handles. [sourcePerfId] is the local CSV `perf_id` for the same ID, if any.
 */
internal fun PerformanceSummaryDto.toRecommendation(
    work: Work,
    sourcePerfId: String? = null
): PerformanceRecommendation? {
    if (!AteppIds.isBackendPerformanceId(performanceID)) return null
    val item = PerformanceItem(
        id = performanceID,
        workId = work.id,
        composer = work.composer,
        work = work.title,
        performer = artistName?.takeIf(String::isNotBlank) ?: UNKNOWN_ARTIST,
        ateppPerfId = sourcePerfId,
        albumTitle = albumName?.takeIf(String::isNotBlank),
        trackDurationSeconds = fullDurationSeconds?.takeIf { it.isFinite() && it > 0.0 },
        analysis = PerformanceAnalysis.from(features, keywords)
    )
    val videoId = youtubeVideoID?.takeIf(String::isNotBlank)
    val state = when {
        videoId == null -> AteppPlaybackState.UNAVAILABLE
        !validClip(clipStartSeconds, clipEndSeconds) -> AteppPlaybackState.INVALID_METADATA
        AteppReviewedHighlights.containsBackend(performanceID, work.id, videoId,
            clipStartSeconds, clipEndSeconds) -> AteppPlaybackState.SERVICE_REVIEWED
        else -> AteppPlaybackState.AUTO_CANDIDATE
    }
    val playable = state == AteppPlaybackState.SERVICE_REVIEWED || state == AteppPlaybackState.AUTO_CANDIDATE
    return PerformanceRecommendation(
        performance = item,
        similarityScore = null,
        category = null,
        videoId = videoId.takeIf { playable },
        highlightStartSeconds = clipStartSeconds.takeIf { playable },
        highlightEndSeconds = clipEndSeconds.takeIf { playable },
        playbackState = state
    )
}

internal const val UNKNOWN_ARTIST = "연주자 정보 없음"
