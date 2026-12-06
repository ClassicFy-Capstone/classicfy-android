package com.classicfy.app.ui.taste

import androidx.compose.ui.graphics.Color

/** Presentation contract for a future AI result. No calculation is performed here. */
internal enum class TasteAnalysisSource { MOCK, REAL }
internal enum class TasteAnalysisStatus { EMPTY, PENDING, MOCK_READY, REAL_READY }
internal enum class TasteAxis { ENERGY, RUBATO, CONNECTION }

internal enum class TasteKeyword(val axis: TasteAxis, val label: String, val color: Color) {
    CALM(TasteAxis.ENERGY, "차분한", Color(0xFF789AF9)),
    DYNAMIC(TasteAxis.ENERGY, "역동적인", Color(0xFFFD7474)),
    STEADY(TasteAxis.RUBATO, "정석적인", Color(0xFFC58359)),
    PUSH_PULL(TasteAxis.RUBATO, "밀당하는", Color(0xFFDDFF62)),
    CLEAR(TasteAxis.CONNECTION, "또렷한", Color(0xFFFC84FC)),
    SOFT(TasteAxis.CONNECTION, "부드러운", Color(0xFFFFB82A))
}

internal fun TasteKeyword.opposite(): TasteKeyword = when (this) {
    TasteKeyword.CALM -> TasteKeyword.DYNAMIC
    TasteKeyword.DYNAMIC -> TasteKeyword.CALM
    TasteKeyword.STEADY -> TasteKeyword.PUSH_PULL
    TasteKeyword.PUSH_PULL -> TasteKeyword.STEADY
    TasteKeyword.CLEAR -> TasteKeyword.SOFT
    TasteKeyword.SOFT -> TasteKeyword.CLEAR
}

internal enum class TasteFeature(
    val label: String,
    val description: String,
    val lowLabel: String,
    val highLabel: String,
    val lowKeyword: TasteKeyword,
    val highKeyword: TasteKeyword
) {
    TEMPO("템포", "곡을 연주하는 전체적인 빠르기", "느림", "빠름",
        TasteKeyword.CALM, TasteKeyword.DYNAMIC),
    RUBATO("루바토", "부분적으로 음의 빠르기를 늦추거나 당기는 것", "적음", "많음",
        TasteKeyword.STEADY, TasteKeyword.PUSH_PULL),
    DYNAMICS("다이내믹스", "소리를 세게 또는 여리게 내는 정도", "작음", "큼",
        TasteKeyword.CALM, TasteKeyword.DYNAMIC),
    ARTICULATION("아티큘레이션", "음을 부드럽게 잇거나 짧게 끊는 정도", "분리됨", "연결됨",
        TasteKeyword.CLEAR, TasteKeyword.SOFT),
    PEDALING("페달링", "페달로 소리의 울림을 키우는 정도", "적음", "많음",
        TasteKeyword.CLEAR, TasteKeyword.SOFT)
}

internal fun TasteAxis.features(): List<TasteFeature> = when (this) {
    TasteAxis.ENERGY -> listOf(TasteFeature.TEMPO, TasteFeature.DYNAMICS)
    TasteAxis.RUBATO -> listOf(TasteFeature.RUBATO)
    TasteAxis.CONNECTION -> listOf(TasteFeature.ARTICULATION, TasteFeature.PEDALING)
}

/** Null positions mean the model has not supplied measured values yet. */
internal data class TasteFeaturePosition(
    val feature: TasteFeature,
    val normalizedPosition: Float?,
    val normalizedReferenceAverage: Float?,
    val source: TasteAnalysisSource
)

/** Only the indicator color changes; the supplied value and reference position stay intact. */
internal fun TasteFeaturePosition.indicatorColor(neutral: Color): Color? =
    normalizedPosition?.let { value ->
        when {
            value < 0.5f -> feature.lowKeyword.color
            value > 0.5f -> feature.highKeyword.color
            else -> neutral
        }
    }

/**
 * One axis of a result. [keyword] is null when the axis has no keyword (a real era keyword can be
 * null); [axis] then names the axis. [features] are shown for every performance unless
 * [performanceFeatures] has that performance's own positions. [preferredPerformanceCount] counts
 * [countKeyword], [oppositePerformanceCount] its opposite.
 */
internal data class TasteAxisResult(
    val keyword: TasteKeyword?,
    val features: List<TasteFeaturePosition>,
    val preferredPerformanceCount: Int? = null,
    val oppositePerformanceCount: Int? = null,
    val explanation: String? = null,
    val axis: TasteAxis = requireNotNull(keyword) { "An axis without a keyword must be named" }.axis,
    val countKeyword: TasteKeyword? = keyword,
    val performanceFeatures: Map<String, List<TasteFeaturePosition>> = emptyMap()
) {
    init {
        require(keyword == null || keyword.axis == axis) { "The keyword must belong to its axis" }
        require(countKeyword == null || countKeyword.axis == axis) { "The counted keyword must belong to its axis" }
    }

    /** The positions shown for [performanceId]: its own when known, else the axis' [features]. */
    fun featuresFor(performanceId: String): List<TasteFeaturePosition> =
        performanceFeatures[performanceId] ?: features
}

internal data class TasteAnalysisResult(
    val eraGroup: TasteEraGroup,
    val source: TasteAnalysisSource,
    val comparedPerformanceIds: Set<String>,
    val axes: List<TasteAxisResult>
) {
    init {
        require(axes.map { it.axis } == TasteAxis.entries) {
            "A result must provide the three taste axes in display order"
        }
    }
}

/**
 * [hasInput]: the era has real taste input (a like, an A/B selection, or a completed era / taste
 * vector on the server) even when the selected performance itself is not known in this session.
 * [canStartAb]: an empty era may open the A/B comparison (the server allows it).
 */
internal data class EraTasteUiState(
    val eraGroup: TasteEraGroup,
    val performanceIds: Set<String>,
    val result: TasteAnalysisResult? = null,
    val hasInput: Boolean = performanceIds.isNotEmpty(),
    val canStartAb: Boolean = true,
    /**
     * The Backend's keywords of this era (eraKeyword) in axis order, only the axes that have one.
     * Null when the Backend has none to show (not computed yet, malformed, no input); an empty
     * list when it computed the era and no axis has a keyword. Never filled in or derived here.
     */
    val serverKeywords: List<TasteKeyword>? = null
) {
    val resultPerformanceIds: Set<String> get() = result?.comparedPerformanceIds ?: performanceIds
    /** The keywords a card shows: the analysis result's, else the Backend's era keywords. */
    val displayKeywords: List<TasteKeyword>
        get() = result?.axes?.mapNotNull { it.keyword } ?: serverKeywords.orEmpty()
    val status: TasteAnalysisStatus get() = when {
        !hasInput && performanceIds.isEmpty() -> TasteAnalysisStatus.EMPTY
        result == null && serverKeywords != null -> TasteAnalysisStatus.REAL_READY
        result == null -> TasteAnalysisStatus.PENDING
        result.source == TasteAnalysisSource.MOCK -> TasteAnalysisStatus.MOCK_READY
        else -> TasteAnalysisStatus.REAL_READY
    }
}

/** A completed A/B choice enables a demo result in every build; favorites are not mock inputs. */
internal fun completedChoiceTasteAnalysisFor(
    eraGroup: TasteEraGroup,
    session: TasteSessionState
): TasteAnalysisResult? {
    val completedIds = session.completedAbByEra.values.map { it.performanceId }
        .filterTo(linkedSetOf()) { id ->
            session.eraResolver(id) == eraGroup && tasteEraGroupForPerformance(id) == eraGroup
        }
    return mockTasteAnalysisFor(eraGroup, completedIds)
}

/** Explicit demonstration data. These positions are illustrations, not measurements. */
internal fun mockTasteAnalysisFor(
    eraGroup: TasteEraGroup,
    performanceIds: Set<String>
): TasteAnalysisResult? {
    if (performanceIds.isEmpty()) return null
    require(performanceIds.all { tasteEraGroupForPerformance(it) == eraGroup }) {
        "Mock result inputs must belong to the requested era"
    }
    val keywords = when (eraGroup) {
        TasteEraGroup.CLASSICAL -> listOf(
            TasteKeyword.DYNAMIC, TasteKeyword.PUSH_PULL, TasteKeyword.SOFT
        )
        TasteEraGroup.ROMANTIC_IMPRESSIONIST -> if (performanceIds.singleOrNull() == "performance_3108") {
            listOf(TasteKeyword.DYNAMIC, TasteKeyword.PUSH_PULL, TasteKeyword.SOFT)
        } else listOf(TasteKeyword.CALM, TasteKeyword.STEADY, TasteKeyword.CLEAR)
        else -> return null
    }
    val examplePositions = mapOf(
        TasteFeature.TEMPO to 0.63f,
        TasteFeature.DYNAMICS to 0.23f,
        TasteFeature.RUBATO to 0.57f,
        TasteFeature.ARTICULATION to 0.61f,
        TasteFeature.PEDALING to 0.74f
    )
    return TasteAnalysisResult(
        eraGroup = eraGroup,
        source = TasteAnalysisSource.MOCK,
        comparedPerformanceIds = performanceIds,
        axes = keywords.map { keyword ->
            TasteAxisResult(
                keyword = keyword,
                features = keyword.axis.features().map { feature ->
                    TasteFeaturePosition(
                        feature = feature,
                        normalizedPosition = examplePositions[feature],
                        normalizedReferenceAverage = 0.5f,
                        source = TasteAnalysisSource.MOCK
                    )
                },
                preferredPerformanceCount = null,
                oppositePerformanceCount = null
            )
        }
    )
}

internal fun TasteAxis.displayName(): String = when (this) {
    TasteAxis.ENERGY -> "에너지"
    TasteAxis.RUBATO -> "루바토"
    TasteAxis.CONNECTION -> "음의 연결감"
}
