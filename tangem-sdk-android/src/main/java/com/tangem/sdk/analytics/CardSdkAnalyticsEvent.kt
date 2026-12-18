package com.tangem.sdk.analytics

import com.tangem.sdk.passwordmanager.AccessCodeSaveResult

sealed interface CardSdkAnalyticsEvent {

    data class ScreenOpened(val screen: Screen) : CardSdkAnalyticsEvent

    data class ButtonTapped(val button: Button, val screen: Screen) : CardSdkAnalyticsEvent

    data class AccessCodeSubmitted(val inputMethod: InputMethod) : CardSdkAnalyticsEvent

    data class AccessCodeRejected(val attempt: Int) : CardSdkAnalyticsEvent

    data class AccessCodeAccepted(val attempt: Int, val inputMethod: InputMethod) : CardSdkAnalyticsEvent

    data object ResetCodesStarted : CardSdkAnalyticsEvent

    data class ResetCodesScanFailed(val screen: Screen, val errorCode: Int) : CardSdkAnalyticsEvent

    data class ResetCodesCanceled(val screen: Screen) : CardSdkAnalyticsEvent

    data class ResetCodesUnavailable(val reason: ResetUnavailableReason) : CardSdkAnalyticsEvent

    data class SavePasswordRequested(
        val trigger: SavePasswordTrigger,
        val result: AccessCodeSaveResult,
    ) : CardSdkAnalyticsEvent

    enum class Screen {
        EnterAccessCode,
        AlreadyActivated,
        ChangeAccessCodeNewCode,
        ResetCodesIntro,
        ResetCodesNewCode,
        ResetCodesScanTarget,
        ResetCodesScanBackup,
        ResetCodesScanTargetAgain,
        ResetCodesCodeChanged,
    }

    enum class Button {
        Continue,
        ForgotCode,
        Close,
        ActivatedEarlier,
        NewWallet,
        Finish,
    }

    enum class InputMethod {
        Typed,
        Autofill,
    }

    enum class ResetUnavailableReason {
        NoBackup,
        RecoveryDisabled,
    }

    enum class SavePasswordTrigger {
        Change,
        Recovery,
    }
}