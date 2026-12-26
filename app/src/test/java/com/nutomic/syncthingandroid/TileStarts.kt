package com.nutomic.syncthingandroid

import android.app.PendingIntent
import android.service.quicksettings.TileService
import java.lang.reflect.Proxy
import org.robolectric.util.ReflectionHelpers

/**
 * Records what a tile sends to the Quick Settings panel with startActivityAndCollapse(PendingIntent),
 * which Robolectric has no shadow for: the real method passes it to the panel's binder.
 */
object TileStarts {

    fun record(tile: TileService): List<PendingIntent> {
        val sent = mutableListOf<PendingIntent>()
        val panel = Class.forName("android.service.quicksettings.IQSService")
        val recorder = Proxy.newProxyInstance(panel.classLoader, arrayOf(panel)) { _, _, args ->
            sent += args.orEmpty().filterIsInstance<PendingIntent>()
            null
        }
        ReflectionHelpers.setField(TileService::class.java, tile, "mService", recorder)
        return sent
    }
}
