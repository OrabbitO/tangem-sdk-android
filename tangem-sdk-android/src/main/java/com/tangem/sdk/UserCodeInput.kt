package com.tangem.sdk

import com.tangem.common.UserCodeType

internal const val USER_CODE_MIN_LENGTH = 4

internal fun normalizeUserCode(code: String, type: UserCodeType, keepAccessCodeEdgeSpaces: Boolean): String {
    return if (type == UserCodeType.AccessCode && keepAccessCodeEdgeSpaces) code else code.trim()
}

internal fun String.hasEdgeSpaces(): Boolean = isNotEmpty() && (first().isWhitespace() || last().isWhitespace())

internal fun String.isLongEnoughUserCode(): Boolean = isNotBlank() && length >= USER_CODE_MIN_LENGTH