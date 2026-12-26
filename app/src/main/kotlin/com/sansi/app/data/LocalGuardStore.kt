package com.sansi.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.min

class LocalGuardStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("sansi_guard_store", Context.MODE_PRIVATE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _rules = MutableStateFlow<Map<String, AppRule>>(emptyMap())
    val rules: StateFlow<Map<String, AppRule>> = _rules.asStateFlow()

    private val _dailyUsage = MutableStateFlow<Map<String, DailyUsage>>(emptyMap())
    val dailyUsage: StateFlow<Map<String, DailyUsage>> = _dailyUsage.asStateFlow()

    private val _historyBlocks = MutableStateFlow<Map<String, Int>>(emptyMap())
    val historyBlocks: StateFlow<Map<String, Int>> = _historyBlocks.asStateFlow()

    private val _settings = MutableStateFlow(GuardSettings())
    val settings: StateFlow<GuardSettings> = _settings.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val iconCache = object : LruCache<String, ImageBitmap>(160) {}

    init {
        _rules.value = loadRules()
        _dailyUsage.value = loadUsageForToday()
        _historyBlocks.value = loadHistoryBlocks()
        _settings.value = loadSettings()

        // Preload app list & guarded app icons asynchronously off the UI thread
        ioScope.launch {
            val apps = queryLaunchableAppsInternal()
            _installedApps.value = apps
            _rules.value.keys.forEach { pkg -> loadAppIconBitmap(pkg) }
        }
    }

    fun refreshInstalledAppsAsync() {
        ioScope.launch {
            _installedApps.value = queryLaunchableAppsInternal()
        }
    }

    fun getCachedIconBitmap(packageName: String): ImageBitmap? = iconCache.get(packageName)

    suspend fun loadAppIconBitmap(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache.get(packageName)?.let { return@withContext it }
            val bmp = runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawableToScaledBitmap(drawable, targetPx = 96)?.asImageBitmap()
            }.getOrNull()
            if (bmp != null) {
                iconCache.put(packageName, bmp)
            }
            bmp
        }
    }

    fun updateSettings(transform: (GuardSettings) -> GuardSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        saveSettings(next)
    }

    fun getRule(packageName: String): AppRule? = _rules.value[packageName]

    fun getUsage(packageName: String): DailyUsage {
        ensureTodayFresh()
        val today = todayKey()
        val existing = _dailyUsage.value[packageName]
        return if (existing != null && existing.dateKey == today) {
            existing
        } else {
            DailyUsage(dateKey = today, packageName = packageName)
        }
    }

    fun upsertRule(rule: AppRule) {
        val updated = _rules.value.toMutableMap()
        updated[rule.packageName] = rule
        _rules.value = updated
        saveRules(updated)

        // Clamp any banked grant time to the updated session/daily limit
        val current = getUsage(rule.packageName)
        val maxAllowedGrant = min(
            rule.sessionLimitSec,
            (rule.dailyLimitSec - current.usedSeconds).coerceAtLeast(0),
        )
        if (current.remainingGrantSec > maxAllowedGrant) {
            setRemainingGrantSeconds(rule.packageName, maxAllowedGrant)
        }
    }

    fun removeRule(packageName: String) {
        val updated = _rules.value.toMutableMap()
        updated.remove(packageName)
        _rules.value = updated
        saveRules(updated)
    }

    /**
     * Records 1 second (or deltaSeconds) of active foreground usage AND consumes from banked grant.
     */
    fun consumeGrantedUsage(packageName: String, deltaSeconds: Int): DailyUsage {
        ensureTodayFresh()
        val today = todayKey()
        val currentMap = _dailyUsage.value.toMutableMap()
        val current = getUsage(packageName)
        val next = current.copy(
            dateKey = today,
            usedSeconds = current.usedSeconds + deltaSeconds.coerceAtLeast(0),
            remainingGrantSec = (current.remainingGrantSec - deltaSeconds.coerceAtLeast(0)).coerceAtLeast(0),
        )
        currentMap[packageName] = next
        _dailyUsage.value = currentMap
        saveUsageForToday(today, currentMap)
        return next
    }

    fun setRemainingGrantSeconds(packageName: String, grantSeconds: Int) {
        ensureTodayFresh()
        val today = todayKey()
        val currentMap = _dailyUsage.value.toMutableMap()
        val current = getUsage(packageName)
        val next = current.copy(
            dateKey = today,
            remainingGrantSec = grantSeconds.coerceAtLeast(0),
        )
        currentMap[packageName] = next
        _dailyUsage.value = currentMap
        saveUsageForToday(today, currentMap)
    }

    fun grantNewSession(packageName: String, grantSeconds: Int) {
        ensureTodayFresh()
        val today = todayKey()
        val currentMap = _dailyUsage.value.toMutableMap()
        val current = getUsage(packageName)
        val next = current.copy(
            dateKey = today,
            unlockCount = current.unlockCount + 1,
            remainingGrantSec = grantSeconds.coerceAtLeast(0),
        )
        currentMap[packageName] = next
        _dailyUsage.value = currentMap
        saveUsageForToday(today, currentMap)
    }

    fun incrementInterceptCount(packageName: String) {
        ensureTodayFresh()
        val today = todayKey()
        val currentMap = _dailyUsage.value.toMutableMap()
        val current = getUsage(packageName)
        val next = current.copy(dateKey = today, interceptCount = current.interceptCount + 1)
        currentMap[packageName] = next
        _dailyUsage.value = currentMap
        saveUsageForToday(today, currentMap)

        val hist = _historyBlocks.value.toMutableMap()
        hist[today] = (hist[today] ?: 0) + 1
        _historyBlocks.value = hist
        saveHistoryBlocks(hist)
    }

    fun resetTodayUsage(packageName: String) {
        val today = todayKey()
        val currentMap = _dailyUsage.value.toMutableMap()
        currentMap[packageName] = DailyUsage(dateKey = today, packageName = packageName)
        _dailyUsage.value = currentMap
        saveUsageForToday(today, currentMap)
    }

    private fun queryLaunchableAppsInternal(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        return resolved
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
                InstalledAppInfo(packageName = pkg, appName = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
            .toList()
    }

    private fun drawableToScaledBitmap(drawable: Drawable, targetPx: Int): Bitmap? {
        return runCatching {
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                val src = drawable.bitmap
                return if (src.width > targetPx * 2 || src.height > targetPx * 2) {
                    Bitmap.createScaledBitmap(src, targetPx, targetPx, true)
                } else {
                    src
                }
            }
            val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, targetPx, targetPx)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
    }

    private fun ensureTodayFresh() {
        val today = todayKey()
        val savedDate = prefs.getString(KEY_USAGE_DATE, null)
        if (savedDate != null && savedDate != today) {
            _dailyUsage.value = emptyMap()
            prefs.edit().putString(KEY_USAGE_DATE, today).putString(KEY_USAGE_MAP, "[]").apply()
        }
    }

    private fun todayKey(): String = LocalDate.now().toString()

    private fun loadRules(): Map<String, AppRule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val schedulesArr = obj.optJSONArray("schedules") ?: JSONArray()
                    val schedules = buildList {
                        for (j in 0 until schedulesArr.length()) {
                            val sObj = schedulesArr.getJSONObject(j)
                            add(
                                ScheduleWindow(
                                    id = sObj.optLong("id", j.toLong()),
                                    daysOfWeekMask = sObj.optInt("daysOfWeekMask", ScheduleWindow.ALL_DAYS_MASK),
                                    startMinute = sObj.optInt("startMinute", 0),
                                    endMinute = sObj.optInt("endMinute", 1439),
                                )
                            )
                        }
                    }.ifEmpty { listOf(ScheduleWindow()) }

                    val challengeType = runCatching {
                        ChallengeType.valueOf(obj.optString("challengeType", ChallengeType.BREATH_10S.name))
                    }.getOrDefault(ChallengeType.BREATH_10S)

                    val pkg = obj.getString("packageName")
                    put(
                        pkg,
                        AppRule(
                            packageName = pkg,
                            appName = obj.optString("appName", pkg),
                            dailyLimitSec = obj.optInt("dailyLimitSec", 30 * 60),
                            sessionLimitSec = obj.optInt("sessionLimitSec", 5 * 60),
                            challengeType = challengeType,
                            breathDurationSec = obj.optInt("breathDurationSec", 10).coerceIn(5, 60),
                            challengePrompt = obj.optString(
                                "challengePrompt",
                                "我确定要打开这个应用",
                            ),
                            enabled = obj.optBoolean("enabled", true),
                            schedules = schedules,
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveRules(rules: Map<String, AppRule>) {
        val arr = JSONArray()
        rules.values.forEach { rule ->
            val obj = JSONObject().apply {
                put("packageName", rule.packageName)
                put("appName", rule.appName)
                put("dailyLimitSec", rule.dailyLimitSec)
                put("sessionLimitSec", rule.sessionLimitSec)
                put("challengeType", rule.challengeType.name)
                put("breathDurationSec", rule.breathDurationSec)
                put("challengePrompt", rule.challengePrompt)
                put("enabled", rule.enabled)
                val schedulesArr = JSONArray()
                rule.schedules.forEach { s ->
                    schedulesArr.put(
                        JSONObject().apply {
                            put("id", s.id)
                            put("daysOfWeekMask", s.daysOfWeekMask)
                            put("startMinute", s.startMinute)
                            put("endMinute", s.endMinute)
                        }
                    )
                }
                put("schedules", schedulesArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    private fun loadUsageForToday(): Map<String, DailyUsage> {
        val today = todayKey()
        val savedDate = prefs.getString(KEY_USAGE_DATE, null)
        if (savedDate != today) return emptyMap()
        val raw = prefs.getString(KEY_USAGE_MAP, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pkg = obj.getString("packageName")
                    put(
                        pkg,
                        DailyUsage(
                            dateKey = today,
                            packageName = pkg,
                            usedSeconds = obj.optInt("usedSeconds", 0),
                            unlockCount = obj.optInt("unlockCount", 0),
                            interceptCount = obj.optInt("interceptCount", 0),
                            remainingGrantSec = obj.optInt("remainingGrantSec", 0),
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveUsageForToday(today: String, usage: Map<String, DailyUsage>) {
        val arr = JSONArray()
        usage.values.filter { it.dateKey == today }.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("packageName", item.packageName)
                    put("usedSeconds", item.usedSeconds)
                    put("unlockCount", item.unlockCount)
                    put("interceptCount", item.interceptCount)
                    put("remainingGrantSec", item.remainingGrantSec)
                }
            )
        }
        prefs.edit()
            .putString(KEY_USAGE_DATE, today)
            .putString(KEY_USAGE_MAP, arr.toString())
            .apply()
    }

    private fun loadHistoryBlocks(): Map<String, Int> {
        val raw = prefs.getString(KEY_HISTORY_BLOCKS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optInt(k, 0))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveHistoryBlocks(history: Map<String, Int>) {
        val cutoff = LocalDate.now().minusDays(14).toString()
        val obj = JSONObject()
        history.forEach { (k, v) ->
            if (k >= cutoff) obj.put(k, v)
        }
        prefs.edit().putString(KEY_HISTORY_BLOCKS, obj.toString()).apply()
    }

    private fun saveSettings(s: GuardSettings) {
        val obj = JSONObject().apply {
            put("onboardingCompleted", s.onboardingCompleted)
            put("themeMode", s.themeMode.name)
            put("keepAliveNotification", s.keepAliveNotification)
            put("keepAlive1x1Overlay", s.keepAlive1x1Overlay)
            put("autoRestoreAccessibility", s.autoRestoreAccessibility)
            put("shizukuTaskPolling", s.shizukuTaskPolling)
            put("shizukuForceStopOnExpire", s.shizukuForceStopOnExpire)
            put("hideFromRecents", s.hideFromRecents)
            put("antiImpulseProtect", s.antiImpulseProtect)
        }
        prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
    }

    private fun loadSettings(): GuardSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return GuardSettings()
        return runCatching {
            val obj = JSONObject(raw)
            val theme = runCatching {
                ThemeMode.valueOf(obj.optString("themeMode", ThemeMode.SYSTEM.name))
            }.getOrDefault(ThemeMode.SYSTEM)
            GuardSettings(
                onboardingCompleted = obj.optBoolean("onboardingCompleted", false),
                themeMode = theme,
                keepAliveNotification = obj.optBoolean("keepAliveNotification", true),
                keepAlive1x1Overlay = obj.optBoolean("keepAlive1x1Overlay", true),
                autoRestoreAccessibility = obj.optBoolean("autoRestoreAccessibility", true),
                shizukuTaskPolling = obj.optBoolean("shizukuTaskPolling", true),
                shizukuForceStopOnExpire = obj.optBoolean("shizukuForceStopOnExpire", false),
                hideFromRecents = obj.optBoolean("hideFromRecents", false),
                antiImpulseProtect = obj.optBoolean("antiImpulseProtect", false),
            )
        }.getOrDefault(GuardSettings())
    }

    companion object {
        private const val KEY_RULES = "rules_json"
        private const val KEY_USAGE_DATE = "usage_date"
        private const val KEY_USAGE_MAP = "usage_json"
        private const val KEY_HISTORY_BLOCKS = "history_blocks_json"
        private const val KEY_SETTINGS = "guard_settings_json"
    }
}
