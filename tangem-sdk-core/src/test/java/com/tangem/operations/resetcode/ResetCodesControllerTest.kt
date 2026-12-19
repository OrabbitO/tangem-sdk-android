package com.tangem.operations.resetcode

import com.tangem.common.CompletionResult
import com.tangem.common.StringsLocator
import com.tangem.common.UserCodeType
import com.tangem.common.core.CardSession
import com.tangem.common.core.CompletionCallback
import com.tangem.common.core.Config
import com.tangem.common.core.SessionBuilder
import com.tangem.common.core.TangemSdkError
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class ResetCodesControllerTest {

    private val stringsLocator: StringsLocator = mockk {
        every { getString(any(), *anyVararg(), defaultValue = any()) } returns ""
    }
    private val viewDelegate: ResetCodesViewDelegate = mockk(relaxed = true) {
        every { stringsLocator } returns this@ResetCodesControllerTest.stringsLocator
    }
    private val session: CardSession = mockk()
    private val sessionBuilder: SessionBuilder = mockk {
        every { build(config = any(), cardId = any(), initialMessage = any()) } returns session
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `GIVEN reset card tap fails WHEN reset proceeds THEN delegate gets the error on that step`() {
        // Arrange
        val error = TangemSdkError.NoActiveBackup()
        every {
            session.startWithRunnable(
                iconScanRes = any(),
                runnable = any<GetResetPinTokenCommand>(),
                callback = any(),
            )
        } answers {
            thirdArg<CompletionCallback<ResetPinCard>>().invoke(CompletionResult.Failure(error))
        }
        val resetService = ResetPinService(
            sessionBuilder = sessionBuilder,
            stringsLocator = stringsLocator,
            config = Config(),
        )
        ResetCodesController(resetService = resetService, viewDelegate = viewDelegate)
            .start(codeType = UserCodeType.AccessCode, cardId = CARD_ID) {}
        resetService.setAccessCode(NEW_CODE)

        // Act
        resetService.proceed(CARD_ID)

        // Assert
        verify(exactly = 1) {
            viewDelegate.onScanFailed(
                type = UserCodeType.AccessCode,
                state = ResetPinService.State.NeedScanResetCard,
                error = error,
            )
        }
    }

    private companion object {
        const val CARD_ID = "AC01000000000001"
        const val NEW_CODE = "123456"
    }
}