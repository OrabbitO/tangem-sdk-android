package com.tangem.sdk

import android.app.Activity
import android.os.Build
import com.tangem.*
import androidx.activity.ComponentActivity
import androidx.credentials.PendingGetCredentialRequest
import com.tangem.common.CardIdFormatter
import com.tangem.common.UserCodeType
import com.tangem.common.card.Card
import com.tangem.common.core.CardIdDisplayFormat
import com.tangem.common.CompletionResult
import com.tangem.common.core.CompletionCallback
import com.tangem.common.core.Config
import com.tangem.common.core.ProductType
import com.tangem.common.core.TangemError
import com.tangem.common.core.TangemSdkError
import com.tangem.common.extensions.VoidCallback
import com.tangem.common.cardIdSuffixOfFormatted
import com.tangem.common.formatCardIdSuffix
import com.tangem.operations.resetcode.ResetCodesViewDelegate
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent
import com.tangem.sdk.analytics.UserCodeAnalytics
import com.tangem.sdk.extensions.sdkThemeContext
import com.tangem.sdk.nfc.CompositeNfcLocationProvider
import com.tangem.sdk.nfc.NfcAntennaLocationProvider
import com.tangem.sdk.nfc.NfcManager
import com.tangem.sdk.passwordmanager.AccessCodePasswordPrompts
import com.tangem.sdk.passwordmanager.AccessCodeSaveTracker
import com.tangem.sdk.ui.AttestationFailedDialog
import com.tangem.sdk.ui.NfcEnableDialog
import com.tangem.sdk.ui.NfcSessionDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * Default implementation of [SessionViewDelegate].
 * If no customisation is required, this is the preferred way to use Tangem SDK.
 */
@Suppress("TooManyFunctions", "LargeClass")
class DefaultSessionViewDelegate(
    private val nfcManager: NfcManager,
    private val activity: ComponentActivity,
    private val featureToggles: CardSdkFeatureToggles = CardSdkFeatureToggles(),
    private val onSupportRequested: ((CardSdkSupportRequest) -> Unit)? = null,
    onAnalyticsEvent: ((CardSdkAnalyticsEvent) -> Unit)? = null,
) : SessionViewDelegate {

    var sdkConfig: Config = Config()

    override val viewVisibility: MutableStateFlow<Boolean> = MutableStateFlow(false)

    private val flowVariants = UserCodeFlowVariants(featureToggles)

    private val userCodeAnalytics = UserCodeAnalytics(onAnalyticsEvent)

    override val resetCodesViewDelegate: ResetCodesViewDelegate = AndroidResetCodesViewDelegate(
        activity = activity,
        onAccessCodeRestored = { cardId, accessCode -> accessCodeSaveTracker.onAccessCodeRestored(cardId, accessCode) },
        featureToggles = featureToggles,
        onSupportRequested = onSupportRequested,
        isResetIntroEnabled = { flowVariants.isForgotAccessCodeEnabled },
        onResetFinished = flowVariants::onCodeResetFinished,
        resetUnavailableReason = flowVariants::resetUnavailableReason,
        onResetStepChanged = flowVariants::onCodeResetStepChanged,
    ).apply { userCodeAnalytics = this@DefaultSessionViewDelegate.userCodeAnalytics }

    private var readingDialog: NfcSessionDialog? = null
        set(value) {
            viewVisibility.value = value != null
            field = value
        }
    private var nfcEnableDialog: NfcEnableDialog? = null
    private var stoppedBySession: Boolean = false

    private val accessCodeSaveTracker = AccessCodeSaveTracker(
        isOfferedOnChange = { flowVariants.isAccessCodeScreensEnabled },
        isOfferedOnRestore = { flowVariants.isForgotAccessCodeEnabled },
    )
    private val passwordPrompts = AccessCodePasswordPrompts(activity, nfcManager, userCodeAnalytics)

    @Volatile
    private var requestedCardId: String? = null

    private val pendingDialogClose = PendingDialogClose()

    override suspend fun onSessionStarted(
        cardId: String?,
        message: ViewDelegateMessage?,
        enableHowTo: Boolean,
        iconScanRes: Int?,
        productType: ProductType,
    ) {
        Log.view { "onSessionStarted" }
        accessCodeSaveTracker.onSessionStarted(cardId, productType)
        createAndShowState(
            state = SessionViewDelegateState.Ready(formatCardId(cardId, sdkConfig.cardIdDisplayFormat), productType),
            enableHowTo = enableHowTo,
            message = message,
            iconScanRes = iconScanRes,
        )
        checkNfcEnabled()
    }

    private fun checkNfcEnabled() {
        Log.view { "checkNfcEnabled" }
        // workaround to delay checking isNfcEnabled to let nfcManager become enabled state after enableReaderMode
        postUI(msTime = DIALOG_NFC_DELAY) {
            Log.view {
                "checkNfcEnabled isNfcEnabled=${nfcManager.isNfcEnabled} " +
                    "readerModeFailed=${nfcManager.readerModeFailed}"
            }
            if (!nfcManager.isNfcEnabled || nfcManager.readerModeFailed) {
                nfcEnableDialog?.cancel()
                nfcEnableDialog = NfcEnableDialog()
                if (!activity.isFinishing && !activity.isDestroyed) {
                    Log.view { "checkNfcEnabled show dialog" }
                    activity.let { nfcEnableDialog?.show(it) }
                }
            }
        }
    }

    override fun onSessionStopped(message: Message?, onDialogHidden: () -> Unit) {
        Log.view { "session stopped" }
        stoppedBySession = true
        flowVariants.onFlowFinished()
        userCodeAnalytics.onFlowFinished()
        val accessCodeSave = accessCodeSaveTracker.takeOnSessionSucceeded()
        val restoredAccessCodeSave = accessCodeSaveTracker.takeRestoredOnSessionSucceeded()
        // the app resets the format once the session returns, before the dialog is closed and the save is offered
        val cardIdDisplayFormat = sdkConfig.cardIdDisplayFormat
        val state = if (accessCodeSave != null) {
            SessionViewDelegateState.AccessCodeChanged(formatCardIdSuffix(accessCodeSave.cardId))
        } else {
            SessionViewDelegateState.Success(message)
        }
        val finish = pendingDialogClose.set {
            onDialogShown()
            onDialogHidden()
            passwordPrompts.offerToSave(accessCodeSave, restoredAccessCodeSave, cardIdDisplayFormat)
        }
        readingDialog?.show(state, finish)
    }

    override fun onCardRead(card: Card) {
        flowVariants.onCardRead(isRecoveryAllowed = card.userSettings.isUserCodeRecoveryAllowed)
        val isRing = sdkConfig.isRingBatchId?.invoke(card.batchId) ?: return
        accessCodeSaveTracker.onDeviceRead(if (isRing) ProductType.RING else ProductType.CARD)
    }

    override fun onSecurityDelay(ms: Int, totalDurationSeconds: Int, productType: ProductType) {
        Log.view { "showing security delay: $ms, $totalDurationSeconds" }
        readingDialog?.show(
            SessionViewDelegateState.SecurityDelay(ms, totalDurationSeconds, productType),
            ::onDialogShown,
        )
    }

    override fun onDelay(total: Int, current: Int, step: Int, productType: ProductType) {
        Log.view { "showing delay" }
        readingDialog?.show(SessionViewDelegateState.Delay(total, current, step, productType), ::onDialogShown)
    }

    override fun onTagLost(productType: ProductType) {
        Log.view { "tag lost" }
        readingDialog?.show(SessionViewDelegateState.TagLost(productType), ::onDialogShown)
    }

    override fun onTagConnected() {
        Log.view { "tag connected" }
        readingDialog?.show(SessionViewDelegateState.TagConnected, ::onDialogShown)
    }

    override fun onWrongCard(wrongValueType: WrongValueType) {
        Log.view { "wrong card detected" }
        readingDialog?.show(SessionViewDelegateState.WrongCard(wrongValueType), ::onDialogShown)
    }

    override fun onError(error: TangemError) {
        flowVariants.onFlowFinished()
        userCodeAnalytics.onFlowFinished()
        // offered once the error is closed, not on top of it
        accessCodeSaveTracker.takeRestoredOnSessionFailed()?.let { save ->
            pendingDialogClose.set { passwordPrompts.offerToSave(null, save, sdkConfig.cardIdDisplayFormat) }
        }
        if (flowVariants.isCodeResetUnavailable(error)) {
            readingDialog?.dismissInternal()
        } else {
            readingDialog?.show(SessionViewDelegateState.Error(error), ::onDialogShown)
        }
    }

    override fun requestUserCode(
        type: UserCodeType,
        isFirstAttempt: Boolean,
        showForgotButton: Boolean,
        cardId: String?,
        callback: CompletionCallback<String>,
    ) {
        Log.view { "showing pin request with type: $type" }
        postUI(msTime = 200) {
            Log.view { "activity lifecycle: ${activity.lifecycle.currentState}" }
            Log.view { "readingDialog: $readingDialog" }
            val dialog = readingDialog ?: createReadingDialog(activity)
            val forgotButton = flowVariants.forgotButton(type, isCardResettable = showForgotButton)

            dialog.show(
                SessionViewDelegateState.PinRequested(
                    type = type,
                    isFirstAttempt = isFirstAttempt,
                    showForgotButton = forgotButton != ForgotButton.Hidden,
                    resetUnavailableReason = (forgotButton as? ForgotButton.Unavailable)?.reason,
                    cardId = cardId,
                    cardIdSuffix = cardId?.let(::cardIdSuffixOfFormatted),
                    callback = callback.doOnUserForgotTheCode { flowVariants.onCodeResetStarted(type) },
                    savedCodeRequest = savedAccessCodeRequest(type, isFirstAttempt, dialog),
                ),
                ::onDialogShown,
            )
        }
    }

    override fun onUserCodeRequested(type: UserCodeType, cardId: String?) {
        requestedCardId = cardId
    }

    override fun onUserCodeRejected(type: UserCodeType) = userCodeAnalytics.onUserCodeRejected(type)

    override fun onAccessCodeAccepted() = userCodeAnalytics.onAccessCodeAccepted()

    override fun showWelcomeBackWarning(callback: CompletionCallback<Unit>) {
        Log.view { "showing welcome back screen" }
        postUI(msTime = 200) {
            Log.view { "readingDialog: $readingDialog" }
            val dialog = readingDialog ?: createReadingDialog(activity)

            dialog.show(
                SessionViewDelegateState.AlreadyActivated(callback = callback),
                ::onDialogShown,
            )
        }
    }

    override fun requestUserCodeChange(type: UserCodeType, cardId: String?, callback: CompletionCallback<String>) {
        Log.view { "showing pin change request with type: $type" }
        val dialog = readingDialog ?: createReadingDialog(activity)

        val trackingCallback: CompletionCallback<String> = { result ->
            if (result is CompletionResult.Success) accessCodeSaveTracker.onUserCodeChanged(type, result.data)
            callback(result)
        }
        val state = SessionViewDelegateState.PinChangeRequested(
            type = type,
            cardId = cardId,
            cardIdSuffix = cardId?.let(::cardIdSuffixOfFormatted),
            callback = trackingCallback,
        )
        dialog.show(state, ::onDialogShown)
    }

    override fun showHealthAlert(onContinue: () -> Unit) {
        // TODO: Implement health alert UI dialog
        onContinue()
    }

    override fun dismiss() {
        flowVariants.onFlowFinished()
        userCodeAnalytics.onFlowFinished()
        val restoredSave = accessCodeSaveTracker.takeRestoredOnSessionFailed()
        readingDialog?.dismissInternal()
        pendingDialogClose.run()
        passwordPrompts.offerToSave(null, restoredSave, sdkConfig.cardIdDisplayFormat)
    }

    override fun setConfig(config: Config) {
        sdkConfig = config
    }

    override fun setMessage(message: ViewDelegateMessage?) {
        Log.view { "set message with header: ${message?.header}, and body: ${message?.body}" }
        postUI { readingDialog?.setMessage(message) }
    }

    override fun attestationDidFail(isDevCard: Boolean, positive: VoidCallback, negative: VoidCallback) {
        AttestationFailedDialog.didFail(activity, isDevCard, positive) {
            negative()
            dismiss()
        }
    }

    override fun attestationCompletedOffline(positive: VoidCallback, negative: VoidCallback, retry: VoidCallback) {
        AttestationFailedDialog.completedOffline(
            context = activity,
            positive = positive,
            negative = {
                negative()
                dismiss()
            },
            retry = retry,
        )
    }

    override fun attestationCompletedWithWarnings(positive: VoidCallback) {
        AttestationFailedDialog.completedWithWarnings(activity, positive)
    }

    /**
     * The saved code is suggested in the field rather than in a sheet opened right away: a sheet pauses the
     * activity while the card is still at the phone, NFC reader mode goes off and Android hands the card to
     * whatever app handles it, ending the session.
     */
    private fun savedAccessCodeRequest(
        type: UserCodeType,
        isFirstAttempt: Boolean,
        dialog: NfcSessionDialog,
    ): PendingGetCredentialRequest? {
        val cardId = requestedCardId
        // after a wrong code the user types it: the saved one has just failed
        val isSuggested = type == UserCodeType.AccessCode && isFirstAttempt
        if (!isSuggested || cardId == null || !flowVariants.isAccessCodeScreensEnabled) return null

        return passwordPrompts.savedCodeRequest(cardId, sdkConfig.cardIdDisplayFormat, dialog::submitSavedAccessCode)
    }

    private fun onDialogShown() {
        readingDialog = null
    }

    private suspend fun createAndShowState(
        state: SessionViewDelegateState,
        enableHowTo: Boolean,
        message: ViewDelegateMessage? = null,
        iconScanRes: Int? = null,
    ) {
        Log.view { "createAndShowState" }
        withContext(Dispatchers.Main.immediate) {
            if (readingDialog == null) {
                Log.view { "createAndConfigDialog" }
                createAndConfigureDialog(state, enableHowTo, message, iconScanRes)
            } else {
                readingDialog?.show(state, ::onDialogShown)
            }
        }
    }

    private fun createAndConfigureDialog(
        state: SessionViewDelegateState,
        enableHowTo: Boolean,
        message: ViewDelegateMessage? = null,
        iconScanRes: Int? = null,
    ) {
        with(createReadingDialog(activity, iconScanRes)) {
            Log.view { "createReadingDialog readingDialog $this" }
            showHowTo(enableHowTo)
            setInitialMessage(message)
            setScanImage(sdkConfig.scanTagImage)
            show(state, ::onDialogShown)
        }
    }

    private fun createReadingDialog(activity: Activity, iconScanRes: Int? = null): NfcSessionDialog {
        Log.view { "createReadingDialog" }
        val compositeProvider = CompositeNfcLocationProvider(
            nfcAdapter = nfcManager.nfcAdapter,
            deviceLocationProvider = NfcAntennaLocationProvider(Build.DEVICE),
        )
        return NfcSessionDialog(
            context = activity.sdkThemeContext(),
            nfcManager = nfcManager,
            compositeProvider = compositeProvider,
            iconScanRes = iconScanRes,
            featureToggles = featureToggles,
            onSupportRequested = onSupportRequested,
        )
            .apply {
                userCodeAnalytics = this@DefaultSessionViewDelegate.userCodeAnalytics
                setOwnerActivity(activity)
                dismissWithAnimation = true
                stoppedBySession = false
                create()
                setOnCancelListener {
                    if (!stoppedBySession) nfcManager.reader.stopSession(true)
                }
                setOnDismissListener {
                    readingDialog = null
                    pendingDialogClose.run()
                }
            }
            .also {
                readingDialog = it
            }
    }

    private fun formatCardIdSuffix(cardId: String?): String? =
        cardId?.let { formatCardIdSuffix(it, sdkConfig.cardIdDisplayFormat) }

    companion object {
        private const val DIALOG_NFC_DELAY = 800L
    }
}

private fun CompletionCallback<String>.doOnUserForgotTheCode(action: () -> Unit): CompletionCallback<String> =
    { result ->
        if (result is CompletionResult.Failure && result.error is TangemSdkError.UserForgotTheCode) action()
        this(result)
    }

private fun formatCardId(cardId: String?, cardIdDisplayFormat: CardIdDisplayFormat): String? =
    cardId?.let(CardIdFormatter(cardIdDisplayFormat)::getFormattedCardId)