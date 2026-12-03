package com.classicfy.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test

class ColdStartUnsureRotationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun unsureAssignmentSurvivesActivityRecreation() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("로그인").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("이메일").performTextInput(UI_TEST_EMAIL)
        compose.onNodeWithContentDescription("비밀번호").performTextInput(UI_TEST_PASSWORD)
        compose.onNodeWithText("로그인").performClick()
        compose.onNodeWithText("잘 모르겠어요").performClick()
        compose.onNodeWithText("선택 완료").performClick()
        val titles = listOf("Partita No. 4", "Piano Sonata No. 2", "10 Preludes")
        compose.waitUntil(15_000) {
            titles.any { compose.onAllNodesWithText(it, substring = true)
                .fetchSemanticsNodes().isNotEmpty() }
        }
        val selectedTitle = titles.single { compose.onAllNodesWithText(it, substring = true)
            .fetchSemanticsNodes().isNotEmpty() }
        val before = compose.activity
        try {
            compose.runOnUiThread {
                compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            compose.waitUntil(15_000) { compose.activity !== before }
            assertNotSame(before, compose.activity)
            compose.onNodeWithText("잘 모르겠어요").assertExists()
            compose.onNodeWithText(selectedTitle, substring = true).assertExists()
        } finally {
            compose.runOnUiThread {
                compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }
}
