package com.tangem.sdk

import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetUnavailableReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class UserCodeFlowVariantsTest {

    private var accessCodeScreensReads = 0
    private var forgotAccessCodeReads = 0
    private var isAccessCodeScreensTreatment = true
    private var isForgotAccessCodeTreatment = true

    private fun createVariants(isNewUserCodeUiEnabled: Boolean = true) = UserCodeFlowVariants(
        CardSdkFeatureToggles(
            isNewUserCodeUiEnabled = isNewUserCodeUiEnabled,
            isAccessCodeScreensEnabled = {
                accessCodeScreensReads++
                isAccessCodeScreensTreatment
            },
            isForgotAccessCodeEnabled = {
                forgotAccessCodeReads++
                isForgotAccessCodeTreatment
            },
        ),
    )

    @Test
    fun `variant is read once per flow`() {
        val variants = createVariants()

        variants.isAccessCodeScreensEnabled
        variants.isAccessCodeScreensEnabled

        assertEquals(1, accessCodeScreensReads)
    }

    @Test
    fun `screen shown before the session starts is read fresh and stays latched for the flow`() {
        val variants = createVariants()
        variants.isAccessCodeScreensEnabled
        variants.onFlowFinished()

        variants.isAccessCodeScreensEnabled
        isAccessCodeScreensTreatment = false
        variants.onCardRead(isRecoveryAllowed = true)

        assertTrue(variants.isAccessCodeScreensEnabled)
        assertEquals(2, accessCodeScreensReads)
    }

    @Test
    fun `next flow reads the variant again`() {
        val variants = createVariants()
        variants.isAccessCodeScreensEnabled
        isAccessCodeScreensTreatment = false

        variants.onFlowFinished()

        assertFalse(variants.isAccessCodeScreensEnabled)
    }

    @Test
    fun `reset sub-session keeps the variant of the flow it started from`() {
        val variants = createVariants()
        variants.isForgotAccessCodeEnabled
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        isForgotAccessCodeTreatment = false

        variants.onFlowFinished()

        assertTrue(variants.isForgotAccessCodeEnabled)
    }

    @Test
    fun `flow finished after the reset reads the variant again`() {
        val variants = createVariants()
        variants.isForgotAccessCodeEnabled
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetFinished()
        isForgotAccessCodeTreatment = false

        variants.onFlowFinished()

        assertFalse(variants.isForgotAccessCodeEnabled)
    }

    @Test
    fun `variants are neither read nor enabled when the new user code UI is off`() {
        val variants = createVariants(isNewUserCodeUiEnabled = false)

        assertFalse(variants.isAccessCodeScreensEnabled)
        assertFalse(variants.isForgotAccessCodeEnabled)
        assertEquals(0, accessCodeScreensReads)
        assertEquals(0, forgotAccessCodeReads)
    }

    @Test
    fun `forgot button starts the reset when the card can reset the code`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = true)

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `GIVEN access code screens control WHEN card cannot reset the code or is not read yet THEN forgot hidden`() {
        // Arrange
        isAccessCodeScreensTreatment = false
        val variants = createVariants()

        // Act
        val button = variants.forgotButton(UserCodeType.AccessCode, isCardResettable = false)

        // Assert
        assertEquals(ForgotButton.Hidden, button)
    }

    @Test
    fun `GIVEN access code screens treatment WHEN card not read yet THEN forgot starts the reset`() {
        // Arrange
        val variants = createVariants()

        // Act
        val button = variants.forgotButton(UserCodeType.AccessCode, isCardResettable = false)

        // Assert
        assertEquals(ForgotButton.Reset, button)
    }

    @Test
    fun `GIVEN access code screens treatment WHEN read card cannot reset the code THEN forgot shows unavailable`() {
        // Arrange
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = true)

        // Act
        val button = variants.forgotButton(UserCodeType.AccessCode, isCardResettable = false)

        // Assert
        assertEquals(ForgotButton.Unavailable(ResetUnavailableReason.NoBackup), button)
    }

    @Test
    fun `GIVEN access code screens treatment WHEN passcode requested before a tap THEN forgot hidden`() {
        // Arrange
        val variants = createVariants()

        // Act
        val button = variants.forgotButton(UserCodeType.Passcode, isCardResettable = false)

        // Assert
        assertEquals(ForgotButton.Hidden, button)
    }

    @Test
    fun `forgot button shows the unavailable alert when recovery is disabled on the read card`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        assertEquals(
            ForgotButton.Unavailable(ResetUnavailableReason.RecoveryDisabled),
            variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true),
        )
    }

    @Test
    fun `GIVEN access code requested WHEN forgot button chosen THEN only the access code screens variant is read`() {
        // Arrange
        val variants = createVariants()

        // Act
        variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true)

        // Assert
        assertEquals(1, accessCodeScreensReads)
        assertEquals(0, forgotAccessCodeReads)
    }

    @Test
    fun `forgot button starts the reset as before when recovery is disabled and the new user code UI is off`() {
        val variants = createVariants(isNewUserCodeUiEnabled = false)
        variants.onCardRead(isRecoveryAllowed = false)

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `passcode forgot button starts the reset as before when recovery is disabled`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.Passcode, isCardResettable = true))
    }

    @Test
    fun `finished flow forgets the read card`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        variants.onFlowFinished()

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `reset sub-session keeps the read card of the flow it started from`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)
        variants.onCodeResetStarted(UserCodeType.AccessCode)

        variants.onFlowFinished()

        assertEquals(
            ForgotButton.Unavailable(ResetUnavailableReason.RecoveryDisabled),
            variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true),
        )
    }

    @Test
    fun `cards read during the reset do not replace the card of the flow`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = true)
        variants.onCodeResetStarted(UserCodeType.AccessCode)

        variants.onCardRead(isRecoveryAllowed = false)
        variants.onCodeResetFinished()

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `GIVEN access code reset in treatment WHEN card cannot be reset THEN reset is unavailable`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)
        val errors = listOf(
            TangemSdkError.NoActiveBackup(),
            TangemSdkError.UserCodeRecoveryDisabled(),
            TangemSdkError.NotSupportedFirmwareVersion(),
        )

        // Act
        val results = errors.map(variants::resetUnavailableReason)

        // Assert
        assertEquals(
            listOf(
                ResetUnavailableReason.NoBackup,
                ResetUnavailableReason.RecoveryDisabled,
                ResetUnavailableReason.NoBackup,
            ),
            results,
        )
    }

    @Test
    fun `GIVEN access code screens treatment WHEN read card has no backup and recovery disabled THEN no backup reported`() {
        // Arrange
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        // Act
        val button = variants.forgotButton(UserCodeType.AccessCode, isCardResettable = false)

        // Assert
        assertEquals(ForgotButton.Unavailable(ResetUnavailableReason.NoBackup), button)
    }

    @Test
    fun `GIVEN access code reset in treatment WHEN other error THEN reset is not unavailable`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.TagLost())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN no reset in progress WHEN card cannot be reset THEN reset is not unavailable`() {
        // Arrange
        val variants = createVariants()

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN access code screens control WHEN reset fails as unavailable THEN regular error kept`() {
        // Arrange
        isAccessCodeScreensTreatment = false
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN passcode reset WHEN card cannot be reset THEN regular error kept`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.Passcode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN reset finished WHEN card cannot be reset THEN reset is not unavailable`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)
        variants.onCodeResetFinished()

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN access code reset in treatment WHEN card cannot be reset after the first tap THEN regular error kept`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        val steps = listOf(
            ResetPinService.State.NeedScanConfirmationCard,
            ResetPinService.State.NeedWriteResetCard,
        )

        // Act
        val results = steps.map { step ->
            variants.onCodeResetStepChanged(step)
            variants.isCodeResetUnavailable(TangemSdkError.UserCodeRecoveryDisabled())
        }

        // Assert
        assertEquals(listOf(false, false), results)
    }

    @Test
    fun `GIVEN access code reset in treatment WHEN no step shown yet THEN reset is not unavailable`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }

    @Test
    fun `GIVEN previous reset reached a later step WHEN new reset started THEN step is forgotten`() {
        // Arrange
        val variants = createVariants()
        variants.onCodeResetStarted(UserCodeType.AccessCode)
        variants.onCodeResetStepChanged(ResetPinService.State.NeedScanResetCard)
        variants.onCodeResetFinished()
        variants.onCodeResetStarted(UserCodeType.AccessCode)

        // Act
        val result = variants.isCodeResetUnavailable(TangemSdkError.NoActiveBackup())

        // Assert
        assertFalse(result)
    }
}