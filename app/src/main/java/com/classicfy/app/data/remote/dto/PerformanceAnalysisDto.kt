package com.classicfy.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend `PerformanceFeatures`: the five style features of one performance from the final feature
 * dataset, by name, each in [-1, 1]. Not related to `relativeValue` / `relativeBinary`.
 * The whole object is null while the Backend has no features for the performance.
 */
@Serializable
data class PerformanceFeaturesDto(
    val tempo: Double,
    val dynamics: Double,
    val rubato: Double,
    val articulation: Double,
    val pedaling: Double
)

/**
 * Backend `PerformanceKeywords`, computed by the Backend from the signs of the features.
 * energy: 역동적인 / 차분한, flexibility: 밀당하는 / 정석적인, texture: 부드러운 / 또렷한.
 * An axis is null when its features have no clear sign; the whole object is null with `features`.
 */
@Serializable
data class PerformanceKeywordsDto(
    val energy: String?,
    val flexibility: String?,
    val texture: String?
)
