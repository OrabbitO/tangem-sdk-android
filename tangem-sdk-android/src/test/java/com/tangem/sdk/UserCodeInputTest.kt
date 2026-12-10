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
    fun `code of 4 characters is long enough`() {
        assertTrue("1234".isLongEnoughUserCode())
        assertTrue("12345".isLongEnoughUserCode())
    }

    @Test
    fun `code shorter than 4 characters is not long enough`() {
        assertFalse("".isLongEnoughUserCode())
        assertFalse("123".isLongEnoughUserCode())
    }

    @Test
    fun `trimmed edge spaces do not count towards the length`() {
        val code = normalizeUserCode(" 123 ", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = false)
        assertFalse(code.isLongEnoughUserCode())
    }

    @Test
    fun `kept edge spaces count towards the length`() {
        val code = normalizeUserCode(" 123", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = true)
        assertTrue(code.isLongEnoughUserCode())
    }

    @Test
    fun `code of spaces only is not long enough`() {
        val code = normalizeUserCode("    ", UserCodeType.AccessCode, keepAccessCodeEdgeSpaces = true)
        assertFalse(code.isLongEnoughUserCode())
    }
}