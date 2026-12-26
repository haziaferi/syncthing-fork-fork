package com.nutomic.syncthingandroid.activities

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.SyncthingApp
import com.nutomic.syncthingandroid.permissions.PermissionPrompt
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import java.io.File
import java.io.FileNotFoundException
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** The camera screen: it opens the camera at once after the intro, and the intro asks for access. */
@RunWith(RobolectricTestRunner::class)
@Config(
    application = SyncthingApp::class,
    sdk = [37],
    shadows = [PhotoShootActivityTest.Files::class, PhotoShootActivityTest.Photos::class],
    instrumentedPackages = ["androidx.core.content"],
)
class PhotoShootActivityTest {

    /** The real FileProvider does not match Windows file paths (FileProviderPathsTest). */
    @Implements(FileProvider::class)
    class Files {
        companion object {
            @JvmStatic
            @Implementation
            fun getUriForFile(context: Context, authority: String, file: File): Uri =
                Uri.parse("content://$authority/${file.name}")
        }
    }

    /** Only photos in [taken] can be read; Android fails on the empty file a cancelled camera leaves. */
    @Implements(MediaStore.Images.Media::class)
    class Photos {
        companion object {
            val taken = mutableSetOf<Uri>()

            @JvmStatic
            @Implementation
            fun getBitmap(resolver: ContentResolver, uri: Uri?): Bitmap {
                if (uri !in taken) throw FileNotFoundException("no photo at $uri")
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            }
        }
    }

    private val app = ApplicationProvider.getApplicationContext<SyncthingApp>()

    @Before
    fun setUp() {
        Photos.taken.clear()
        ShadowEnvironment.addExternalDir("sdcard")
        val packages = shadowOf(app.packageManager)
        packages.setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, true)
        val camera = ComponentName("com.example.camera", "com.example.camera.Camera")
        packages.addActivityIfNotPresent(camera)
        packages.addIntentFilterForActivity(camera,
            IntentFilter(MediaStore.ACTION_IMAGE_CAPTURE).apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    private fun allowEverything() = shadowOf(app)
        .grantPermissions(Manifest.permission.MANAGE_EXTERNAL_STORAGE, Manifest.permission.CAMERA)

    private fun introAccepted() {
        allowEverything()
        PreferenceManager.getDefaultSharedPreferences(app).edit()
            .putBoolean(Constants.PREF_ENABLE_SYNCTHING_CAMERA, true).commit()
    }

    private fun open(): ActivityController<PhotoShootActivity> =
        Robolectric.buildActivity(PhotoShootActivity::class.java).setup()

    /** The activity Android creates in place of [old] when the phone turns. */
    private fun rotated(old: ActivityController<PhotoShootActivity>): ActivityController<PhotoShootActivity> {
        val state = Bundle()
        old.pause().saveInstanceState(state).stop().destroy()
        return Robolectric.buildActivity(PhotoShootActivity::class.java).setup(state)
    }

    private fun cameraOpened(activity: PhotoShootActivity): Uri? = shadowOf(activity).nextStartedActivity?.let {
        assertThat(it.action).isEqualTo(MediaStore.ACTION_IMAGE_CAPTURE)
        it.clipData!!.getItemAt(0).uri
    }

    private fun cameraReturns(activity: PhotoShootActivity, result: Int) {
        ReflectionHelpers.callInstanceMethod<Void>(PhotoShootActivity::class.java, activity, "onActivityResult",
            ClassParameter.from(Int::class.javaPrimitiveType, 150),
            ClassParameter.from(Int::class.javaPrimitiveType, result),
            ClassParameter.from(Intent::class.java, null))
    }

    @Test
    fun rotatedWhileTheCameraIsOpen_keepsThePhoto() {
        introAccepted()
        val first = open()
        val photo = cameraOpened(first.get())!!

        val second = rotated(first).get()

        assertThat(cameraOpened(second)).isNull()
        Photos.taken += photo
        cameraReturns(second, Activity.RESULT_OK)
        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(app.getString(R.string.photo_shoot_take_picture_success))
        assertThat(second.isFinishing).isTrue()
    }

    @Test
    fun cameraCancelled_closesTheEmptyScreen() {
        introAccepted()
        val activity = open().get()
        assertThat(cameraOpened(activity)).isNotNull()

        cameraReturns(activity, Activity.RESULT_CANCELED)

        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(app.getString(R.string.photo_shoot_take_picture_failure))
        assertThat(activity.isFinishing).isTrue()
    }

    @Test
    fun cameraCancelled_afterGoOnTheIntro_goesBackToTheIntro() {
        allowEverything()
        val first = open()
        first.get().findViewById<View>(R.id.btn_go).performClick()
        assertThat(cameraOpened(first.get())).isNotNull()

        cameraReturns(first.get(), Activity.RESULT_CANCELED)

        assertThat(first.get().isFinishing).isFalse()
        // Turning the phone keeps the intro; it does not open the camera.
        val second = rotated(first).get()
        assertThat(cameraOpened(second)).isNull()
        assertThat(second.findViewById<View>(R.id.btn_go)).isNotNull()
    }

    // SPEC:ui-design:R44
    @Test
    fun accessAllowedInSettings_grantButtonsGo() {
        // Robolectric allows all-files access by default; leave it to the permission instead.
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode("android:manage_external_storage",
            app.applicationInfo.uid, app.packageName, AppOpsManager.MODE_DEFAULT)
        val controller = open()
        val camera = controller.get().findViewById<View>(R.id.btnGrantCameraPerm)
        val storage = controller.get().findViewById<View>(R.id.btnGrantStoragePerm)
        assertThat(camera.visibility).isEqualTo(View.VISIBLE)
        assertThat(storage.visibility).isEqualTo(View.VISIBLE)

        controller.pause().stop()
        allowEverything()
        controller.restart().start().resume()

        assertThat(camera.visibility).isEqualTo(View.GONE)
        assertThat(storage.visibility).isEqualTo(View.GONE)
    }

    // SPEC:ui-design:R44
    @Test
    fun accessAllowedInSettings_theNextDenialCountsAsTheFirst() {
        val permissions = arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val controller = open()
        permissions.forEach { PermissionPrompt.blockedAfterDenial(controller.get(), it) }

        controller.pause().stop()
        shadowOf(app).grantPermissions(*permissions)
        controller.restart().start().resume()

        // Android takes both back and the user closes its new prompt.
        shadowOf(app).denyPermissions(*permissions)
        assertThat(permissions.filter { PermissionPrompt.blockedAfterDenial(controller.get(), it) }).isEmpty()
    }
}
