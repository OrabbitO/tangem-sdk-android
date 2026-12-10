package com.tangem.sdk.ui.widget

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import com.tangem.common.UserCodeType
import com.tangem.sdk.NewCodeEdgeSpacesCheck
import com.tangem.sdk.R
import com.tangem.sdk.extensions.hide
import com.tangem.sdk.extensions.show
import com.tangem.sdk.hasEdgeSpaces

internal class EdgeSpacesNote(private val root: View, private val isEnabled: Boolean) {

    private val tvText = root.findViewById<TextView>(R.id.tvEdgeSpacesNote)
    private val newCodeCheck = NewCodeEdgeSpacesCheck(isEnabled)

    /** Returns false and shows the warning on the first tap with a new code that has edge spaces. */
    fun confirmNewCode(type: UserCodeType, code: String): Boolean {
        if (!newCodeCheck.needsWarning(type, code)) return true
        update(isShown = true, R.string.user_code_edge_spaces_warning)
        return false
    }

    fun onNewCodeChanged(code: String) {
        if (newCodeCheck.onCodeChanged(code)) hide()
    }

    fun updateForWrongCode(type: UserCodeType, isFirstAttempt: Boolean, lastSubmittedCode: String?) {
        val isShown = type == UserCodeType.AccessCode && !isFirstAttempt && lastSubmittedCode?.hasEdgeSpaces() == true
        update(isShown, R.string.user_code_edge_spaces_wrong_code_hint)
    }

    fun reset() {
        newCodeCheck.reset()
        hide()
    }

    fun hide() {
        root.hide()
    }

    private fun update(isShown: Boolean, @StringRes textRes: Int) {
        if (isEnabled && isShown) {
            tvText.setText(textRes)
            root.show()
        } else {
            root.hide()
        }
    }
}