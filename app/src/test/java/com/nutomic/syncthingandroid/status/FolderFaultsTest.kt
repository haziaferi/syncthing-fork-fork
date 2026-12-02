package com.nutomic.syncthingandroid.status

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.model.Folder
import com.nutomic.syncthingandroid.model.FolderStatus
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class FolderFaultsTest {

    private lateinit var res: Resources

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        res = context.resources
    }

    private fun folder(id: String, label: String = "") = Folder().apply {
        this.id = id
        this.label = label
    }

    private fun status(
        state: String = "idle",
        error: String = "",
        pullErrors: Long = 0,
    ) = FolderStatus().apply {
        this.state = state
        this.error = error
        this.pullErrors = pullErrors
    }

    private fun cards(folders: List<Folder>, statuses: Map<String, FolderStatus>) =
        FolderFaults.cards(res, folders, statuses::get)

    // SPEC:ui-design:R23
    @Test
    fun errorState_oneCardWithText() {
        val list = cards(
            listOf(folder("abcd-1234", "Photos")),
            mapOf("abcd-1234" to status(state = "error", error = "folder path missing")),
        )

        assertThat(list).hasSize(1)
        assertThat(list[0].title).isEqualTo("Photos")
        assertThat(list[0].text).isEqualTo("Can't sync: folder path missing")
        assertThat(list[0].actionLabel).isEqualTo("Open folder")
        assertThat(list[0].action).isEqualTo(FaultAction.OpenFolder("abcd-1234"))
    }

    // SPEC:ui-design:R23
    @Test
    fun pullErrors_plural() {
        val many = cards(listOf(folder("a", "A")), mapOf("a" to status(pullErrors = 3)))
        val one = cards(listOf(folder("a", "A")), mapOf("a" to status(pullErrors = 1)))

        assertThat(many.single().text).isEqualTo("3 files couldn't sync")
        assertThat(one.single().text).isEqualTo("1 file couldn't sync")
    }

    // SPEC:ui-design:R23
    @Test
    fun errorAndPullErrors_oneCardErrorFirst() {
        val list = cards(
            listOf(folder("a", "A")),
            mapOf("a" to status(state = "error", error = "disk full", pullErrors = 4)),
        )

        assertThat(list).hasSize(1)
        assertThat(list[0].text).isEqualTo("Can't sync: disk full")
    }

    // SPEC:ui-design:R23
    @Test
    fun errorStateWithoutErrorText_fallsBackToPullErrors() {
        val list = cards(
            listOf(folder("a", "A")),
            mapOf("a" to status(state = "error", pullErrors = 2)),
        )

        assertThat(list.single().text).isEqualTo("2 files couldn't sync")
    }

    // SPEC:ui-design:R23
    @Test
    fun errorStateNoTextNoPullErrors_cantSyncThisFolder() {
        val list = cards(
            listOf(folder("a", "A")),
            mapOf("a" to status(state = "error")),
        )

        assertThat(list.single().text).isEqualTo("Can't sync this folder.")
    }

    // SPEC:ui-design:R23
    @Test
    fun blankLabel_titleIsId() {
        val list = cards(
            listOf(folder("abcd-1234", "  ")),
            mapOf("abcd-1234" to status(pullErrors = 1)),
        )

        assertThat(list.single().title).isEqualTo("abcd-1234")
    }

    // SPEC:ui-design:R23
    @Test
    fun healthyFolder_noCard() {
        val list = cards(
            listOf(folder("a", "A")),
            mapOf("a" to status(state = "idle")),
        )

        assertThat(list).isEmpty()
    }

    // SPEC:ui-design:R23
    @Test
    fun noStatus_noCard() {
        val list = cards(listOf(folder("a", "A")), emptyMap())

        assertThat(list).isEmpty()
    }

    // SPEC:ui-design:R23
    @Test
    fun cards_keepFolderOrder() {
        val list = cards(
            listOf(folder("b", "B"), folder("ok", "Ok"), folder("a", "A")),
            mapOf(
                "a" to status(pullErrors = 1),
                "ok" to status(),
                "b" to status(error = "x"),
            ),
        )

        assertThat(list.map { it.title }).containsExactly("B", "A").inOrder()
    }
}
