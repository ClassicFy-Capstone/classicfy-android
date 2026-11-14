package com.classicfy.app.ui.screen.my

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountValidationTest {
    @Test fun nicknameOnlyKeepsPasswordOptional() {
        assertEquals(AccountValidation.VALID, validateAccountChanges("새 이름", "", ""))
    }

    @Test fun passwordOnlyAndCombinedChangesAreValid() {
        assertEquals(AccountValidation.VALID, validateAccountChanges("기존 이름", "newpass", "newpass"))
        assertEquals(AccountValidation.VALID, validateAccountChanges("새 이름", "newpass", "newpass"))
    }

    @Test fun invalidInputsAreRejected() {
        assertEquals(AccountValidation.EMPTY_NICKNAME, validateAccountChanges("  ", "", ""))
        assertEquals(AccountValidation.INCOMPLETE_PASSWORD, validateAccountChanges("이름", "newpass", ""))
        assertEquals(AccountValidation.INCOMPLETE_PASSWORD, validateAccountChanges("이름", "", "newpass"))
        assertEquals(AccountValidation.SHORT_PASSWORD, validateAccountChanges("이름", "123", "123"))
        assertEquals(AccountValidation.PASSWORD_MISMATCH, validateAccountChanges("이름", "newpass", "different"))
    }
}
