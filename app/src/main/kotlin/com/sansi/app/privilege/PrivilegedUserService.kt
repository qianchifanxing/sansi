package com.sansi.app.privilege

import android.content.Context
import android.os.IBinder
import androidx.annotation.Keep
import kotlin.system.exitProcess

class PrivilegedUserService : IPrivilegedService.Stub {

    @Keep
    constructor() : super()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun grantSelfPermissions(packageName: String?): Boolean {
        val pkg = packageName?.takeIf { SAFE_PKG_REGEX.matches(it) } ?: return false
        val grantOk = execShell("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS")
        // Best-effort on Android 13+ for restricted settings
        execShell("appops set $pkg ACCESS_RESTRICTED_SETTINGS allow")
        return grantOk
    }

    override fun forceStopPackage(packageName: String?): Boolean {
        val pkg = packageName?.takeIf { SAFE_PKG_REGEX.matches(it) } ?: return false
        return execShell("am force-stop $pkg")
    }

    override fun pressHome(): Boolean {
        return execShell("input keyevent 3")
    }

    override fun getTopTaskPackage(): String? {
        val atmBinder = getSystemServiceBinder("activity_task")
        TopTaskResolver.resolveFromActivityTaskBinder(atmBinder)?.let { return it }
        val amBinder = getSystemServiceBinder("activity")
        return TopTaskResolver.resolveFromActivityManagerBinder(amBinder)
    }

    private fun getSystemServiceBinder(name: String): IBinder? {
        return runCatching {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            getService.invoke(null, name) as? IBinder
        }.getOrNull()
    }

    private fun execShell(command: String): Boolean {
        return runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            process.waitFor() == 0
        }.getOrDefault(false)
    }

    companion object {
        private val SAFE_PKG_REGEX = Regex("^[a-zA-Z0-9_.]+$")
    }
}
