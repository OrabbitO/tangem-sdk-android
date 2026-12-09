package com.tangem.sdk

import com.tangem.common.UserCodeType

internal fun normalizeUserCode(code: String, type: UserCodeType, keepAccessCodeEdgeSpaces: Boolean): String {
    return if (type == UserCodeType.AccessCode && keepAccessCodeEdgeSpaces) code else code.trim()
}

internal fun String.hasEdgeSpaces(): Boolean = isNotEmpty() && (first().isWhitespace() || last().isWhitespace())