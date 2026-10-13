package com.classicfy.app.ui.radio

import com.classicfy.app.ui.screen.performance.allMockPerformances
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.search.MusicEra
import com.classicfy.app.ui.screen.search.mockWorks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioSessionStateTest {
    private val seed = allMockPerformances().first()
    private val orderedCandidates = allMockPerformances()
        .asSequence()
        .filter { it.workId != seed.workId && it.audioAssetPath == null }
        .distinctBy { it.workId }
        .take(4)
        .map { RadioRecommendation(it.id) }
        .toList()

    private fun session() = RadioSessionState(RadioRecommendationProvider { _, _ -> orderedCandidates })

    @Test
    fun manualNavigationUsesAdjacentEntriesEvenAfterNaturalCompletion() {
        val session = session()
        session.start(seed.id)
        val original = session.queuePerformanceIds.toList()

        assertNull(session.previousForManual(seed.id))
        assertEquals(original[1], session.nextForManual(seed.id))
        assertEquals(seed.id, session.previousForManual(original[1]))
        assertEquals(original[2], session.nextForManual(original[1]))
        assertNull(session.nextForManual(original.last()))

        session.completeAndNext(original[1])
        assertEquals(original[1], session.nextForManual(seed.id))
        assertEquals(original, session.queuePerformanceIds)
        assertEquals(seed.id, session.seedPerformanceId)
    }

    @Test
    fun manualNavigationFromOffListTrackUsesFirstCandidateOrDisablesButtons() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)

        assertNull(session.previousForManual("asap_MaslovV02M"))
        assertEquals("asap_Huang16M", session.nextForManual("asap_MaslovV02M"))
        assertNull(session.previousForManual(null))
        assertNull(session.nextForManual(null))

        session.applyMode(RadioRecommendationMode.SAME_COMPOSER)
        assertNull(session.nextForManual("asap_MaslovV02M"))
        assertEquals("asap_Hebert03M", session.seedPerformanceId)
    }

    @Test
    fun manualNavigationUsesRestoredQueueOrderWithoutChangingModeCache() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        val original = session.queuePerformanceIds.toList()
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY)

        assertEquals(original, session.queuePerformanceIds)
        assertEquals(original[1], session.nextForManual(original[0]))
        assertEquals(original[0], session.previousForManual(original[1]))
        assertEquals(original, session.queuePerformanceIds)
        assertEquals(RadioRecommendationMode.INTERPRETATION_SIMILARITY, session.recommendationMode)
    }

    @Test
    fun nextAfterFollowsExistingQueueWithoutChangingSeedOrOrder() {
        val session = session()
        session.start(seed.id)
        val originalQueue = session.queuePerformanceIds.toList()
        val second = originalQueue[1]
        val third = originalQueue[2]

        assertEquals(second, session.nextAfter(seed.id))
        assertEquals(third, session.nextAfter(second))
        assertEquals(seed.id, session.seedPerformanceId)
        assertEquals(originalQueue, session.queuePerformanceIds)
    }

    @Test
    fun selectingMiddleItemContinuesFromItsOwnPosition() {
        val session = session()
        session.start(seed.id)
        val originalQueue = session.queuePerformanceIds.toList()
        val middle = originalQueue[2]

        assertEquals(originalQueue[3], session.nextAfter(middle))
        assertEquals(seed.id, session.seedPerformanceId)
        assertEquals(originalQueue, session.queuePerformanceIds)
    }

    @Test
    fun lastItemHasNoSuccessor() {
        val session = session()
        session.start(seed.id)
        val last = session.queuePerformanceIds.last()
        assertNull(session.nextAfter(last))
        assertEquals(seed.id, session.seedPerformanceId)
    }

    @Test
    fun staleOrUnknownCompletionCannotAdvanceQueue() {
        val session = session()
        session.start(seed.id)
        val next = session.queuePerformanceIds[1]

        assertNull(session.nextAfter("unknown_performance"))

        session.start(next)
        assertNull(session.nextAfter(seed.id))
        session.clear()
        assertNull(session.nextAfter(next))
    }

    @Test
    fun emptyQueueDoesNotSelectAnotherItem() {
        val session = RadioSessionState(RadioRecommendationProvider { _, _ -> emptyList() })
        session.start(seed.id)

        assertNull(session.nextAfter(seed.id))
        assertEquals(listOf(seed.id), session.queuePerformanceIds)
    }

    @Test
    fun demoRecommendationsContainOnlyPlayableDifferentWorks() {
        val demoSeed = allMockPerformances().first { it.audioAssetPath != null }
        val candidates = MockRadioRecommendationProvider.recommendationsFor(
            demoSeed, RadioRecommendationMode.INTERPRETATION_SIMILARITY
        )
        val performances = candidates.map { requireNotNull(mockPerformanceById(it.performanceId)) }

        assertTrue(performances.isNotEmpty())
        assertEquals(
            listOf("asap_Huang16M", "asap_MaslovV02M"),
            candidates.map { it.performanceId }
        )
        assertTrue(performances.all { it.audioAssetPath != null && it.workId != demoSeed.workId })
        assertEquals(performances.size, performances.map { it.workId }.distinct().size)
        assertTrue(candidates.all { it.seedReason == null })
    }

    @Test
    fun sameComposerHasNoOtherPlayableWorkForAnyDemoSeed() {
        listOf(
            "asap_Hebert03M", "asap_JeonH02M", "asap_Huang16M",
            "asap_LiuY06M", "asap_MaslovV02M"
        ).forEach { seedId ->
            val demoSeed = requireNotNull(mockPerformanceById(seedId))
            assertTrue(MockRadioRecommendationProvider.recommendationsFor(
                demoSeed, RadioRecommendationMode.SAME_COMPOSER
            ).isEmpty())
            val session = RadioSessionState(MockRadioRecommendationProvider)
            session.start(seedId)
            session.applyMode(RadioRecommendationMode.SAME_COMPOSER)
            assertEquals(RadioRecommendationMode.SAME_COMPOSER, session.recommendationMode)
            assertEquals(listOf(seedId), session.queuePerformanceIds)
            assertEquals(0, session.recommendationCount)
            assertNull(session.nextAfter(seedId))
        }
    }

    @Test
    fun sameComposerExcludesTheOtherRecordingOfTheSeedWork() {
        val pairs = listOf(
            "asap_Huang16M" to "asap_LiuY06M",
            "asap_LiuY06M" to "asap_Huang16M",
            "asap_Hebert03M" to "asap_JeonH02M",
            "asap_JeonH02M" to "asap_Hebert03M"
        )
        pairs.forEach { (seedId, expectedId) ->
            val seed = requireNotNull(mockPerformanceById(seedId))
            val candidates = MockRadioRecommendationProvider.recommendationsFor(
                seed, RadioRecommendationMode.SAME_COMPOSER
            )
            assertTrue(expectedId !in candidates.map { it.performanceId })
        }
    }

    @Test
    fun modeChangeExcludesMismatchedCurrentTrackWithoutFallback() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_COMPOSER)

        assertEquals("asap_Hebert03M", session.seedPerformanceId)
        assertEquals(listOf("asap_Hebert03M"), session.queuePerformanceIds)
        assertEquals(0, session.recommendationCount)
        assertNull(session.completeAndNext("asap_MaslovV02M"))
    }

    @Test
    fun completedCurrentDoesNotReplayWhenSeedIsSelectedLater() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        assertEquals("asap_Huang16M", session.completeAndNext("asap_MaslovV02M"))

        assertEquals("asap_Huang16M", session.nextAfter("asap_Hebert03M"))
    }

    @Test
    fun modeListsAreGeneratedOnceAndRestoredInTheirOriginalOrder() {
        val calls = mutableMapOf<RadioRecommendationMode, Int>()
        val provider = RadioRecommendationProvider { _, mode ->
            calls[mode] = (calls[mode] ?: 0) + 1
            when (mode) {
                RadioRecommendationMode.INTERPRETATION_SIMILARITY ->
                    listOf(RadioRecommendation("asap_MaslovV02M"), RadioRecommendation("asap_Huang16M"))
                RadioRecommendationMode.SAME_COMPOSER -> emptyList()
                RadioRecommendationMode.SAME_ERA -> listOf(RadioRecommendation("asap_Huang16M"))
            }
        }
        val session = RadioSessionState(provider)
        session.start("asap_Hebert03M")
        val original = session.queuePerformanceIds.toList()

        session.applyMode(RadioRecommendationMode.SAME_COMPOSER)
        assertEquals(listOf("asap_Hebert03M"), session.queuePerformanceIds)
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        assertEquals(listOf("asap_Hebert03M", "asap_Huang16M"), session.queuePerformanceIds)
        session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY)
        assertEquals(original, session.queuePerformanceIds)
        val generation = session.queueGeneration
        assertFalse(session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY))
        assertEquals(generation, session.queueGeneration)
        assertEquals(1, calls[RadioRecommendationMode.INTERPRETATION_SIMILARITY])
        assertEquals(1, calls[RadioRecommendationMode.SAME_COMPOSER])
        assertEquals(1, calls[RadioRecommendationMode.SAME_ERA])
    }

    @Test
    fun matchingCurrentTrackStaysAtItsCachedPosition() {
        // This provider isolates order handling; matching rules are covered by catalog tests.
        val provider = RadioRecommendationProvider { _, mode ->
            when (mode) {
                RadioRecommendationMode.SAME_ERA ->
                    listOf(RadioRecommendation("asap_Huang16M"), RadioRecommendation("asap_MaslovV02M"))
                else -> listOf(RadioRecommendation("asap_MaslovV02M"), RadioRecommendation("asap_Huang16M"))
            }
        }
        val session = RadioSessionState(provider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)

        assertEquals(
            listOf("asap_Hebert03M", "asap_Huang16M", "asap_MaslovV02M"),
            session.queuePerformanceIds
        )
        assertEquals(1, session.queuePerformanceIds.count { it == "asap_MaslovV02M" })
        assertNull(session.completeAndNext("asap_MaslovV02M"))
    }

    @Test
    fun offListCompletionSkipsPreviouslyCompletedCandidateInRestoredMode() {
        val provider = RadioRecommendationProvider { _, mode ->
            when (mode) {
                RadioRecommendationMode.SAME_ERA -> listOf(
                    RadioRecommendation("asap_Hebert03M"), RadioRecommendation("asap_Huang16M")
                )
                else -> listOf(RadioRecommendation("asap_MaslovV02M"))
            }
        }
        val session = RadioSessionState(provider)
        session.start(seed.id)
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        assertEquals("asap_Huang16M", session.completeAndNext("asap_Hebert03M"))
        session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY)
        session.applyMode(RadioRecommendationMode.SAME_ERA)

        assertEquals(
            listOf(seed.id, "asap_Hebert03M", "asap_Huang16M"),
            session.queuePerformanceIds
        )
        assertEquals("asap_Huang16M", session.completeAndNext("asap_MaslovV02M"))
        assertNull(session.completeAndNext("asap_Huang16M"))
        assertEquals(RadioRecommendationMode.SAME_ERA, session.recommendationMode)
    }

    @Test
    fun newSeedInvalidatesModeCachesButRetainsSelectedMode() {
        var calls = 0
        val provider = RadioRecommendationProvider { seed, _ ->
            calls++
            if (seed.id == "asap_Hebert03M") listOf(RadioRecommendation("asap_Huang16M"))
            else listOf(RadioRecommendation("asap_Hebert03M"))
        }
        val session = RadioSessionState(provider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        assertEquals(2, calls)
        session.start("asap_Huang16M")

        assertEquals(RadioRecommendationMode.SAME_ERA, session.recommendationMode)
        assertEquals(listOf("asap_Huang16M", "asap_Hebert03M"), session.queuePerformanceIds)
        assertEquals(3, calls)
        session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY)
        assertEquals(4, calls)
    }

    @Test
    fun syntheticCatalogFiltersComposerEraSameWorkAndMissingAudio() {
        val seed = requireNotNull(mockPerformanceById("asap_Hebert03M"))
        val sameWork = seed.copy(id = "same_work", audioAssetPath = "test.wav")
        val sameComposer = seed.copy(id = "same_composer", workId = "other_chopin", audioAssetPath = "test.wav")
        val sameEra = seed.copy(
            id = "same_era", workId = "other_liszt", composer = "리스트", audioAssetPath = "test.wav"
        )
        val noAudio = seed.copy(id = "no_audio", workId = "third_chopin", audioAssetPath = null)
        val unclassified = seed.copy(
            id = "unclassified", workId = "other_unknown", composer = "베토벤", audioAssetPath = "test.wav"
        )
        val catalog = listOf(sameWork, sameComposer, sameComposer, sameEra, noAudio, unclassified)
        val eras = mapOf(
            seed.workId to MusicEra.ROMANTIC,
            sameComposer.workId to MusicEra.ROMANTIC,
            sameEra.workId to MusicEra.ROMANTIC
        )

        assertEquals(
            listOf("same_composer"),
            demoRadioRecommendations(seed, RadioRecommendationMode.SAME_COMPOSER, catalog, eras)
                .map { it.performanceId }
        )
        assertEquals(
            listOf("same_composer", "same_era"),
            demoRadioRecommendations(seed, RadioRecommendationMode.SAME_ERA, catalog, eras)
                .map { it.performanceId }
        )
    }

    @Test
    fun sameEraUsesExplicitMetadataAndDifferentPlayableWork() {
        val chopin = requireNotNull(mockPerformanceById("asap_Hebert03M"))
        val candidates = MockRadioRecommendationProvider.recommendationsFor(
            chopin, RadioRecommendationMode.SAME_ERA
        )
        val liszt = requireNotNull(mockPerformanceById(candidates.single().performanceId))

        assertEquals("asap_Huang16M", liszt.id)
        assertEquals(MusicEra.ROMANTIC, mockWorks.find { it.id == chopin.workId }?.era)
        assertEquals(MusicEra.ROMANTIC, mockWorks.find { it.id == liszt.workId }?.era)
        assertTrue(liszt.audioAssetPath != null && liszt.workId != chopin.workId)
        assertTrue(MockRadioRecommendationProvider.recommendationsFor(
            requireNotNull(mockPerformanceById("asap_MaslovV02M")), RadioRecommendationMode.SAME_ERA
        ).isEmpty())
    }

    @Test
    fun modeChangeKeepsSeedFirstAndContinuesAfterOffListCurrent() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")

        assertTrue(session.applyMode(RadioRecommendationMode.SAME_ERA))
        assertEquals("asap_Hebert03M", session.seedPerformanceId)
        assertEquals(listOf("asap_Hebert03M", "asap_Huang16M"), session.queuePerformanceIds)
        assertEquals(1, session.recommendationCount)
        assertEquals("asap_Huang16M", session.nextAfter("asap_MaslovV02M"))
        assertEquals(0, session.queuePerformanceIds.count { it == "asap_MaslovV02M" })
    }

    @Test
    fun completedTrackStaysVisibleOnRestoreButIsSkippedAutomatically() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        assertEquals("asap_MaslovV02M", session.completeAndNext("asap_Huang16M"))
        session.applyMode(RadioRecommendationMode.SAME_COMPOSER)
        session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY)

        assertEquals(
            listOf("asap_Hebert03M", "asap_Huang16M", "asap_MaslovV02M"),
            session.queuePerformanceIds
        )
        assertEquals(2, session.recommendationCount)
        assertEquals("asap_MaslovV02M", session.nextAfter("asap_Hebert03M"))
        assertEquals("asap_MaslovV02M", session.nextAfter("asap_Huang16M"))
        assertNull(session.nextAfter("asap_MaslovV02M"))
    }

    @Test
    fun stoppedPlaybackBuildsSeedBasedQueueWithoutCurrentTrack() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)

        assertEquals(listOf("asap_Hebert03M", "asap_Huang16M"), session.queuePerformanceIds)
    }

    @Test
    fun unopenedApplyAndSameModeKeepGenerationAndOrder() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        val originalQueue = session.queuePerformanceIds.toList()
        val generation = session.queueGeneration

        // A pending UI choice has no effect until Apply calls applyMode.
        assertEquals(originalQueue, session.queuePerformanceIds)
        assertFalse(session.applyMode(RadioRecommendationMode.INTERPRETATION_SIMILARITY))
        assertEquals(generation, session.queueGeneration)
        assertEquals(originalQueue, session.queuePerformanceIds)
    }

    @Test
    fun newSeedKeepsModeAndLogoutClearResetsIt() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start("asap_Hebert03M")
        session.applyMode(RadioRecommendationMode.SAME_ERA)
        session.start("asap_Huang16M")

        assertEquals("asap_Huang16M", session.seedPerformanceId)
        assertEquals(RadioRecommendationMode.SAME_ERA, session.recommendationMode)
        assertEquals(listOf("asap_Huang16M", "asap_Hebert03M"), session.queuePerformanceIds)
        session.clear()
        assertFalse(session.isActive)
        assertEquals(RadioRecommendationMode.INTERPRETATION_SIMILARITY, session.recommendationMode)
    }
}
