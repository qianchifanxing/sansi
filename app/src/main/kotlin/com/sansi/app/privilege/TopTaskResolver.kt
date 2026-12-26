package com.sansi.app.privilege

import android.app.ActivityManager
import android.os.IBinder

/**
 * Multi-ROM reflection compatibility for IActivityTaskManager.getTasks
 * (handles 1-arg, 3-arg, and 4-arg method signatures across Android 10-16 & OEM ROMs).
 */
object TopTaskResolver {

    fun resolveFromActivityTaskBinder(binder: IBinder?): String? {
        if (binder == null) return null
        return runCatching {
            val stubClass = Class.forName("android.app.IActivityTaskManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val atm = asInterface.invoke(null, binder) ?: return null
            invokeGetTasksAndExtractTopPkg(atm)
        }.getOrNull()
    }

    fun resolveFromActivityManagerBinder(binder: IBinder?): String? {
        if (binder == null) return null
        return runCatching {
            val stubClass = Class.forName("android.app.IActivityManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val am = asInterface.invoke(null, binder) ?: return null
            invokeGetTasksAndExtractTopPkg(am)
        }.getOrNull()
    }

    private fun invokeGetTasksAndExtractTopPkg(managerInstance: Any): String? {
        val methods = managerInstance.javaClass.methods
            .filter { it.name == "getTasks" }
            .sortedBy { it.parameterCount }

        for (method in methods) {
            val args: Array<Any> = when (method.parameterCount) {
                1 -> arrayOf(1)
                2 -> arrayOf(1, 0)
                3 -> arrayOf(1, false, false)
                4 -> arrayOf(1, false, false, 0)
                else -> continue
            }
            val result = runCatching { method.invoke(managerInstance, *args) }.getOrNull()
            val list = result as? List<*> ?: continue
            val first = list.firstOrNull() as? ActivityManager.RunningTaskInfo ?: continue
            val pkg = first.topActivity?.packageName ?: first.baseActivity?.packageName
            if (!pkg.isNullOrBlank()) return pkg
        }
        return null
    }
}
