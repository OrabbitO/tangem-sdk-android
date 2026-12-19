package com.tangem.sdk

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import com.tangem.common.StringsLocator
import com.tangem.common.UserCodeType
import com.tangem.common.core.TangemError
import com.tangem.common.extensions.VoidCallback
import com.tangem.operations.resetcode.ResetCodesViewDelegate
import com.tangem.operations.resetcode.ResetPinService
import com.tangem.operations.resetcode.ResetCodesViewState
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Button
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.ResetUnavailableReason
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.Screen
import com.tangem.sdk.analytics.UserCodeAnalytics
import com.tangem.sdk.extensions.SecurityModeController
import com.tangem.sdk.extensions.sdkThemeContext
import com.tangem.sdk.ui.ResetCodesDialog

class AndroidResetCodesViewDelegate(
    val activity: Activity,
    private val onAccessCodeRestored: (cardId: String?, accessCode: String) -> Unit = { _, _ -> },
    private val featureToggles: CardSdkFeatureToggles = CardSdkFeatureToggles(),
    private val onSupportRequested: ((CardSdkSupportRequest) -> Unit)? = null,
    private val isResetIntroEnabled: () -> Boolean = { featureToggles.isNewUserCodeUiEnabled },
    private val onResetFinished: VoidCallback = {},
    private val resetUnavailableReason: (TangemError) -> ResetUnavailableReason? = { null },
    private val onResetStepChanged: (ResetPinService.State) -> Unit = {},
) : ResetCodesViewDelegate {

    override var stopSessionCallback: VoidCallback = {}

    override val stringsLocator: StringsLocator = AndroidStringLocator(activity)

    private var resetCodesDialog: ResetCodesDialog? = null

    internal var userCodeAnalytics: UserCodeAnalytics? = null

    override fun setState(state: ResetCodesViewState) {
        if (state is ResetCodesViewState.ResetCodes) onResetStepChanged(state.state)
        postUI {
            val dialog = resetCodesDialog ?: createResetCodesDialog()

            dialog.showState(state)
            SecurityModeController.setSecurityMode(dialog = dialog, value = true)
        }
    }

    // not cancel(): it would stop the session with UserCancelled before the callback passes the result
    override fun hide(callback: VoidCallback) {
        postUI(msTime = HIDE_DELAY_MS) {
            resetCodesDialog?.dismissInternal()
            onResetFinished()
            callback()
        }
    }

    override fun showError(error: TangemError) {
        postUI {
            AlertDialog.Builder(activity).apply {
                setTitle(R.string.common_error)
                setMessage(error.customMessage)
                setPositiveButton(R.string.common_ok) { _, _ ->
                }
                setOnDismissListener {
                    postUI(msTime = HIDE_DELAY_MS) { resetCodesDialog?.cancelWithoutAnalytics() }
                }
            }.create().show()
        }
    }

    override fun showAlert(title: String, message: String, onContinue: VoidCallback) {
        postUI {
            AlertDialog.Builder(activity).apply {
                setTitle(title)
                setMessage(message)
                setPositiveButton(R.string.common_ok) { _, _ ->
                }
                setOnDismissListener {
                    hide(onContinue)
                }
            }.create().show()
        }
    }

    override fun showRestored(
        type: UserCodeType,
        title: String,
        message: String,
        cardIdSuffix: String?,
        onFinish: VoidCallback,
    ) {
        postUI {
            val isShown = resetCodesDialog?.showRestored(type, cardIdSuffix, onFinish) ?: false
            if (!isShown) showRestoredAlert(type = type, title = title, message = message, onFinish = onFinish)
        }
    }

    override fun onScanFailed(type: UserCodeType, state: ResetPinService.State, error: TangemError) {
        if (type != UserCodeType.AccessCode) return
        userCodeAnalytics?.onResetCodesScanFailed(state, error)
        resetUnavailableReason(error)?.let { reason ->
            userCodeAnalytics?.onResetCodesUnavailable(reason)
            showCodeResetUnavailable()
        }
    }

    private fun showRestoredAlert(type: UserCodeType, title: String, message: String, onFinish: VoidCallback) {
        val analytics = userCodeAnalytics?.takeIf { type == UserCodeType.AccessCode }
        analytics?.onScreenOpened(Screen.ResetCodesCodeChanged)
        showAlert(title = title, message = message) {
            analytics?.onButtonTapped(Button.Finish, Screen.ResetCodesCodeChanged)
            onFinish()
        }
    }

    private fun showCodeResetUnavailable() {
        postUI {
            AlertDialog.Builder(activity)
                .setTitle(R.string.reset_codes_unavailable_title)
                .setMessage(R.string.reset_codes_unavailable_message)
                .setPositiveButton(R.string.common_got_it, null)
                .setOnDismissListener { resetCodesDialog?.cancelWithoutAnalytics() }
                .show()
        }
    }

    override fun onUserCodeRestored(type: UserCodeType, cardId: String?, code: String) {
        if (type == UserCodeType.AccessCode) onAccessCodeRestored(cardId, code)
    }

    private fun createResetCodesDialog(): ResetCodesDialog {
        return ResetCodesDialog(
            context = activity.sdkThemeContext(),
            featureToggles = featureToggles,
            onSupportRequested = onSupportRequested,
            isIntroEnabled = isResetIntroEnabled,
        ).apply {
            resetCodesDialog = this
            userCodeAnalytics = this@AndroidResetCodesViewDelegate.userCodeAnalytics

            setOwnerActivity(activity)
            dismissWithAnimation = true
            create()
            // a reused dialog keeps the layout of the previous restore, e.g. a sheet that is no longer expanded
            setOnDismissListener {
                SecurityModeController.setSecurityMode(dialog = this, value = false)
                if (resetCodesDialog === this) {
                    resetCodesDialog = null
                    onResetFinished()
                }
            }
            setOnCancelListener {
                onResetFinished()
                stopSessionCallback()
            }
        }
    }

    private companion object {
        const val HIDE_DELAY_MS = 400L
    }
}