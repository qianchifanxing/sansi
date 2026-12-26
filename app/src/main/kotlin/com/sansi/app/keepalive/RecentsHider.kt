package com.sansi.app.keepalive

import android.app.ActivityManager
import android.content.Context

/**
 * Dynamic exclusion from recent tasks screen.
 */
object RecentsHider {
    fun applyExcludeFromRecents(context: Context, exclude: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.appTasks.forEach { task ->
                task.setExcludeFromRecents(exclude)
            }
        }
    }
}
