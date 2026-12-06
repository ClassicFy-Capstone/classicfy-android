package com.classicfy.app.data.taste

import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto

/**
 * Backend analysis data of performances and of the user's eras, checked and kept exactly as sent.
 * Nothing here computes taste: keywords and the per-era aggregation are the Backend's. Missing data
 * stays missing (null); it is never replaced by relativeValue / relativeBinary, mock values or 0.
 */

/** The three keyword axes, in eraKeyword order, with the only values the Backend sends. */
enum class KeywordAxis(val allowed: Set<String>) {
    ENERGY(setOf("역동적인", "차분한")),
    FLEXIBILITY(setOf("밀당하는", "정석적인")),
    TEXTURE(setOf("부드러운", "또렷한"))
}

/** The five named features of one performance, each finite and in [-1, 1]. */
data class PerformanceFeatures(
    val tempo: Double,
    val dynamics: Double,
    val rubato: Double,
    val articulation: Double,
    val pedaling: Double
) {
    companion object {
        /** Null for a missing object or any value outside the documented contract. */
        fun from(dto: PerformanceFeaturesDto?): PerformanceFeatures? {
            dto ?: return null
            val values = listOf(dto.tempo, dto.dynamics, dto.rubato, dto.articulation, dto.pedaling)
            if (values.any { !it.isFinite() || it < -1.0 || it > 1.0 }) return null
            return PerformanceFeatures(dto.tempo, dto.dynamics, dto.rubato, dto.articulation, dto.pedaling)
        }
    }
}

/** One keyword per axis; a null axis means the Backend found no clear direction for it. */
data class AxisKeywords(
    val energy: String?,
    val flexibility: String?,
    val texture: String?
) {
    fun of(axis: KeywordAxis): String? = when (axis) {
        KeywordAxis.ENERGY -> energy
        KeywordAxis.FLEXIBILITY -> flexibility
        KeywordAxis.TEXTURE -> texture
    }

    val presentCount: Int get() = KeywordAxis.entries.count { of(it) != null }

    companion object {
        /** Null when any value is not one of its axis' documented keywords. */
        fun of(energy: String?, flexibility: String?, texture: String?): AxisKeywords? {
            val keywords = AxisKeywords(energy, flexibility, texture)
            return keywords.takeIf { KeywordAxis.entries.all { axis -> keywords.of(axis)?.let { it in axis.allowed } != false } }
        }
    }
}

/** A performance's own features and keywords (never a user aggregate). */
data class PerformanceAnalysis(
    val features: PerformanceFeatures,
    val keywords: AxisKeywords
) {
    companion object {
        /**
         * Both present and valid, or null. The Backend sends both or neither; a response with only
         * one of them, an unknown keyword or an out-of-range value is treated as "no data".
         */
        fun from(features: PerformanceFeaturesDto?, keywords: PerformanceKeywordsDto?): PerformanceAnalysis? {
            val checkedFeatures = PerformanceFeatures.from(features) ?: return null
            keywords ?: return null
            val checkedKeywords = AxisKeywords.of(keywords.energy, keywords.flexibility, keywords.texture)
                ?: return null
            return PerformanceAnalysis(checkedFeatures, checkedKeywords)
        }
    }
}

/** `GET /api/v1/users/me` eraKeyword, decoded (baroque, classical_transition, romantic_impressionist). */
sealed interface UserEraKeywords {
    /** eraKeyword is null: the Backend has not computed keywords for this user yet. */
    data object NotComputed : UserEraKeywords
    /** Not a 3 x 3 array of documented keywords; nothing of it is used. */
    data object Malformed : UserEraKeywords
    data class Computed(val byEra: Map<EraGroupDto, AxisKeywords>) : UserEraKeywords

    companion object {
        private val eraOrder = listOf(
            EraGroupDto.BAROQUE, EraGroupDto.CLASSICAL_TRANSITION, EraGroupDto.ROMANTIC_IMPRESSIONIST
        )

        fun from(raw: List<List<String?>>?): UserEraKeywords {
            raw ?: return NotComputed
            if (raw.size != eraOrder.size || raw.any { it.size != KeywordAxis.entries.size }) return Malformed
            val byEra = eraOrder.zip(raw).associate { (era, row) ->
                era to (AxisKeywords.of(row[0], row[1], row[2]) ?: return Malformed)
            }
            return Computed(byEra)
        }
    }
}

/** What the data says about one era's keywords; how each state is shown is a UI decision. */
enum class EraKeywordDataState {
    /** The era has no taste input (no like, no completed A/B). */
    NO_INPUT,
    /** Input exists but eraKeyword is null: not computed yet (for example right after Cold Start). */
    NOT_COMPUTED,
    /** The stored eraKeyword is malformed; the Backend keeps it unchanged and nothing is shown from it. */
    MALFORMED,
    /**
     * Input exists and all three axes are null: either the calculation for new input has not run
     * yet, or the aggregate has no clear direction on any axis. The data cannot tell these apart.
     */
    ALL_NULL,
    /** Some axes have a keyword, the others are null. */
    PARTIAL,
    /** All three axes have a keyword. */
    COMPLETE
}

/** [hasInput] comes from the Cold Start state and likes (see TasteSessionState.hasTaste). */
fun eraKeywordDataState(keywords: UserEraKeywords, era: EraGroupDto, hasInput: Boolean): EraKeywordDataState {
    if (!hasInput) return EraKeywordDataState.NO_INPUT
    return when (keywords) {
        UserEraKeywords.NotComputed -> EraKeywordDataState.NOT_COMPUTED
        UserEraKeywords.Malformed -> EraKeywordDataState.MALFORMED
        is UserEraKeywords.Computed -> when (keywords.byEra.getValue(era).presentCount) {
            0 -> EraKeywordDataState.ALL_NULL
            KeywordAxis.entries.size -> EraKeywordDataState.COMPLETE
            else -> EraKeywordDataState.PARTIAL
        }
    }
}
