package com.tangem.sdk.passwordmanager

import com.tangem.common.UserCodeType
import com.tangem.common.core.ProductType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal class AccessCodeSaveTrackerTest {

    private val tracker = AccessCodeSaveTracker(isOfferedOnChange = { true }, isOfferedOnRestore = { true })

    @Test
    fun `access code set in a succeeded session is offered for that card`() {
        tracker.onSessionStarted(CARD_ID, ProductType.RING)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)

        val save = tracker.takeOnSessionSucceeded()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.RING, ACCESS_CODE), save)
    }

    @Test
    fun `access code is named by the device read in the session`() {
        tracker.onSessionStarted(CARD_ID, ProductType.ANY)
        tracker.onDeviceRead(ProductType.RING)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)

        val save = tracker.takeOnSessionSucceeded()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.RING, ACCESS_CODE), save)
    }

    @Test
    fun `device read in the previous session does not name the code of the next one`() {
        tracker.onSessionStarted(CARD_ID, ProductType.ANY)
        tracker.onDeviceRead(ProductType.RING)
        tracker.takeRestoredOnSessionFailed()
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)

        val save = tracker.takeOnSessionSucceeded()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.CARD, ACCESS_CODE), save)
    }

    @Test
    fun `access code is offered only once`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)
        tracker.takeOnSessionSucceeded()

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `failed session offers nothing`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)
        tracker.takeRestoredOnSessionFailed()

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `code requested while the command prepares, before the session starts, is offered`() {
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)

        val save = tracker.takeOnSessionSucceeded()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.CARD, ACCESS_CODE), save)
    }

    @Test
    fun `code of a failed session is not offered after the next session`() {
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)
        tracker.takeRestoredOnSessionFailed()
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `passcode is never offered`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onUserCodeChanged(UserCodeType.Passcode, ACCESS_CODE)

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `session without a card id offers nothing`() {
        tracker.onSessionStarted(cardId = null, productType = ProductType.CARD)
        tracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `access code set without the change offer is not offered`() {
        val disabledTracker = AccessCodeSaveTracker(isOfferedOnChange = { false }, isOfferedOnRestore = { true })
        disabledTracker.onSessionStarted(CARD_ID, ProductType.CARD)
        disabledTracker.onUserCodeChanged(UserCodeType.AccessCode, ACCESS_CODE)

        assertNull(disabledTracker.takeOnSessionSucceeded())
    }

    @Test
    fun `restored access code is offered when the session that asked for it ends`() {
        tracker.onSessionStarted(CARD_ID, ProductType.RING)
        tracker.onAccessCodeRestored(CARD_ID, ACCESS_CODE)

        val save = tracker.takeRestoredOnSessionSucceeded()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.RING, ACCESS_CODE), save)
    }

    @Test
    fun `restored access code is not shown as a changed one`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onAccessCodeRestored(CARD_ID, ACCESS_CODE)

        assertNull(tracker.takeOnSessionSucceeded())
    }

    @Test
    fun `restored access code is offered only once`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onAccessCodeRestored(CARD_ID, ACCESS_CODE)
        tracker.takeRestoredOnSessionSucceeded()

        assertNull(tracker.takeRestoredOnSessionSucceeded())
    }

    @Test
    fun `restored access code is offered when the session that asked for it fails`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onAccessCodeRestored(CARD_ID, ACCESS_CODE)

        val save = tracker.takeRestoredOnSessionFailed()

        assertEquals(AccessCodeSave(CARD_ID, ProductType.CARD, ACCESS_CODE), save)
        assertNull(tracker.takeRestoredOnSessionFailed())
        assertNull(tracker.takeRestoredOnSessionSucceeded())
    }

    @Test
    fun `restored access code without a card id is not offered`() {
        tracker.onSessionStarted(CARD_ID, ProductType.CARD)
        tracker.onAccessCodeRestored(cardId = null, accessCode = ACCESS_CODE)

        assertNull(tracker.takeRestoredOnSessionSucceeded())
    }

    @Test
    fun `restored access code without the restore offer is not offered`() {
        val disabledTracker = AccessCodeSaveTracker(isOfferedOnChange = { true }, isOfferedOnRestore = { false })
        disabledTracker.onSessionStarted(CARD_ID, ProductType.CARD)
        disabledTracker.onAccessCodeRestored(CARD_ID, ACCESS_CODE)

        assertNull(disabledTracker.takeRestoredOnSessionSucceeded())
    }

    private companion object {
        const val CARD_ID = "AC01000000000042"
        const val ACCESS_CODE = "Str0ng code"
    }
}