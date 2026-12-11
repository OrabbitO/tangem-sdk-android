package com.tangem.sdk

import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemError
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetPinService

internal enum class ForgotButton { Hidden, Reset, Unavailable }

internal class UserCodeFlowVariants(private val featureToggles: CardSdkFeatureToggles) {

    @Volatile
    private var isAccessCodeScreensOn: Boolean? = null

    @Volatile
    private var isForgotAccessCodeOn: Boolean? = null

    @Volatile
    private var isReadCardRecoveryAllowed: Boolean = true

    @Volatile
    private var isCardRead: Boolean = false

    @Volatile
    private var resetCodeType: UserCodeType? = null

    @Volatile
    private var resetStep: ResetPinService.State? = null

    private val isCodeResetInProgress: Boolean
        get() = resetCodeType != null

    val isAccessCodeScreensEnabled: Boolean
        get() = isAccessCodeScreensOn
            ?: read(featureToggles.isAccessCodeScreensEnabled).also { isAccessCodeScreensOn = it }

    val isForgotAccessCodeEnabled: Boolean
        get() = isForgotAccessCodeOn
            ?: read(featureToggles.isForgotAccessCodeEnabled).also { isForgotAccessCodeOn = it }

    fun forgotButton(type: UserCodeType, isCardResettable: Boolean): ForgotButton = when {
        type == UserCodeType.AccessCode && isAccessCodeScreensEnabled -> alwaysShownForgotButton(isCardResettable)
        !isCardResettable -> ForgotButton.Hidden
        type == UserCodeType.AccessCode && featureToggles.isNewUserCodeUiEnabled && !isReadCardRecoveryAllowed ->
            ForgotButton.Unavailable
        else -> ForgotButton.Reset
    }

    fun isCodeResetUnavailable(error: TangemError): Boolean = resetCodeType == UserCodeType.AccessCode &&
        resetStep == ResetPinService.State.NeedScanResetCard &&
        isAccessCodeScreensEnabled &&
        error.isNotResettableCardError()

    fun onCardRead(isRecoveryAllowed: Boolean) {
        if (isCodeResetInProgress) return
        isCardRead = true
        isReadCardRecoveryAllowed = isRecoveryAllowed
    }

    fun onFlowFinished() {
        if (isCodeResetInProgress) return
        isAccessCodeScreensOn = null
        isForgotAccessCodeOn = null
        isCardRead = false
        isReadCardRecoveryAllowed = true
    }

    fun onCodeResetStarted(type: UserCodeType) {
        resetCodeType = type
        resetStep = null
    }

    fun onCodeResetStepChanged(step: ResetPinService.State) {
        resetStep = step
    }

    fun onCodeResetFinished() {
        resetCodeType = null
        resetStep = null
    }

    private fun alwaysShownForgotButton(isCardResettable: Boolean): ForgotButton = when {
        !isCardRead -> ForgotButton.Reset
        isCardResettable && isReadCardRecoveryAllowed -> ForgotButton.Reset
        else -> ForgotButton.Unavailable
    }

    private fun TangemError.isNotResettableCardError(): Boolean = this is TangemSdkError.NoActiveBackup ||
        this is TangemSdkError.UserCodeRecoveryDisabled ||
        this is TangemSdkError.NotSupportedFirmwareVersion

    private fun read(isEnabled: () -> Boolean): Boolean = featureToggles.isNewUserCodeUiEnabled && isEnabled()
}