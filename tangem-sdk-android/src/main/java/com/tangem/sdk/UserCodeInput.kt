package com.tangem.sdk

import com.tangem.common.UserCodeType

/**
 * Returns the user code to send to the card: the access code keeps its edge spaces when [keepAccessCodeEdgeSpaces] is
 * on, any other code is trimmed.
 */
internal fun normalizeUserCode(code: String, type: UserCodeType, keepAccessCodeEdgeSpaces: Boolean): String {
    return if (type == UserCodeType.AccessCode && keepAccessCodeEdgeSpaces) code else code.trim()
}

/** Whether the code starts or ends with a space, which the user can't see in a password field. */
internal fun String.hasEdgeSpaces(): Boolean = isNotEmpty() && (first().isWhitespace() || last().isWhitespace())