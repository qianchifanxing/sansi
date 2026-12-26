package com.sansi.app.domain

import com.sansi.app.data.ChallengeType
import com.sansi.app.data.LocalGuardStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDateTime

sealed interface GuardState {
    data object Idle : GuardState

    data class Intercepting(
        val packageName: String,
        val appName: String,
        val usedTodaySec: Int,
        val dailyLimitSec: Int,
        val remainingDailySec: Int,
        val nextSessionSec: Int,
        val interceptCountToday: Int,
        val challengeType: ChallengeType,
        val breathDurationSec: Int,
        val challengePrompt: String,
    ) : GuardState

    data class GrantedRunning(
        val packageName: String,
        val appName: String,
        val remainingSessionSec: Int,
        val remainingDailySec: Int,
    ) : GuardState

    data class ExpiredEnforcing(
        val packageName: String,
        val appName: String,
    ) : GuardState
}

class SessionStateMachine(
    private val store: LocalGuardStore,
    private val selfPackageName: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<GuardState>(GuardState.Idle)
    val state: StateFlow<GuardState> = _state.asStateFlow()

    private val _lastDetectedPackage = MutableStateFlow<String?>(null)
    val lastDetectedPackage: StateFlow<String?> = _lastDetectedPackage.asStateFlow()

    private val _lastDetectionSource = MutableStateFlow<String?>(null)
    val lastDetectionSource: StateFlow<String?> = _lastDetectionSource.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var tickerJob: Job? = null
    private var interceptStartedAtMs: Long = 0L

    fun reportError(message: String) {
        _lastError.value = message.ifBlank { null }
    }

    fun onForegroundPackageChanged(packageName: String, source: String = "无障碍") {
        // 1. Ignore transient system overlays (keyboard, system dialogs, permission popups, in-app overlays)
        // so viewing images/menus inside QQ/WeChat or typing in our challenge never interrupts the active state.
        if (RuleEvaluator.isTransientSystemOverlay(packageName)) {
            return
        }

        _lastDetectedPackage.value = packageName
        _lastDetectionSource.value = source

        val currentState = _state.value

        // 2. Ignore self-package events while Intercepting (our own overlay window has selfPackageName!)
        if (packageName == selfPackageName) {
            if (currentState is GuardState.GrantedRunning) {
                pauseToIdlePreservingBank()
            }
            return
        }

        // 3. Switched to launcher / system settings -> pause running state, or dismiss overlay
        // (ignore trailing launcher exit-animation events within 700ms of opening the guarded app)
        if (RuleEvaluator.isWhitelistedPackage(packageName, selfPackageName)) {
            if (currentState is GuardState.GrantedRunning) {
                pauseToIdlePreservingBank()
            } else if (currentState is GuardState.Intercepting) {
                if (System.currentTimeMillis() - interceptStartedAtMs > 700L) {
                    pauseToIdlePreservingBank()
                }
            }
            return
        }

        // 3. Already actively running or intercepting this exact package -> nothing to change
        if (currentState is GuardState.GrantedRunning && currentState.packageName == packageName) {
            return
        }
        if (currentState is GuardState.Intercepting && currentState.packageName == packageName) {
            return
        }

        // 4. Switched away from a previous app -> pause previous timer cleanly (its remainingGrantSec stays banked!)
        cancelTimers()

        val rule = store.getRule(packageName)
        if (rule == null || !RuleEvaluator.isRuleActiveAt(rule, LocalDateTime.now())) {
            _state.value = GuardState.Idle
            return
        }

        val usage = store.getUsage(packageName)
        val remainingDaily = RuleEvaluator.computeRemainingDailySec(rule.dailyLimitSec, usage.usedSeconds)
        val bankedSec = RuleEvaluator.computeEffectiveBankedGrantSec(
            remainingGrantSec = usage.remainingGrantSec,
            dailyLimitSec = rule.dailyLimitSec,
            usedSeconds = usage.usedSeconds,
        )

        // 5. If this app still has banked session seconds (e.g. used 3m of 5m, or returning from QZone image viewer),
        // resume seamlessly without re-triggering breathing/typing challenge!
        if (bankedSec > 0) {
            startGrantedSession(
                packageName = rule.packageName,
                appName = rule.appName,
                initialSessionSec = bankedSec,
                initialRemainingDailySec = remainingDaily,
            )
            return
        }

        // 6. No banked session time left -> show Visual-Brake Overlay
        store.incrementInterceptCount(packageName)
        val updatedUsage = store.getUsage(packageName)
        val nextSession = RuleEvaluator.computeNextSessionSec(rule, updatedUsage.usedSeconds)

        interceptStartedAtMs = System.currentTimeMillis()
        _state.value = GuardState.Intercepting(
            packageName = rule.packageName,
            appName = rule.appName,
            usedTodaySec = updatedUsage.usedSeconds,
            dailyLimitSec = rule.dailyLimitSec,
            remainingDailySec = remainingDaily,
            nextSessionSec = nextSession,
            interceptCountToday = updatedUsage.interceptCount,
            challengeType = rule.challengeType,
            breathDurationSec = rule.breathDurationSec,
            challengePrompt = rule.challengePrompt,
        )
    }

    fun onChallengePassed() {
        val current = _state.value as? GuardState.Intercepting ?: return
        val rule = store.getRule(current.packageName) ?: run {
            _state.value = GuardState.Idle
            return
        }
        val usage = store.getUsage(current.packageName)
        val remainingDaily = RuleEvaluator.computeRemainingDailySec(rule.dailyLimitSec, usage.usedSeconds)
        val sessionSec = RuleEvaluator.computeNextSessionSec(rule, usage.usedSeconds)

        if (sessionSec <= 0 || remainingDaily <= 0) {
            store.setRemainingGrantSeconds(current.packageName, 0)
            _state.value = GuardState.ExpiredEnforcing(current.packageName, current.appName)
            return
        }

        // Bank the full newly granted session duration (e.g. 5 mins = 300s)
        store.grantNewSession(current.packageName, sessionSec)
        startGrantedSession(
            packageName = current.packageName,
            appName = current.appName,
            initialSessionSec = sessionSec,
            initialRemainingDailySec = remainingDaily,
        )
    }

    fun onUserGiveUpOrBackHome() {
        pauseToIdlePreservingBank()
    }

    fun onEnforcementCompleted() {
        cancelTimers()
        _state.value = GuardState.Idle
    }

    fun onScreenLocked() {
        // Locking screen pauses the active countdown and keeps unused minutes banked for next unlock!
        if (_state.value !is GuardState.Idle) {
            pauseToIdlePreservingBank()
        }
    }

    private fun pauseToIdlePreservingBank() {
        cancelTimers()
        _state.value = GuardState.Idle
    }

    private fun startGrantedSession(
        packageName: String,
        appName: String,
        initialSessionSec: Int,
        initialRemainingDailySec: Int,
    ) {
        cancelTimers()
        _state.value = GuardState.GrantedRunning(
            packageName = packageName,
            appName = appName,
            remainingSessionSec = initialSessionSec,
            remainingDailySec = initialRemainingDailySec,
        )

        tickerJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val rule = store.getRule(packageName)
                if (rule == null || !rule.enabled) {
                    _state.value = GuardState.Idle
                    break
                }

                val updatedUsage = store.consumeGrantedUsage(packageName, 1)
                val dailyLeft = RuleEvaluator.computeRemainingDailySec(
                    rule.dailyLimitSec,
                    updatedUsage.usedSeconds,
                )
                val sessionLeft = RuleEvaluator.computeEffectiveBankedGrantSec(
                    remainingGrantSec = updatedUsage.remainingGrantSec,
                    dailyLimitSec = rule.dailyLimitSec,
                    usedSeconds = updatedUsage.usedSeconds,
                )

                if (sessionLeft <= 0 || dailyLeft <= 0) {
                    store.setRemainingGrantSeconds(packageName, 0)
                    _state.value = GuardState.ExpiredEnforcing(packageName, appName)
                    break
                } else {
                    _state.value = GuardState.GrantedRunning(
                        packageName = packageName,
                        appName = appName,
                        remainingSessionSec = sessionLeft,
                        remainingDailySec = dailyLeft,
                    )
                }
            }
        }
    }

    private fun cancelTimers() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
