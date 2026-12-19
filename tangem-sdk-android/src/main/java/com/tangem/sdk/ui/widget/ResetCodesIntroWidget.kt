package com.tangem.sdk.ui.widget

import android.view.View
import com.tangem.common.extensions.VoidCallback
import com.tangem.sdk.R
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.extensions.show

class ResetCodesIntroWidget(mainView: View) : BaseSessionDelegateStateWidget(mainView) {

    var onContinue: VoidCallback? = null
    var onClose: VoidCallback? = null
    var onSupport: VoidCallback? = null

    private val btnSupport = mainView.findViewById<View>(R.id.btnSupport)

    init {
        mainView.findViewById<View>(R.id.btnContinue).setOnClickListener { onContinue?.invoke() }
        mainView.findViewById<View>(R.id.btnClose).setOnClickListener { onClose?.invoke() }
        btnSupport.setOnClickListener { onSupport?.invoke() }
    }

    fun setSupportVisible(isVisible: Boolean) {
        btnSupport.show(isVisible)
    }

    override fun setState(params: SessionViewDelegateState) {
        /* No-op */
    }
}