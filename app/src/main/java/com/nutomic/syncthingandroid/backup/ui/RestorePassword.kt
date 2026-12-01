package com.nutomic.syncthingandroid.backup.ui

/** Password handling after a restore (spec auto-config-backup R17). */
object RestorePassword {

    /**
     * The backup password to keep after a restore: the one set before, or, when none was set,
     * the one entered to open the archive. The import writes it in the same commit as the
     * restored settings, so the automatic backup never sees itself on without a password.
     */
    @JvmStatic
    fun keep(entered: String?, setBefore: String): String =
        if (setBefore.isEmpty()) entered.orEmpty() else setBefore
}
