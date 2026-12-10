package com.tangem.sdk.ui.widget

import android.content.Context
import androidx.annotation.StringRes
import com.tangem.common.UserCodeType
import com.tangem.sdk.R

@StringRes
internal fun UserCodeType.nameResId(): Int = when (this) {
    UserCodeType.AccessCode -> R.string.pin1
    UserCodeType.Passcode -> R.string.pin2
}

/** Builds titles like "Enter access code" the same way as the iOS SDK: the code name starts lowercase. */
internal fun Context.userCodeTitle(@StringRes formatResId: Int, type: UserCodeType): String {
    val name = getString(type.nameResId())
    return getString(formatResId, name.replaceFirstChar { it.lowercase(resources.configuration.locales[0]) })
}