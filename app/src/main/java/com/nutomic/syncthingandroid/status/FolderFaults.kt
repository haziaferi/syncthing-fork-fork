package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.model.Folder
import com.nutomic.syncthingandroid.model.FolderStatus

/** Status's folder fault cards (spec ui-design R23). */
object FolderFaults {

    /** One card per folder in an error state, in the order of [folders]. */
    fun cards(
        res: Resources,
        folders: List<Folder>,
        statusOf: (String) -> FolderStatus?,
    ): List<FaultCard> = folders.mapNotNull { folder ->
        val status = statusOf(folder.id) ?: return@mapNotNull null
        val error = status.error
        val hasError = !error.isNullOrBlank()
        if (status.state != "error" && !hasError && status.pullErrors <= 0) return@mapNotNull null
        val text = when {
            hasError -> res.getString(R.string.fork_status_folder_error, error)
            status.pullErrors > 0 -> {
                val n = status.pullErrors.toInt()
                res.getQuantityString(R.plurals.fork_status_folder_pull_errors, n, n)
            }
            else -> res.getString(R.string.fork_status_folder_error_unknown)
        }
        FaultCard(
            title = if (folder.label.isNullOrBlank()) folder.id else folder.label,
            text = text,
            actionLabel = res.getString(R.string.fork_action_open_folder),
            action = FaultAction.OpenFolder(folder.id),
        )
    }
}
