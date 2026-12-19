package com.tangem.sdk.passwordmanager

import com.tangem.Log
import com.tangem.common.UserCodeType
import com.tangem.common.core.ProductType

internal data class AccessCodeSave(
    val cardId: String,
    val productType: ProductType,
    val accessCode: String,
) {
    override fun toString(): String = "AccessCodeSave(cardId=$cardId, productType=$productType)"
}

/**
 * Keeps the access code set in the current session until the session ends: it is offered for saving only once
 * the card has accepted it. An entered code is never offered, only a saved one is suggested.
 */
internal class AccessCodeSaveTracker(
    private val isOfferedOnChange: () -> Boolean,
    private val isOfferedOnRestore: () -> Boolean,
) {

    @Volatile
    private var cardId: String? = null

    @Volatile
    private var productType: ProductType = ProductType.ANY

    @Volatile
    private var accessCode: String? = null

    @Volatile
    private var restoredSave: AccessCodeSave? = null

    // a command may ask for the new code while preparing, before the session starts, so the code is kept here
    fun onSessionStarted(cardId: String?, productType: ProductType) {
        this.cardId = cardId
        this.productType = productType
    }

    fun onDeviceRead(productType: ProductType) {
        this.productType = productType
    }

    fun onUserCodeChanged(type: UserCodeType, code: String) {
        if (type == UserCodeType.AccessCode && isOfferedOnChange()) accessCode = code
    }

    // the restored code is already on the card, so it is offered however the session that asked for it ends
    fun takeRestoredOnSessionFailed(): AccessCodeSave? {
        accessCode = null
        return takeRestoredOnSessionSucceeded()
    }

    // offered once the session that asked for the code ends: it goes on with the card while the code is restored
    fun onAccessCodeRestored(cardId: String?, accessCode: String) {
        if (!isOfferedOnRestore()) return
        if (cardId == null) {
            Log.error { "Cannot offer to save the restored access code: no card id" }
            return
        }
        restoredSave = AccessCodeSave(cardId = cardId, productType = productType, accessCode = accessCode)
    }

    fun takeRestoredOnSessionSucceeded(): AccessCodeSave? {
        val save = restoredSave
        restoredSave = null
        return save
    }

    fun takeOnSessionSucceeded(): AccessCodeSave? {
        val code = accessCode ?: return null
        accessCode = null
        val cardId = cardId
        if (cardId == null) {
            Log.error { "Cannot offer to save the access code: the session has no card id" }
            return null
        }
        return AccessCodeSave(cardId = cardId, productType = productType, accessCode = code)
    }
}