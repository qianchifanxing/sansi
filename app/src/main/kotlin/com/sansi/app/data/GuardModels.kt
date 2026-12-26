package com.sansi.app.data

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

enum class DreamTone(val label: String) {
    MUTED("微褪色（推荐）"),
    MONO("黑白胶片"),
    VIVID("原彩"),
}

enum class DreamFitMode(val label: String) {
    FRAME("自适应画框"),
    CONTAIN("完整不裁切"),
}

enum class DreamOrientation {
    LANDSCAPE,
    PORTRAIT,
    SQUARE,
}

enum class ChallengeType(val label: String) {
    BREATH_10S("深呼吸"),
    TYPING("输入指定文案"),
    CONFIRM_ONLY("仅弹窗确认"),
}

data class ScheduleWindow(
    val id: Long = 0L,
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    val startMinute: Int = 0,
    val endMinute: Int = 1439,
) {
    companion object {
        const val ALL_DAYS_MASK = 0b1111111
    }
}

data class AppRule(
    val packageName: String,
    val appName: String,
    val dailyLimitSec: Int = 30 * 60,
    val sessionLimitSec: Int = 5 * 60,
    val challengeType: ChallengeType = ChallengeType.BREATH_10S,
    val breathDurationSec: Int = 10,
    val challengePrompt: String = "我确定要打开这个应用",
    val enabled: Boolean = true,
    val schedules: List<ScheduleWindow> = listOf(ScheduleWindow()),
) {
    fun challengeSummary(): String = when (challengeType) {
        ChallengeType.BREATH_10S -> "深呼吸 ${breathDurationSec} 秒"
        ChallengeType.TYPING -> "输入指定文案"
        ChallengeType.CONFIRM_ONLY -> "仅弹窗确认"
    }

    fun scheduleSummary(): String {
        val first = schedules.firstOrNull() ?: return "00:00 - 23:59"
        return "${formatMinuteOfDay(first.startMinute)} - ${formatMinuteOfDay(first.endMinute)}"
    }
}

fun formatMinuteOfDay(minute: Int): String {
    val safe = minute.coerceIn(0, 1439)
    val h = safe / 60
    val m = safe % 60
    return "%02d:%02d".format(h, m)
}

data class DailyUsage(
    val dateKey: String,
    val packageName: String,
    val usedSeconds: Int = 0,
    val unlockCount: Int = 0,
    val interceptCount: Int = 0,
    val remainingGrantSec: Int = 0,
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
)

data class GuardSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keepAliveNotification: Boolean = true,
    val keepAlive1x1Overlay: Boolean = true,
    val autoRestoreAccessibility: Boolean = true,
    val shizukuTaskPolling: Boolean = true,
    val shizukuForceStopOnExpire: Boolean = false,
    val hideFromRecents: Boolean = false,
    val antiImpulseProtect: Boolean = false,
    val inspirationEnabled: Boolean = false,
    val inspirationMotto: String = "",
    val hasInspirationImage: Boolean = false,
    val inspirationImageVersion: Long = 0L,
    val inspirationOrientation: DreamOrientation = DreamOrientation.LANDSCAPE,
    val inspirationFitMode: DreamFitMode = DreamFitMode.FRAME,
    val inspirationFocalY: Int = 35,
    val inspirationTone: DreamTone = DreamTone.MUTED,
)
