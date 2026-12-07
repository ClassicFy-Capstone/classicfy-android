package com.classicfy.app.ui.taste

import androidx.compose.runtime.saveable.SaverScope
import com.classicfy.app.data.remote.dto.ColdStartEraDto
import com.classicfy.app.data.remote.dto.ColdStartOptionDto
import com.classicfy.app.data.remote.dto.ColdStartQuestionDto
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikeMutationDto
import com.classicfy.app.data.remote.dto.LikedPerformanceDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Server-backed favorites and Cold Start state (Android step 5). */
class TasteServerStateTest {
    private fun era(group: EraGroupDto, completed: Boolean = false, canStart: Boolean = !completed,
                    embedding: Boolean = completed) =
        ColdStartEraDto(group, completed, canStart, embedding, null,
            ColdStartQuestionDto("composition_1", listOf(ColdStartOptionDto("A", "performance_1"),
                ColdStartOptionDto("B", "performance_2"))))

    private fun status(baroque: ColdStartEraDto = era(EraGroupDto.BAROQUE),
                       classical: ColdStartEraDto = era(EraGroupDto.CLASSICAL_TRANSITION),
                       romantic: ColdStartEraDto = era(EraGroupDto.ROMANTIC_IMPRESSIONIST)) =
        ColdStartStatusDto(listOf(baroque, classical, romantic))

    private fun liked(id: String, group: EraGroupDto, at: String) = LikedPerformanceDto(
        id, "composition_99999", "Title", "composer_1", "Composer", "artist_1", null, group, at)

    private fun likes(vararg items: LikedPerformanceDto) = LikeListDto(items.toList(), items.size)

    private val saveScope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    @Test fun newUserStartsColdStartOnlyAfterTheServerAnswered() {
        val state = TasteSessionState()
        assertFalse("nothing is assumed before the server answered", state.shouldStartInitialColdStart)
        state.applyServerSnapshot(likes(), status())
        assertTrue(state.shouldStartInitialColdStart)
        assertEquals(TasteEraGroup.activeEntries, state.startableEras())
    }

    @Test fun anyCompletedEraOrNoStartableEraOpensHome() {
        val completed = TasteSessionState().apply {
            applyServerSnapshot(likes(), status(classical = era(EraGroupDto.CLASSICAL_TRANSITION, completed = true)))
        }
        assertFalse(completed.shouldStartInitialColdStart)
        assertTrue(completed.isAbCompleted(TasteEraGroup.CLASSICAL))
        // Completed on the server without a known selection: still taste input, never EMPTY again.
        assertTrue(completed.hasTaste(TasteEraGroup.CLASSICAL))
        assertTrue(completed.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL).isEmpty())

        val blocked = TasteSessionState().apply {
            applyServerSnapshot(likes(), status(
                era(EraGroupDto.BAROQUE, canStart = false), era(EraGroupDto.CLASSICAL_TRANSITION, canStart = false),
                era(EraGroupDto.ROMANTIC_IMPRESSIONIST, canStart = false)))
        }
        assertFalse(blocked.shouldStartInitialColdStart)
        assertTrue(blocked.startableEras().isEmpty())
    }

    @Test fun likesOutsideTheCsvRestoreWithServerTimesAndEra() {
        val state = TasteSessionState() // default resolvers know nothing about this ID
        state.applyServerSnapshot(likes(liked("performance_999999", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z")),
            status(baroque = era(EraGroupDto.BAROQUE, canStart = false)))
        assertEquals(setOf("performance_999999"), state.favoritePerformanceIds)
        assertEquals(1796119200000L, state.favoriteAddedAtById["performance_999999"])
        assertEquals(TasteEraGroup.BAROQUE, state.favoriteEra("performance_999999"))
        assertEquals("연주자 정보 없음", state.favoriteDetails["performance_999999"]?.performer)
        assertTrue(state.hasTaste(TasteEraGroup.BAROQUE))
        assertFalse(state.canStartAb(TasteEraGroup.BAROQUE))
        assertEquals(listOf(TasteEraGroup.CLASSICAL, TasteEraGroup.ROMANTIC_IMPRESSIONIST), state.startableEras())
    }

    @Test fun unknownPerformanceCanBeLikedWithoutAnException() {
        val state = TasteSessionState()
        state.addFavorite("performance_999999", nowMs = 5L)
        state.removeFavorite("performance_999999")
        state.restoreFavorite("performance_999999")
        assertEquals(setOf("performance_999999"), state.favoritePerformanceIds)
    }

    @Test fun optimisticLikeIsSingleFlightAndTakesTheServerAnswer() {
        val state = TasteSessionState().apply { applyServerSnapshot(likes(), status()) }
        assertTrue(state.beginLikeChange("performance_5", true, nowMs = 100L))
        assertTrue("shown at once", "performance_5" in state.favoritePerformanceIds)
        assertFalse("a second tap while saving is ignored", state.beginLikeChange("performance_5", false))

        state.finishLikeChange("performance_5",
            LikeMutationDto("performance_5", true, true, "2026-12-01T10:00:00Z"))
        assertTrue("performance_5" in state.favoritePerformanceIds)
        assertEquals(1796119200000L, state.favoriteAddedAtById["performance_5"])
        assertTrue(state.pendingLikeIds.isEmpty())
    }

    @Test fun failedLikeAndUnlikeRestoreThePreviousState() {
        val state = TasteSessionState().apply {
            applyServerSnapshot(likes(liked("performance_1", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z")), status())
        }
        assertTrue(state.beginLikeChange("performance_1", false))
        assertFalse("performance_1" in state.favoritePerformanceIds)
        state.finishLikeChange("performance_1", null)
        assertTrue("performance_1" in state.favoritePerformanceIds)
        assertEquals(1796119200000L, state.favoriteAddedAtById["performance_1"])

        assertTrue(state.beginLikeChange("performance_2", true, nowMs = 50L))
        state.finishLikeChange("performance_2", null)
        assertFalse("performance_2" in state.favoritePerformanceIds)
        assertNull(state.favoriteAddedAtById["performance_2"])
        assertFalse("no change for the current state", state.beginLikeChange("performance_1", true))
    }

    @Test fun serverAnswerWinsOverTheRequestedState() {
        val state = TasteSessionState().apply { applyServerSnapshot(likes(), status()) }
        state.beginLikeChange("performance_3", true)
        state.finishLikeChange("performance_3", LikeMutationDto("performance_3", false, false, null))
        assertFalse("performance_3" in state.favoritePerformanceIds)
    }

    @Test fun completionRecordsOnlyASelectionThisRequestStored() {
        val state = TasteSessionState().apply { applyServerSnapshot(likes(), status()) }
        state.recordServerColdStart(TasteEraGroup.BAROQUE, null, InitialEraChoice.BAROQUE)
        assertTrue(state.isAbCompleted(TasteEraGroup.BAROQUE))
        assertNull("200 changed:false stores nothing new", state.completedAbByEra[TasteEraGroup.BAROQUE])
        assertNull(state.coldStartRecord)
        assertEquals(TasteEraGroup.BAROQUE, state.completedInitialEra)
        assertFalse(state.canStartAb(TasteEraGroup.BAROQUE))

        state.recordServerColdStart(TasteEraGroup.CLASSICAL, "performance_5753", null)
        assertEquals("performance_5753", state.completedAbByEra[TasteEraGroup.CLASSICAL]?.performanceId)
        assertEquals(TasteEraGroup.BAROQUE, state.completedInitialEra)
    }

    @Test fun saverKeepsSessionChoicesButNeverServerData() {
        val state = TasteSessionState().apply {
            applyServerSnapshot(likes(liked("performance_1", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z")), status())
            recordServerColdStart(TasteEraGroup.CLASSICAL, "performance_5753", InitialEraChoice.CLASSICAL)
        }
        val saved = with(TasteSessionState.Saver) { with(saveScope) { save(state) } }
        val restored = requireNotNull(TasteSessionState.Saver.restore(requireNotNull(saved)))
        assertFalse("reloaded from the server after recreation", restored.serverLoaded)
        assertTrue(restored.coldStartByEra.isEmpty())
        assertTrue(restored.favoriteDetails.isEmpty())
        assertEquals(TasteEraGroup.CLASSICAL, restored.completedInitialEra)
        assertEquals("performance_5753", restored.coldStartRecord?.preference?.performanceId)
    }

    @Test fun unsureDrawsOnlyStartableErasAndRedrawsAStaleDraw() {
        val state = TasteSessionState()
        assertEquals(TasteEraGroup.BAROQUE, state.assignUnsureEra { 0 })
        val later = listOf(TasteEraGroup.CLASSICAL, TasteEraGroup.ROMANTIC_IMPRESSIONIST)
        assertEquals("the earlier draw is no longer startable", TasteEraGroup.CLASSICAL,
            state.assignUnsureEra(later) { 0 })
        assertEquals("a valid draw is kept", TasteEraGroup.CLASSICAL, state.assignUnsureEra(later) { 1 })
    }

    @Test fun logoutClearsServerState() {
        val state = TasteSessionState().apply {
            applyServerSnapshot(likes(liked("performance_1", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z")), status())
            beginLikeChange("performance_2", true)
        }
        state.clearForLogout()
        assertFalse(state.serverLoaded)
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertTrue(state.pendingLikeIds.isEmpty())
        assertTrue(state.coldStartByEra.isEmpty())
    }

    @Test fun myCardStatesUseRealInputOnly() {
        val pending = EraTasteUiState(TasteEraGroup.BAROQUE, emptySet(), hasInput = true, canStartAb = false)
        assertEquals(TasteAnalysisStatus.PENDING, pending.status)
        val blocked = EraTasteUiState(TasteEraGroup.BAROQUE, emptySet(), hasInput = false, canStartAb = false)
        assertEquals(TasteAnalysisStatus.EMPTY, blocked.status)
        assertFalse(blocked.canStartAb)
    }

    /** L-1: only the last unlike of an era without an A/B record asks the Backend again. */
    @Test fun onlyTheLastUnlikeOfAnEraWithoutAbRechecksAndAStaleAnswerIsDropped() {
        val blocked = status(
            baroque = era(EraGroupDto.BAROQUE, canStart = false, embedding = true),
            romantic = era(EraGroupDto.ROMANTIC_IMPRESSIONIST, completed = true))
        val state = TasteSessionState().apply {
            applyServerSnapshot(likes(
                liked("performance_901", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z"),
                liked("performance_902", EraGroupDto.BAROQUE, "2026-12-01T10:00:01Z"),
                liked("performance_903", EraGroupDto.ROMANTIC_IMPRESSIONIST, "2026-12-01T10:00:02Z")), blocked)
        }
        fun unlike(id: String) {
            assertTrue(state.beginLikeChange(id, false))
            state.finishLikeChange(id, LikeMutationDto(id, false, true, null))
        }
        unlike("performance_901")
        assertNull("a like of the era remains", state.eraToRecheckAfterUnlike("performance_901"))
        unlike("performance_903")
        assertNull("A/B era keeps its selection", state.eraToRecheckAfterUnlike("performance_903"))
        // Another unlike of the era still in flight: wait for that one.
        assertTrue(state.beginLikeChange("performance_902", false))
        assertNull(state.eraToRecheckAfterUnlike("performance_901"))
        state.finishLikeChange("performance_902", LikeMutationDto("performance_902", false, true, null))
        assertEquals(TasteEraGroup.BAROQUE, state.eraToRecheckAfterUnlike("performance_902"))
        assertFalse("not before the Backend says so", state.canStartAb(TasteEraGroup.BAROQUE))

        // An answer read before a newer state change is dropped; a current one is applied.
        val readFrom = state.coldStartByEra
        state.recordServerColdStart(TasteEraGroup.CLASSICAL, "performance_2", null)
        assertFalse(state.applyColdStartStatusIfCurrent(readFrom, status()))
        assertTrue(state.isAbCompleted(TasteEraGroup.CLASSICAL))
        assertFalse(state.canStartAb(TasteEraGroup.BAROQUE))
        val afterUnlike = status(classical = era(EraGroupDto.CLASSICAL_TRANSITION, completed = true),
            romantic = era(EraGroupDto.ROMANTIC_IMPRESSIONIST, completed = true))
        assertTrue(state.applyColdStartStatusIfCurrent(state.coldStartByEra, afterUnlike))
        assertTrue(state.canStartAb(TasteEraGroup.BAROQUE))
        assertFalse(state.hasTaste(TasteEraGroup.BAROQUE))
        assertNull("already startable", state.eraToRecheckAfterUnlike("performance_902"))
        assertFalse(state.canStartAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
    }

    private fun unliked(id: String) = LikeMutationDto(id, false, true, null)
    private fun likedAnswer(id: String) = LikeMutationDto(id, true, true, "2026-12-01T10:00:00Z")
    private fun withLike() = TasteSessionState().apply {
        applyServerSnapshot(likes(liked("performance_1", EraGroupDto.BAROQUE, "2026-12-01T10:00:00Z")), status())
    }

    @Test fun undoWhileTheRemovalIsStillRunningIsQueuedAndRestoresTheLike() {
        val state = withLike()
        assertTrue(state.beginLikeChange("performance_1", false))
        // The earlier behavior: a like change for the same performance is refused while one runs.
        assertFalse(state.beginLikeChange("performance_1", true))
        assertTrue(state.queueLikeChange("performance_1", true))
        assertTrue("shown again at once", "performance_1" in state.favoritePerformanceIds)
        // The removal is answered: the queued like is sent next and the change stays in flight.
        assertEquals(true, state.nextQueuedLike("performance_1", unliked("performance_1")))
        assertTrue("performance_1" in state.pendingLikeIds)
        state.finishLikeChange("performance_1", likedAnswer("performance_1"))
        assertTrue("performance_1" in state.favoritePerformanceIds)
        assertEquals(1796119200000L, state.favoriteAddedAtById["performance_1"])
        assertTrue(state.pendingLikeIds.isEmpty())
    }

    @Test fun failedRestoreFallsBackToTheRemovalTheServerAlreadyAnswered() {
        val state = withLike()
        state.beginLikeChange("performance_1", false)
        state.queueLikeChange("performance_1", true)
        assertEquals(true, state.nextQueuedLike("performance_1", unliked("performance_1")))
        state.finishLikeChange("performance_1", null) // the PUT failed
        assertFalse("not shown as restored when the server did not restore it",
            "performance_1" in state.favoritePerformanceIds)
        assertTrue(state.pendingLikeIds.isEmpty())
    }

    @Test fun confirmedRemovalAndNothingInFlightNeedNoQueue() {
        val state = withLike()
        assertFalse("nothing is running, the normal like change is used", state.queueLikeChange("performance_1", true))
        state.beginLikeChange("performance_1", false)
        assertNull(state.nextQueuedLike("performance_1", unliked("performance_1")))
        state.finishLikeChange("performance_1", unliked("performance_1"))
        assertFalse("performance_1" in state.favoritePerformanceIds)
        // After the answer a restore is an ordinary like change again.
        assertTrue(state.beginLikeChange("performance_1", true))
        state.finishLikeChange("performance_1", likedAnswer("performance_1"))
        assertTrue("performance_1" in state.favoritePerformanceIds)
    }

    @Test fun lastChoiceWinsWhenTheUserChangesTheirMindAgain() {
        val state = withLike()
        state.beginLikeChange("performance_1", false)
        state.queueLikeChange("performance_1", true)
        state.queueLikeChange("performance_1", false)
        assertFalse("performance_1" in state.favoritePerformanceIds)
        assertNull("the server already is in the wanted state",
            state.nextQueuedLike("performance_1", unliked("performance_1")))
    }

    @Test fun aSnapshotOrLogoutForgetsQueuedChanges() {
        val state = withLike()
        state.beginLikeChange("performance_1", false)
        state.queueLikeChange("performance_1", true)
        state.clearForLogout()
        assertNull(state.nextQueuedLike("performance_1", unliked("performance_1")))
        assertTrue(state.pendingLikeIds.isEmpty())
    }
}
