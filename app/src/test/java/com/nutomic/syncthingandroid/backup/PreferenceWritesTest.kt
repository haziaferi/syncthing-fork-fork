package com.nutomic.syncthingandroid.backup

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * Repeats the search R22's table was made with: every preference the app writes outside the
 * settings screens. A key that is new there fails [everyKeyWrittenOutsideSettings_isSorted] until
 * someone decides which it is. A key the app writes for itself while it runs goes into
 * [AutoBackupPrefs]' RUNTIME_KEYS and R22's table; one that belongs to the user's configuration
 * goes into [notRuntime].
 */
class PreferenceWritesTest {

    /** Keys R22's table leaves out, by the name the code writes them with, and why. */
    private val notRuntime = mapOf(
        "AutoBackupPrefs.KEY_ENABLED" to "the user's switch, also turned off with the password (R19)",
        "AutoBackupScheduler.KEY_FIRST_CHANGE" to "in a preferences file of its own",
        "ConfigArchive.key" to "an import or its rollback, which put back a whole set of settings",
        "Constants.DYN_PREF_OBJECT_CUSTOM_SYNC_CONDITIONS" to "the user's switch for a folder or device",
        "Constants.DYN_PREF_OBJECT_FOLDER_RUN_SCRIPT" to "the user's switch for a folder",
        "Constants.PREF_BACKUP_PASSWORD" to "the user's password, or the one an import keeps",
        "Constants.PREF_BACKUP_REL_PATH_TO_ZIP" to "the user's path, which an import keeps",
        "Constants.PREF_ENABLE_SYNCTHING_CAMERA" to "the user's consent to the camera folder",
        "Constants.PREF_LOCAL_DEVICE_ID" to "cached when first needed; not in R22's table, so it counts",
        "Constants.PREF_WEBUI_PASSWORD" to "set with a new config.xml; not in R22's table, so it counts",
        "PermissionPrompt.DECLINED_KEY_PREFIX" to "in a preferences file of its own",
        "PermissionPrompt.DENIED_KEY_PREFIX" to "in a preferences file of its own",
        "PermissionPrompt.key" to "in a preferences file of its own",
        "RecentChangesActivity.PREF_SHOW_EXACT_TIMES" to "the user's choice on that screen",
        "SyncConditionsActivity.mPrefSelectedWhitelistSsid" to "the user's run conditions",
        "SyncConditionsActivity.mPrefSyncOnMeteredWifi" to "the user's run conditions",
        "SyncConditionsActivity.mPrefSyncOnMobileData" to "the user's run conditions",
        "SyncConditionsActivity.mPrefSyncOnPowerSource" to "the user's run conditions",
        "SyncConditionsActivity.mPrefSyncOnWhitelistedWifi" to "the user's run conditions",
        "SyncConditionsActivity.mPrefSyncOnWifi" to "the user's run conditions",
        "folder.id" to "VersioningCleanup's own preferences file, one interval per folder",
    )

    private val sources = File("src/main/java").walkTopDown()
        .filter { it.extension == "java" || it.extension == "kt" }.toList()

    /** The text of each string constant, by class and name, such as "Constants.PREF_LAST_RUN_TIME". */
    private val constants: Map<String, String> = sources.flatMap { file ->
        Regex("""\b(?:String|const val)\s+(\w+)\s*(?::\s*String\s*)?=\s*"([^"]*)"""")
            .findAll(file.readText())
            .map { "${file.nameWithoutExtension}.${it.groupValues[1]}" to it.groupValues[2] }
    }.toMap()

    private fun writtenOutsideSettings(): Set<String> =
        sources.filterNot { "settings" in it.invariantSeparatorsPath.split('/') }
            .flatMap { PreferenceWrites.keys(it.readText(), it.nameWithoutExtension) }.toSet()

    private fun isRuntime(name: String) = AutoBackupPrefs.isRuntimeKey(constants[name] ?: name.trim('"'))

    // SPEC:auto-config-backup:R22
    @Test
    fun everyKeyWrittenOutsideSettings_isSorted() {
        val unknown = writtenOutsideSettings().filterNot { isRuntime(it) || it in notRuntime }

        assertWithMessage("written outside the settings screens, and neither runtime (R22) nor listed here")
            .that(unknown).isEmpty()
    }

    // SPEC:auto-config-backup:R22: the search sees the writes the table lists.
    @Test
    fun search_findsEveryKeyOfTheTable() {
        assertThat(writtenOutsideSettings().mapNotNull { constants[it] }).containsAtLeast(
            "last_sync_id", "last_run_time", "app_start_counter", "device_lastseen_",
            "debug_facilities_available", "lastBinaryVersion", "btnStateForceStartStop",
            "previously_selected_syncthing_folder", "saved_sub_directory_",
            "auto_backup_last_success", "auto_backup_last_failure", "auto_backup_last_hash",
            "manual_export_last_success", "manual_export_last_failure",
        )
    }

    @Test
    fun search_readsEachWayToWrite() {
        val chained = """
            prefs.edit()
                .putLong(Constants.PREF_A, now(1, 2)) // a comment.putLong(NOT_THIS, 1)
                .putString(Constants.PREF_B + id, "x, y)")
                .apply();
            bundle.putString("not a preference", value);
        """
        assertThat(PreferenceWrites.keys(chained, "Some")).containsExactly("Constants.PREF_A", "Constants.PREF_B")

        val editor = """
            SharedPreferences.Editor editor = prefs.edit().remove(KEY_C);
            outState.putBoolean("not a preference", true);
            editor.putBoolean(
                Constants.DYN_D(PREFIX + mId, 2), true);
            editor.commit();
        """
        assertThat(PreferenceWrites.keys(editor, "Some")).containsExactly("Some.KEY_C", "Constants.DYN_D")

        val passedOn = "void f(SharedPreferences.Editor e, String key) { e.putInt(key, 1); }"
        assertThat(PreferenceWrites.keys(passedOn, "Some")).containsExactly("Some.key")

        val block = """prefs.edit(commit = true) { putInt(PREF_E, 1); remove("plain_key") }"""
        assertThat(PreferenceWrites.keys(block, "Some")).containsExactly("Some.PREF_E", "\"plain_key\"")

        val scoped = """
            prefs.edit().apply { putInt(PREF_F, 1); remove(PREF_G) }.apply()
            with(prefs.edit()) { putBoolean(PREF_H, true); apply() }
        """
        assertThat(PreferenceWrites.keys(scoped, "Some")).containsExactly("Some.PREF_F", "Some.PREF_G", "Some.PREF_H")

        val typed = "fun store(e: SharedPreferences.Editor, key: String) { e.putInt(key, 1) }"
        assertThat(PreferenceWrites.keys(typed, "Some")).containsExactly("Some.key")

        val unknown = PreferenceWrites.keys("""prefs.edit().putInt("new_counter", 1).apply();""", "Some")
        assertThat(unknown.filterNot { isRuntime(it) || it in notRuntime }).containsExactly("\"new_counter\"")
    }
}

/** Finds the keys Java or Kotlin code writes to shared preferences. Reads text, not syntax. */
private object PreferenceWrites {

    /** The keys [source] writes, each as the name it uses; [owner] is put before a name of its own. */
    fun keys(source: String, owner: String): Set<String> {
        val text = source.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("""(?<!:)//.*"""), "")
        val keys = mutableListOf<String>()
        for (edit in Regex("""\.edit\s*(?=[({])""").findAll(text)) {
            var at = edit.range.last + 1
            if (text[at] == '(') at = closing(text, at) + 1
            // edit { }, edit().apply { } and the like, or with(prefs.edit()) { }
            val block = Regex("""(?:\s*\.\s*(?:apply|also|let|run)|\s*\))?\s*\{""").matchAt(text, at)
            if (block == null) {
                keys += chained(text, at)
            } else {
                val body = text.substring(block.range.last, closing(text, block.range.last))
                Regex("""\b(?:put\w+|remove)\s*(?=\()""").findAll(body)
                    .mapTo(keys) { firstArgument(body, it.range.last + 1) }
            }
        }
        val editors = Regex("""SharedPreferences\.Editor\s+(\w+)|(\w+)\s*(?::\s*SharedPreferences\.Editor\b|=\s*[\w.()]+\.edit\(\))""")
            .findAll(text).map { it.groupValues[1] + it.groupValues[2] }.toSet()
        for (name in editors) {
            for (use in Regex("""\b$name\b(?=\s*\.)""").findAll(text)) keys += chained(text, use.range.last + 1)
        }
        return keys.map { key ->
            val name = Regex("""[\w.]+""").matchAt(key, 0)?.value
            if (name == null || '.' in name) name ?: key else "$owner.$name"
        }.toSet()
    }

    /** The first argument of each put or remove in the calls chained from [start]. */
    private fun chained(text: String, start: Int): List<String> {
        val call = Regex("""\s*\.\s*(\w+)\s*(?=\()""")
        val keys = mutableListOf<String>()
        var at = start
        while (true) {
            val next = if (at < text.length) call.matchAt(text, at) else null
            if (next == null) return keys
            val open = next.range.last + 1
            val name = next.groupValues[1]
            if (name.startsWith("put") || name == "remove") keys += firstArgument(text, open)
            at = closing(text, open) + 1
        }
    }

    /** The index of the bracket that closes the one at [open], reading over string literals. */
    private fun closing(text: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < text.length) {
            when (text[i]) {
                '"' -> {
                    i++
                    while (i < text.length && text[i] != '"') i += if (text[i] == '\\') 2 else 1
                }
                '(', '{' -> depth++
                ')', '}' -> if (--depth == 0) return i
            }
            i++
        }
        return text.length
    }

    private fun firstArgument(text: String, open: Int): String {
        var depth = 0
        for (i in open + 1 until closing(text, open)) {
            when (text[i]) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) return text.substring(open + 1, i).trim()
            }
        }
        return text.substring(open + 1, closing(text, open)).trim()
    }
}
