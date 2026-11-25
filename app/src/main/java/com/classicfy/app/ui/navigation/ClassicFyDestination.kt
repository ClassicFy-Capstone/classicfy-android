package com.classicfy.app.ui.navigation

import android.net.Uri
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup

internal enum class AbEntrySource { INITIAL, MY }
internal enum class PerformanceEntrySource { COLD_START, MY_AB, SEARCH, FAVORITES, BACK_STACK, HOME_PERFORMANCE }

internal object ClassicFyDestination {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val SIGN_UP = "sign_up"
    const val SIGN_UP_COMPLETE = "sign_up_complete/{nickname}"
    const val COLD_START_ERA = "cold_start_era"
    const val AB_COMPARISON = "ab_comparison/{source}/{choice}/{eraGroup}"
    const val COLD_START_COMPLETE = "cold_start_complete"
    const val MY_AB_COMPLETE = "my_ab_complete/{eraGroup}"
    const val WORK_SEARCH = "work_search"
    const val TASTE = "taste"
    const val MY_PAGE = "my_page"
    const val ERA_TASTE_DETAIL = "era_taste_detail/{eraGroup}"
    const val ACCOUNT_MANAGEMENT = "account_management"
    const val PERFORMANCE_SELECTION = "performance_selection/{workId}?selectedPerformanceId={selectedPerformanceId}&eraGroup={eraGroup}&entrySource={entrySource}&depth={depth}"
    const val RADIO_QUEUE = "radio_queue?tasteContext={tasteContext}"
    const val DETAIL = "detail"

    fun abComparison(source: AbEntrySource, choice: InitialEraChoice, eraGroup: TasteEraGroup?) =
        "ab_comparison/${source.name}/${choice.name}/${eraGroup?.name ?: "UNSET"}"
    fun myAbComparison(eraGroup: TasteEraGroup) =
        abComparison(AbEntrySource.MY, InitialEraChoice.valueOf(eraGroup.name), eraGroup)
    fun myAbComplete(eraGroup: TasteEraGroup) = "my_ab_complete/${eraGroup.name}"
    fun eraTasteDetail(eraGroup: TasteEraGroup) = "era_taste_detail/${eraGroup.name}"
    fun performanceSelection(
        workId: String,
        selectedPerformanceId: String? = null,
        eraGroup: TasteEraGroup? = null,
        entrySource: PerformanceEntrySource = PerformanceEntrySource.BACK_STACK,
        depth: Int = 0
    ) = "performance_selection/${Uri.encode(workId)}?selectedPerformanceId=${Uri.encode(selectedPerformanceId.orEmpty())}&eraGroup=${eraGroup?.name.orEmpty()}&entrySource=${entrySource.name}&depth=$depth"
    fun radioQueue(fromTaste: Boolean = false) = "radio_queue?tasteContext=$fromTaste"
    fun signUpComplete(nickname: String) = "sign_up_complete/${Uri.encode(nickname)}"
}
