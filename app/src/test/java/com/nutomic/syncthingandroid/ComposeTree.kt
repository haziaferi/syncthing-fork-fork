package com.nutomic.syncthingandroid

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.google.common.truth.Truth.assertWithMessage
import java.time.Duration
import kotlin.coroutines.ContinuationInterceptor
import org.robolectric.Shadows.shadowOf

/**
 * Reads a real Compose layout through its semantics tree, as TalkBack does. The project has no
 * Compose UI test library; these helpers need only Compose itself and Robolectric.
 */
object ComposeTree {

    /**
     * Runs composition, layout and a scroll animation to their end. Never returns while an endless
     * animation, such as a progress spinner, is on screen.
     */
    fun settle() {
        reviveDispatcher()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    /**
     * Compose runs its work through one dispatcher per process, which posts a message and then waits
     * for it. Robolectric empties the main looper between tests: if that drops the message, the
     * dispatcher waits for ever, and no later test in the process recomposes. The same goes for a
     * frame it waits for. Doing both again is harmless when nothing was lost.
     */
    private fun reviveDispatcher() {
        val dispatcher = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
        val callback = dispatcher.javaClass.getDeclaredField("dispatchCallback")
            .apply { isAccessible = true }.get(dispatcher) as Runnable
        Handler(Looper.getMainLooper()).post {
            callback.run()
            (callback as Choreographer.FrameCallback).doFrame(SystemClock.uptimeMillis() * 1_000_000)
        }
    }

    private fun roots(view: View): List<RootForTest> = when (view) {
        is RootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun withDescendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::withDescendants)

    private fun nodes(window: Window): List<SemanticsNode> =
        roots(window.decorView).flatMap { withDescendants(it.semanticsOwner.rootSemanticsNode) }

    private fun words(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    /** Every text and content description in [window]. */
    fun words(window: Window): List<String> = nodes(window).flatMap(::words)

    /** The control or text that reads [text]. */
    fun find(window: Window, text: String): SemanticsNode =
        nodes(window).firstOrNull { text in words(it) } ?: error("no \"$text\" among ${words(window)}")

    fun click(window: Window, text: String) {
        find(window, text).config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    /**
     * Scrolls [text] into view if something around it scrolls, then asserts that all of it is
     * inside [window], at 24 dp or more each way (R36's smallest hit area), with no word cut.
     */
    fun assertReachable(window: Window, text: String) {
        var node = find(window, text)
        val scroller = generateSequence(node.parent) { it.parent }
            .firstOrNull { SemanticsActions.ScrollBy in it.config }
        if (scroller != null) {
            val port = scroller.boundsInWindow
            val top = node.positionInWindow.y
            val bottom = top + node.size.height
            val by = if (bottom > port.bottom) bottom - port.bottom else minOf(top - port.top, 0f)
            if (by != 0f) {
                scroller.config[SemanticsActions.ScrollBy].action!!.invoke(0f, by)
                settle()
                node = find(window, text)
            }
        }
        val seen = node.boundsInWindow
        val floor = 24 * window.context.resources.displayMetrics.density
        assertWithMessage("\"$text\" visible height, px").that(seen.height).isAtLeast(floor)
        assertWithMessage("\"$text\" visible width, px").that(seen.width).isAtLeast(floor)
        assertWithMessage("\"$text\" visible height, px").that(seen.height).isWithin(1f).of(node.size.height.toFloat())
        assertWithMessage("\"$text\" visible width, px").that(seen.width).isWithin(1f).of(node.size.width.toFloat())
        assertWithMessage("\"$text\" bottom in its window").that(seen.bottom).isAtMost(window.decorView.height + 1f)
        assertWithMessage("\"$text\" right edge in its window").that(seen.right).isAtMost(window.decorView.width + 1f)
        assertNoWordBroken(node, text)
    }

    /** A label squeezed below its longest word breaks inside the word; one that wraps at spaces does not. */
    private fun assertNoWordBroken(node: SemanticsNode, text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        for (layout in layouts) {
            val drawn = layout.layoutInput.text.text
            for (line in 0 until layout.lineCount - 1) {
                assertWithMessage("\"$text\" line ${line + 1} ends at a space, not inside a word")
                    .that(drawn[layout.getLineEnd(line) - 1].isWhitespace()).isTrue()
            }
        }
    }
}
