package com.classicfy.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend `RecommendedPerformance`: a [PerformanceSummaryDto] with the caller's rank in its work.
 * [rank] and [similarityScore] are both null when the performance could not be ranked. The score is
 * a cosine similarity for ordering only; it is never shown to the user.
 */
@Serializable
data class RecommendedPerformanceDto(
    val performanceID: String,
    val artistID: String,
    val artistName: String?,
    val albumName: String?,
    val eraGroup: EraGroupDto?,
    val youtubeVideoID: String?,
    val clipStartSeconds: Double?,
    val clipEndSeconds: Double?,
    val fullDurationSeconds: Double?,
    val rank: Int?,
    val similarityScore: Double?,
    /** The performance's own analysis data; display only, never part of the ranking. */
    val features: PerformanceFeaturesDto? = null,
    val keywords: PerformanceKeywordsDto? = null
) {
    fun toSummary() = PerformanceSummaryDto(performanceID, artistID, artistName, albumName, eraGroup,
        youtubeVideoID, clipStartSeconds, clipEndSeconds, fullDurationSeconds, features, keywords)
}

/**
 * Backend `RecommendationResponse` of `GET /api/v1/compositions/{id}/recommendations`: every
 * performance of the work, ranked ones first in rank order. `unavailable` is a normal 200 that still
 * carries the whole list (all unranked). Status, reason and freshness stay strings as sent; the
 * repository checks them against the documented values.
 */
@Serializable
data class RecommendationResponseDto(
    val compositionID: String,
    val eraGroup: EraGroupDto?,
    val personalizationStatus: String,
    val unavailableReason: String?,
    val embeddingFreshness: String,
    val total: Int,
    val rankedCount: Int,
    val items: List<RecommendedPerformanceDto>
) {
    companion object {
        const val PERSONALIZED = "personalized"
        const val UNAVAILABLE = "unavailable"
        val UNAVAILABLE_REASONS = setOf("no_taste_input", "not_computed", "invalid_embedding",
            "era_unavailable", "no_rankable_candidates")
        val FRESHNESS = setOf("confirmed_current", "refreshing", "refresh_failed", "unknown")

        /** The response invariants the Backend documents (recommendations-api.md 2절). */
        fun isValid(dto: RecommendationResponseDto, compositionId: String): Boolean {
            if (dto.compositionID != compositionId || dto.total != dto.items.size) return false
            if (dto.embeddingFreshness !in FRESHNESS) return false
            if (dto.items.map { it.performanceID }.toSet().size != dto.items.size) return false
            val ranks = dto.items.map { it.rank }
            val ranked = ranks.filterNotNull()
            if (dto.rankedCount != ranked.size) return false
            if (ranks.take(ranked.size) != (1..ranked.size).toList()) return false
            if (dto.items.any { (it.rank == null) != (it.similarityScore == null) }) return false
            if (dto.items.any { score -> score.similarityScore?.let { !it.isFinite() || it < -1.0 || it > 1.0 } == true }) return false
            return when (dto.personalizationStatus) {
                PERSONALIZED -> dto.unavailableReason == null && ranked.isNotEmpty()
                UNAVAILABLE -> dto.unavailableReason in UNAVAILABLE_REASONS && ranked.isEmpty()
                else -> false
            }
        }
    }
}
