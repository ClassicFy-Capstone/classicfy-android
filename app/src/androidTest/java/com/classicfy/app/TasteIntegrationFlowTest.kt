package com.classicfy.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteKeyword
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.FileInputStream
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * STEP 4-C-5: the taste features across screens in one app, against the fake Backend only (not the
 * production API). Each test is one user flow; single screens are covered by their own tests.
 */
class TasteIntegrationFlowTest {
    @get:Rule val compose = createComposeRule()

    @After fun reset() = UiTestProfile.reset()

    private val clairDeLune = "Debussy: Suite bergamasque: III. Clair de lune"

    private fun screenshot(name: String) {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/$name.png")
            .use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
    }

    private fun waitForText(text: String, timeout: Long = 10_000) = compose.waitUntil(timeout) {
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForTag(tag: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun startAtHome() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        waitForText("개발용 · 홈 바로가기", 30_000)
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
    }

    private fun openMy() {
        compose.onNodeWithText("MY").performClick()
        waitForText("마이 페이지")
    }

    private fun openClairDeLune() {
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText(clairDeLune).performClick()
        waitForTag("favorite_performance_3104")
    }

    private fun inCard(text: String, era: TasteEraGroup) =
        compose.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag("my_taste_${era.name}")), useUnmergedTree = true)

    private fun tabLabels() = listOf("ENERGY", "RUBATO", "CONNECTION").map { axis ->
        compose.onNodeWithTag("taste_axis_label_$axis", useUnmergedTree = true).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text }
    }

    /** Center of the bar indicator of [color], as a fraction of the bar width. */
    private fun indicator(feature: String, color: Color): Float {
        val bitmap = compose.onNodeWithTag("feature_$feature").captureToImage().asAndroidBitmap()
        val c = color.toArgb()
        val xs = (0 until bitmap.width).filter { x ->
            val p = bitmap.getPixel(x, bitmap.height / 2)
            listOf(16, 8, 0).all { abs((p shr it and 0xFF) - (c shr it and 0xFF)) <= 12 }
        }
        assertTrue("indicator of $feature", xs.isNotEmpty())
        return xs.average().toFloat() / bitmap.width
    }

    private fun features(t: Double, d: Double, r: Double, a: Double, p: Double) = PerformanceFeaturesDto(t, d, r, a, p)

    private val gilels = "performance_3104" to (features(0.6, 0.2, -0.4, 0.0, 0.3) to
        PerformanceKeywordsDto("역동적인", null, "부드러운"))
    private val barenboim = "performance_3108" to (features(-0.6, -0.8, 0.5, -0.2, -0.4) to
        PerformanceKeywordsDto("차분한", "정석적인", "또렷한"))
    private val arrau = "performance_5755" to (features(-1.0, 0.0, 0.4, -0.6, 1.0) to
        PerformanceKeywordsDto(null, null, null))

    /**
     * Scenario A (after the Cold Start screens, which need YouTube): a just-finished classical A/B,
     * search, gold tags, like, MY before and after the Backend computes, both details.
     */
    @Test fun newUserSearchLikeAndMyDetailFollowTheBackendAcrossScreens() {
        UiTestProfile.completedEras = setOf(EraGroupDto.CLASSICAL_TRANSITION)
        UiTestProfile.selected = mapOf(EraGroupDto.CLASSICAL_TRANSITION to "performance_5755")
        UiTestProfile.analyses = mapOf(gilels, barenboim, arrau)
        startAtHome()
        openClairDeLune()
        // Work detail: the performance's own keywords, null axis left out, in axis order.
        val tags = "performance_feature_tags_performance_3104"
        waitForTag(tags)
        // The existing gold tag format ("#" + keyword), energy then texture.
        compose.onNodeWithTag("feature_tag_performance_3104_ENERGY", useUnmergedTree = true).assertTextEquals("#역동적인")
        compose.onNodeWithTag("feature_tag_performance_3104_TEXTURE", useUnmergedTree = true).assertTextEquals("#부드러운")
        compose.onAllNodesWithTag("feature_tag_performance_3104_FLEXIBILITY", useUnmergedTree = true).assertCountEquals(0)
        screenshot("classicfy_4c5_a1_work_gold_tags")
        compose.onNodeWithTag("favorite_performance_3104").performClick()

        // MY before the Backend computed: the existing pending cards; no keyword anywhere.
        openMy()
        compose.waitUntil(10_000) { UiTestApiCalls.profileGets.get() == 1 }
        inCard("취향 분석\n준비 중", TasteEraGroup.CLASSICAL).assertCountEquals(1)
        inCard("취향 분석\n준비 중", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(1)
        inCard("연주 취향 찾기", TasteEraGroup.BAROQUE).assertCountEquals(1)
        screenshot("classicfy_4c5_a2_my_not_computed")

        // The Backend finished: the next MY entry reads it once and shows it as given.
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf(null, null, null),
            listOf("역동적인", null, "부드러운"))
        compose.onNodeWithText("홈").performClick()
        openMy()
        compose.waitUntil(10_000) { inCard("부드러운", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        assertEquals(2, UiTestApiCalls.profileGets.get())
        inCard("역동적인", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(1)
        TasteKeyword.entries.forEach { inCard(it.label, TasteEraGroup.CLASSICAL).assertCountEquals(0) } // ALL_NULL
        screenshot("classicfy_4c5_a3_my_keywords")

        // MY detail of the liked era: the like list's own features, no detail request.
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        waitForTag("taste_performance_performance_3104")
        compose.onNodeWithTag("taste_summary_keywords").assertTextEquals("역동적인 부드러운")
        assertEquals(listOf("역동적인", "루바토", "부드러운"), tabLabels())
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 1개 | 차분한 연주 0개")
        assertEquals(0.8f, indicator("TEMPO", TasteKeyword.DYNAMIC.color), 0.03f)
        assertNull(UiTestApiCalls.performanceGets["performance_3104"])
        screenshot("classicfy_4c5_a4_detail_like")

        // MY detail of the A/B era (ALL_NULL): the selection's own features from the detail API.
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        waitForTag("taste_performance_performance_5755")
        compose.onAllNodesWithTag("taste_summary_intro").assertCountEquals(0)
        assertEquals(listOf("에너지", "루바토", "음의 연결감"), tabLabels())
        compose.waitUntil(10_000) { runCatching { indicator("TEMPO", TasteKeyword.CALM.color) }.isSuccess }
        assertEquals(0f, indicator("TEMPO", TasteKeyword.CALM.color), 0.03f)
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 0개 | 차분한 연주 0개")
        assertEquals(1, UiTestApiCalls.performanceGets["performance_5755"])
        screenshot("classicfy_4c5_a5_detail_ab")
        // MY was entered three times (the third when returning from the first detail).
        assertEquals("one profile read per MY entry only", 3, UiTestApiCalls.profileGets.get())
    }

    /** Scenario C: like added and removed; each MY entry reads the profile once and follows it. */
    @Test fun likeChangesReachMyOnTheNextEntryAndTheLastUnlikeRestoresTheEmptyEra() {
        UiTestProfile.likedAtStart = listOf("performance_3104")
        UiTestProfile.analyses = mapOf(gilels, barenboim)
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf(null, null, null),
            listOf("역동적인", null, "부드러운"))
        startAtHome()
        openMy()
        compose.waitUntil(10_000) { inCard("역동적인", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }

        // A second like; the Backend recomputes the era meanwhile.
        compose.onNodeWithText("홈").performClick()
        openClairDeLune()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list").performScrollToNode(hasText("Daniel Barenboim"))
        compose.onNodeWithTag("favorite_performance_3108").performClick()
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf(null, null, null),
            listOf("차분한", "정석적인", "또렷한"))
        openMy()
        compose.waitUntil(10_000) { inCard("정석적인", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        assertEquals(2, UiTestApiCalls.profileGets.get())
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        waitForTag("taste_performance_performance_3108")
        compose.onAllNodesWithTag("taste_performance_performance_3104").assertCountEquals(1)
        // Each performance's own energy keyword, counted once each (not the era's direction).
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("차분한 연주 1개 | 역동적인 연주 1개")
        screenshot("classicfy_4c5_c1_detail_two_likes")
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        waitForText("마이 페이지")
        compose.waitForIdle()
        assertEquals("returning from the detail reads once more", 3, UiTestApiCalls.profileGets.get())

        // Both likes removed. The first leaves a like in the era: no Cold Start read. The last one
        // (no A/B record) makes the Backend drop the era's vector: one read takes the new state.
        assertEquals("read once at sign-in", 1, UiTestApiCalls.coldStartGets.get())
        compose.onNodeWithText("취향").performClick()
        waitForText("찜한 연주 2개")
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        waitForText("찜한 연주 1개")
        compose.waitForIdle()
        assertEquals("a like remains: no read", 1, UiTestApiCalls.coldStartGets.get())
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        waitForText("찜한 연주가 없습니다")
        compose.waitUntil(10_000) { UiTestApiCalls.coldStartGets.get() == 2 }
        openMy()
        compose.waitUntil(10_000) { UiTestApiCalls.profileGets.get() == 4 }
        // Without relaunching: no keyword, no pending text, the existing A/B button is back (L-1 fixed).
        compose.waitUntil(10_000) { inCard("연주 취향 찾기", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        inCard("취향 분석\n준비 중", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(0)
        TasteKeyword.entries.forEach { inCard(it.label, TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(0) }
        screenshot("classicfy_4c5_c2_my_after_last_unlike")
        Thread.sleep(500)
        compose.waitForIdle()
        assertEquals("MY entry reads the profile only", 2, UiTestApiCalls.coldStartGets.get())

        // The button opens the existing A/B comparison of the era.
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        waitForText("선택 완료")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        screenshot("classicfy_4c5_c3_ab_from_my")
    }

    /**
     * L-1 boundaries: the last unlike of an era with an A/B record reads nothing and keeps the A/B
     * taste; a failed read keeps the earlier state and is not retried.
     */
    @Test fun lastUnlikeKeepsAnAbEraAndAFailedStatusReadKeepsTheEarlierState() {
        UiTestProfile.completedEras = setOf(EraGroupDto.ROMANTIC_IMPRESSIONIST)
        UiTestProfile.selected = mapOf(EraGroupDto.ROMANTIC_IMPRESSIONIST to "performance_206")
        UiTestProfile.likedAtStart = listOf("performance_5755", "performance_3104")
        UiTestProfile.analyses = mapOf(gilels, arrau)
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf("차분한", null, null),
            listOf("역동적인", null, "부드러운"))
        startAtHome()
        openMy()
        compose.waitUntil(10_000) { inCard("역동적인", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        inCard("차분한", TasteEraGroup.CLASSICAL).assertCountEquals(1)
        assertEquals(1, UiTestApiCalls.coldStartGets.get())

        // Newest first: the romantic like goes, the era keeps its A/B selection: no read.
        compose.onNodeWithText("취향").performClick()
        waitForText("찜한 연주 2개")
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        waitForText("찜한 연주 1개")
        Thread.sleep(500)
        compose.waitForIdle()
        assertEquals("A/B era: no Cold Start read", 1, UiTestApiCalls.coldStartGets.get())

        // The classical era's last like goes while the status read fails: one attempt, no retry.
        UiTestProfile.failColdStartGets = true
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        waitForText("찜한 연주가 없습니다")
        compose.waitUntil(10_000) { UiTestApiCalls.coldStartGets.get() == 2 }
        openMy()
        compose.waitUntil(10_000) { UiTestApiCalls.profileGets.get() == 2 }
        // Romantic: the A/B taste stays, no A/B button.
        compose.waitUntil(10_000) { inCard("부드러운", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        inCard("연주 취향 찾기", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(0)
        // Classical: the earlier state stays; no button is made up without the Backend's answer.
        inCard("연주 취향 찾기", TasteEraGroup.CLASSICAL).assertCountEquals(0)
        screenshot("classicfy_4c5_f1_status_read_failed")
        Thread.sleep(1_000)
        compose.waitForIdle()
        assertEquals("no retry", 2, UiTestApiCalls.coldStartGets.get())
    }

    /** A status read still in flight at sign-out never reaches the next account. */
    @Test fun aLateStatusReadIsIgnoredAfterSwitchingAccounts() {
        UiTestProfile.likedAtStart = listOf("performance_3104")
        UiTestProfile.analyses = mapOf(gilels)
        UiTestProfile.otherUserCompletedEras = setOf(EraGroupDto.BAROQUE)
        startAtHome()
        compose.onNodeWithText("취향").performClick()
        waitForText("찜한 연주 1개")
        UiTestProfile.coldStartGetDelayMs = 4_000
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        compose.waitUntil(10_000) { UiTestApiCalls.coldStartGets.get() == 2 }
        UiTestProfile.coldStartGetDelayMs = 0
        openMy()
        compose.onNodeWithText("로그아웃").performClick()
        waitForText("로그인")
        compose.onNodeWithContentDescription("이메일").performTextInput("second.listener@example.test")
        compose.onNodeWithContentDescription("비밀번호").performTextInput(UI_TEST_PASSWORD)
        compose.onNodeWithText("로그인").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("MY").fetchSemanticsNodes().isNotEmpty() }
        openMy()
        Thread.sleep(5_000)
        compose.waitForIdle()
        // The second account's own state: baroque completed (pending), the others can start.
        inCard("취향 분석\n준비 중", TasteEraGroup.BAROQUE).assertCountEquals(1)
        inCard("연주 취향 찾기", TasteEraGroup.BAROQUE).assertCountEquals(0)
        inCard("연주 취향 찾기", TasteEraGroup.CLASSICAL).assertCountEquals(1)
        inCard("연주 취향 찾기", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(1)
        assertEquals("sign-in read of the second account only", 3, UiTestApiCalls.coldStartGets.get())
    }

    /** Scenario D: a failed A/B detail, a failed profile read and a malformed eraKeyword in one session. */
    @Test fun failuresKeepTheEarlierStateAndAMalformedKeywordFallsBackToPending() {
        UiTestProfile.completedEras = setOf(EraGroupDto.ROMANTIC_IMPRESSIONIST)
        UiTestProfile.selected = mapOf(EraGroupDto.ROMANTIC_IMPRESSIONIST to "performance_206")
        UiTestProfile.failPerformanceIds = setOf("performance_206")
        UiTestProfile.analyses = mapOf("performance_206" to (features(0.2, 0.2, 0.2, 0.2, 0.2) to
            PerformanceKeywordsDto("역동적인", "밀당하는", "부드러운")))
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf(null, null, null),
            listOf("역동적인", "밀당하는", "부드러운"))
        startAtHome()
        openMy()
        compose.waitUntil(10_000) { inCard("밀당하는", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }

        // The selection's detail fails: the row stays, without a position and outside the counts.
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        waitForTag("taste_performance_performance_206")
        compose.waitUntil(10_000) { (UiTestApiCalls.performanceGets["performance_206"] ?: 0) >= 1 }
        compose.waitForIdle()
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 0개 | 차분한 연주 0개")
        listOf(TasteKeyword.CALM, TasteKeyword.DYNAMIC).forEach { color ->
            assertTrue(runCatching { indicator("TEMPO", color.color) }.isFailure)
        }
        screenshot("classicfy_4c5_d1_ab_detail_failed")
        // Not cached: the next entry asks again (no automatic retry in between).
        UiTestProfile.failPerformanceIds = emptySet()
        val failedReads = UiTestApiCalls.performanceGets["performance_206"] ?: 0
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        compose.waitUntil(10_000) { (UiTestApiCalls.performanceGets["performance_206"] ?: 0) == failedReads + 1 }
        compose.waitUntil(10_000) { runCatching { indicator("TEMPO", TasteKeyword.DYNAMIC.color) }.isSuccess }
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 1개 | 차분한 연주 0개")

        // A failed profile read keeps the shown keywords (no new message).
        UiTestProfile.failProfileGets = true
        UiTestProfile.eraKeyword = null
        compose.onNodeWithContentDescription("뒤로가기").performClick() // this MY entry also reads (fails)
        waitForText("마이 페이지")
        Thread.sleep(500)
        val before = UiTestApiCalls.profileGets.get()
        compose.onNodeWithText("홈").performClick()
        openMy()
        compose.waitUntil(10_000) { UiTestApiCalls.profileGets.get() == before + 1 }
        compose.waitForIdle()
        inCard("밀당하는", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(1)

        // A malformed eraKeyword is not shown: the existing pending card.
        UiTestProfile.failProfileGets = false
        UiTestProfile.eraKeyword = listOf(listOf("밀당하는", null, null))
        compose.onNodeWithText("홈").performClick()
        openMy()
        compose.waitUntil(10_000) { inCard("취향 분석\n준비 중", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        TasteKeyword.entries.forEach { inCard(it.label, TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(0) }
        screenshot("classicfy_4c5_d2_my_malformed_pending")
    }

    /**
     * Scenarios B and E: a second account sees none of the first one's keywords, likes or A/B
     * records, also when the first account's profile answer arrives late; signing back in restores
     * the first account from the server.
     */
    @Test fun anotherAccountStartsCleanAndTheFirstIsRestoredAfterSigningBackIn() {
        UiTestProfile.likedAtStart = listOf("performance_5755", "performance_3104")
        UiTestProfile.completedEras = setOf(EraGroupDto.CLASSICAL_TRANSITION)
        UiTestProfile.selected = mapOf(EraGroupDto.CLASSICAL_TRANSITION to "performance_5755")
        UiTestProfile.analyses = mapOf(gilels, arrau)
        UiTestProfile.eraKeyword = listOf(listOf(null, null, null), listOf(null, null, null),
            listOf("역동적인", null, "부드러운"))
        UiTestProfile.otherUserCompletedEras = setOf(EraGroupDto.BAROQUE)
        startAtHome()
        openMy()
        compose.waitUntil(10_000) { inCard("부드러운", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        waitForTag("taste_performance_performance_5755")
        compose.onAllNodesWithTag("taste_performance_performance_5755").assertCountEquals(1) // A/B + like once
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        waitForText("마이 페이지")

        // The first account's next profile answer is slow; sign out while it is on its way.
        UiTestProfile.profileGetDelayMs = 4_000
        UiTestProfile.eraKeyword = listOf(listOf("차분한", "정석적인", "또렷한"), listOf(null, null, null),
            listOf("차분한", "정석적인", "또렷한"))
        compose.onNodeWithText("홈").performClick()
        openMy()
        compose.onNodeWithText("로그아웃").performClick()
        UiTestProfile.profileGetDelayMs = 0
        waitForText("로그인")
        compose.onNodeWithContentDescription("이메일").performTextInput("second.listener@example.test")
        compose.onNodeWithContentDescription("비밀번호").performTextInput(UI_TEST_PASSWORD)
        compose.onNodeWithText("로그인").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("MY").fetchSemanticsNodes().isNotEmpty() }
        openMy()
        Thread.sleep(5_000) // past the first account's late answer
        compose.waitForIdle()
        TasteEraGroup.activeEntries.forEach { era ->
            TasteKeyword.entries.forEach { inCard(it.label, era).assertCountEquals(0) }
        }
        inCard("취향 분석\n준비 중", TasteEraGroup.BAROQUE).assertCountEquals(1)
        inCard("연주 취향 찾기", TasteEraGroup.CLASSICAL).assertCountEquals(1)
        inCard("연주 취향 찾기", TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertCountEquals(1)
        screenshot("classicfy_4c5_e1_second_account_my")
        compose.onNodeWithText("취향").performClick()
        waitForText("찜한 연주가 없습니다")
        compose.onAllNodesWithText("Emil Gilels").assertCountEquals(0)

        // Back to the first account: likes, A/B record and keywords come back from the server.
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("로그아웃").performClick()
        startAgainAtHomeAfterLogout()
        openMy()
        compose.waitUntil(10_000) { inCard("정석적인", TasteEraGroup.ROMANTIC_IMPRESSIONIST).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        waitForTag("taste_performance_performance_5755")
        compose.onAllNodesWithTag("taste_performance_performance_5755").assertCountEquals(1)
        screenshot("classicfy_4c5_b1_first_account_restored")
    }

    private fun startAgainAtHomeAfterLogout() {
        waitForText("개발용 · 홈 바로가기", 15_000)
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
    }
}
