package com.sansi.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.sansi.app.MainActivity
import com.sansi.app.R
import com.sansi.app.SansiApplication
import com.sansi.app.domain.GuardState
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.privilege.PrivilegeState
import com.sansi.app.ui.intervention.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GuardForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var watchdogJob: Job? = null
    private var latestStatusText: String = "守护运行中"

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForegroundCompat(buildNotification(latestStatusText))

        val app = application as SansiApplication
        stateJob = scope.launch {
            combine(
                app.stateMachine.state,
                app.privilegeBridge.state,
            ) { guardState, privState ->
                val modeBadge = if (privState == PrivilegeState.READY) "无障碍 + Shizuku" else "无障碍模式"
                when (guardState) {
                    GuardState.Idle -> "守护运行中 · $modeBadge"
                    is GuardState.Intercepting -> "正在拦截：${guardState.appName}"
                    is GuardState.GrantedRunning ->
                        "放行 ${guardState.appName} · 本次剩余 ${formatDuration(guardState.remainingSessionSec)}"
                    is GuardState.ExpiredEnforcing -> "时长已到，正在退出 ${guardState.appName}"
                }
            }.collect { text ->
                latestStatusText = text
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                runCatching { nm.notify(NOTIFICATION_ID, buildNotification(text)) }
            }
        }

        watchdogJob = scope.launch {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            while (isActive) {
                delay(2_000L)
                if (!pm.isInteractive) continue

                val settings = app.guardStore.settings.value

                if (settings.autoRestoreAccessibility &&
                    AccessibilityRestorer.hasWriteSecureSettings(this@GuardForegroundService) &&
                    !AccessibilityRestorer.isAccessibilityEnabled(this@GuardForegroundService)
                ) {
                    AccessibilityRestorer.tryRestoreAccessibilityService(this@GuardForegroundService)
                }

                if (settings.shizukuTaskPolling &&
                    app.privilegeBridge.state.value == PrivilegeState.READY
                ) {
                    val topPkg = app.privilegeBridge.getTopPackageName()
                    if (!topPkg.isNullOrBlank()) {
                        app.stateMachine.onForegroundPackageChanged(topPkg, source = "Shizuku")
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startForegroundCompat(buildNotification(latestStatusText))
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        watchdogJob?.cancel()
        stateJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            // Use IMPORTANCE_DEFAULT with null sound & no vibration so OEM ROMs display the
            // persistent notification visibly instead of folding/hiding it in silent boxes.
            val channel = NotificationChannel(
                CHANNEL_ID,
                "三思常驻守护",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "保持三思后台守护存活并实时展示放行剩余时长"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sansi)
            .setContentTitle("三思")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "sansi_guard_live_v2"
        private const val NOTIFICATION_ID = 1002

        fun start(context: Context) {
            val intent = Intent(context, GuardForegroundService::class.java)
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GuardForegroundService::class.java)
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
