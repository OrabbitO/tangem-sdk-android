package com.tangem.sdk

import com.tangem.common.UserCodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserCodeInputTest {

    @Test
    fun `access code keeps edge spaces when they are kept`() {
        assertEquals(" 1234 ", normalizeUserCode(" 1234 ", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = true))
    }

    @Test
    fun `access code is trimmed when edge spaces are not kept`() {
        assertEquals("1234", normalizeUserCode(" 1234 ", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = false))
    }

    @Test
    fun `passcode is always trimmed`() {
        assertEquals("1234", normalizeUserCode(" 1234 ", UserCodeType.Passcode, keepAccessCodeEdgeSpaces = true))
        assertEquals("1234", normalizeUserCode(" 1234 ", UserCodeType.Passcode, keepAccessCodeEdgeSpaces = false))
    }

    @Test
    fun `space inside the code is kept either way`() {
        assertEquals("12 34", normalizeUserCode("12 34", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = false))
        assertEquals("12 34", normalizeUserCode("12 34", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = true))
    }

    @Test
    fun `edge spaces are found at the start or the end only`() {
        assertTrue(" 1234".hasEdgeSpaces())
        assertTrue("1234 ".hasEdgeSpaces())
        assertTrue(" ".hasEdgeSpaces())
        assertFalse("12 34".hasEdgeSpaces())
        assertFalse("1234".hasEdgeSpaces())
        assertFalse("".hasEdgeSpaces())
    }

    @Test
    fun `code of any length can be submitted`() {
        assertTrue("1".isSubmittableUserCode())
        assertTrue("12345".isSubmittableUserCode())
    }

    @Test
    fun `empty code cannot be submitted`() {
        assertFalse("".isSubmittableUserCode())
    }

    @Test
    fun `code of spaces only cannot be submitted`() {
        val code = normalizeUserCode("    ", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = true)
        assertFalse(code.isSubmittableUserCode())
    }
}