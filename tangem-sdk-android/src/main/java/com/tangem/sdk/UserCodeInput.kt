package com.tangem.sdk

import com.tangem.common.UserCodeType

internal const val USER_CODE_MIN_LENGTH = 4

internal fun normalizeUserCode(code: String, type: UserCodeType, keepAccessCodeEdgeSpaces: Boolean): String {
    return if (type == UserCodeType.AccessCode && keepAccessCodeEdgeSpaces) code else code.trim()
}

internal fun String.hasEdgeSpaces(): Boolean = isNotEmpty() && (first().isWhitespace() || last().isWhitespace())

internal fun String.isLongEnoughUserCode(): Boolean = isNotBlank() && length >= USER_CODE_MIN_LENGTH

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