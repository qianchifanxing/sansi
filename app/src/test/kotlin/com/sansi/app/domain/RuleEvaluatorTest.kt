package com.sansi.app.domain

import com.sansi.app.data.AppRule
import com.sansi.app.data.ScheduleWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RuleEvaluatorTest {

    @Test
    fun crossMidnightWindowMatchesBeforeAndAfterMidnightCorrectly() {
        val window = ScheduleWindow(
            daysOfWeekMask = 0b0000001,
            startMinute = 23 * 60,
            endMinute = 7 * 60,
        )

        assertTrue(RuleEvaluator.isWindowActiveAt(window, LocalDateTime.of(2026, 12, 7, 23, 30)))
        assertTrue(RuleEvaluator.isWindowActiveAt(window, LocalDateTime.of(2026, 12, 8, 6, 30)))
        assertFalse(RuleEvaluator.isWindowActiveAt(window, LocalDateTime.of(2026, 12, 8, 7, 30)))
        assertFalse(RuleEvaluator.isWindowActiveAt(window, LocalDateTime.of(2026, 12, 8, 23, 30)))
    }

    @Test
    fun computeNextSessionSecTruncatesToRemainingDailyQuota() {
        val rule = AppRule(
            packageName = "com.example.video",
            appName = "Video",
            dailyLimitSec = 180,
            sessionLimitSec = 60,
        )

        assertEquals(60, RuleEvaluator.computeNextSessionSec(rule, usedSeconds = 0))
        assertEquals(40, RuleEvaluator.computeNextSessionSec(rule, usedSeconds = 140))
        assertEquals(0, RuleEvaluator.computeNextSessionSec(rule, usedSeconds = 200))
    }

    @Test
    fun computeEffectiveBankedGrantSecCapsAtRemainingDailyQuota() {
        assertEquals(120, RuleEvaluator.computeEffectiveBankedGrantSec(remainingGrantSec = 120, dailyLimitSec = 1800, usedSeconds = 180))
        assertEquals(30, RuleEvaluator.computeEffectiveBankedGrantSec(remainingGrantSec = 120, dailyLimitSec = 300, usedSeconds = 270))
        assertEquals(0, RuleEvaluator.computeEffectiveBankedGrantSec(remainingGrantSec = 120, dailyLimitSec = 300, usedSeconds = 300))
    }

    @Test
    fun transientSystemOverlaysAreRecognized() {
        assertTrue(RuleEvaluator.isTransientSystemOverlay("android"))
        assertTrue(RuleEvaluator.isTransientSystemOverlay("com.android.systemui"))
        assertTrue(RuleEvaluator.isTransientSystemOverlay("com.sohu.inputmethod.sogou"))
        assertFalse(RuleEvaluator.isTransientSystemOverlay("com.tencent.mobileqq"))
    }
}
