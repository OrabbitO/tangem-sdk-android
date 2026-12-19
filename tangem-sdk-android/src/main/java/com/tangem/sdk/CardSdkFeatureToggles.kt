package com.tangem.sdk

class CardSdkFeatureToggles(
    val isNewUserCodeUiEnabled: Boolean = false,
    /** Once enabled, must never be disabled: codes set with edge spaces could not be entered anymore. */
    val isAccessCodeEdgeSpacesEnabled: Boolean = false,
    val isAccessCodeScreensEnabled: () -> Boolean = { isNewUserCodeUiEnabled },
    val isForgotAccessCodeEnabled: () -> Boolean = { isNewUserCodeUiEnabled },
)