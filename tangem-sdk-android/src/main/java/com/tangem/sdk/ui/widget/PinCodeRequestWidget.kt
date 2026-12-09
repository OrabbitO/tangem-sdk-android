package com.tangem.sdk.ui.widget

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.tangem.common.CompletionResult
import com.tangem.common.UserCodeType
import com.tangem.common.core.CompletionCallback
import com.tangem.common.core.TangemSdkError
import com.tangem.sdk.R
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.extensions.hideSoftKeyboard
import com.tangem.sdk.extensions.localizedDescription
import com.tangem.sdk.extensions.show
import com.tangem.sdk.extensions.showSoftKeyboard
import com.tangem.sdk.normalizeUserCode
import com.tangem.sdk.postUI
import com.tangem.sdk.ui.common.setupImeActionDone

/**
[REDACTED_AUTHOR]
 */
class PinCodeRequestWidget(
    mainView: View,
    private val keepAccessCodeEdgeSpaces: Boolean = false,
) : BaseSessionDelegateStateWidget(mainView) {

    var onContinue: CompletionCallback<String>? = null

    private val tilPinCode = mainView.findViewById<TextInputLayout>(R.id.tilPinCode)
    private val etPinCode = tilPinCode.findViewById<TextInputEditText>(R.id.etPinCode)
    private val btnContinue = mainView.findViewById<Button>(R.id.btnContinue)
    private val btnForgotCode = mainView.findViewById<Button>(R.id.btnForgotCode)
    private val tvWarningMessage = mainView.findViewById<TextView>(R.id.tvWarningMessage)
    private val edgeSpacesNote = EdgeSpacesNote(mainView.findViewById(R.id.edgeSpacesNote), keepAccessCodeEdgeSpaces)

    /** The code sent last time, to tell the user about edge spaces if the card rejects it. */
    private var lastSubmittedCode: String? = null

    init {
        tilPinCode.hint = getString(R.string.pin1)
        tvWarningMessage.setText(R.string.tangem_never_pregenerate_access_code_alert)

        etPinCode.setupImeActionDone(btnContinue::performClick)
        etPinCode.doAfterTextChanged { edgeSpacesNote.hide() }
    }

    override fun setState(params: SessionViewDelegateState) {
        when (params) {
            is SessionViewDelegateState.PinRequested -> {
                val code = when (params.type) {
                    UserCodeType.AccessCode -> getString(R.string.pin1)
                    UserCodeType.Passcode -> getString(R.string.pin2)
                }
                tilPinCode.hint = code
                tilPinCode.error = if (params.isFirstAttempt) {
                    null
                } else {
                    when (params.type) {
                        UserCodeType.AccessCode -> String.format(
                            TangemSdkError.WrongAccessCode().localizedDescription(mainView.context),
                            mainView.context.getString(R.string.pin1),
                        )
                        UserCodeType.Passcode -> String.format(
                            TangemSdkError.WrongPasscode().localizedDescription(mainView.context),
                            mainView.context.getString(R.string.pin2),
                        )
                    }
                }

                etPinCode.setText("")
                showWrongCodeHint(params)
                postUI(msTime = 1000) { etPinCode.showSoftKeyboard() }

                btnContinue.setOnClickListener {
                    val pin = normalizeUserCode(etPinCode.text.toString(), params.type, keepAccessCodeEdgeSpaces)
                    if (pin.isBlank()) {
                        tilPinCode.error = mainView.context.getString(R.string.pin_enter, code)
                    } else {
                        tilPinCode.error = null
                        tilPinCode.isErrorEnabled = false
                        mainView.requestFocus()
                        etPinCode.hideSoftKeyboard()
                        lastSubmittedCode = pin
                        postUI(msTime = 250) {
                            onContinue?.invoke(CompletionResult.Success(pin))
                        }
                    }
                }
                btnForgotCode.show(params.showForgotButton)
                btnForgotCode.setOnClickListener {
                    tilPinCode.error = null
                    tilPinCode.isErrorEnabled = false
                    mainView.requestFocus()
                    etPinCode.hideSoftKeyboard()
                    postUI(msTime = 250) {
                        onContinue?.invoke(CompletionResult.Failure(TangemSdkError.UserForgotTheCode()))
                    }
                }
            }
            else -> Unit
        }
    }

    private fun showWrongCodeHint(params: SessionViewDelegateState.PinRequested) {
        if (params.isFirstAttempt) lastSubmittedCode = null
        edgeSpacesNote.updateForWrongCode(params.type, params.isFirstAttempt, lastSubmittedCode)
    }
}