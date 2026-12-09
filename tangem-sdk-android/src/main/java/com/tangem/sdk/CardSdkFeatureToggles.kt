package com.tangem.sdk

class CardSdkFeatureToggles(
    val isNewUserCodeUiEnabled: Boolean = false,
    /**
     * Keeps spaces at the start and end of the access code instead of trimming them, warns about them and turns off
     * pasting into the new code fields.
     *
     * Once it is on, it must never be turned off: a code set with such spaces could not be entered anymore.
     */
    val isAccessCodeEdgeSpacesEnabled: Boolean = false,
)