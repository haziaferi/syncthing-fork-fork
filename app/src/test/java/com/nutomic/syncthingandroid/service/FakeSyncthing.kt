package com.nutomic.syncthingandroid.service

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Runs [launch] in place of the binary, which the test machine lacks. */
internal class FakeSyncthing(
    context: Context,
    command: Command,
    private val launch: () -> Process,
) : SyncthingRunnable(context, command) {

    /** The environment of the last launch. */
    var environment: Map<String, String> = emptyMap()

    /** Runs while the app waits for the process to end. */
    var whileRunning: () -> Unit = {}

    override fun setupAndLaunch(env: HashMap<String, String>): Process {
        environment = env
        return launch().also { if (it is FakeProcess) it.awaitEnd = { whileRunning() } }
    }
}

/** A native process that prints nothing and ends with [code] once [awaitEnd] returns. */
internal class FakeProcess(private val code: Int) : Process() {
    var awaitEnd: () -> Unit = {}

    @Volatile
    var destroyed = false

    override fun getOutputStream() = ByteArrayOutputStream()
    override fun getInputStream() = ByteArrayInputStream(ByteArray(0))
    override fun getErrorStream() = ByteArrayInputStream(ByteArray(0))
    override fun waitFor(): Int {
        awaitEnd()
        return code
    }
    override fun exitValue() = code
    override fun destroy() {
        destroyed = true
    }
}
