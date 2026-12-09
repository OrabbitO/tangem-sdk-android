package com.tangem.sdk.ui.common

import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import com.google.android.material.textfield.TextInputEditText
import com.tangem.sdk.R

internal fun TextInputEditText.disableContextMenu() {
    setOnCreateContextMenuListener { _, _, _ -> }

    customInsertionActionModeCallback = EmptyActionModeCallback
    customSelectionActionModeCallback = EmptyActionModeCallback

    setTextIsSelectable(false)

    isLongClickable = false
    setOnLongClickListener { false }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        setTextSelectHandle(R.drawable.empty_text_selector)
        setTextSelectHandleLeft(R.drawable.empty_text_selector)
        setTextSelectHandleRight(R.drawable.empty_text_selector)
    }
}

internal fun TextInputEditText.setupImeActionDone(action: () -> Unit) {
    imeOptions = EditorInfo.IME_ACTION_DONE

    setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) {
            action()
            true
        } else {
            false
        }
    }
}

/**
 * Turns pasting from the clipboard on or off: the Paste items are removed from the text menus, and clipboard content
 * is dropped. A keyboard's own clipboard suggestions are typed by the keyboard, so they are not blocked.
 */
internal fun EditText.setPasteEnabled(isEnabled: Boolean) {
    val callback = if (isEnabled) null else NoPasteActionModeCallback
    customInsertionActionModeCallback = callback
    customSelectionActionModeCallback = callback
    ViewCompat.setOnReceiveContentListener(
        this,
        if (isEnabled) null else arrayOf("text/*"),
        if (isEnabled) null else NoClipboardContentListener,
    )
}

private object NoPasteActionModeCallback : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = removePasteItems(menu)
    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = removePasteItems(menu)
    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
    override fun onDestroyActionMode(mode: ActionMode?) = Unit

    private fun removePasteItems(menu: Menu?): Boolean {
        menu?.removeItem(android.R.id.paste)
        menu?.removeItem(android.R.id.pasteAsPlainText)
        return true
    }
}

private object NoClipboardContentListener : androidx.core.view.OnReceiveContentListener {
    override fun onReceiveContent(view: android.view.View, payload: ContentInfoCompat): ContentInfoCompat? {
        return if (payload.source == ContentInfoCompat.SOURCE_CLIPBOARD) null else payload
    }
}

private object EmptyActionModeCallback : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
    override fun onDestroyActionMode(mode: ActionMode?) = Unit
}