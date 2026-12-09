package com.tangem.sdk

import com.tangem.common.UserCodeType

internal enum class ForgotButton { Hidden, Reset, Unavailable }

internal class UserCodeFlowVariants(private val featureToggles: CardSdkFeatureToggles) {

    @Volatile
    private var isAccessCodeScreensOn: Boolean? = null

    @Volatile
    private var isForgotAccessCodeOn: Boolean? = null

    @Volatile
    private var isReadCardRecoveryAllowed: Boolean = true

    @Volatile
    private var isCodeResetInProgress: Boolean = false

    val isAccessCodeScreensEnabled: Boolean
        get() = isAccessCodeScreensOn
            ?: read(featureToggles.isAccessCodeScreensEnabled).also { isAccessCodeScreensOn = it }

    val isForgotAccessCodeEnabled: Boolean
        get() = isForgotAccessCodeOn
            ?: read(featureToggles.isForgotAccessCodeEnabled).also { isForgotAccessCodeOn = it }

    fun forgotButton(type: UserCodeType, isCardResettable: Boolean): ForgotButton = when {
        !isCardResettable -> ForgotButton.Hidden
        type == UserCodeType.AccessCode && featureToggles.isNewUserCodeUiEnabled && !isReadCardRecoveryAllowed ->
            ForgotButton.Unavailable
        else -> ForgotButton.Reset
    }

    fun onCardRead(isRecoveryAllowed: Boolean) {
        if (isCodeResetInProgress) return
        isReadCardRecoveryAllowed = isRecoveryAllowed
    }

    fun onFlowFinished() {
        if (isCodeResetInProgress) return
        isAccessCodeScreensOn = null
        isForgotAccessCodeOn = null
        isReadCardRecoveryAllowed = true
    }

    fun onCodeResetStarted() {
        isCodeResetInProgress = true
    }

    fun onCodeResetFinished() {
        isCodeResetInProgress = false
    }

    private fun read(isEnabled: () -> Boolean): Boolean = featureToggles.isNewUserCodeUiEnabled && isEnabled()
}