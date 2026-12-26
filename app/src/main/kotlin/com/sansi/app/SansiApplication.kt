package com.sansi.app

import android.app.Application
import com.sansi.app.data.LocalGuardStore
import com.sansi.app.domain.SessionStateMachine
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.privilege.ShizukuPrivilegeBridge
import com.sansi.app.service.GuardForegroundService

class SansiApplication : Application() {
    lateinit var guardStore: LocalGuardStore
        private set

    lateinit var stateMachine: SessionStateMachine
        private set

    lateinit var privilegeBridge: ShizukuPrivilegeBridge
        private set

    override fun onCreate() {
        super.onCreate()
        guardStore = LocalGuardStore(this)
        stateMachine = SessionStateMachine(
            store = guardStore,
            selfPackageName = packageName,
        )
        privilegeBridge = ShizukuPrivilegeBridge(this).also { it.init() }

        val settings = guardStore.settings.value
        if (settings.autoRestoreAccessibility && !AccessibilityRestorer.isAccessibilityEnabled(this)) {
            AccessibilityRestorer.tryRestoreAccessibilityService(this)
        }
        if (settings.keepAliveNotification && AccessibilityRestorer.isAccessibilityEnabled(this)) {
            GuardForegroundService.start(this)
        }

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val msg = "${throwable.javaClass.simpleName}: ${throwable.message}\n" +
                    throwable.stackTraceToString().take(600)
                getSharedPreferences("sansi_crash", MODE_PRIVATE)
                    .edit()
                    .putString("last_crash", msg)
                    .commit()
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
