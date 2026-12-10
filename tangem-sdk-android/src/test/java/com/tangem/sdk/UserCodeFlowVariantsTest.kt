package com.tangem.sdk

import com.tangem.common.UserCodeType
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
        variants.onCodeResetStarted()
        isForgotAccessCodeTreatment = false

        variants.onFlowFinished()

        assertTrue(variants.isForgotAccessCodeEnabled)
    }

    @Test
    fun `flow finished after the reset reads the variant again`() {
        val variants = createVariants()
        variants.isForgotAccessCodeEnabled
        variants.onCodeResetStarted()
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
    fun `forgot button is hidden when the card cannot reset the code or is not read yet`() {
        val variants = createVariants()

        assertEquals(ForgotButton.Hidden, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = false))
    }

    @Test
    fun `forgot button shows the unavailable alert when recovery is disabled on the read card`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        assertEquals(ForgotButton.Unavailable, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `forgot button does not depend on the experiment variants`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = false)

        variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true)

        assertEquals(0, accessCodeScreensReads)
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
        variants.onCodeResetStarted()

        variants.onFlowFinished()

        assertEquals(ForgotButton.Unavailable, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }

    @Test
    fun `cards read during the reset do not replace the card of the flow`() {
        val variants = createVariants()
        variants.onCardRead(isRecoveryAllowed = true)
        variants.onCodeResetStarted()

        variants.onCardRead(isRecoveryAllowed = false)
        variants.onCodeResetFinished()

        assertEquals(ForgotButton.Reset, variants.forgotButton(UserCodeType.AccessCode, isCardResettable = true))
    }
}