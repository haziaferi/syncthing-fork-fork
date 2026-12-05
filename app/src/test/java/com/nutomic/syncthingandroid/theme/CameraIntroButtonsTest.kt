package com.nutomic.syncthingandroid.theme

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The camera intro's four buttons use upstream's Theme.Syncthing.GreyButton, whose AppCompat parent
 * sets capitals. The fork's overrides in values-v23 and values-night-v23 turn them off (R17, ruling 8).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class CameraIntroButtonsTest {

    class ForkThemedActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.Theme_SyncthingFork)
            super.onCreate(savedInstanceState)
        }
    }

    private val ids = mapOf(
        "storage" to R.id.btnGrantStoragePerm,
        "camera" to R.id.btnGrantCameraPerm,
        "back" to R.id.btn_back,
        "continue" to R.id.btn_go,
    )

    private fun inflate(): Pair<AppCompatActivity, View> {
        val activity = Robolectric.buildActivity(ForkThemedActivity::class.java).setup().get()
        return activity to activity.layoutInflater.inflate(R.layout.activity_photo_shoot_intro, FrameLayout(activity), false)
    }

    private fun checkNotAllCaps() {
        val root = inflate().second
        for ((name, id) in ids) {
            assertWithMessage(name).that(root.findViewById<Button>(id).isAllCaps).isFalse()
        }
    }

    // SPEC:ui-design:R17
    @Test
    fun introButtons_notAllCaps() = checkNotAllCaps()

    // SPEC:ui-design:R17
    @Test
    @Config(qualifiers = "night")
    fun introButtons_night_notAllCaps() = checkNotAllCaps()

    /** The night override must keep the label colour it set for contrast (UpstreamColourOverrideTest). */
    // SPEC:ui-design:R36
    @Test
    @Config(qualifiers = "night")
    fun introButtons_night_keepColours() {
        val (activity, root) = inflate()
        val expected = activity.getColorStateList(R.color.btn_welcome_slide_color).defaultColor
        for ((name, id) in ids) {
            assertWithMessage(name).that(root.findViewById<Button>(id).textColors.defaultColor).isEqualTo(expected)
        }
    }
}
