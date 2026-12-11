package com.tangem.sdk.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.tangem.common.CompletionResult
import com.tangem.common.UserCodeType
import com.tangem.common.extensions.VoidCallback
import com.tangem.common.core.TangemSdkError
import com.tangem.operations.resetcode.ResetCodesViewState
import com.tangem.sdk.CardSdkFeatureToggles
import com.tangem.sdk.CardSdkSupportRequest
import com.tangem.sdk.R
import com.tangem.sdk.normalizeUserCode
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.extensions.hide
import com.tangem.sdk.extensions.show
import com.tangem.sdk.ui.widget.AccessCodeChangedWidget
import com.tangem.sdk.ui.widget.HeaderWidget
import com.tangem.sdk.ui.widget.PinCodeModificationWidget
import com.tangem.sdk.ui.widget.PinCodeModificationWidgetV2
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Button
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Screen
import com.tangem.sdk.analytics.UserCodeAnalytics
import com.tangem.sdk.analytics.toResetCodesScanScreen
import com.tangem.sdk.ui.widget.ResetCodesIntroWidget
import com.tangem.sdk.ui.widget.ResetCodesWidget
import com.tangem.sdk.ui.widget.ResetCodesWidgetV2

class ResetCodesDialog(
    context: Context,
    private val featureToggles: CardSdkFeatureToggles = CardSdkFeatureToggles(),
    private val onSupportRequested: ((CardSdkSupportRequest) -> Unit)? = null,
    private val isIntroEnabled: () -> Boolean = { featureToggles.isNewUserCodeUiEnabled },
) : BaseSdkDialog(context) {

    private lateinit var taskContainer: View
    private lateinit var fullScreenContainer: ViewGroup
    private lateinit var pinCodeSetChangeWidget: PinCodeModificationWidget
    private lateinit var resetCodesWidget: ResetCodesWidget
    private lateinit var headerWidget: HeaderWidget
    private var introWidget: ResetCodesIntroWidget? = null
    private var pinCodeChangeWidgetV2: PinCodeModificationWidgetV2? = null
    private var resetCodesWidgetV2: ResetCodesWidgetV2? = null
    private var accessCodeChangedWidget: AccessCodeChangedWidget? = null

    internal var userCodeAnalytics: UserCodeAnalytics? = null

    private var shownScreen: Screen? = null

    init {
        val dialogView =
            LayoutInflater.from(context).inflate(R.layout.reset_codes_widget_layout, null)
        setContentView(dialogView)
    }

    override fun setContentView(view: View) {
        super.setContentView(view)

        taskContainer = view.findViewById(R.id.taskContainer)
        fullScreenContainer = view.findViewById(R.id.fullScreenContainer)
        headerWidget = HeaderWidget(view.findViewById(R.id.llHeader))
        pinCodeSetChangeWidget = PinCodeModificationWidget(
            mainView = view.findViewById(R.id.llChangePin),
            mode = PinCodeModificationWidget.Mode.RESET,
            keepAccessCodeEdgeSpaces = featureToggles.isAccessCodeEdgeSpacesEnabled,
        )
        resetCodesWidget = ResetCodesWidget(view.findViewById(R.id.reset_codes))

        stateWidgets.add(headerWidget)
        stateWidgets.add(pinCodeSetChangeWidget)
        stateWidgets.add(resetCodesWidget)

        if (featureToggles.isNewUserCodeUiEnabled) {
            val isSupportVisible = onSupportRequested != null
            val inflater = LayoutInflater.from(view.context)
            introWidget = ResetCodesIntroWidget(
                inflateIntoFullScreenContainer(inflater, R.layout.reset_codes_intro_layout),
            ).also { widget ->
                widget.setSupportVisible(isSupportVisible)
                stateWidgets.add(widget)
            }
            pinCodeChangeWidgetV2 = PinCodeModificationWidgetV2(
                inflateIntoFullScreenContainer(inflater, R.layout.pin_code_change_layout_v2),
                featureToggles.isAccessCodeEdgeSpacesEnabled,
            ).also { widget ->
                widget.setSupportVisible(isSupportVisible)
                stateWidgets.add(widget)
            }
            resetCodesWidgetV2 = ResetCodesWidgetV2(
                inflateIntoFullScreenContainer(inflater, R.layout.reset_codes_layout_v2),
            ).also { widget ->
                widget.setSupportVisible(isSupportVisible)
                stateWidgets.add(widget)
            }
            accessCodeChangedWidget = AccessCodeChangedWidget(
                inflateIntoFullScreenContainer(inflater, R.layout.access_code_changed_layout),
            ).also(stateWidgets::add)
            roundBottomSheetTopCorners()
        }

        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        show()
    }

    private fun inflateIntoFullScreenContainer(inflater: LayoutInflater, layoutRes: Int): View {
        val view = inflater.inflate(layoutRes, fullScreenContainer, false)
        view.hide()
        fullScreenContainer.addView(view)
        return view
    }

    override fun cancel() {
        shownScreen?.let { userCodeAnalytics?.onResetCodesCanceled(it) }
        super.cancel()
    }

    fun cancelWithoutAnalytics() {
        shownScreen = null
        cancel()
    }

    fun showState(state: ResetCodesViewState) {
        if (ownerActivity == null || ownerActivity?.isFinishing == true) return
        if (!this.isShowing) this.show()

        when (state) {
            ResetCodesViewState.Empty -> {}
            is ResetCodesViewState.RequestCode -> showRequestCodeByToggle(state)
            is ResetCodesViewState.ResetCodes -> showResetCodesByToggle(state)
        }
    }

    /** Shows that the access code is restored, if the new screens are on; returns `false` otherwise. */
    fun showRestored(type: UserCodeType, cardIdSuffix: String?, onFinish: VoidCallback): Boolean {
        shownScreen = null
        val widget = accessCodeChangedWidget?.takeIf { type == UserCodeType.AccessCode } ?: return false
        if (ownerActivity == null || ownerActivity?.isFinishing == true) return true
        if (!this.isShowing) this.show()

        enableBottomSheetAnimation()
        showFullScreen(true)
        // the code is already on the device: only Finish closes the screen
        setCancelable(false)
        widget.onFinish = {
            widget.onFinish = null
            shownScreen = null
            userCodeAnalytics?.onButtonTapped(Button.Finish, Screen.ResetCodesCodeChanged)
            // a non-cancelable bottom sheet can't be hidden, so the delegate couldn't close it
            setCancelable(true)
            onFinish()
        }
        reportScreenOpened(type, Screen.ResetCodesCodeChanged)
        setStateAndShow(SessionViewDelegateState.AccessCodeChanged(cardIdSuffix), widget)
        performHapticFeedback()
        return true
    }

    private fun showRequestCodeByToggle(state: ResetCodesViewState.RequestCode) {
        // the delegate shows the next flow in the same dialog
        setCancelable(true)
        val changeWidget = pinCodeChangeWidgetV2
        // the new screens are about the access code only
        if (changeWidget == null || state.type != UserCodeType.AccessCode) {
            showRequestCode(state)
            return
        }

        enableBottomSheetAnimation()
        showFullScreen(true)
        val answer = answerOnce(state, changeWidget)
        val intro = introWidget
        if (intro != null && isIntroEnabled()) {
            showIntro(state = state, intro = intro, changeWidget = changeWidget, answer = answer)
        } else {
            showNewCode(state, changeWidget, answer)
        }
        performHapticFeedback()
    }

    private fun showRequestCode(state: ResetCodesViewState.RequestCode) {
        enableBottomSheetAnimation()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED

        headerWidget.onClose = {
            dismissWithAnimation = false
            cancel()
        }
        // userCode changes failed if an user dismiss the dialog from any moment
        pinCodeSetChangeWidget.onBottomSheetDismiss = {
            state.callback(CompletionResult.Failure(TangemSdkError.UserCancelled()))
        }
        pinCodeSetChangeWidget.onSave = {
            // disable sending the error if dialog closed after accepting an userCode
            pinCodeSetChangeWidget.onBottomSheetDismiss = null
            pinCodeSetChangeWidget.onSave = null

            state.callback(CompletionResult.Success(normalize(it, state.type)))
        }

        val viewState = SessionViewDelegateState.PinChangeRequested(
            type = state.type,
            cardId = state.cardId,
            callback = state.callback,
        )
        reportScreenOpened(state.type, Screen.ResetCodesNewCode)
        setStateAndShow(viewState, pinCodeSetChangeWidget, headerWidget)
        performHapticFeedback()
    }

    private fun answerOnce(
        state: ResetCodesViewState.RequestCode,
        changeWidget: PinCodeModificationWidgetV2,
    ): (CompletionResult<String>) -> Unit {
        // the new code screen sends the code with a delay, so it may come after the dialog is closed: the first
        // answer wins
        var isAnswered = false
        val answer: (CompletionResult<String>) -> Unit = { result ->
            if (!isAnswered) {
                isAnswered = true
                state.callback(result)
            }
        }
        // closing the dialog on the intro or on the new code screen cancels the flow until the new code is accepted
        changeWidget.onBottomSheetDismiss = { answer(CompletionResult.Failure(TangemSdkError.UserCancelled())) }
        return answer
    }

    private fun showIntro(
        state: ResetCodesViewState.RequestCode,
        intro: ResetCodesIntroWidget,
        changeWidget: PinCodeModificationWidgetV2,
        answer: (CompletionResult<String>) -> Unit,
    ) {
        intro.onClose = ::close
        intro.onSupport = { requestSupport(state.type, state.cardId) }
        intro.onContinue = {
            intro.onContinue = null
            userCodeAnalytics?.onButtonTapped(Button.Continue, Screen.ResetCodesIntro)
            showNewCode(state, changeWidget, answer)
        }

        reportScreenOpened(state.type, Screen.ResetCodesIntro)
        setStateAndShow(state.toPinChangeRequested(), intro)
    }

    private fun showNewCode(
        state: ResetCodesViewState.RequestCode,
        widget: PinCodeModificationWidgetV2,
        answer: (CompletionResult<String>) -> Unit,
    ) {
        enableBottomSheetAnimation()

        widget.onClose = ::close
        widget.onSupport = { requestSupport(state.type, state.cardId) }
        widget.onSave = { code ->
            widget.onBottomSheetDismiss = null
            widget.onSave = null
            answer(CompletionResult.Success(normalize(code, state.type)))
        }

        // the device number isn't shown: the code is changed on the device tapped in the next step
        reportScreenOpened(state.type, Screen.ResetCodesNewCode)
        setStateAndShow(state.toPinChangeRequested(), widget)
    }

    private fun reportScreenOpened(type: UserCodeType, screen: Screen) {
        if (type != UserCodeType.AccessCode || screen == shownScreen) return
        shownScreen = screen
        userCodeAnalytics?.onScreenOpened(screen)
    }

    private fun reportScanScreenOpened(state: ResetCodesViewState.ResetCodes) {
        state.state.toResetCodesScanScreen()?.let { reportScreenOpened(state.type, it) }
    }

    private fun close() {
        dismissWithAnimation = false
        cancel()
    }

    private fun requestSupport(type: UserCodeType, cardId: String?) {
        shownScreen = null
        close()
        onSupportRequested?.invoke(CardSdkSupportRequest.ResetUserCode(type, cardId))
    }

    private fun showResetCodesByToggle(state: ResetCodesViewState.ResetCodes) {
        val widget = resetCodesWidgetV2
        if (widget != null && state.type == UserCodeType.AccessCode) {
            showResetCodesV2(state, widget)
        } else {
            showResetCodes(state)
        }
    }

    private fun showResetCodesV2(state: ResetCodesViewState.ResetCodes, widget: ResetCodesWidgetV2) {
        enableBottomSheetAnimation()
        showFullScreen(true)

        widget.onClose = ::close
        widget.onSupport = { requestSupport(state.type, state.cardId) }

        val viewState = SessionViewDelegateState.ResetCodes(
            type = state.type,
            state = state.state,
            cardId = state.cardId,
            callback = state.callback,
            cardIdSuffix = state.cardIdSuffix,
        )
        reportScanScreenOpened(state)
        setStateAndShow(viewState, widget)
    }

    private fun showResetCodes(state: ResetCodesViewState.ResetCodes) {
        enableBottomSheetAnimation()
        showFullScreen(false)
        behavior.state = BottomSheetBehavior.STATE_EXPANDED

        val viewState = SessionViewDelegateState.ResetCodes(
            type = state.type,
            state = state.state,
            cardId = state.cardId,
            callback = state.callback,
        )
        reportScanScreenOpened(state)
        setStateAndShow(viewState, resetCodesWidget, headerWidget)
    }

    private fun showFullScreen(show: Boolean) {
        if (fullScreenContainer.isVisible == show) return

        taskContainer.show(!show)
        fullScreenContainer.show(show)
        val sheetHeight = if (show) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        findDesignBottomSheetView()?.let {
            it.layoutParams.height = sheetHeight
            it.requestLayout()
        }
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    private fun ResetCodesViewState.RequestCode.toPinChangeRequested() = SessionViewDelegateState.PinChangeRequested(
        type = type,
        cardId = cardId,
        callback = callback,
    )

    private fun normalize(code: String, type: UserCodeType): String {
        return normalizeUserCode(code, type, featureToggles.isAccessCodeEdgeSpacesEnabled)
    }
}