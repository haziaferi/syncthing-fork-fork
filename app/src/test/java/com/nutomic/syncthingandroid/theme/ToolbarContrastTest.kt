package com.nutomic.syncthingandroid.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.status.ToolbarRunState
import com.nutomic.syncthingandroid.status.WidgetModels
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Everything drawn on the XML screens' toolbar, which is filled with the primary colour, against
 * the floors of SPEC:ui-design:R36: 3:1 for icons, 7:1 for the small text in the sync ring. Icons are drawn and their
 * pixels read, so a tint, a selector or an untinted PNG all count as the user sees them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolbarContrastTest {

    class ForkThemedActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
        }
    }

    private fun toolbar(): Toolbar {
        val activity = Robolectric.buildActivity(ForkThemedActivity::class.java).setup().get()
        return activity.layoutInflater.inflate(R.layout.widget_toolbar, FrameLayout(activity), false) as Toolbar
    }

    private fun fill(toolbar: Toolbar): Int = (toolbar.background as ColorDrawable).color

    private fun mostOpaquePixel(icon: Drawable): Int {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, size, size)
        icon.draw(Canvas(bitmap))
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        return pixels.maxBy { it ushr 24 }
    }

    /** The colour of a one-coloured icon: that of its most opaque pixel. */
    private fun drawnColour(icon: Drawable): Int {
        val pixel = mostOpaquePixel(icon)
        assertWithMessage("alpha of the most opaque pixel").that(pixel ushr 24).isAtLeast(200)
        return ColorUtils.setAlphaComponent(pixel, 255)
    }

    private val states = mapOf(
        "at rest" to intArrayOf(android.R.attr.state_enabled),
        "focused" to intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused),
        "pressed" to intArrayOf(android.R.attr.state_enabled, android.R.attr.state_pressed),
    )

    private fun checkMenu(menu: Int) {
        val toolbar = toolbar()
        toolbar.inflateMenu(menu)
        val icons = toolbar.menu.children.filter { it.icon != null }.toList()
        assertWithMessage("items with an icon").that(icons).isNotEmpty()
        for (item in icons) {
            for ((name, state) in states) {
                val icon = item.icon!!
                icon.state = state
                assertWithMessage("\"${item.title}\" $name")
                    .that(Contrast.ratio(drawnColour(icon), fill(toolbar))).isAtLeast(3.0)
            }
        }
    }

    // SPEC:ui-design:R36
    @Test
    fun deviceList_icons() = checkMenu(R.menu.device_list)

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun deviceList_icons_night() = checkMenu(R.menu.device_list)

    // SPEC:ui-design:R36
    @Test
    fun folderList_icons() = checkMenu(R.menu.folder_list)

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun folderList_icons_night() = checkMenu(R.menu.folder_list)

    // SPEC:ui-design:R36
    @Test
    fun folderPicker_icons() = checkMenu(R.menu.folder_picker)

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun folderPicker_icons_night() = checkMenu(R.menu.folder_picker)

    // SPEC:ui-design:R36
    @Test
    fun webView_icons() = checkMenu(R.menu.webview_options)

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun webView_icons_night() = checkMenu(R.menu.webview_options)

    /**
     * D-pad focus: the toolbar's focus highlight is only 1.1:1, so the add icons show it themselves,
     * by a colour as far from the icon at rest as an icon has to be from its background.
     */
    private fun checkAddIconsShowFocus() {
        val toolbar = toolbar()
        toolbar.inflateMenu(R.menu.device_list)
        toolbar.inflateMenu(R.menu.folder_list)
        for (id in listOf(R.id.add_device, R.id.add_folder)) {
            val item = toolbar.menu.findItem(id)
            val icon = item.icon!!
            icon.state = states.getValue("at rest")
            val atRest = drawnColour(icon)
            icon.state = states.getValue("focused")
            assertWithMessage("\"${item.title}\" focused against at rest")
                .that(Contrast.ratio(drawnColour(icon), atRest)).isAtLeast(3.0)
        }
    }

    // SPEC:ui-design:R37
    @Test
    fun addIcons_showFocus() = checkAddIconsShowFocus()

    // SPEC:ui-design:R37
    @Test
    @Config(qualifiers = "night")
    fun addIcons_showFocus_night() = checkAddIconsShowFocus()

    // SPEC:ui-design:R36
    @Test
    fun editors_icons() {
        checkMenu(R.menu.device_settings)
        checkMenu(R.menu.folder_settings)
    }

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun editors_icons_night() {
        checkMenu(R.menu.device_settings)
        checkMenu(R.menu.folder_settings)
    }

    private fun checkRunState() {
        val toolbar = toolbar()
        val view = toolbar.findViewById<ImageView>(R.id.forkRunState)
        assertWithMessage("shown before a screen follows the run state").that(view.isVisible).isFalse()
        for (state in RunState.entries) {
            val snapshot = RunSnapshot(true, state, null, -1, 0)
            ToolbarRunState.show(view, snapshot)
            assertWithMessage("$state icon").that(shadowOf(view.drawable).createdFromResId)
                .isEqualTo(WidgetModels.of(view.resources, snapshot).icon)
            assertWithMessage("$state shown").that(view.isVisible).isTrue()
            assertWithMessage("$state for TalkBack").that(view.contentDescription.toString())
                .isEqualTo(view.resources.getString(state.word))
            assertWithMessage("$state on the toolbar")
                .that(Contrast.ratio(drawnColour(view.drawable), fill(toolbar))).isAtLeast(3.0)
        }
    }

    // SPEC:ui-design:R06, SPEC:ui-design:R36
    @Test
    fun runState_icon() = checkRunState()

    // SPEC:ui-design:R06, SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun runState_icon_night() = checkRunState()

    private fun checkSyncRing() {
        val toolbar = toolbar()
        val ring = toolbar.findViewById<ProgressBar>(R.id.pbTotalSyncComplete)
        ring.progress = 100
        assertWithMessage("sync ring on the toolbar")
            .that(Contrast.ratio(drawnColour(ring.progressDrawable), fill(toolbar))).isAtLeast(3.0)
        // The filled part lies on the ring's own track, a half-transparent ring in the same place.
        val track = ColorUtils.compositeColors(mostOpaquePixel(ring.background), fill(toolbar))
        assertWithMessage("sync ring on its track")
            .that(Contrast.ratio(drawnColour(ring.progressDrawable), track)).isAtLeast(3.0)
        val percent = toolbar.findViewById<TextView>(R.id.tvTotalSyncComplete)
        assertWithMessage("percentage in the ring")
            .that(Contrast.ratio(ColorUtils.compositeColors(percent.currentTextColor, fill(toolbar)), fill(toolbar)))
            .isAtLeast(7.0)
    }

    // SPEC:ui-design:R36
    @Test
    fun syncRing_andItsNumber() = checkSyncRing()

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun syncRing_andItsNumber_night() = checkSyncRing()

    /** The overflow menu opens from the toolbar but is filled like any other menu. */
    private fun checkOverflowText() {
        val activity = Robolectric.buildActivity(ForkThemedActivity::class.java).setup().get()
        activity.setContentView(R.layout.widget_toolbar)
        val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.log_list)
        shadowOf(Looper.getMainLooper()).idle()
        toolbar.showOverflowMenu()
        shadowOf(Looper.getMainLooper()).idle()
        val popup = shadowOf(RuntimeEnvironment.getApplication()).latestPopupWindow
        val list = popup.contentView as ListView
        assertWithMessage("entries in the menu").that(list.adapter.count).isEqualTo(2)
        for (i in 0 until list.adapter.count) {
            val title = list.adapter.getView(i, null, list).findViewById<TextView>(androidx.appcompat.R.id.title)
            assertWithMessage("\"${title.text}\" on the menu")
                .that(Contrast.ratio(title.currentTextColor, drawnColour(popup.background))).isAtLeast(7.0)
        }
    }

    // SPEC:ui-design:R36
    @Test
    fun overflowMenu_text() = checkOverflowText()

    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun overflowMenu_text_night() = checkOverflowText()
}
