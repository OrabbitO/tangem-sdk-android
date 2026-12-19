package com.tangem.sdk

import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemError
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetUnavailableReason

internal sealed interface ForgotButton {
    data object Hidden : ForgotButton
    data object Reset : ForgotButton
    data class Unavailable(val reason: ResetUnavailableReason) : ForgotButton
}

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
            ForgotButton.Unavailable(ResetUnavailableReason.RecoveryDisabled)
        else -> ForgotButton.Reset
    }

    fun isCodeResetUnavailable(error: TangemError): Boolean = resetUnavailableReason(error) != null

    fun resetUnavailableReason(error: TangemError): ResetUnavailableReason? {
        val isFirstResetScan = resetCodeType == UserCodeType.AccessCode &&
            resetStep == ResetPinService.State.NeedScanResetCard &&
            isAccessCodeScreensEnabled
        return if (isFirstResetScan) error.toResetUnavailableReason() else null
    }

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
        !isCardResettable -> ForgotButton.Unavailable(ResetUnavailableReason.NoBackup)
        !isReadCardRecoveryAllowed -> ForgotButton.Unavailable(ResetUnavailableReason.RecoveryDisabled)
        else -> ForgotButton.Reset
    }

    private fun TangemError.toResetUnavailableReason(): ResetUnavailableReason? = when (this) {
        is TangemSdkError.NoActiveBackup, is TangemSdkError.NotSupportedFirmwareVersion -> {
            ResetUnavailableReason.NoBackup
        }
        is TangemSdkError.UserCodeRecoveryDisabled -> ResetUnavailableReason.RecoveryDisabled
        else -> null
    }

    private fun read(isEnabled: () -> Boolean): Boolean = featureToggles.isNewUserCodeUiEnabled && isEnabled()
}