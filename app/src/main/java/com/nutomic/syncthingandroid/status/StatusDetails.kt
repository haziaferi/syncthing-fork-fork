package com.nutomic.syncthingandroid.status

import android.content.ContextWrapper
import android.content.res.Resources
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.util.Util
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One row of Status's details: a label and its value. */
data class DetailRow(val label: String, val value: String)

/** The details on Status while Syncthing runs (spec ui-design R23), the values of upstream's Status. */
object StatusDetails {

    fun rows(
        res: Resources,
        uptimeSeconds: Long,
        memoryBytes: Long,
        inBytesPerSecond: Long,
        inTotal: Long,
        outBytesPerSecond: Long,
        outTotal: Long,
        announceConnected: Int,
        announceTotal: Int,
    ): List<DetailRow> {
        // Util's formatters only read the resources from their context.
        val context = object : ContextWrapper(null) {
            override fun getResources(): Resources = res
        }
        val days = TimeUnit.SECONDS.toDays(uptimeSeconds)
        val hours = TimeUnit.SECONDS.toHours(uptimeSeconds) - TimeUnit.DAYS.toHours(days)
        val minutes = TimeUnit.SECONDS.toMinutes(uptimeSeconds) - TimeUnit.HOURS.toMinutes(
            TimeUnit.SECONDS.toHours(uptimeSeconds)
        )
        // Rates under 1 KiB/s show as zero, so discovery and index traffic doesn't distract.
        fun transfer(bytesPerSecond: Long, total: Long): String {
            val rate = if (bytesPerSecond < 1024) "0 B/s" else Util.readableTransferRate(context, bytesPerSecond * 8)
            return rate + " (" + Util.readableFileSize(context, total.toDouble()) + ")"
        }
        return listOfNotNull(
            DetailRow(
                res.getString(R.string.fork_status_uptime),
                String.format(Locale.getDefault(), "%dd %02dh %02dm", days, hours, minutes),
            ),
            DetailRow(res.getString(R.string.fork_status_memory), Util.readableFileSize(context, memoryBytes.toDouble())),
            DetailRow(res.getString(R.string.fork_status_download), transfer(inBytesPerSecond, inTotal)),
            DetailRow(res.getString(R.string.fork_status_upload), transfer(outBytesPerSecond, outTotal)),
            // Hidden when no announce server is configured, as upstream's Status did.
            if (announceTotal == 0) null else DetailRow(
                res.getString(R.string.fork_status_announce),
                res.getString(R.string.fork_status_announce_value, announceConnected, announceTotal),
            ),
        )
    }
}
