package com.tangem.sdk.ui.widget

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import com.tangem.common.UserCodeType
import com.tangem.sdk.R
import com.tangem.sdk.extensions.hide
import com.tangem.sdk.extensions.show
import com.tangem.sdk.hasEdgeSpaces

/**
 * The warning about spaces at the start or end of the access code, from `user_code_edge_spaces_note.xml`.
 * It is shown only while [isEnabled], see [com.tangem.sdk.CardSdkFeatureToggles.isAccessCodeEdgeSpacesEnabled].
 */
internal class EdgeSpacesNote(private val root: View, private val isEnabled: Boolean) {

    private val tvText = root.findViewById<TextView>(R.id.tvEdgeSpacesNote)

    /** On the new code screens: warns while any of the [codes] starts or ends with a space. */
    fun updateForNewCode(type: UserCodeType, vararg codes: String) {
        val isShown = type == UserCodeType.AccessCode && codes.any { it.hasEdgeSpaces() }
        update(isShown, R.string.user_code_edge_spaces_warning)
    }

    /**
     * After a wrong code: the edge spaces of codes set before they were kept are lost, so a code typed with them
     * may be one of those.
     */
    fun updateForWrongCode(type: UserCodeType, isFirstAttempt: Boolean, lastSubmittedCode: String?) {
        val isShown = type == UserCodeType.AccessCode && !isFirstAttempt && lastSubmittedCode?.hasEdgeSpaces() == true
        update(isShown, R.string.user_code_edge_spaces_wrong_code_hint)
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