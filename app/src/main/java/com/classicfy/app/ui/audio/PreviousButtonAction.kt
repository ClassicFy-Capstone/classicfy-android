package com.classicfy.app.ui.audio

internal const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000

internal sealed interface PreviousButtonAction {
    data object Disabled : PreviousButtonAction
    data object RestartCurrent : PreviousButtonAction
    data class PlayPrevious(val performanceId: String) : PreviousButtonAction
}

internal fun previousButtonAction(
    currentPerformanceId: String?,
    canSeek: Boolean,
    positionMs: Int,
    previousPerformanceId: String?
): PreviousButtonAction {
    if (currentPerformanceId == null || !canSeek) return PreviousButtonAction.Disabled
    return if (positionMs >= PREVIOUS_RESTART_THRESHOLD_MS) {
        PreviousButtonAction.RestartCurrent
    } else {
        previousPerformanceId?.let(PreviousButtonAction::PlayPrevious)
            ?: PreviousButtonAction.Disabled
    }
}
