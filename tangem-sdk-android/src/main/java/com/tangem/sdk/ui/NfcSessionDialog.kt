package com.tangem.sdk.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.annotation.UiThread
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.tangem.Log
import com.tangem.ViewDelegateMessage
import com.tangem.common.CompletionResult
import com.tangem.common.Timer
import com.tangem.common.UserCodeType
import com.tangem.common.core.*
import com.tangem.sdk.CardSdkFeatureToggles
import com.tangem.sdk.CardSdkSupportRequest
import com.tangem.sdk.R
import com.tangem.sdk.normalizeUserCode
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Button
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.InputMethod
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Screen
import com.tangem.sdk.analytics.UserCodeAnalytics
import com.tangem.sdk.extensions.SecurityModeController
import com.tangem.sdk.extensions.hide
import com.tangem.sdk.extensions.hideSoftKeyboard
import com.tangem.sdk.extensions.show
import com.tangem.sdk.nfc.CompositeNfcLocationProvider
import com.tangem.sdk.nfc.NfcManager
import com.tangem.sdk.postUI
import com.tangem.sdk.ui.widget.*
import com.tangem.sdk.ui.widget.howTo.HowToTapWidget
import com.tangem.sdk.ui.widget.progressBar.ProgressbarStateWidget
import com.tangem.sdk.url.DefaultUrlOpener
import com.tangem.sdk.url.UrlOpener
import kotlinx.coroutines.Dispatchers
import androidx.core.view.isVisible

@Suppress("LargeClass")
class NfcSessionDialog(
    context: Context,
    private val nfcManager: NfcManager,
    private val compositeProvider: CompositeNfcLocationProvider,
    private val iconScanRes: Int? = null,
    internal val featureToggles: CardSdkFeatureToggles = CardSdkFeatureToggles(),
    private val onSupportRequested: ((CardSdkSupportRequest) -> Unit)? = null,
) : BaseSdkDialog(context) {

    private lateinit var taskContainer: ViewGroup
    private lateinit var howToContainer: ViewGroup
    private lateinit var welcomeBackContainer: ViewGroup
    private lateinit var pinCodeContainer: ViewGroup

    private lateinit var headerWidget: HeaderWidget
    private lateinit var touchCardWidget: TouchCardWidget
    private lateinit var progressStateWidget: ProgressbarStateWidget
    private lateinit var pinCodeRequestWidget: PinCodeRequestWidget
    private lateinit var pinCodeSetChangeWidget: PinCodeModificationWidget
    private lateinit var messageWidget: MessageWidget
    private lateinit var howToTapWidget: HowToTapWidget
    private lateinit var welcomeBackWidget: AlreadyActivatedWidget
    private var pinCodeRequestWidgetV2: PinCodeRequestWidgetV2? = null
    private var pinCodeChangeWidgetV2: PinCodeModificationWidgetV2? = null
    private var accessCodeChangedWidget: AccessCodeChangedWidget? = null
    private val fullScreenWidgets: List<StateWidget<SessionViewDelegateState>>
        get() = listOfNotNull(pinCodeRequestWidgetV2, pinCodeChangeWidgetV2, accessCodeChangedWidget)

    private var currentState: SessionViewDelegateState? = null

    internal var userCodeAnalytics: UserCodeAnalytics? = null
    private var isSavedAccessCodeSubmitted = false
    private val urlOpener: UrlOpener = DefaultUrlOpener(context)

    @Deprecated("Used to fix lack of security delay on cards with firmware version below 1.21")
    private var emulateSecurityDelayTimer: Timer? = null

    init {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_layout, null)
        setContentView(dialogView)
    }

    override fun setContentView(view: View) {
        super.setContentView(view)

        val nfcLocationData = compositeProvider.getLocationData()

        taskContainer = view.findViewById(R.id.taskContainer)
        howToContainer = view.findViewById(R.id.howToContainer)
        welcomeBackContainer = view.findViewById(R.id.welcomeBackContainer)
        pinCodeContainer = view.findViewById(R.id.pinCodeContainer)

        headerWidget = HeaderWidget(view.findViewById(R.id.llHeader))
        touchCardWidget = TouchCardWidget(view.findViewById(R.id.flImageContainer), nfcLocationData)
        touchCardWidget.setIconScanRes(iconScanRes)
        progressStateWidget = ProgressbarStateWidget(view.findViewById(R.id.clProgress))
        val keepEdgeSpaces = featureToggles.isAccessCodeEdgeSpacesEnabled
        pinCodeRequestWidget = PinCodeRequestWidget(view.findViewById(R.id.csPinCode), keepEdgeSpaces)
        pinCodeSetChangeWidget = PinCodeModificationWidget(
            view.findViewById(R.id.llChangePin),
            PinCodeModificationWidget.Mode.SET,
            keepEdgeSpaces,
        )
        messageWidget = MessageWidget(view.findViewById(R.id.llMessage))
        howToTapWidget = HowToTapWidget(howToContainer, nfcManager, compositeProvider)
        val layoutInflater = LayoutInflater.from(view.context)
        val welcomeBackLayout = if (featureToggles.isNewUserCodeUiEnabled) {
            R.layout.already_activated_widget_layout_v2
        } else {
            R.layout.already_activated_widget_layout
        }
        val welcomeBackView = layoutInflater.inflate(welcomeBackLayout, null)
        welcomeBackContainer.removeAllViews()
        welcomeBackContainer.addView(welcomeBackView)
        welcomeBackWidget = AlreadyActivatedWidget(welcomeBackView)
        welcomeBackWidget.setSupportVisible(onSupportRequested != null)

        stateWidgets.add(headerWidget)
        stateWidgets.add(touchCardWidget)
        stateWidgets.add(progressStateWidget)
        stateWidgets.add(pinCodeRequestWidget)
        stateWidgets.add(pinCodeSetChangeWidget)
        stateWidgets.add(messageWidget)
        stateWidgets.add(howToTapWidget)
        stateWidgets.add(welcomeBackWidget)

        if (featureToggles.isNewUserCodeUiEnabled) {
            val pinCodeView = layoutInflater.inflate(R.layout.pin_code_request_layout_v2, pinCodeContainer, false)
            pinCodeContainer.addView(pinCodeView)
            pinCodeRequestWidgetV2 = PinCodeRequestWidgetV2(pinCodeView, keepEdgeSpaces).also { widget ->
                widget.setSupportVisible(onSupportRequested != null)
                stateWidgets.add(widget)
            }
            pinCodeChangeWidgetV2 = PinCodeModificationWidgetV2(
                inflateIntoPinCodeContainer(layoutInflater, R.layout.pin_code_change_layout_v2),
                keepEdgeSpaces,
            ).also(stateWidgets::add)
            accessCodeChangedWidget = AccessCodeChangedWidget(
                inflateIntoPinCodeContainer(layoutInflater, R.layout.access_code_changed_layout),
            ).also(stateWidgets::add)
        }

        headerWidget.onHowTo = { show(SessionViewDelegateState.HowToTap) {} }

        if (featureToggles.isNewUserCodeUiEnabled) roundBottomSheetTopCorners()
        hideKeyboardWithoutTextField(view)

        behavior.skipCollapsed = true
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    // The system shows the keyboard back when the window gets the focus again, e.g. after the saved access code is
    // picked in the password manager, even though the code is already sent and no text field has the focus
    private fun hideKeyboardWithoutTextField(view: View) {
        view.viewTreeObserver.addOnGlobalLayoutListener {
            val isKeyboardShown = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (isKeyboardShown && view.findFocus() !is EditText) view.hideSoftKeyboard()
        }
    }

    private fun inflateIntoPinCodeContainer(inflater: LayoutInflater, layoutRes: Int): View {
        val view = inflater.inflate(layoutRes, pinCodeContainer, false)
        view.hide()
        pinCodeContainer.addView(view)
        return view
    }

    override fun onStop() {
        super.onStop()
        dismiss()
        SecurityModeController.setSecurityMode(dialog = this, value = false)
    }

    @UiThread
    fun showHowTo(enable: Boolean) {
        headerWidget.howToIsEnabled = enable
    }

    @UiThread
    fun setInitialMessage(message: ViewDelegateMessage?) {
        messageWidget.setInitialMessage(message)
    }

    @UiThread
    fun setMessage(message: ViewDelegateMessage?) {
        messageWidget.setMessage(message)
    }

    fun setScanImage(scanImage: ScanTagImage) {
        touchCardWidget.setScanImage(scanImage)
    }

    fun show(state: SessionViewDelegateState, onDialogShowed: () -> Unit) {
        postUI {
            if (ownerActivity?.isFinishing == true) return@postUI
            if (isHiddenByCardEvent(state)) return@postUI
            if (!this.isShowing) {
                show()
            }

            setSecurityModelIfPinCode(state)

            handleSessionViewDelegateState(state, onDialogShowed)

            currentState = state
        }
    }

    // the card stays in the NFC field after the code is written: its events must not replace the success screen
    private fun isHiddenByCardEvent(state: SessionViewDelegateState): Boolean {
        if (currentState !is SessionViewDelegateState.AccessCodeChanged) return false
        return state is SessionViewDelegateState.TagConnected ||
            state is SessionViewDelegateState.TagLost ||
            state is SessionViewDelegateState.WrongCard ||
            state is SessionViewDelegateState.Ready
    }

    private fun setSecurityModelIfPinCode(state: SessionViewDelegateState) {
        if (state is SessionViewDelegateState.PinRequested || state is SessionViewDelegateState.PinChangeRequested) {
            SecurityModeController.setSecurityMode(dialog = this, value = true)
        } else if (SecurityModeController.isEnabled) { // if current state isn't pin code and Security mode is enabled
            SecurityModeController.setSecurityMode(dialog = this, value = false)
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun handleSessionViewDelegateState(state: SessionViewDelegateState, onDialogShowed: () -> Unit) {
        when (state) {
            is SessionViewDelegateState.Ready -> onReady(state)
            is SessionViewDelegateState.Success -> onSuccess(state, onDialogShowed)
            is SessionViewDelegateState.Error -> onError(state)
            is SessionViewDelegateState.SecurityDelay -> onSecurityDelay(state)
            is SessionViewDelegateState.Delay -> onDelay(state)
            is SessionViewDelegateState.PinRequested -> onPinRequestedByToggle(state)
            is SessionViewDelegateState.PinChangeRequested -> onPinChangeRequestedByToggle(state)
            is SessionViewDelegateState.AccessCodeChanged -> onAccessCodeChanged(state, onDialogShowed)
            is SessionViewDelegateState.WrongCard -> onWrongCard(state)
            is SessionViewDelegateState.TagConnected -> onTagConnected(state)
            is SessionViewDelegateState.TagLost -> onTagLost(state)
            is SessionViewDelegateState.HowToTap -> howToTap(state)
            is SessionViewDelegateState.AlreadyActivated -> alreadyActivated(state, state.callback)
            is SessionViewDelegateState.None,
            is SessionViewDelegateState.ResetCodes,
            -> Unit
        }
    }

    private fun onReady(state: SessionViewDelegateState.Ready) {
        setStateAndShow(state, headerWidget, touchCardWidget, messageWidget)
    }

    private fun onSuccess(state: SessionViewDelegateState.Success, onDialogShowed: () -> Unit) {
        setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
        performHapticFeedback()
        postUI(msTime = 100) {
            dismissInternal()
            onDialogShowed()
        }
    }

    private fun onError(state: SessionViewDelegateState.Error) {
        setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
        performHapticFeedback()
    }

    private fun onSecurityDelay(state: SessionViewDelegateState.SecurityDelay) {
        if (state.ms == SessionEnvironment.missingSecurityDelayCode) {
            activateTrickySecurityDelay(state.totalDurationSeconds.toLong())
            return
        }
        setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
        performHapticFeedback()
    }

    private fun onDelay(state: SessionViewDelegateState.Delay) {
        setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
        performHapticFeedback()
    }

    private fun onPinRequested(state: SessionViewDelegateState.PinRequested) {
        val delayMs = if (currentState is SessionViewDelegateState.SecurityDelay) SECURITY_DELAY_MS else 0L

        postUI(delayMs) {
            enableBottomSheetAnimation()
            headerWidget.onClose = {
                dismissWithAnimation = false
                cancel()
            }
            behavior.state = BottomSheetBehavior.STATE_EXPANDED

            // pincode entering failed if an user dismiss the dialog from any moment
            pinCodeRequestWidget.onBottomSheetDismiss = {
                reportEnterCodeClosed(state)
                state.callback(CompletionResult.Failure(TangemSdkError.UserCancelled()))
            }

            pinCodeRequestWidget.onContinue = {
                if (it.isUserForgotTheCode()) reportForgotTapped(state)
                reportEnterCodeResult(state, it)
                enableBottomSheetAnimation()
                pinCodeRequestWidget.onContinue = null
                pinCodeRequestWidget.onBottomSheetDismiss = null
                setStateAndShow(getEmptyOnReadyEvent(), headerWidget, touchCardWidget, messageWidget)
                postUI(msTime = 200) { state.callback(it) }
            }

            reportEnterCodeOpened(state)
            setStateAndShow(state, headerWidget, pinCodeRequestWidget)
            performHapticFeedback()
        }
    }

    private fun onPinRequestedByToggle(state: SessionViewDelegateState.PinRequested) {
        val widgetV2 = pinCodeRequestWidgetV2
        if (widgetV2 != null) onPinRequestedV2(state, widgetV2) else onPinRequested(state)
    }

    private fun onPinRequestedV2(state: SessionViewDelegateState.PinRequested, widget: PinCodeRequestWidgetV2) {
        val delayMs = if (currentState is SessionViewDelegateState.SecurityDelay) SECURITY_DELAY_MS else 0L

        postUI(delayMs) {
            enableBottomSheetAnimation()
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            showPinCodeContainer(true)

            widget.onClose = {
                dismissWithAnimation = false
                cancel()
            }
            var isClosedForSupport = false
            widget.onSupport = {
                widget.onSupport = null
                isClosedForSupport = true
                dismissWithAnimation = false
                cancel()
                onSupportRequested?.invoke(CardSdkSupportRequest.EnterUserCode(state.type, state.cardId))
            }
            widget.onBottomSheetDismiss = {
                if (!isClosedForSupport) reportEnterCodeClosed(state)
                state.callback(CompletionResult.Failure(TangemSdkError.UserCancelled()))
            }
            widget.onForgotTapped = {
                reportForgotTapped(state)
                state.resetUnavailableReason?.let { reason -> userCodeAnalytics?.onResetCodesUnavailable(reason) }
            }
            widget.onContinue = {
                reportEnterCodeResult(state, it)
                enableBottomSheetAnimation()
                widget.onContinue = null
                widget.onBottomSheetDismiss = null
                setStateAndShow(getEmptyOnReadyEvent(), headerWidget, touchCardWidget, messageWidget)
                postUI(msTime = 200) { state.callback(it) }
            }

            reportEnterCodeOpened(state)
            setStateAndShow(state, headerWidget, widget)
            performHapticFeedback()
        }
    }

    fun submitSavedAccessCode(code: String) {
        postUI {
            // the user may have typed and sent a code while the password manager sheet was open
            if (currentState !is SessionViewDelegateState.PinRequested) return@postUI
            isSavedAccessCodeSubmitted = true
            pinCodeRequestWidgetV2?.submitSavedCode(code)
        }
    }

    private fun showPinCodeContainer(show: Boolean) {
        taskContainer.show(!show)
        pinCodeContainer.show(show)
        val sheetHeight = if (show) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        findDesignBottomSheetView()?.let {
            it.layoutParams.height = sheetHeight
            it.requestLayout()
        }
    }

    private fun onPinChangeRequestedByToggle(state: SessionViewDelegateState.PinChangeRequested) {
        val widgetV2 = pinCodeChangeWidgetV2
        if (widgetV2 != null && state.type == UserCodeType.AccessCode) {
            onPinChangeRequestedV2(state, widgetV2)
        } else {
            onPinChangeRequested(state)
        }
    }

    private fun onPinChangeRequestedV2(
        state: SessionViewDelegateState.PinChangeRequested,
        widget: PinCodeModificationWidgetV2,
    ) {
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        showPinCodeContainer(true)

        widget.onClose = {
            dismissWithAnimation = false
            cancel()
        }
        widget.onBottomSheetDismiss = {
            state.callback(CompletionResult.Failure(TangemSdkError.UserCancelled()))
        }
        widget.onSave = { code ->
            enableBottomSheetAnimation()
            widget.onBottomSheetDismiss = null
            widget.onSave = null
            setStateAndShow(getEmptyOnReadyEvent(), headerWidget, touchCardWidget, messageWidget)
            postUI(msTime = 200) { state.callback(CompletionResult.Success(state.normalize(code))) }
        }

        reportNewCodeOpened(state)
        setStateAndShow(state, widget)
        performHapticFeedback()
    }

    private fun onAccessCodeChanged(state: SessionViewDelegateState.AccessCodeChanged, onFinished: () -> Unit) {
        val widget = accessCodeChangedWidget ?: return
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        showPinCodeContainer(true)

        // the code is already on the card, so closing the screen in any way finishes the flow
        widget.onBottomSheetDismiss = {
            widget.onFinish = null
            onFinished()
        }
        widget.onFinish = {
            widget.onFinish = null
            widget.onBottomSheetDismiss = null
            dismissInternal()
            onFinished()
        }

        setStateAndShow(state, widget)
        performHapticFeedback()
    }

    private fun onPinChangeRequested(state: SessionViewDelegateState.PinChangeRequested) {
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED

        headerWidget.howToIsEnabled = false
        headerWidget.onClose = {
            dismissWithAnimation = false
            cancel()
        }
        // userCode changes failed if an user dismiss the dialog from any moment
        pinCodeSetChangeWidget.onBottomSheetDismiss = {
            state.callback(CompletionResult.Failure(TangemSdkError.UserCancelled()))
        }
        pinCodeSetChangeWidget.onSave = {
            enableBottomSheetAnimation()
            // disable sending the error if dialog closed after accepting an userCode
            pinCodeSetChangeWidget.onBottomSheetDismiss = null
            pinCodeSetChangeWidget.onSave = null

            setStateAndShow(getEmptyOnReadyEvent(), headerWidget, touchCardWidget, messageWidget)
            postUI(msTime = 200) { state.callback(CompletionResult.Success(state.normalize(it))) }
        }

        reportNewCodeOpened(state)
        setStateAndShow(state, headerWidget, pinCodeSetChangeWidget)
        performHapticFeedback()
    }

    private fun onTagLost(state: SessionViewDelegateState) {
        when (currentState) {
            is SessionViewDelegateState.Success,
            is SessionViewDelegateState.PinRequested,
            is SessionViewDelegateState.PinChangeRequested,
            is SessionViewDelegateState.AccessCodeChanged,
            is SessionViewDelegateState.Error,
            -> {
                return
            }

            else -> {
                setStateAndShow(state, headerWidget, touchCardWidget, messageWidget)
            }
        }
    }

    private fun onTagConnected(state: SessionViewDelegateState) {
        setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
    }

    private fun onWrongCard(state: SessionViewDelegateState.WrongCard) {
        Log.view { "showing wrong card. Type: ${state.wrongValueType}" }
        if (currentState !is SessionViewDelegateState.WrongCard) {
            performHapticFeedback()
            setStateAndShow(state, headerWidget, progressStateWidget, messageWidget)
            postUI(msTime = 4000) {
                currentState = getEmptyOnReadyEvent()
                setStateAndShow(currentState!!, headerWidget, touchCardWidget, messageWidget)
            }
        }
    }

    private fun howToTap(state: SessionViewDelegateState) {
        Log.view { "showing how to tap" }
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        taskContainer.hide()
        findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT }
        howToContainer.show()

        howToTapWidget.previousState = currentState
        howToTapWidget.onCloseListener = {
            howToTapWidget.onCloseListener = null
            enableBottomSheetAnimation()
            howToContainer.hide()
            findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT }
            taskContainer.show()

            howToTapWidget.previousState?.let {
                howToTapWidget.setState(it)
                show(it) {}
            }
            howToTapWidget.previousState = null
        }
        setStateAndShow(state, howToTapWidget)
    }

    private fun alreadyActivated(state: SessionViewDelegateState, callback: CompletionCallback<Unit>) {
        Log.view { "showing alreadyActivated" }
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        taskContainer.hide()
        findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT }
        howToContainer.hide()
        welcomeBackContainer.show()

        welcomeBackWidget.onConfirm = {
            welcomeBackWidget.onConfirm = null
            userCodeAnalytics?.onButtonTapped(Button.ActivatedEarlier, Screen.AlreadyActivated)
            welcomeBackContainer.hide()
            taskContainer.show()
            findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT }
            setStateAndShow(getEmptyOnReadyEvent(), headerWidget, touchCardWidget, messageWidget)
            callback.invoke(CompletionResult.Success(Unit))
        }

        welcomeBackWidget.onJustBoughtClick = {
            welcomeBackWidget.onJustBoughtClick = null
            userCodeAnalytics?.onButtonTapped(Button.NewWallet, Screen.AlreadyActivated)
            urlOpener.openUrlExternalBrowser(getPreactivatedWalletsUrl(context))
            welcomeBackContainer.hide()
            taskContainer.show()
            findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT }
            dismissInternal()
            callback.invoke(CompletionResult.Failure(TangemSdkError.UserCancelled()))
        }

        welcomeBackWidget.onClose = {
            welcomeBackWidget.onClose = null
            userCodeAnalytics?.onButtonTapped(Button.Close, Screen.AlreadyActivated)
            closeAlreadyActivated(callback)
        }

        welcomeBackWidget.onSupport = {
            welcomeBackWidget.onSupport = null
            closeAlreadyActivated(callback)
            onSupportRequested?.invoke(CardSdkSupportRequest.AlreadyActivated)
        }
        userCodeAnalytics?.onScreenOpened(Screen.AlreadyActivated)
        setStateAndShow(state, welcomeBackWidget)
    }

    private fun reportEnterCodeOpened(state: SessionViewDelegateState.PinRequested) {
        isSavedAccessCodeSubmitted = false
        if (state.type == UserCodeType.AccessCode) userCodeAnalytics?.onScreenOpened(Screen.EnterAccessCode)
    }

    private fun reportEnterCodeResult(state: SessionViewDelegateState.PinRequested, result: CompletionResult<String>) {
        val analytics = userCodeAnalytics ?: return
        if (state.type != UserCodeType.AccessCode) return
        when {
            result is CompletionResult.Success -> {
                val inputMethod = if (isSavedAccessCodeSubmitted) InputMethod.Autofill else InputMethod.Typed
                analytics.onAccessCodeSubmitted(inputMethod)
            }
            result.isUserForgotTheCode() -> analytics.onResetCodesStarted()
        }
    }

    private fun reportForgotTapped(state: SessionViewDelegateState.PinRequested) {
        if (state.type == UserCodeType.AccessCode) {
            userCodeAnalytics?.onButtonTapped(Button.ForgotCode, Screen.EnterAccessCode)
        }
    }

    private fun reportEnterCodeClosed(state: SessionViewDelegateState.PinRequested) {
        if (state.type == UserCodeType.AccessCode) userCodeAnalytics?.onEnterAccessCodeClosed()
    }

    private fun reportNewCodeOpened(state: SessionViewDelegateState.PinChangeRequested) {
        if (state.type == UserCodeType.AccessCode) userCodeAnalytics?.onScreenOpened(Screen.ChangeAccessCodeNewCode)
    }

    private fun CompletionResult<String>.isUserForgotTheCode(): Boolean =
        this is CompletionResult.Failure && error is TangemSdkError.UserForgotTheCode

    private fun closeAlreadyActivated(callback: CompletionCallback<Unit>) {
        welcomeBackContainer.hide()
        taskContainer.show()
        findDesignBottomSheetView()?.let { it.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT }
        dismissInternal()
        callback.invoke(CompletionResult.Failure(TangemSdkError.UserCancelled()))
    }

    override fun setStateAndShow(
        state: SessionViewDelegateState,
        vararg views: StateWidget<SessionViewDelegateState>,
    ) {
        handleStateForTrickySecurityDelay(state)
        if (pinCodeContainer.isVisible && fullScreenWidgets.none { it in views }) {
            showPinCodeContainer(false)
        }
        super.setStateAndShow(state, *views)
    }

    @Deprecated("Used to fix lack of security delay on cards with firmware version below 1.21")
    private fun activateTrickySecurityDelay(totalDuration: Long) {
        val timer = Timer(period = totalDuration, step = 100L, delayMs = 1000L, dispatcher = Dispatchers.IO)
        timer.onComplete = {
            postUI { onSecurityDelay(SessionViewDelegateState.SecurityDelay(0, 0, ProductType.ANY)) }
        }
        timer.onTick = {
            postUI {
                onSecurityDelay(
                    SessionViewDelegateState.SecurityDelay(
                        ms = (totalDuration - it).toInt(),
                        totalDurationSeconds = 0,
                        productType = ProductType.ANY,
                    ),
                )
            }
        }
        timer.start()
        emulateSecurityDelayTimer = timer
    }

    @Deprecated("Used to fix lack of security delay on cards with firmware version below 1.21")
    private fun handleStateForTrickySecurityDelay(state: SessionViewDelegateState) {
        if (emulateSecurityDelayTimer == null) return

        when (state) {
            SessionViewDelegateState.TagConnected -> {
                emulateSecurityDelayTimer?.period?.let { activateTrickySecurityDelay(it) }
            }

            is SessionViewDelegateState.TagLost -> {
                emulateSecurityDelayTimer?.cancel()
            }

            is SessionViewDelegateState.SecurityDelay -> {
                // do nothing for saving the securityDelay timer logic
            }

            else -> {
                emulateSecurityDelayTimer?.cancel()
                emulateSecurityDelayTimer = null
            }
        }
    }

    private fun getEmptyOnReadyEvent(): SessionViewDelegateState {
        return SessionViewDelegateState.Ready(headerWidget.cardId, ProductType.ANY)
    }

    private fun getPreactivatedWalletsUrl(context: Context): String {
        val defaultLanguage = "en"
        val supportedLanguages = setOf("en", "es", "de", "ja", "ru")
        val deviceLocales = context.resources.configuration.locales
        val currentLanguage = if (deviceLocales.isEmpty) {
            defaultLanguage
        } else {
            deviceLocales[0].language
        }
        val actualLanguage = if (currentLanguage in supportedLanguages) {
            currentLanguage
        } else {
            defaultLanguage
        }
        val deviceLang = currentLanguage.uppercase()
        return "https://tangem.com/embed/$actualLanguage/blog/post/preactivated-wallets/" +
            "?utm_source=tangem-app&utm_medium=app" +
            "&utm_campaign=articles-sdk-$actualLanguage&utm_content=devicelang-$deviceLang"
    }

    private fun SessionViewDelegateState.PinChangeRequested.normalize(code: String): String {
        return normalizeUserCode(code, type, featureToggles.isAccessCodeEdgeSpacesEnabled)
    }

    private companion object {
        const val SECURITY_DELAY_MS = 950L
    }
}