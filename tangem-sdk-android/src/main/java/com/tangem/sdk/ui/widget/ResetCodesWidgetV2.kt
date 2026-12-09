package com.tangem.sdk.ui.widget

import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.tangem.common.CompletionResult
import com.tangem.common.extensions.VoidCallback
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.sdk.CARD_ID_SUFFIX_PREFIX
import com.tangem.sdk.R
import com.tangem.sdk.SessionViewDelegateState
import com.tangem.sdk.extensions.show
import com.tangem.sdk.ui.widget.leapfrogWidget.LeapfrogWidget
import com.tangem.sdk.ui.widget.leapfrogWidget.PropertyCalculator

/** The steps of the Forgot access code flow where the user taps the devices of the set. */
class ResetCodesWidgetV2(mainView: View) : BaseSessionDelegateStateWidget(mainView) {

    var onClose: VoidCallback? = null
    var onSupport: VoidCallback? = null

    private val tvTitle = mainView.findViewById<TextView>(R.id.tvTitle)
    private val tvMessage = mainView.findViewById<TextView>(R.id.tvMessage)
    private val btnContinue = mainView.findViewById<View>(R.id.btnContinue)
    private val btnSupport = mainView.findViewById<View>(R.id.btnSupport)

    // the card of the restored device is the first child: it goes on top for its steps
    private val leapfrogWidget = LeapfrogWidget(
        parentContainer = mainView.findViewById<FrameLayout>(R.id.cardsContainer),
        calculator = PropertyCalculator(decreaseScaleFactor = CARD_SCALE_DECREASE, yTranslationFactor = CARD_Y_SHIFT),
        isLeapView = { it.id == R.id.cardRestored || it.id == R.id.cardBackup },
    )

    init {
        mainView.findViewById<View>(R.id.btnClose).setOnClickListener { onClose?.invoke() }
        btnSupport.setOnClickListener { onSupport?.invoke() }
    }

    fun setSupportVisible(isVisible: Boolean) {
        btnSupport.show(isVisible)
    }

    override fun setState(params: SessionViewDelegateState) {
        val state = params as? SessionViewDelegateState.ResetCodes ?: return
        val suffix = state.cardIdSuffix?.let { "$CARD_ID_SUFFIX_PREFIX$it" }

        btnContinue.setOnClickListener { state.callback(CompletionResult.Success(true)) }

        when (state.state) {
            ResetPinService.State.NeedScanResetCard -> {
                tvTitle.text = suffix
                    ?.let { getFormattedString(R.string.reset_codes_prepare_device_title_format, it) }
                    ?: getString(R.string.reset_codes_prepare_device_title)
                tvMessage.setText(R.string.reset_codes_prepare_device_message)
                leapfrogWidget.initViews()
                leapfrogWidget.unfold()
                leapfrogWidget.leap()
            }
            ResetPinService.State.NeedScanConfirmationCard -> {
                tvTitle.setText(R.string.reset_codes_prepare_backup_title)
                tvMessage.setText(R.string.reset_codes_prepare_backup_message)
                leapfrogWidget.leap()
            }
            ResetPinService.State.NeedWriteResetCard -> {
                tvTitle.text = suffix
                    ?.let { getFormattedString(R.string.reset_codes_prepare_device_again_title_format, it) }
                    ?: getString(R.string.reset_codes_prepare_device_again_title)
                tvMessage.setText(R.string.reset_codes_prepare_device_message)
                leapfrogWidget.leap()
            }
            ResetPinService.State.NeedCode, ResetPinService.State.Finished -> Unit
        }
    }

    private companion object {
        // the card below is 266dp of 298dp wide and shows 16dp under the top one, as in the design
        const val CARD_SCALE_DECREASE = 0.107f
        const val CARD_Y_SHIFT = 26f
    }
}