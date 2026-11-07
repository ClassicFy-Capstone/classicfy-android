package com.classicfy.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.classicfy.app.ui.screen.my.AccountManagementScreen
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
                AccountManagementScreen("기존 이름", "classicfy", { backs++ }, { _, _ -> saves++ })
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
                })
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
}
