package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.Constants

/**
 * The per-folder and per-device Run conditions title (SPEC:ui-design:R16): "Run conditions: <name>",
 * or the id without its prefix when no name can be read.
 */
object ObjectTitle {
    fun of(res: Resources, readableName: String?, objectPrefixAndId: String): String {
        val name = readableName?.takeIf { it.isNotBlank() }
            ?: if (objectPrefixAndId.startsWith(Constants.PREF_OBJECT_PREFIX_FOLDER)) {
                objectPrefixAndId.removePrefix(Constants.PREF_OBJECT_PREFIX_FOLDER)
            } else {
                objectPrefixAndId.removePrefix(Constants.PREF_OBJECT_PREFIX_DEVICE)
            }
        return res.getString(R.string.fork_run_conditions_for, name)
    }
}
