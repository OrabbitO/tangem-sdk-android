package com.tangem.sdk.analytics

import com.tangem.sdk.analytics.CardSdkAnalyticsEvent.InputMethod

internal class AccessCodeAttemptTracker {

    data class AcceptedAttempt(val number: Int, val inputMethod: InputMethod)

    val hasRejectedAttempts: Boolean
        get() = rejectedAttempts > 0

    private var submittedInputMethod: InputMethod? = null
    private var rejectedAttempts = 0

    fun submit(inputMethod: InputMethod) {
        submittedInputMethod = inputMethod
    }

    fun reject(): Int? {
        submittedInputMethod ?: return null
        submittedInputMethod = null
        rejectedAttempts++
        return rejectedAttempts
    }

    fun accept(): AcceptedAttempt? {
        val inputMethod = submittedInputMethod ?: return null
        val attempt = AcceptedAttempt(number = rejectedAttempts + 1, inputMethod = inputMethod)
        reset()
        return attempt
    }

    fun reset() {
        submittedInputMethod = null
        rejectedAttempts = 0
    }
}