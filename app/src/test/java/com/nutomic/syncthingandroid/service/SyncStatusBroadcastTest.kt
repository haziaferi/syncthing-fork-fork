package com.nutomic.syncthingandroid.service

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.model.Folder
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The folder-sync-complete broadcast names the action and the permission with this app's package
 * name in front, as the manifest declares the permission; without it no subscriber could hold it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37])
class SyncStatusBroadcastTest {

    private val pkg = "com.example.app"

    @Test
    fun intent_actionCarriesPackageName() {
        val folder = Folder().apply { id = "abc"; label = "Photos"; path = "/sdcard/DCIM" }
        val intent = RestApi.folderSyncCompleteIntent(pkg, "DEVICE", folder, "idle")
        assertThat(intent.action).isEqualTo("$pkg.ACTION_NOTIFY_FOLDER_SYNC_COMPLETE")
        assertThat(intent.getStringExtra("folderId")).isEqualTo("abc")
        assertThat(intent.getStringExtra("folderState")).isEqualTo("idle")
    }

    @Test
    fun send_requiresTheManifestPermission() {
        val sent = mutableListOf<Pair<Intent, String?>>()
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Application>()) {
            override fun getPackageName() = pkg
            override fun sendBroadcast(intent: Intent, receiverPermission: String?) {
                sent += Intent(intent) to receiverPermission
            }
        }
        RestApi.sendBroadcastToApps(context, Intent("$pkg.ACTION_NOTIFY_FOLDER_SYNC_COMPLETE"))
        assertThat(sent).isNotEmpty()
        sent.forEach { (intent, permission) ->
            assertThat(permission).isEqualTo("$pkg.permission.RECEIVE_SYNC_STATUS")
            assertThat(intent.`package`).isNotNull()
        }
    }
}
