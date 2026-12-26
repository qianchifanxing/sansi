package com.sansi.app.domain

import com.sansi.app.data.AppRule
import com.sansi.app.data.ScheduleWindow
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

object RuleEvaluator {

    /**
     * Transient system overlays (IME keyboard, permission dialogs, system volume/toast/chooser windows)
     * that appear ON TOP of the current app without actually leaving it.
     */
    private val transientOverlayPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.securitycenter",
        "com.lbe.security.miui",
        "com.miui.Screenshot",
        "com.oplus.safecenter",
        "com.coloros.safecenter",
        "com.vivo.permissionmanager",
        "com.huawei.systemmanager",
    )

    private val systemWhitelistPackages = setOf(
        "com.android.settings",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.incallui",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.huawei.android.launcher",
        "com.hihonor.android.launcher",
        "com.oppo.launcher",
        "com.android.launcher2",
        "com.bbk.launcher2",
        "com.sec.android.app.launcher",
    )

    fun isTransientSystemOverlay(packageName: String): Boolean {
        if (packageName in transientOverlayPackages) return true
        if (packageName.contains("inputmethod", ignoreCase = true)) return true
        if (packageName.contains("keyboard", ignoreCase = true)) return true
        if (packageName.contains("搜狗输入法", ignoreCase = true)) return true
        if (packageName == "com.sohu.inputmethod.sogou" ||
            packageName == "com.baidu.input" ||
            packageName == "com.iflytek.inputmethod" ||
            packageName == "com.tencent.wetype"
        ) {
            return true
        }
        return false
    }

    fun isWhitelistedPackage(packageName: String, selfPackageName: String): Boolean {
        if (packageName == selfPackageName) return true
        if (isTransientSystemOverlay(packageName)) return true
        if (packageName in systemWhitelistPackages) return true
        if (packageName.contains("launcher", ignoreCase = true)) return true
        return false
    }

    fun isRuleActiveAt(rule: AppRule, dateTime: LocalDateTime): Boolean {
        if (!rule.enabled) return false
        if (rule.schedules.isEmpty()) return true
        return rule.schedules.any { isWindowActiveAt(it, dateTime) }
    }

    fun isWindowActiveAt(window: ScheduleWindow, dateTime: LocalDateTime): Boolean {
        val currentMinute = dateTime.hour * 60 + dateTime.minute
        val todayBit = dayOfWeekBit(dateTime.dayOfWeek)
        val yesterdayBit = dayOfWeekBit(dateTime.dayOfWeek.minus(1))

        return if (window.startMinute <= window.endMinute) {
            (window.daysOfWeekMask and todayBit) != 0 &&
                currentMinute in window.startMinute..window.endMinute
        } else {
            val inLatePart = (window.daysOfWeekMask and todayBit) != 0 && currentMinute >= window.startMinute
            val inEarlyPart = (window.daysOfWeekMask and yesterdayBit) != 0 && currentMinute <= window.endMinute
            inLatePart || inEarlyPart
        }
    }

    fun computeRemainingDailySec(dailyLimitSec: Int, usedSeconds: Int): Int {
        return max(0, dailyLimitSec - usedSeconds)
    }

    fun computeNextSessionSec(rule: AppRule, usedSeconds: Int): Int {
        val remainingDaily = computeRemainingDailySec(rule.dailyLimitSec, usedSeconds)
        return min(rule.sessionLimitSec, remainingDaily)
    }

    fun computeEffectiveBankedGrantSec(remainingGrantSec: Int, dailyLimitSec: Int, usedSeconds: Int): Int {
        val remainingDaily = computeRemainingDailySec(dailyLimitSec, usedSeconds)
        return min(max(0, remainingGrantSec), remainingDaily)
    }

    private fun dayOfWeekBit(dayOfWeek: DayOfWeek): Int {
        return 1 shl (dayOfWeek.value - 1)
    }
}
