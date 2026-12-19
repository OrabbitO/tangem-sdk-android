package com.tangem.common.core

import com.google.common.truth.Truth.assertThat
import com.tangem.SessionViewDelegate
import com.tangem.common.CompletionResult
import com.tangem.common.UserCode
import com.tangem.common.UserCodeType
import com.tangem.common.cardIdSuffixOfFormatted
import com.tangem.common.json.JSONRPCConverter
import com.tangem.common.services.secure.RuntimeAccessDataCache
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Test

internal class CardSessionTest {

    private val viewDelegate: SessionViewDelegate = mockk(relaxed = true)

    private val session = createSession()

    @Test
    fun `session is preparing while the runnable prepare is pending`() {
        session.startWithRunnable(runnable = PendingPrepareRunnable()) {}

        assertThat(session.state).isEqualTo(CardSession.CardSessionState.Preparing)
    }

    @Test
    fun `second start while prepare is pending fails with Busy`() {
        session.startWithRunnable(runnable = PendingPrepareRunnable()) {}
        var secondResult: CompletionResult<Unit>? = null

        session.startWithRunnable(runnable = PendingPrepareRunnable()) { secondResult = it }

        val failure = secondResult as CompletionResult.Failure
        assertThat(failure.error).isInstanceOf(TangemSdkError.Busy::class.java)
    }

    @Test
    fun `failed prepare returns the session to inactive`() {
        val runnable = PendingPrepareRunnable()
        var result: CompletionResult<Unit>? = null
        session.startWithRunnable(runnable = runnable) { result = it }

        runnable.completePrepare(CompletionResult.Failure(TangemSdkError.UserCancelled()))

        assertThat(session.state).isEqualTo(CardSession.CardSessionState.Inactive)
        val failure = result as CompletionResult.Failure
        assertThat(failure.error).isInstanceOf(TangemSdkError.UserCancelled::class.java)
    }

    @Test
    fun `wrong access code is reported to the view delegate`() {
        session.handleWrongUserCode(UserCodeType.AccessCode) {}

        verify(exactly = 1) { viewDelegate.onUserCodeRejected(UserCodeType.AccessCode) }
    }

    @Test
    fun `GIVEN twin card with last luhn 4 format WHEN passcode requested THEN subtitle suffix is 4 digits before luhn`() {
        // Arrange
        val twinSession = createSession(
            cardId = "CB61000000009015",
            config = Config(cardIdDisplayFormat = CardIdDisplayFormat.LastLuhn(numbers = 4)),
        )
        twinSession.environment.passcode = UserCode(UserCodeType.Passcode, null as ByteArray?)
        val cardIdSlot = slot<String>()

        // Act
        twinSession.requestUserCodeIfNeeded(
            type = UserCodeType.Passcode,
            isFirstAttempt = true,
            showWelcomeBackWarning = false,
        ) {}

        // Assert
        verify { viewDelegate.requestUserCode(UserCodeType.Passcode, true, any(), capture(cardIdSlot), any()) }
        assertThat(cardIdSuffixOfFormatted(cardIdSlot.captured)).isEqualTo("0901")
    }

    private fun createSession(cardId: String? = null, config: Config = Config()) = CardSession(
        cardId = cardId,
        viewDelegate = viewDelegate,
        environment = SessionEnvironment(
            config = config,
            secureStorage = mockk(relaxed = true),
            tangemApiService = mockk(),
        ),
        userCodeRepository = null,
        preflightReadFilter = null,
        cardAccessTokensRepository = null,
        reader = mockk(relaxed = true),
        jsonRpcConverter = JSONRPCConverter(),
        secureStorage = mockk(relaxed = true),
        runtimeAccessDataCache = RuntimeAccessDataCache(),
    )

    private class PendingPrepareRunnable : CardSessionRunnable<Unit> {

        override val allowsRequestAccessCodeFromRepository: Boolean = false

        private var prepareCallback: CompletionCallback<Unit>? = null

        override fun prepare(session: CardSession, callback: CompletionCallback<Unit>) {
            prepareCallback = callback
        }

        fun completePrepare(result: CompletionResult<Unit>) {
            checkNotNull(prepareCallback) { "prepare was not called" }(result)
        }

        override fun run(session: CardSession, callback: CompletionCallback<Unit>) {
            error("run is not expected while prepare is pending")
        }
    }
}