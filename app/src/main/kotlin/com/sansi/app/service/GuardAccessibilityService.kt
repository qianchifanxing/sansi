package com.sansi.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.sansi.app.MainActivity
import com.sansi.app.SansiApplication
import com.sansi.app.domain.GuardState
import com.sansi.app.privilege.PrivilegeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GuardAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var settingsJob: Job? = null
    private var overlayHost: InterventionOverlayHost? = null
    private var keepAliveOverlay: KeepAliveOverlay? = null
    private var receiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                runCatching {
                    (application as SansiApplication).stateMachine.onScreenLocked()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as SansiApplication

        if (overlayHost == null) {
            overlayHost = InterventionOverlayHost(
                context = this,
                onGiveUp = {
                    val current = app.stateMachine.state.value
                    val targetPkg = (current as? GuardState.Intercepting)?.packageName
                    app.stateMachine.onUserGiveUpOrBackHome()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    if (targetPkg != null &&
                        app.guardStore.settings.value.shizukuForceStopOnExpire &&
                        app.privilegeBridge.state.value == PrivilegeState.READY
                    ) {
                        serviceScope.launch { app.privilegeBridge.forceStopPackage(targetPkg) }
                    }
                },
                onContinueOpen = { app.stateMachine.onChallengePassed() },
                onError = { msg -> app.stateMachine.reportError(msg) },
            )
        }

        if (keepAliveOverlay == null) {
            keepAliveOverlay = KeepAliveOverlay(this)
        }

        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            app.guardStore.settings.collect { settings ->
                if (settings.keepAlive1x1Overlay) {
                    keepAliveOverlay?.attach()
                } else {
                    keepAliveOverlay?.detach()
                }
                if (settings.keepAliveNotification) {
                    GuardForegroundService.start(this@GuardAccessibilityService)
                } else {
                    GuardForegroundService.stop(this@GuardAccessibilityService)
                }
            }
        }

        if (!receiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    this,
                    screenOffReceiver,
                    IntentFilter(Intent.ACTION_SCREEN_OFF),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                receiverRegistered = true
            }
        }

        stateJob?.cancel()
        stateJob = serviceScope.launch {
            app.stateMachine.state.collect { state ->
                runCatching {
                    when (state) {
                        is GuardState.Intercepting -> {
                            val settings = app.guardStore.settings.value
                            val dreamBitmap = if (settings.inspirationEnabled && settings.hasInspirationImage) {
                                app.guardStore.getDreamBitmap()
                            } else {
                                null
                            }
                            overlayHost?.render(state, settings, dreamBitmap)
                        }

                        is GuardState.ExpiredEnforcing -> {
                            val expiredPkg = state.packageName
                            overlayHost?.dismiss()
                            performGlobalAction(GLOBAL_ACTION_HOME)
                            if (app.guardStore.settings.value.shizukuForceStopOnExpire &&
                                app.privilegeBridge.state.value == PrivilegeState.READY
                            ) {
                                serviceScope.launch {
                                    app.privilegeBridge.forceStopPackage(expiredPkg)
                                }
                            }
                            app.stateMachine.onEnforcementCompleted()
                        }

                        GuardState.Idle,
                        is GuardState.GrantedRunning -> {
                            overlayHost?.dismiss()
                        }
                    }
                }.onFailure { err ->
                    app.stateMachine.reportError("${err.javaClass.simpleName}: ${err.message}")
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ignore window focus events emitted by our own overlay windows (InterventionOverlayHost /
        // KeepAliveOverlay / Toast), which share packageName == "com.sansi.app" and would otherwise
        // dismiss the active overlay in an infinite flicker loop!
        if (pkg == packageName) {
            val cls = event.className?.toString().orEmpty()
            if (cls != MainActivity::class.java.name) {
                return
            }
        }

        runCatching {
            (application as SansiApplication).stateMachine.onForegroundPackageChanged(pkg, source = "无障碍")
        }
    }

    override fun onInterrupt() {
        overlayHost?.dismiss()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        overlayHost?.dismiss()
        keepAliveOverlay?.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            receiverRegistered = false
        }
        settingsJob?.cancel()
        stateJob?.cancel()
        overlayHost?.dismiss()
        keepAliveOverlay?.detach()
        GuardForegroundService.stop(this)
        serviceScope.cancel()
        super.onDestroy()
    }
}
