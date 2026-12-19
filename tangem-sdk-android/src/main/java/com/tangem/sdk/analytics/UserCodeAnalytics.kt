package com.tangem.sdk.analytics

import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemError
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Button
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.InputMethod
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetUnavailableReason
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.SavePasswordTrigger
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Screen
import com.tangem.sdk.passwordmanager.AccessCodeSaveResult
import com.tangem.sdk.postUI

internal class UserCodeAnalytics(
    private val onEvent: ((CardSdkAnalyticsEvent) -> Unit)?,
    private val runOnMain: (() -> Unit) -> Unit = { action -> postUI(func = action) },
) {

    private val attempts = AccessCodeAttemptTracker()

    private var isResetCodesCanceled = false

    fun onScreenOpened(screen: Screen) {
        if (screen == Screen.EnterAccessCode && attempts.hasRejectedAttempts) return
        send(CardSdkAnalyticsEvent.ScreenOpened(screen))
    }

    fun onButtonTapped(button: Button, screen: Screen) {
        send(CardSdkAnalyticsEvent.ButtonTapped(button, screen))
    }

    fun onAccessCodeSubmitted(inputMethod: InputMethod) {
        attempts.submit(inputMethod)
        send(CardSdkAnalyticsEvent.AccessCodeSubmitted(inputMethod))
    }

    fun onEnterAccessCodeClosed() {
        attempts.reset()
        send(CardSdkAnalyticsEvent.ButtonTapped(Button.Close, Screen.EnterAccessCode))
    }

    fun onResetCodesStarted() {
        attempts.reset()
        isResetCodesCanceled = false
        send(CardSdkAnalyticsEvent.ResetCodesStarted)
    }

    fun onResetCodesCanceled(screen: Screen) {
        if (isResetCodesCanceled) return
        isResetCodesCanceled = true
        send(CardSdkAnalyticsEvent.ResetCodesCanceled(screen))
    }

    fun onResetCodesScanFailed(state: ResetPinService.State, error: TangemError) = runOnMain {
        state.toResetCodesScanScreen()?.let { screen ->
            if (error is TangemSdkError.UserCancelled) {
                onResetCodesCanceled(screen)
            } else {
                send(CardSdkAnalyticsEvent.ResetCodesScanFailed(screen, error.code))
            }
        }
    }

    fun onResetCodesUnavailable(reason: ResetUnavailableReason) = runOnMain {
        send(CardSdkAnalyticsEvent.ResetCodesUnavailable(reason))
    }

    fun onSavePasswordAnswered(trigger: SavePasswordTrigger, result: AccessCodeSaveResult) {
        if (result == AccessCodeSaveResult.NotShown) return
        send(CardSdkAnalyticsEvent.SavePasswordRequested(trigger, result))
    }

    fun onUserCodeRejected(type: UserCodeType) = runOnMain {
        if (type != UserCodeType.AccessCode) return@runOnMain
        attempts.reject()?.let { attempt -> send(CardSdkAnalyticsEvent.AccessCodeRejected(attempt)) }
    }

    fun onAccessCodeAccepted() = runOnMain {
        attempts.accept()?.let { attempt ->
            send(CardSdkAnalyticsEvent.AccessCodeAccepted(attempt.number, attempt.inputMethod))
        }
    }

    fun onFlowFinished() = runOnMain(attempts::reset)

    private fun send(event: CardSdkAnalyticsEvent) {
        onEvent?.invoke(event)
    }
}

internal fun ResetPinService.State.toResetCodesScanScreen(): Screen? = when (this) {
    ResetPinService.State.NeedScanResetCard -> Screen.ResetCodesScanTarget
    ResetPinService.State.NeedScanConfirmationCard -> Screen.ResetCodesScanBackup
    ResetPinService.State.NeedWriteResetCard -> Screen.ResetCodesScanTargetAgain
    ResetPinService.State.NeedCode, ResetPinService.State.Finished -> null
}