package com.tangem.sdk.passwordmanager

import androidx.activity.ComponentActivity
import androidx.credentials.PendingGetCredentialRequest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.tangem.common.core.CardIdDisplayFormat
import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.SavePasswordTrigger
import com.tangem.sdk.analytics.UserCodeAnalytics
import com.tangem.sdk.nfc.NfcManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class AccessCodePasswordPrompts(
    private val activity: ComponentActivity,
    nfcManager: NfcManager,
    private val userCodeAnalytics: UserCodeAnalytics,
) {

    private val saver by lazy { AccessCodePasswordSaver(activity, nfcManager) }

    fun savedCodeRequest(
        cardId: String,
        cardIdDisplayFormat: CardIdDisplayFormat,
        onSavedCode: (String) -> Unit,
    ): PendingGetCredentialRequest {
        val request = saver.savedCodeRequest(cardId, cardIdDisplayFormat)
        return PendingGetCredentialRequest(request) { response -> saver.savedCode(response)?.let(onSavedCode) }
    }

    fun offerToSave(changed: AccessCodeSave?, restored: AccessCodeSave?, cardIdDisplayFormat: CardIdDisplayFormat) {
        when {
            changed != null -> offerToSave(changed, cardIdDisplayFormat, SavePasswordTrigger.Change)
            restored != null -> offerToSave(restored, cardIdDisplayFormat, SavePasswordTrigger.Recovery)
        }
    }

    private fun offerToSave(
        save: AccessCodeSave,
        cardIdDisplayFormat: CardIdDisplayFormat,
        trigger: SavePasswordTrigger,
    ) {
        activity.lifecycleScope.launch {
            // the session may end because the app went to the background: the sheet waits for the user to come back
            activity.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            val result = saver.offerToSave(activity, save, cardIdDisplayFormat)
            userCodeAnalytics.onSavePasswordAnswered(trigger, result)
        }
    }
}