package com.classicfy.app.ui.screen.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** recommendations-api.md 8절 rules applied to Backend-ranked performances. */
class PersonalizedRecommendationTest {
    private fun rec(id: String, rank: Int?) = PerformanceRecommendation(
        PerformanceItem(id, "composition_1", "C", "W", "P $id"), rank?.let { 1f - it / 10f }, null,
        null, null, null, rank = rank)

    /** Server order: ranked ones in rank order, then unranked. */
    private fun ranked(count: Int, unranked: Int = 0) =
        (1..count).map { rec("performance_$it", it) } + (1..unranked).map { rec("performance_u$it", null) }

    private fun List<Pair<String, PerformanceRecommendation>>.labels() = map { "${it.first}=${it.second.performance.id}" }

    @Test fun generalEntryByCandidateCount() {
        assertEquals(listOf("내 스타일 1=performance_1", "내 스타일 2=performance_2",
            "다른 스타일 1=performance_5", "다른 스타일 2=performance_4"),
            personalizedStyleGroups(ranked(5), null).labels())
        assertEquals(listOf("내 스타일 1=performance_1", "내 스타일 2=performance_2",
            "다른 스타일 1=performance_4", "다른 스타일 2=performance_3"),
            personalizedStyleGroups(ranked(4), null).labels())
        assertEquals(listOf("내 스타일 1=performance_1", "내 스타일 2=performance_2",
            "다른 스타일 1=performance_3"), personalizedStyleGroups(ranked(3), null).labels())
        assertEquals(listOf("내 스타일 1=performance_1", "내 스타일 2=performance_2"),
            personalizedStyleGroups(ranked(2), null).labels())
        assertEquals(listOf("내 스타일 1=performance_1"), personalizedStyleGroups(ranked(1), null).labels())
        assertTrue(personalizedStyleGroups(ranked(0), null).isEmpty())
    }

    @Test fun unrankedPerformancesNeverGetAStyleButton() {
        assertEquals(listOf("내 스타일 1=performance_1"),
            personalizedStyleGroups(ranked(1, unranked = 3), null).labels())
        // Not personalized: the whole list is unranked, so there are no buttons at all.
        assertTrue(personalizedStyleGroups(ranked(0, unranked = 4), null).isEmpty())
    }

    @Test fun homeEntryShowsTheSelectedPerformanceThenOneMineAndTwoDifferent() {
        assertEquals(listOf("선택한 연주=performance_1", "내 스타일 1=performance_2",
            "다른 스타일 1=performance_5", "다른 스타일 2=performance_4"),
            personalizedStyleGroups(ranked(5), "performance_1").labels())
        assertEquals(listOf("선택한 연주=performance_3", "내 스타일 1=performance_1",
            "다른 스타일 1=performance_5", "다른 스타일 2=performance_4"),
            personalizedStyleGroups(ranked(5), "performance_3").labels())
        assertEquals(listOf("선택한 연주=performance_2", "내 스타일 1=performance_1",
            "다른 스타일 1=performance_3"), personalizedStyleGroups(ranked(3), "performance_2").labels())
        assertEquals(listOf("선택한 연주=performance_1", "내 스타일 1=performance_2"),
            personalizedStyleGroups(ranked(2), "performance_1").labels())
        // An unranked selection is still shown first; not personalized gives only the selection.
        assertEquals(listOf("선택한 연주=performance_u1"),
            personalizedStyleGroups(ranked(0, unranked = 3), "performance_u1").labels())
        assertEquals(listOf("선택한 연주=performance_1"),
            personalizedStyleGroups(ranked(1), "performance_1").labels())
    }

    @Test fun noPerformanceAppearsTwice() {
        val withDuplicate = ranked(4) + rec("performance_1", 1)
        listOf(null, "performance_1", "performance_4").forEach { selected ->
            val ids = personalizedStyleGroups(withDuplicate, selected).map { it.second.performance.id }
            assertEquals(ids.distinct(), ids)
        }
    }

    @Test fun nearIsRankOrderAndFarItsExactReverseWithUnrankedLast() {
        val all = ranked(3, unranked = 2)
        assertEquals(listOf("performance_1", "performance_2", "performance_3", "performance_u1", "performance_u2"),
            sortedByRank(all, RecommendationSort.NEAR).map { it.performance.id })
        assertEquals(listOf("performance_3", "performance_2", "performance_1", "performance_u1", "performance_u2"),
            sortedByRank(all, RecommendationSort.FAR).map { it.performance.id })
        val unavailable = ranked(0, unranked = 3)
        assertEquals(unavailable, sortedByRank(unavailable, RecommendationSort.FAR))
    }
}
