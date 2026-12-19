package com.tangem.sdk.passwordmanager

import android.app.Activity
import androidx.credentials.CreateCredentialRequest
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.tangem.common.core.CardIdDisplayFormat
import com.tangem.common.core.ProductType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class AccessCodePasswordSaverTest {

    private val credentialManager: CredentialManager = mockk()
    private val activity: Activity = mockk()
    private val saver = AccessCodePasswordSaver(credentialManager, awaitCardRemoved = { true })

    @Test
    fun `card code is saved under the card`() = runTest {
        assertEquals("Tangem ••0042", savedUsername(ProductType.CARD))
    }

    @Test
    fun `ring code is saved under the ring`() = runTest {
        assertEquals("Tangem Ring ••0042", savedUsername(ProductType.RING))
    }

    @Test
    fun `entry name has the digits the screen shows for a number with a check digit`() = runTest {
        assertEquals("Tangem ••0004", savedUsername(ProductType.CARD, CardIdDisplayFormat.LastLuhn(numbers = 4)))
    }

    @Test
    fun `card whose number is not shown is saved without digits`() = runTest {
        assertEquals("Tangem Card", savedUsername(ProductType.CARD, CardIdDisplayFormat.None))
    }

    @Test
    fun `ring whose number is not shown is saved without digits`() = runTest {
        assertEquals("Tangem Ring", savedUsername(ProductType.RING, CardIdDisplayFormat.None))
    }

    @Test
    fun `the access code is the saved password`() = runTest {
        val request = slot<CreateCredentialRequest>()
        coEvery { credentialManager.createCredential(activity, capture(request)) } returns mockk()

        saver.offer(activity, save(ProductType.CARD))

        assertEquals(ACCESS_CODE, (request.captured as CreatePasswordRequest).password)
    }

    @Test
    fun `public entry point saves the given code under the given card`() = runTest {
        val request = slot<CreateCredentialRequest>()
        coEvery { credentialManager.createCredential(activity, capture(request)) } returns mockk()

        saver.offerToSave(
            activity,
            cardId = "AC01000000000042",
            productType = ProductType.RING,
            accessCode = ACCESS_CODE,
        )

        val passwordRequest = request.captured as CreatePasswordRequest
        assertEquals("Tangem Ring ••0042", passwordRequest.id)
        assertEquals(ACCESS_CODE, passwordRequest.password)
    }

    @Test
    fun `saved code gives saved`() = runTest {
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } returns mockk()

        assertEquals(AccessCodeSaveResult.Saved, saver.offer(activity, save(ProductType.CARD)))
    }

    @Test
    fun `declined sheet gives dismissed`() = runTest {
        assertEquals(AccessCodeSaveResult.Dismissed, offerFailingWith(CreateCredentialCancellationException()))
    }

    @Test
    fun `missing provider gives not shown`() = runTest {
        assertEquals(AccessCodeSaveResult.NotShown, offerFailingWith(CreateCredentialNoCreateOptionException()))
    }

    @Test
    fun `provider failure outside the credentials contract gives not shown`() = runTest {
        val result = offerFailingWith(IllegalStateException("Google services are unavailable"))

        assertEquals(AccessCodeSaveResult.NotShown, result)
    }

    @Test(expected = CancellationException::class)
    fun `coroutine cancellation is not swallowed`() = runTest {
        offerFailingWith(CancellationException("screen closed"))
    }

    @Test
    fun `saved code is looked up only among the entries of the card`() {
        val request = saver.savedCodeRequest(CARD_ID, CardIdDisplayFormat.Full)

        val option = request.credentialOptions.single() as GetPasswordOption
        assertEquals(setOf("Tangem ••0042", "Tangem Ring ••0042"), option.allowedUserIds)
    }

    @Test
    fun `saved code of a device whose number is not shown is looked up by the names without digits`() {
        val request = saver.savedCodeRequest(CARD_ID, CardIdDisplayFormat.None)

        val option = request.credentialOptions.single() as GetPasswordOption
        assertEquals(setOf("Tangem Card", "Tangem Ring"), option.allowedUserIds)
    }

    @Test
    fun `picked password entry gives the saved code`() {
        val response = GetCredentialResponse(PasswordCredential(id = "Tangem ••0042", password = ACCESS_CODE))

        assertEquals(ACCESS_CODE, saver.savedCode(response))
    }

    @Test
    fun `picked entry of another credential type gives nothing`() {
        val response = GetCredentialResponse(mockk<Credential>())

        assertNull(saver.savedCode(response))
    }

    @Test
    fun `sheet that disappears without an answer completes once the app is back`() = runTest {
        val (activity, lifecycle) = resumedActivity()
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } coAnswers {
            awaitCancellation()
        }
        var result: AccessCodeSaveResult? = null
        val offer = launch { result = saver.offer(activity, save(ProductType.CARD)) }
        runCurrent()

        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        runCurrent()
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        advanceTimeBy(SHEET_ANSWER_GRACE_MS + 1)

        assertTrue(offer.isCompleted)
        assertEquals(AccessCodeSaveResult.Dismissed, result)
    }

    @Test
    fun `sheet that answers right after the app is back is not treated as lost`() = runTest {
        val (activity, lifecycle) = resumedActivity()
        val answer = CompletableDeferred<Unit>()
        var isAnswered = false
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } coAnswers {
            answer.await()
            isAnswered = true
            mockk()
        }
        var result: AccessCodeSaveResult? = null
        val offer = launch { result = saver.offer(activity, save(ProductType.CARD)) }
        runCurrent()

        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        runCurrent()
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        advanceTimeBy(SHEET_ANSWER_GRACE_MS / 2)
        answer.complete(Unit)
        runCurrent()

        assertTrue(offer.isCompleted)
        assertTrue(isAnswered)
        assertEquals(AccessCodeSaveResult.Saved, result)
    }

    @Test
    fun `sheet is shown only after the card leaves the phone`() = runTest {
        val cardRemoved = CompletableDeferred<Unit>()
        val saver = AccessCodePasswordSaver(
            credentialManager,
            awaitCardRemoved = {
                cardRemoved.await()
                true
            },
        )
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } returns mockk()
        val offer = launch { saver.offer(activity, save(ProductType.CARD)) }
        runCurrent()

        coVerify(exactly = 0) { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) }
        cardRemoved.complete(Unit)
        runCurrent()

        coVerify(exactly = 1) { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) }
        assertTrue(offer.isCompleted)
    }

    @Test
    fun `sheet is shown anyway when the card stays at the phone`() = runTest {
        val saver = AccessCodePasswordSaver(credentialManager, awaitCardRemoved = { awaitCancellation() })
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } returns mockk()
        val offer = launch { saver.offer(activity, save(ProductType.CARD)) }

        advanceTimeBy(CARD_REMOVAL_TIMEOUT_MS + 1)

        coVerify(exactly = 1) { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) }
        assertTrue(offer.isCompleted)
    }

    @Test
    fun `sheet is not shown when a new session starts before the card leaves the phone`() = runTest {
        val saver = AccessCodePasswordSaver(credentialManager, awaitCardRemoved = { false })

        val result = saver.offer(activity, save(ProductType.CARD))

        assertEquals(AccessCodeSaveResult.NotShown, result)
        coVerify(exactly = 0) { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) }
    }

    private fun resumedActivity(): Pair<Activity, LifecycleRegistry> {
        val activity = mockk<Activity>(moreInterfaces = arrayOf(LifecycleOwner::class))
        val lifecycle = LifecycleRegistry.createUnsafe(activity as LifecycleOwner)
        lifecycle.currentState = Lifecycle.State.RESUMED
        every { (activity as LifecycleOwner).lifecycle } returns lifecycle
        return activity to lifecycle
    }

    private suspend fun savedUsername(
        productType: ProductType,
        cardIdDisplayFormat: CardIdDisplayFormat = CardIdDisplayFormat.Full,
    ): String {
        val request = slot<CreateCredentialRequest>()
        coEvery { credentialManager.createCredential(activity, capture(request)) } returns mockk()

        saver.offerToSave(activity, save(productType), cardIdDisplayFormat)

        return (request.captured as CreatePasswordRequest).id
    }

    private suspend fun offerFailingWith(error: Exception): AccessCodeSaveResult {
        coEvery { credentialManager.createCredential(any(), any<CreateCredentialRequest>()) } throws error

        return saver.offer(activity, save(ProductType.CARD))
    }

    private suspend fun AccessCodePasswordSaver.offer(activity: Activity, save: AccessCodeSave): AccessCodeSaveResult =
        offerToSave(activity, save, CardIdDisplayFormat.Full)

    private fun save(productType: ProductType) = AccessCodeSave(
        cardId = CARD_ID,
        productType = productType,
        accessCode = ACCESS_CODE,
    )

    private companion object {
        const val SHEET_ANSWER_GRACE_MS = 1_000L
        const val CARD_REMOVAL_TIMEOUT_MS = 30_000L
        const val CARD_ID = "AC01000000000042"
        const val ACCESS_CODE = "Str0ng code"
    }
}