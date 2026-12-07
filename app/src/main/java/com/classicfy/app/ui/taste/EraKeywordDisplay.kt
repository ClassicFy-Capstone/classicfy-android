package com.classicfy.app.ui.taste

import com.classicfy.app.data.taste.EraKeywordDataState
import com.classicfy.app.data.taste.KeywordAxis
import com.classicfy.app.data.taste.UserEraKeywords
import com.classicfy.app.data.taste.eraKeywordDataState

private fun KeywordAxis.tasteAxis(): TasteAxis = when (this) {
    KeywordAxis.ENERGY -> TasteAxis.ENERGY
    KeywordAxis.FLEXIBILITY -> TasteAxis.RUBATO
    KeywordAxis.TEXTURE -> TasteAxis.CONNECTION
}

/**
 * The Backend's keywords of [era] for the MY card, energy -> flexibility -> texture, null axes left
 * out. COMPLETE / PARTIAL / ALL_NULL (with input) give a list (empty for ALL_NULL); NO_INPUT,
 * NOT_COMPUTED and MALFORMED give null, so the card keeps its earlier state. Nothing is computed:
 * each label is matched to the existing keyword of its axis.
 */
internal fun serverEraKeywords(keywords: UserEraKeywords, era: TasteEraGroup, hasInput: Boolean): List<TasteKeyword>? {
    val dto = era.toEraGroupDto() ?: return null
    return when (eraKeywordDataState(keywords, dto, hasInput)) {
        EraKeywordDataState.COMPLETE, EraKeywordDataState.PARTIAL, EraKeywordDataState.ALL_NULL -> {
            val axes = (keywords as UserEraKeywords.Computed).byEra.getValue(dto)
            KeywordAxis.entries.mapNotNull { axis ->
                axes.of(axis)?.let { label ->
                    TasteKeyword.entries.first { it.axis == axis.tasteAxis() && it.label == label }
                }
            }
        }
        EraKeywordDataState.NO_INPUT, EraKeywordDataState.NOT_COMPUTED, EraKeywordDataState.MALFORMED -> null
    }
}
