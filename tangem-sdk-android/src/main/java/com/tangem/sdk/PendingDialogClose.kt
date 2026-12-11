package com.tangem.sdk

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * What closing the session dialog must still do, e.g. offer to save the access code written to the card: the dialog
 * can also be closed without the user, when the app goes to the background and the session is stopped.
 */
internal class PendingDialogClose {

    private val pending = AtomicReference<(() -> Unit)?>(null)

    /** Returns [action] made to run only once, whether the user closes the dialog or [run] is called. */
    fun set(action: () -> Unit): () -> Unit {
        val isDone = AtomicBoolean(false)
        val once = { if (!isDone.getAndSet(true)) action() }
        pending.set(once)
        return once
    }

    fun run() {
        pending.getAndSet(null)?.invoke()
    }
}