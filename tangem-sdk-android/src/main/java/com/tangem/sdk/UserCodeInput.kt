package com.tangem.sdk

import com.tangem.common.UserCodeType

internal fun normalizeUserCode(code: String, type: UserCodeType, keepAccessCodeEdgeSpaces: Boolean): String {
    return if (type == UserCodeType.AccessCode && keepAccessCodeEdgeSpaces) code else code.trim()
}

internal fun String.hasEdgeSpaces(): Boolean = isNotEmpty() && (first().isWhitespace() || last().isWhitespace())

// the minimum length applies only when a code is created or changed: a card may hold a shorter one
internal fun String.isSubmittableUserCode(): Boolean = isNotBlank()

/**
 * A new access code with edge spaces is held back once with a warning. Tapping Continue again with the same code lets it
 * through, changing the code asks again.
 */
internal class NewCodeEdgeSpacesCheck(private val isEnabled: Boolean) {

    private var warnedCode: String? = null

    fun needsWarning(type: UserCodeType, code: String): Boolean {
        val isApplicable = isEnabled && type == UserCodeType.AccessCode
        if (!isApplicable || !code.hasEdgeSpaces() || code == warnedCode) return false
        warnedCode = code
        return true
    }

    /** Returns true when the warning shown for the previous code no longer applies. */
    fun onCodeChanged(code: String): Boolean {
        if (code == warnedCode) return false
        warnedCode = null
        return true
    }

    fun reset() {
        warnedCode = null
    }
}