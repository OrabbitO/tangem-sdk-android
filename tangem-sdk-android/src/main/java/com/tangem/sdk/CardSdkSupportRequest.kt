package com.tangem.sdk

import com.tangem.common.UserCodeType

sealed interface CardSdkSupportRequest {

    data object AlreadyActivated : CardSdkSupportRequest

    data class EnterUserCode(val type: UserCodeType, val cardId: String?) : CardSdkSupportRequest

    data class ResetUserCode(val type: UserCodeType, val cardId: String?) : CardSdkSupportRequest
}