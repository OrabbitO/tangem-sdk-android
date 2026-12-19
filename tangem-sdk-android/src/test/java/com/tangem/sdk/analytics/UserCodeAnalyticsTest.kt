package com.tangem.sdk.analytics

import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.AccessCodeAccepted
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.AccessCodeRejected
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.AccessCodeSubmitted
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Button
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ButtonTapped
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.InputMethod
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetCodesCanceled
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetCodesScanFailed
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetCodesStarted
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetCodesUnavailable
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetUnavailableReason
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.SavePasswordRequested
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.SavePasswordTrigger
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Screen
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ScreenOpened
import com.tangem.sdk.passwordmanager.AccessCodeSaveResult
import org.junit.Assert.assertEquals
import org.junit.Test

internal class UserCodeAnalyticsTest {

    private val events = mutableListOf<CardSdkAnalyticsEvent>()
    private val analytics = UserCodeAnalytics(onEvent = events::add, runOnMain = { action -> action() })

    @Test
    fun `GIVEN code typed WHEN card accepts it THEN accepted on the first attempt`() {
        // Act
        analytics.onScreenOpened(Screen.EnterAccessCode)
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onAccessCodeAccepted()

        // Assert
        assertEquals(
            listOf(
                ScreenOpened(Screen.EnterAccessCode),
                AccessCodeSubmitted(InputMethod.Typed),
                AccessCodeAccepted(attempt = 1, inputMethod = InputMethod.Typed),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN wrong code WHEN code requested again and accepted THEN screen opened once and attempts counted`() {
        // Act
        analytics.onScreenOpened(Screen.EnterAccessCode)
        analytics.onAccessCodeSubmitted(InputMethod.Autofill)
        analytics.onUserCodeRejected(UserCodeType.AccessCode)
        analytics.onScreenOpened(Screen.EnterAccessCode)
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onAccessCodeAccepted()

        // Assert
        assertEquals(
            listOf(
                ScreenOpened(Screen.EnterAccessCode),
                AccessCodeSubmitted(InputMethod.Autofill),
                AccessCodeRejected(attempt = 1),
                AccessCodeSubmitted(InputMethod.Typed),
                AccessCodeAccepted(attempt = 2, inputMethod = InputMethod.Typed),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN no code submitted WHEN card rejects or accepts THEN nothing sent`() {
        // Act
        analytics.onUserCodeRejected(UserCodeType.AccessCode)
        analytics.onAccessCodeAccepted()

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }

    @Test
    fun `GIVEN access code submitted WHEN passcode rejected THEN nothing sent`() {
        // Arrange
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        events.clear()

        // Act
        analytics.onUserCodeRejected(UserCodeType.Passcode)

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }

    @Test
    fun `GIVEN code accepted WHEN another command succeeds THEN accepted sent once`() {
        // Arrange
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onAccessCodeAccepted()
        events.clear()

        // Act
        analytics.onAccessCodeAccepted()

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }

    @Test
    fun `GIVEN wrong code WHEN screen closed and opened again THEN new show starts from the first attempt`() {
        // Arrange
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onUserCodeRejected(UserCodeType.AccessCode)
        analytics.onEnterAccessCodeClosed()
        events.clear()

        // Act
        analytics.onScreenOpened(Screen.EnterAccessCode)
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onAccessCodeAccepted()

        // Assert
        assertEquals(
            listOf(
                ScreenOpened(Screen.EnterAccessCode),
                AccessCodeSubmitted(InputMethod.Typed),
                AccessCodeAccepted(attempt = 1, inputMethod = InputMethod.Typed),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN wrong code WHEN flow finished THEN next flow opens the screen again`() {
        // Arrange
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onUserCodeRejected(UserCodeType.AccessCode)
        analytics.onFlowFinished()
        events.clear()

        // Act
        analytics.onScreenOpened(Screen.EnterAccessCode)

        // Assert
        assertEquals(listOf(ScreenOpened(Screen.EnterAccessCode)), events)
    }

    @Test
    fun `GIVEN enter code screen WHEN closed THEN close tapped on it`() {
        // Act
        analytics.onEnterAccessCodeClosed()

        // Assert
        assertEquals(listOf(ButtonTapped(Button.Close, Screen.EnterAccessCode)), events)
    }

    @Test
    fun `GIVEN wrong code WHEN reset started THEN started sent and attempts dropped`() {
        // Arrange
        analytics.onAccessCodeSubmitted(InputMethod.Typed)
        analytics.onUserCodeRejected(UserCodeType.AccessCode)
        events.clear()

        // Act
        analytics.onResetCodesStarted()
        analytics.onScreenOpened(Screen.EnterAccessCode)

        // Assert
        assertEquals(listOf(ResetCodesStarted, ScreenOpened(Screen.EnterAccessCode)), events)
    }

    @Test
    fun `GIVEN reset intro WHEN screen opened THEN sent each time`() {
        // Act
        analytics.onScreenOpened(Screen.ResetCodesIntro)
        analytics.onScreenOpened(Screen.ResetCodesIntro)

        // Assert
        assertEquals(List(2) { ScreenOpened(Screen.ResetCodesIntro) }, events)
    }

    @Test
    fun `GIVEN save prompt WHEN user answers THEN answer sent with its trigger`() {
        // Act
        analytics.onSavePasswordAnswered(SavePasswordTrigger.Change, AccessCodeSaveResult.Saved)
        analytics.onSavePasswordAnswered(SavePasswordTrigger.Recovery, AccessCodeSaveResult.Dismissed)

        // Assert
        assertEquals(
            listOf(
                SavePasswordRequested(SavePasswordTrigger.Change, AccessCodeSaveResult.Saved),
                SavePasswordRequested(SavePasswordTrigger.Recovery, AccessCodeSaveResult.Dismissed),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN save prompt WHEN not shown THEN nothing sent`() {
        // Act
        analytics.onSavePasswordAnswered(SavePasswordTrigger.Change, AccessCodeSaveResult.NotShown)

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }

    @Test
    fun `GIVEN card cannot reset the code WHEN first reset tap fails THEN failure and unavailable sent`() {
        // Act
        analytics.onResetCodesScanFailed(
            ResetPinService.State.NeedScanResetCard,
            TangemSdkError.UserCodeRecoveryDisabled(),
        )
        analytics.onResetCodesUnavailable(ResetUnavailableReason.RecoveryDisabled)

        // Assert
        assertEquals(
            listOf(
                ResetCodesScanFailed(Screen.ResetCodesScanTarget, TangemSdkError.UserCodeRecoveryDisabled().code),
                ResetCodesUnavailable(ResetUnavailableReason.RecoveryDisabled),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN each reset step WHEN tap fails THEN failure sent on its screen with the error code`() {
        // Act
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedScanResetCard, TangemSdkError.TagLost())
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedScanConfirmationCard, TangemSdkError.TagLost())
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedWriteResetCard, TangemSdkError.TagLost())

        // Assert
        assertEquals(
            listOf(
                ResetCodesScanFailed(Screen.ResetCodesScanTarget, errorCode = 10001),
                ResetCodesScanFailed(Screen.ResetCodesScanBackup, errorCode = 10001),
                ResetCodesScanFailed(Screen.ResetCodesScanTargetAgain, errorCode = 10001),
            ),
            events,
        )
    }

    @Test
    fun `GIVEN reset step WHEN NFC sheet closed THEN flow canceled on its screen`() {
        // Act
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedScanConfirmationCard, TangemSdkError.UserCancelled())

        // Assert
        assertEquals(listOf(ResetCodesCanceled(Screen.ResetCodesScanBackup)), events)
    }

    @Test
    fun `GIVEN no tap step WHEN failure reported THEN nothing sent`() {
        // Act
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedCode, TangemSdkError.TagLost())
        analytics.onResetCodesScanFailed(ResetPinService.State.Finished, TangemSdkError.TagLost())

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }

    @Test
    fun `GIVEN NFC sheet closed WHEN reset screen closed after it THEN flow canceled sent once`() {
        // Arrange
        analytics.onResetCodesStarted()
        events.clear()

        // Act
        analytics.onResetCodesScanFailed(ResetPinService.State.NeedScanResetCard, TangemSdkError.UserCancelled())
        analytics.onResetCodesCanceled(Screen.ResetCodesScanTarget)

        // Assert
        assertEquals(listOf(ResetCodesCanceled(Screen.ResetCodesScanTarget)), events)
    }

    @Test
    fun `GIVEN reset canceled WHEN new reset started and canceled THEN flow canceled sent again`() {
        // Arrange
        analytics.onResetCodesStarted()
        analytics.onResetCodesCanceled(Screen.ResetCodesIntro)
        events.clear()

        // Act
        analytics.onResetCodesStarted()
        analytics.onResetCodesCanceled(Screen.ResetCodesNewCode)

        // Assert
        assertEquals(listOf(ResetCodesStarted, ResetCodesCanceled(Screen.ResetCodesNewCode)), events)
    }

    @Test
    fun `GIVEN reset canceled WHEN session of the step finishes THEN flow canceled not sent again`() {
        // Arrange
        analytics.onResetCodesStarted()
        analytics.onResetCodesCanceled(Screen.ResetCodesScanTarget)
        events.clear()

        // Act
        analytics.onFlowFinished()
        analytics.onResetCodesCanceled(Screen.ResetCodesScanTarget)

        // Assert
        assertEquals(emptyList<CardSdkAnalyticsEvent>(), events)
    }
}