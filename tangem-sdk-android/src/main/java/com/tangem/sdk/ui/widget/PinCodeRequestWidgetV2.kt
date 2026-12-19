package com.tangem.sdk.ui.widget

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputLayout
import com.tangem.common.CompletionResult
import com.tangem.common.UserCodeType
import com.tangem.common.core.CompletionCallback
import com.tangem.common.core.TangemSdkError
import com.tangem.common.extensions.VoidCallback
import com.tangem.sdk.CARD_ID_SUFFIX_PREFIX
import com.tangem.sdk.R
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.extensions.dpToPx
import com.tangem.sdk.extensions.hideSoftKeyboard
import com.tangem.sdk.extensions.localizedDescription
import com.tangem.sdk.extensions.show
import com.tangem.sdk.extensions.showSoftKeyboard
import com.tangem.sdk.isSubmittableUserCode
import com.tangem.sdk.normalizeUserCode
import com.tangem.sdk.postUI
import com.tangem.sdk.ui.common.NoAutofillTextInputEditText
import com.tangem.sdk.ui.common.setupImeActionDone

class PinCodeRequestWidgetV2(
    mainView: View,
    private val keepAccessCodeEdgeSpaces: Boolean = false,
) : BaseSessionDelegateStateWidget(mainView) {

    var onContinue: CompletionCallback<String>? = null
    var onClose: VoidCallback? = null
    var onForgotTapped: VoidCallback? = null
    var onSupport: VoidCallback? = null

    private val tvTitle = mainView.findViewById<TextView>(R.id.tvTitle)
    private val tvSubtitle = mainView.findViewById<TextView>(R.id.tvSubtitle)
    private val tilPinCode = mainView.findViewById<TextInputLayout>(R.id.tilPinCode)
    private val etPinCode = mainView.findViewById<NoAutofillTextInputEditText>(R.id.etPinCode)
    private val btnForgotCode = mainView.findViewById<View>(R.id.btnForgotCode)
    private val btnContinue = mainView.findViewById<Button>(R.id.btnContinue)
    private val btnClose = mainView.findViewById<View>(R.id.btnClose)
    private val btnSupport = mainView.findViewById<View>(R.id.btnSupport)
    private val svContent = mainView.findViewById<View>(R.id.svContent)
    private val edgeSpacesNote = EdgeSpacesNote(mainView.findViewById(R.id.edgeSpacesNote), keepAccessCodeEdgeSpaces)

    private var userCodeType = UserCodeType.AccessCode

    private var lastSubmittedCode: String? = null

    private var codeResetUnavailableAlert: AlertDialog? = null

    init {
        etPinCode.setupImeActionDone { if (btnContinue.isEnabled) btnContinue.performClick() }
        etPinCode.doAfterTextChanged {
            btnContinue.isEnabled = enteredCode().isSubmittableUserCode()
            if (tilPinCode.error != null) showError(null)
            edgeSpacesNote.hide()
        }
        svContent.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) edgeSpacesNote.bringIntoView()
        }
        btnClose.setOnClickListener { onClose?.invoke() }
        btnSupport.setOnClickListener { onSupport?.invoke() }
    }

    fun setSupportVisible(isVisible: Boolean) {
        btnSupport.show(isVisible)
    }

    override fun setState(params: SessionViewDelegateState) {
        if (params !is SessionViewDelegateState.PinRequested) return

        userCodeType = params.type
        tvTitle.text = getString(
            when (params.type) {
                UserCodeType.AccessCode -> R.string.user_code_request_access_code_title
                UserCodeType.Passcode -> R.string.user_code_request_passcode_title
            },
        )
        tvSubtitle.text = params.cardIdSuffix
            ?.let { suffix ->
                val formattedSuffix = "$CARD_ID_SUFFIX_PREFIX$suffix"
                getFormattedString(R.string.user_code_request_subtitle_with_card_format, formattedSuffix)
            }
            ?: getString(R.string.user_code_request_subtitle)
        tilPinCode.hint = getString(
            when (params.type) {
                UserCodeType.AccessCode -> R.string.user_code_request_access_code_label
                UserCodeType.Passcode -> R.string.pin2
            },
        )

        etPinCode.setText("")
        etPinCode.setSavedCodeRequest(params.savedCodeRequest)
        showError(if (params.isFirstAttempt) null else params.type.wrongCodeMessage())
        showWrongCodeHint(params)
        postUI(msTime = 1000) { etPinCode.showSoftKeyboard() }

        btnContinue.setOnClickListener {
            val pin = enteredCode()
            if (pin.isSubmittableUserCode()) submitCode(pin)
        }
        btnForgotCode.show(params.showForgotButton)
        btnForgotCode.setOnClickListener {
            onForgotTapped?.invoke()
            if (params.resetUnavailableReason == null) {
                showError(null)
                submit(CompletionResult.Failure(TangemSdkError.UserForgotTheCode()))
            } else {
                showCodeResetUnavailable()
            }
        }
    }

    fun submitSavedCode(code: String) {
        etPinCode.setText(code)
        submitCode(code)
    }

    private fun enteredCode(): String {
        return normalizeUserCode(etPinCode.text?.toString().orEmpty(), userCodeType, keepAccessCodeEdgeSpaces)
    }

    private fun submitCode(code: String) {
        lastSubmittedCode = code
        submit(CompletionResult.Success(code))
    }

    private fun showWrongCodeHint(params: SessionViewDelegateState.PinRequested) {
        if (params.isFirstAttempt) lastSubmittedCode = null
        edgeSpacesNote.updateForWrongCode(params.type, params.isFirstAttempt, lastSubmittedCode)
        edgeSpacesNote.bringIntoView()
    }

    private fun submit(result: CompletionResult<String>) {
        mainView.requestFocus()
        etPinCode.hideSoftKeyboard()
        postUI(msTime = 250) { onContinue?.invoke(result) }
    }

    private fun showCodeResetUnavailable() {
        if (codeResetUnavailableAlert?.isShowing == true) return
        codeResetUnavailableAlert = AlertDialog.Builder(mainView.context)
            .setTitle(R.string.reset_codes_unavailable_title)
            .setMessage(R.string.reset_codes_unavailable_message)
            .setPositiveButton(R.string.common_got_it, null)
            .show()
    }

    private fun showError(message: String?) {
        val isError = message != null
        tilPinCode.error = message
        tilPinCode.isErrorEnabled = isError
        btnForgotCode.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = if (isError) 0 else mainView.dpToPx(FORGOT_BUTTON_TOP_DP).toInt()
        }
    }

    private fun UserCodeType.nameResId(): Int = when (this) {
        UserCodeType.AccessCode -> R.string.pin1
        UserCodeType.Passcode -> R.string.pin2
    }

    private fun UserCodeType.wrongCodeMessage(): String {
        val error = when (this) {
            UserCodeType.AccessCode -> TangemSdkError.WrongAccessCode()
            UserCodeType.Passcode -> TangemSdkError.WrongPasscode()
        }
        return String.format(error.localizedDescription(mainView.context), getString(nameResId()))
    }

    private companion object {
        const val FORGOT_BUTTON_TOP_DP = 4f
    }
}