package com.classicfy.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend `LikeMutationResponse` (PUT / DELETE `/api/v1/users/me/likes/{performanceID}`).
 * [changed] is false when the like already was in the requested state. [createdAt] is the ISO-8601
 * UTC time of the like, present exactly when [isLiked] is true.
 */
@Serializable
data class LikeMutationDto(
    val performanceID: String,
    val isLiked: Boolean,
    val changed: Boolean,
    val createdAt: String?
)

/** One entry of `GET /api/v1/users/me/likes`. The list carries no video or clip data. */
@Serializable
data class LikedPerformanceDto(
    val performanceID: String,
    val compositionID: String,
    val compositionTitle: String?,
    val composerID: String,
    val composerName: String?,
    val artistID: String,
    val artistName: String?,
    val eraGroup: EraGroupDto,
    val createdAt: String,
    /** The liked performance's own analysis data; null while the Backend has none. */
    val features: PerformanceFeaturesDto? = null,
    val keywords: PerformanceKeywordsDto? = null
)

/** Backend `LikeListResponse`, newest first; [total] equals `items.size`. */
@Serializable
data class LikeListDto(
    val items: List<LikedPerformanceDto>,
    val total: Int
)

@Serializable
data class ColdStartOptionDto(val label: String, val performanceID: String)

/** The fixed A/B question of one era: option A then option B of one composition. */
@Serializable
data class ColdStartQuestionDto(
    val compositionID: String,
    val options: List<ColdStartOptionDto>
)

/**
 * Per-era Cold Start state (advisory; the submit call re-validates). [hasEmbedding] only says that a
 * current taste vector exists, not that an AI calculation finished. [reason] is
 * `already_completed`, `personalization_exists` or null.
 */
@Serializable
data class ColdStartEraDto(
    val eraGroup: EraGroupDto,
    val isCompleted: Boolean,
    val canStart: Boolean,
    val hasEmbedding: Boolean,
    val reason: String?,
    val question: ColdStartQuestionDto,
    /**
     * The approved option chosen in a completed era, recovered by the Backend from the stored initial
     * vector. Null when the era is not completed, the selection cannot be recovered exactly, or an
     * older Backend does not send the field: null alone never means "no selection was made".
     */
    val selectedPerformanceID: String? = null
)

/** `GET /api/v1/users/me/cold-start`: the three eras in isEraColdStart order. */
@Serializable
data class ColdStartStatusDto(val eras: List<ColdStartEraDto>)

/** Body of `POST /api/v1/users/me/cold-start/{eraGroup}/selection`. The Backend accepts this field only. */
@Serializable
data class ColdStartSelectionDto(val performanceID: String)

/**
 * 201 with [changed] true: this selection completed the era. 200 with [changed] false: the era had
 * already been completed and nothing was stored for this selection.
 */
@Serializable
data class ColdStartSelectionResultDto(
    val eraGroup: EraGroupDto,
    val isCompleted: Boolean,
    val changed: Boolean
)
