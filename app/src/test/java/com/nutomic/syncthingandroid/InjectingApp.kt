package com.nutomic.syncthingandroid

import android.annotation.SuppressLint

/** The app with its dependency injection, for classes that inject themselves, but no start-up work. */
class InjectingApp : SyncthingApp() {

    private val injection: DaggerComponent by lazy {
        DaggerDaggerComponent.builder().syncthingModule(SyncthingModule(this)).build()
    }

    @SuppressLint("MissingSuperCall")
    override fun onCreate() = Unit

    override fun component(): DaggerComponent = injection
}
