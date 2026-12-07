package com.classicfy.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend `PerformanceSummary`. Every key is required; the nullable ones may be an explicit null.
 * Clip times are the Backend's highlight range in seconds; nothing here says the video is playable.
 */
@Serializable
data class PerformanceSummaryDto(
    val performanceID: String,
    val artistID: String,
    val artistName: String?,
    val albumName: String?,
    val eraGroup: EraGroupDto?,
    val youtubeVideoID: String?,
    val clipStartSeconds: Double?,
    val clipEndSeconds: Double?,
    val fullDurationSeconds: Double?,
    /** Null while the Backend has no features for this performance (also when an older Backend omits it). */
    val features: PerformanceFeaturesDto? = null,
    val keywords: PerformanceKeywordsDto? = null
)

/** Backend `PerformanceList`: all performances of one composition (not paginated), server order. */
@Serializable
data class PerformanceListDto(
    val compositionID: String,
    val items: List<PerformanceSummaryDto>,
    val total: Int
)

/**
 * Backend `PerformanceDetail`. relativeBinary / relativeValue are decoded but not shown: their
 * meaning differs from the local ATEPP feature tags, which are kept separately for now.
 * [features] / [keywords] are the performance's own analysis data (see [PerformanceFeaturesDto]).
 */
@Serializable
data class PerformanceDetailDto(
    val performanceID: String,
    val sourcePerformanceID: String?,
    val compositionID: String,
    val compositionTitle: String?,
    val composerID: String,
    val composerName: String?,
    val artistID: String,
    val artistName: String?,
    val albumName: String?,
    val eraGroup: EraGroupDto?,
    val youtubeVideoID: String?,
    val clipStartSeconds: Double?,
    val clipEndSeconds: Double?,
    val fullDurationSeconds: Double?,
    val relativeBinary: List<Int>?,
    val relativeValue: List<Double>?,
    /** Null while the Backend has no features for this performance (also when an older Backend omits it). */
    val features: PerformanceFeaturesDto? = null,
    val keywords: PerformanceKeywordsDto? = null
)
