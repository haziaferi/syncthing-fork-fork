package com.nutomic.syncthingandroid

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.robolectric.Shadows.shadowOf

/** Finds what an activity's Compose content shows, without the Compose test library. */
object ComposeSemantics {

    /** Every node, with a button's texts merged into the button. */
    fun nodes(activity: Activity): List<SemanticsNode> {
        shadowOf(Looper.getMainLooper()).idle()
        val root = checkNotNull(find(activity.window.decorView)) { "no Compose content" }
        return root.semanticsOwner.rootSemanticsNode.flatten()
    }

    /** The node whose own or merged text is [text]. */
    fun withText(activity: Activity, text: String): SemanticsNode = nodes(activity).first { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
    }

    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }

    private fun find(view: View): RootForTest? = when {
        view is RootForTest -> view
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }
}
