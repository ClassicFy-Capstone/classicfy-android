package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.classicfy.app.ui.screen.my.AccountManagementScreen
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountManagementScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun nicknameOnlySaveReturnsTheNicknameAndKeepsPassword() {
        var savedNickname: String? = null
        var savedPassword: String? = "unchanged"
        compose.setContent {
            ClassicFyTheme {
                AccountManagementScreen("기존 이름", "classicfy", {}, { nickname, password ->
                    savedNickname = nickname
                    savedPassword = password
                })
            }
        }
        compose.onNodeWithText("회원정보 관리").assertIsDisplayed()
        compose.onNodeWithTag("account_id").assertTextContains("classicfy")
        compose.onNodeWithTag("account_nickname").performTextReplacement("새 이름")
        compose.onNodeWithTag("account_save").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("새 이름", savedNickname)
            assertNull(savedPassword)
        }
    }

    @Test fun invalidPasswordDoesNotSaveAndBackDiscardsDraft() {
        var saves = 0
        var backs = 0
        compose.setContent {
            ClassicFyTheme {
                AccountManagementScreen("기존 이름", "classicfy", { backs++ }, { _, _ -> saves++ },
                    passwordChangeEnabled = true)
            }
        }
        compose.onNodeWithTag("account_new_password").performScrollTo()
            .performTextReplacement("1234")
        compose.onNodeWithTag("account_confirmation").performScrollTo()
            .performTextReplacement("xxxx")
        compose.onNodeWithTag("account_save").performScrollTo().performClick()
        compose.onNodeWithText("비밀번호가 일치하지 않습니다").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, saves) }
        compose.onNodeWithTag("account_back").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(0, saves)
        }
    }

    @Test fun passwordOnlySaveSendsNewPassword() {
        var savedNickname: String? = null
        var savedPassword: String? = null
        compose.setContent {
            ClassicFyTheme {
                AccountManagementScreen("기존 이름", "classicfy", {}, { nickname, password ->
                    savedNickname = nickname
                    savedPassword = password
                }, passwordChangeEnabled = true)
            }
        }
        compose.onNodeWithTag("account_new_password").performScrollTo()
            .performTextReplacement("newpass")
        compose.onNodeWithTag("account_confirmation").performScrollTo()
            .performTextReplacement("newpass")
        compose.onNodeWithTag("account_save").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("기존 이름", savedNickname)
            assertEquals("newpass", savedPassword)
        }
    }

    @Test fun headerIsOneRowAndCreditsKeepTheOriginalDialog() {
        compose.setContent {
            ClassicFyTheme {
                AccountManagementScreen("기존 이름", "classicfy", {}, { _, _ -> })
            }
        }
        val back = compose.onNodeWithTag("account_back").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("회원정보 관리").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(back.center.y - title.center.y) < 2f)
        assertTrue(title.left >= back.right)
        val save = compose.onNodeWithTag("account_save").fetchSemanticsNode().boundsInRoot
        val credits = compose.onNodeWithTag("account_data_credits")
        assertTrue(credits.fetchSemanticsNode().boundsInRoot.top > save.bottom)
        credits.performScrollTo().performClick()
        compose.onNodeWithText("ATEPP 1.2 · ISMIR 2022", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("닫기").performClick()
        compose.onAllNodesWithText("ATEPP 1.2 · ISMIR 2022", substring = true)
            .assertCountEquals(0)
    }

    @Test fun creditsRemainReachableOnShortScreen() {
        compose.setContent {
            ClassicFyTheme {
                Box(Modifier.width(320.dp).height(480.dp)) {
                    AccountManagementScreen("기존 이름", "classicfy", {}, { _, _ -> })
                }
            }
        }
        compose.onNodeWithTag("account_save").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("account_data_credits").performScrollTo().assertIsDisplayed()
    }
}
