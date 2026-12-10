package com.tangem.sdk

import com.tangem.common.UserCodeType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewCodeEdgeSpacesCheckTest {

    private val check = NewCodeEdgeSpacesCheck(isEnabled = true)

    @Test
    fun `GIVEN code with edge spaces WHEN first tap THEN warning is needed`() {
        assertTrue(check.needsWarning(UserCodeType.AccessCode, " 1234"))
    }

    @Test
    fun `GIVEN warned code WHEN second tap with the same code THEN it goes through`() {
        check.needsWarning(UserCodeType.AccessCode, " 1234")
        check.onCodeChanged(" 1234")

        assertFalse(check.needsWarning(UserCodeType.AccessCode, " 1234"))
    }

    @Test
    fun `GIVEN warned code WHEN code changed THEN warning is needed again`() {
        check.needsWarning(UserCodeType.AccessCode, " 1234")

        assertTrue(check.onCodeChanged("1234 "))
        assertTrue(check.needsWarning(UserCodeType.AccessCode, "1234 "))
    }

    @Test
    fun `GIVEN warned code WHEN reset THEN warning is needed again`() {
        check.needsWarning(UserCodeType.AccessCode, " 1234")
        check.reset()

        assertTrue(check.needsWarning(UserCodeType.AccessCode, " 1234"))
    }

    @Test
    fun `GIVEN code without edge spaces WHEN tap THEN no warning`() {
        assertFalse(check.needsWarning(UserCodeType.AccessCode, "12 34"))
    }

    @Test
    fun `GIVEN passcode with edge spaces WHEN tap THEN no warning`() {
        assertFalse(check.needsWarning(UserCodeType.Passcode, " 1234"))
    }

    @Test
    fun `GIVEN disabled check WHEN tap with edge spaces THEN no warning`() {
        assertFalse(NewCodeEdgeSpacesCheck(isEnabled = false).needsWarning(UserCodeType.AccessCode, " 1234"))
    }
}