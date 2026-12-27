package com.nutomic.syncthingandroid.activities

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText

/**
 * Fork: the sharing lists of the folder and the device screen. Android restores views and the focus by
 * view ID, and all rows of a list use the same IDs. So when the phone was turned, every row got the switch
 * and the password of the last one, and the cursor went to the first. The screens restore the rows instead.
 */
internal object SharingRows {

    private const val FOCUSED_ROW = "sharingRowFocused"
    private const val FOCUSED_VIEW = "sharingRowFocusedView"
    private const val SELECTION_START = "sharingRowSelectionStart"
    private const val SELECTION_END = "sharingRowSelectionEnd"

    /** Keeps Android from restoring [row], which stands for the folder or device [id]. */
    @JvmStatic
    fun setUp(row: ViewGroup, id: String) {
        row.tag = id
        row.isSaveFromParentEnabled = false
    }

    @JvmStatic
    fun saveFocus(rows: ViewGroup, outState: Bundle) {
        val focused = rows.findFocus() ?: return
        val row = focused.parent as? ViewGroup ?: return
        val id = row.tag as? String ?: return
        outState.putString(FOCUSED_ROW, id)
        outState.putInt(FOCUSED_VIEW, row.indexOfChild(focused))
        if (focused is EditText) {
            outState.putInt(SELECTION_START, focused.selectionStart)
            outState.putInt(SELECTION_END, focused.selectionEnd)
        }
    }

    /** Call this after Android restored the focus. If the row is gone, [fallback] gets the focus. */
    @JvmStatic
    fun restoreFocus(rows: ViewGroup, savedState: Bundle, fallback: View) {
        val id = savedState.getString(FOCUSED_ROW) ?: return
        val row = (0 until rows.childCount).map(rows::getChildAt).firstOrNull { it.tag == id } as? ViewGroup
        val view = row?.getChildAt(savedState.getInt(FOCUSED_VIEW))
        if (view == null || !view.requestFocus()) {
            fallback.requestFocus()
            return
        }
        if (view is EditText) {
            view.setSelection(
                savedState.getInt(SELECTION_START).coerceIn(0, view.length()),
                savedState.getInt(SELECTION_END).coerceIn(0, view.length()),
            )
        }
    }
}
