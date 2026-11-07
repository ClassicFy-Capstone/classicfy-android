package com.classicfy.app.ui.navigation

import android.net.Uri
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup

internal enum class AbEntrySource { INITIAL, MY }

internal object ClassicFyDestination {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val SIGN_UP = "sign_up"
    const val SIGN_UP_COMPLETE = "sign_up_complete/{nickname}"
    const val COLD_START_ERA = "cold_start_era"
    const val AB_COMPARISON = "ab_comparison/{source}/{choice}/{eraGroup}"
    const val COLD_START_COMPLETE = "cold_start_complete"
    const val WORK_SEARCH = "work_search"
    const val TASTE = "taste"
    const val MY_PAGE = "my_page"
    const val ACCOUNT_MANAGEMENT = "account_management"
    const val PERFORMANCE_SELECTION = "performance_selection/{workId}"
    const val PERFORMANCE_DETAIL = "performance_detail/{performanceId}?tasteContext={tasteContext}"
    const val RADIO_QUEUE = "radio_queue?tasteContext={tasteContext}"
    const val DETAIL = "detail"

    fun abComparison(source: AbEntrySource, choice: InitialEraChoice, eraGroup: TasteEraGroup?) =
        "ab_comparison/${source.name}/${choice.name}/${eraGroup?.name ?: "UNSET"}"
    fun myAbComparison(eraGroup: TasteEraGroup) =
        abComparison(AbEntrySource.MY, InitialEraChoice.valueOf(eraGroup.name), eraGroup)
    fun performanceSelection(workId: String) = "performance_selection/$workId"
    fun performanceDetail(performanceId: String, fromTaste: Boolean = false) =
        "performance_detail/$performanceId?tasteContext=$fromTaste"
    fun radioQueue(fromTaste: Boolean = false) = "radio_queue?tasteContext=$fromTaste"
    fun signUpComplete(nickname: String) = "sign_up_complete/${Uri.encode(nickname)}"
}
