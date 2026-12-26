package com.sansi.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sansi.app.SansiApplication
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.service.GuardForegroundService

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        runCatching {
            val app = ctx.applicationContext as? SansiApplication ?: return
            val settings = app.guardStore.settings.value
            if (settings.autoRestoreAccessibility) {
                AccessibilityRestorer.tryRestoreAccessibilityService(ctx)
            }
            if (settings.keepAliveNotification) {
                GuardForegroundService.start(ctx)
            }
        }
    }
}
