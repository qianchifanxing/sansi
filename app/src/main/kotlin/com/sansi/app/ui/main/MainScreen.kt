package com.sansi.app.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sansi.app.SansiApplication
import com.sansi.app.data.AppRule
import com.sansi.app.data.ChallengeType
import com.sansi.app.data.DailyUsage
import com.sansi.app.data.LocalGuardStore
import com.sansi.app.domain.GuardState
import com.sansi.app.domain.RuleEvaluator
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.service.GuardForegroundService
import com.sansi.app.ui.components.ZenAppIconBox
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenDivider
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenOutlineButton
import com.sansi.app.ui.components.ZenPillToggle
import com.sansi.app.ui.components.ZenRow
import com.sansi.app.ui.components.ZenSerifTitle
import com.sansi.app.ui.intervention.InterventionOverlayScreen
import com.sansi.app.ui.intervention.formatDuration
import com.sansi.app.ui.theme.LocalZenPalette

@Composable
fun SansiMainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val palette = LocalZenPalette.current
    val app = context.applicationContext as SansiApplication
    val store = app.guardStore
    val stateMachine = app.stateMachine
    val privilegeBridge = app.privilegeBridge

    val rules by store.rules.collectAsState()
    val usageMap by store.dailyUsage.collectAsState()
    val historyBlocks by store.historyBlocks.collectAsState()
    val settings by store.settings.collectAsState()
    val guardState by stateMachine.state.collectAsState()
    val lastDetectedPackage by stateMachine.lastDetectedPackage.collectAsState()
    val lastDetectionSource by stateMachine.lastDetectionSource.collectAsState()
    val lastError by stateMachine.lastError.collectAsState()
    val privilegeState by privilegeBridge.state.collectAsState()
    val privilegeUid by privilegeBridge.uid.collectAsState()

    var lastCrash by remember {
        mutableStateOf(
            context.getSharedPreferences("sansi_crash", Context.MODE_PRIVATE)
                .getString("last_crash", null),
        )
    }

    var accessibilityEnabled by remember { mutableStateOf(AccessibilityRestorer.isAccessibilityEnabled(context)) }
    var writeSecureGranted by remember { mutableStateOf(AccessibilityRestorer.hasWriteSecureSettings(context)) }
    var batteryIgnored by remember { mutableStateOf(AccessibilityRestorer.isIgnoringBatteryOptimizations(context)) }
    var overlayEnabled by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var notificationEnabled by remember { mutableStateOf(isNotificationGranted(context)) }

    fun refreshAllDiagnostics() {
        privilegeBridge.refreshState()
        accessibilityEnabled = AccessibilityRestorer.isAccessibilityEnabled(context)
        writeSecureGranted = AccessibilityRestorer.hasWriteSecureSettings(context)
        batteryIgnored = AccessibilityRestorer.isIgnoringBatteryOptimizations(context)
        overlayEnabled = Settings.canDrawOverlays(context)
        notificationEnabled = isNotificationGranted(context)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        refreshAllDiagnostics()
        if (store.settings.value.keepAliveNotification) {
            GuardForegroundService.start(context)
        }
    }

    // Only auto-mark onboardingCompleted on cold start if ALL 4 permissions were already granted
    // prior to entering onboarding (e.g. seamless upgrade); never auto-skip mid-onboarding!
    LaunchedEffect(Unit) {
        if (!settings.onboardingCompleted &&
            accessibilityEnabled &&
            overlayEnabled &&
            batteryIgnored &&
            notificationEnabled
        ) {
            store.updateSettings { it.copy(onboardingCompleted = true) }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAllDiagnostics()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val installedApps by store.installedApps.collectAsState()

    // 扁平导航状态：前置引导 / 第一层三 Tab / 第二层单应用规则页 / 应用选择页 / 独立拦截浮层演示
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAppPicker by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<Pair<AppRule, Boolean>?>(null) }
    var previewOverlay by remember { mutableStateOf<GuardState.Intercepting?>(null) }
    var pendingProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun openAccessibilityAction() {
        if (!accessibilityEnabled && writeSecureGranted) {
            val ok = AccessibilityRestorer.tryRestoreAccessibilityService(context)
            refreshAllDiagnostics()
            if (ok) return
        }
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openOverlayAction() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        context.startActivity(intent)
    }

    fun openBatteryAction() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            )
            context.startActivity(intent)
        }.onFailure {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun runWithImpulseGuardIfNeeded(appName: String, action: () -> Unit) {
        if (settings.antiImpulseProtect) {
            pendingProtectedAction = action
            previewOverlay = GuardState.Intercepting(
                packageName = context.packageName,
                appName = "$appName（修改保护）",
                usedTodaySec = 0,
                dailyLimitSec = 600,
                remainingDailySec = 600,
                nextSessionSec = 60,
                interceptCountToday = 1,
                challengeType = ChallengeType.BREATH_10S,
                breathDurationSec = 10,
                challengePrompt = "我确定要修改这条管控规则",
            )
        } else {
            action()
        }
    }

    // 1. 独立浮层：拦截弹窗预览 / 防误删保护挑战
    if (previewOverlay != null) {
        val previewDreamBitmap = remember(settings.hasInspirationImage, settings.inspirationImageVersion) {
            if (settings.hasInspirationImage) store.getDreamBitmap() else null
        }
        InterventionOverlayScreen(
            state = previewOverlay!!,
            settings = settings,
            dreamBitmap = previewDreamBitmap,
            onGiveUp = {
                pendingProtectedAction = null
                previewOverlay = null
            },
            onContinueOpen = {
                val action = pendingProtectedAction
                pendingProtectedAction = null
                previewOverlay = null
                action?.invoke()
            },
            modifier = modifier.statusBarsPadding().navigationBarsPadding(),
        )
        return
    }

    fun requestNotificationAction() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationEnabled) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    // 2. 前置层：首次启动权限引导 (Onboarding) — 只有用户明确点击进入才会关闭，绝不在从设置返回时自动跳过
    if (!settings.onboardingCompleted) {
        OnboardingScreen(
            accessibilityGranted = accessibilityEnabled,
            overlayGranted = overlayEnabled,
            batteryGranted = batteryIgnored,
            notificationGranted = notificationEnabled,
            onGrantAccessibility = ::openAccessibilityAction,
            onGrantOverlay = ::openOverlayAction,
            onGrantBattery = ::openBatteryAction,
            onGrantNotification = ::requestNotificationAction,
            onEnterMain = {
                store.updateSettings { it.copy(onboardingCompleted = true) }
                if (store.settings.value.keepAliveNotification) {
                    GuardForegroundService.start(context)
                }
            },
            modifier = modifier,
        )
        return
    }

    // 3. 第二层页面 A：单应用规则配置页
    editingRule?.let { (ruleDraft, isExisting) ->
        RuleDetailScreen(
            initialRule = ruleDraft,
            isExisting = isExisting,
            onBack = { editingRule = null },
            onSave = { updated ->
                store.upsertRule(updated)
                editingRule = null
            },
            onDelete = if (isExisting) {
                {
                    runWithImpulseGuardIfNeeded(ruleDraft.appName) {
                        store.removeRule(ruleDraft.packageName)
                        editingRule = null
                    }
                }
            } else {
                null
            },
            onTestOverlay = { draft ->
                val usage = usageMap[draft.packageName]
                previewOverlay = GuardState.Intercepting(
                    packageName = draft.packageName,
                    appName = draft.appName,
                    usedTodaySec = usage?.usedSeconds ?: 0,
                    dailyLimitSec = draft.dailyLimitSec,
                    remainingDailySec = (draft.dailyLimitSec - (usage?.usedSeconds ?: 0)).coerceAtLeast(60),
                    nextSessionSec = draft.sessionLimitSec,
                    interceptCountToday = (usage?.interceptCount ?: 0) + 1,
                    challengeType = draft.challengeType,
                    breathDurationSec = draft.breathDurationSec,
                    challengePrompt = draft.challengePrompt,
                )
            },
            modifier = modifier,
        )
        return
    }

    // 4. 添加受控应用选择页
    if (showAppPicker) {
        AppPickerScreen(
            installedApps = installedApps,
            existingRulePackages = rules.keys,
            store = store,
            onBack = { showAppPicker = false },
            onSelectApp = { selected ->
                showAppPicker = false
                editingRule = AppRule(
                    packageName = selected.packageName,
                    appName = selected.appName,
                    enabled = true,
                ) to false
            },
            modifier = modifier,
        )
        return
    }

    // 5. 第一层主框架（主页 / 统计 / 设置）
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> HomeOverviewTab(
                    rules = rules,
                    usageMap = usageMap,
                    store = store,
                    guardState = guardState,
                    accessibilityEnabled = accessibilityEnabled,
                    notificationEnabled = notificationEnabled,
                    keepAliveNotificationSetting = settings.keepAliveNotification,
                    onRecoverAccessibility = ::openAccessibilityAction,
                    onEnableNotification = ::requestNotificationAction,
                    onOpenAddApp = {
                        store.refreshInstalledAppsAsync()
                        showAppPicker = true
                    },
                    onOpenRuleDetail = { rule -> editingRule = rule to true },
                    onToggleRuleEnabled = { rule ->
                        if (rule.enabled) {
                            runWithImpulseGuardIfNeeded(rule.appName) {
                                store.upsertRule(rule.copy(enabled = false))
                            }
                        } else {
                            store.upsertRule(rule.copy(enabled = true))
                        }
                    },
                    onOpenDemoOverlay = { type ->
                        val sample = rules.values.firstOrNull()
                        previewOverlay = GuardState.Intercepting(
                            packageName = sample?.packageName ?: "com.example.demo",
                            appName = sample?.appName ?: "示例应用",
                            usedTodaySec = 12 * 60,
                            dailyLimitSec = sample?.dailyLimitSec ?: (30 * 60),
                            remainingDailySec = 18 * 60,
                            nextSessionSec = sample?.sessionLimitSec ?: (5 * 60),
                            interceptCountToday = 4,
                            challengeType = type,
                            breathDurationSec = sample?.breathDurationSec ?: 10,
                            challengePrompt = sample?.challengePrompt ?: "我确定要打开这个应用",
                        )
                    },
                )

                1 -> StatsTab(
                    rules = rules,
                    usageMap = usageMap,
                    historyBlocks = historyBlocks,
                )

                else -> SettingsTab(
                    store = store,
                    settings = settings,
                    privilegeBridge = privilegeBridge,
                    privilegeState = privilegeState,
                    privilegeUid = privilegeUid,
                    accessibilityEnabled = accessibilityEnabled,
                    writeSecureGranted = writeSecureGranted,
                    batteryIgnored = batteryIgnored,
                    notificationEnabled = notificationEnabled,
                    overlayEnabled = overlayEnabled,
                    lastDetectedPackage = lastDetectedPackage,
                    lastDetectionSource = lastDetectionSource,
                    lastError = lastError ?: lastCrash,
                    onUpdateSettings = { store.updateSettings(it) },
                    onPreviewInspiration = {
                        val sample = rules.values.firstOrNull()
                        previewOverlay = GuardState.Intercepting(
                            packageName = sample?.packageName ?: "com.example.demo",
                            appName = sample?.appName ?: "示例应用",
                            usedTodaySec = 12 * 60,
                            dailyLimitSec = sample?.dailyLimitSec ?: (30 * 60),
                            remainingDailySec = 18 * 60,
                            nextSessionSec = sample?.sessionLimitSec ?: (5 * 60),
                            interceptCountToday = 4,
                            challengeType = ChallengeType.BREATH_10S,
                            breathDurationSec = sample?.breathDurationSec ?: 10,
                            challengePrompt = sample?.challengePrompt ?: "我确定要打开这个应用",
                        )
                    },
                    onRefreshPermissions = ::refreshAllDiagnostics,
                    onOpenAccessibility = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onRequestNotification = ::requestNotificationAction,
                    onOpenOverlay = ::openOverlayAction,
                    onClearError = {
                        stateMachine.reportError("")
                        context.getSharedPreferences("sansi_crash", Context.MODE_PRIVATE)
                            .edit()
                            .remove("last_crash")
                            .apply()
                        lastCrash = null
                    },
                )
            }
        }

        // 底部极简三 Tab 导航栏（胶囊仅包裹当前选中 Tab 图标）
        ZenBottomNavigationBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
        )
    }
}

@Composable
private fun HomeOverviewTab(
    rules: Map<String, AppRule>,
    usageMap: Map<String, DailyUsage>,
    store: LocalGuardStore,
    guardState: GuardState,
    accessibilityEnabled: Boolean,
    notificationEnabled: Boolean,
    keepAliveNotificationSetting: Boolean,
    onRecoverAccessibility: () -> Unit,
    onEnableNotification: () -> Unit,
    onOpenAddApp: () -> Unit,
    onOpenRuleDetail: (AppRule) -> Unit,
    onToggleRuleEnabled: (AppRule) -> Unit,
    onOpenDemoOverlay: (ChallengeType) -> Unit,
) {
    val palette = LocalZenPalette.current
    val activeCount = rules.values.count { it.enabled }
    val sortedRules = remember(rules) {
        rules.values.sortedWith(compareByDescending<AppRule> { it.enabled }.thenBy { it.appName })
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        // 顶部大标题区
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ZenSerifTitle(text = "三思")
                Spacer(modifier = Modifier.height(4.dp))
                ZenMutedDesc(text = "三思而后行 · 正在守护 $activeCount 个应用")
            }
            ZenOutlineButton(
                text = "+ 添加",
                onClick = onOpenAddApp,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 核心服务断开异常警告条
            if (!accessibilityEnabled) {
                item {
                    ZenBox(
                        cornerRadius = 16.dp,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ZenRow {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "核心无障碍服务已断开",
                                    color = palette.fg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                ZenMutedDesc(text = "管控暂未生效，点击右侧恢复")
                            }
                            ZenPillToggle(
                                text = "一键恢复",
                                active = true,
                                onClick = onRecoverAccessibility,
                            )
                        }
                    }
                }
            }

            // 常驻通知权限未授权提醒条（解决覆盖升级后通知被系统静默隐藏的问题）
            if (keepAliveNotificationSetting && !notificationEnabled) {
                item {
                    ZenBox(
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ZenRow {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "常驻通知尚未授权",
                                    color = palette.fg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                ZenMutedDesc(text = "开启后可在通知栏查看守护状态与剩余时长")
                            }
                            ZenPillToggle(
                                text = "开启通知",
                                active = true,
                                onClick = onEnableNotification,
                            )
                        }
                    }
                }
            }

            // 当前限时放行倒计时提示条
            if (guardState is GuardState.GrantedRunning) {
                item {
                    ZenBox(
                        cornerRadius = 16.dp,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Text(
                                text = "限时放行中 · ${guardState.appName}",
                                color = palette.fg,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            ZenMutedDesc(
                                text = "本次剩余 ${formatDuration(guardState.remainingSessionSec)} · 今日剩余 ${formatDuration(guardState.remainingDailySec)}",
                            )
                        }
                    }
                }
            }

            // 拦截浮层演示快捷条
            item {
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "拦截预览",
                            color = palette.fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ZenPillToggle(
                                text = "深呼吸",
                                active = false,
                                onClick = { onOpenDemoOverlay(ChallengeType.BREATH_10S) },
                            )
                            ZenPillToggle(
                                text = "输文案",
                                active = false,
                                onClick = { onOpenDemoOverlay(ChallengeType.TYPING) },
                            )
                        }
                    }
                }
            }

            // 已管控应用卡片列表（纯同色背景 + 1px 描边 + 2x2 规则网格，无插画）
            items(
                items = sortedRules,
                key = { it.packageName },
                contentType = { "guarded_card" },
            ) { rule ->
                val usage = usageMap[rule.packageName]
                ZenGuardedAppCard(
                    rule = rule,
                    usage = usage,
                    store = store,
                    onCardClick = { onOpenRuleDetail(rule) },
                    onToggleEnabled = { onToggleRuleEnabled(rule) },
                )
            }

            // 底部添加受控应用入口
            item {
                ZenBox(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenAddApp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+ 添加受控应用",
                            color = palette.muted,
                            fontSize = 13.sp,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun ZenGuardedAppCard(
    rule: AppRule,
    usage: DailyUsage?,
    store: LocalGuardStore,
    onCardClick: () -> Unit,
    onToggleEnabled: () -> Unit,
) {
    val palette = LocalZenPalette.current
    val usedSec = usage?.usedSeconds ?: 0
    val usedMin = usedSec / 60
    val limitMin = rule.dailyLimitSec / 60
    val sessionMin = rule.sessionLimitSec / 60
    val intercepts = usage?.interceptCount ?: 0
    val bankedSec = RuleEvaluator.computeEffectiveBankedGrantSec(
        remainingGrantSec = usage?.remainingGrantSec ?: 0,
        dailyLimitSec = rule.dailyLimitSec,
        usedSeconds = usedSec,
    )

    ZenBox(
        cornerRadius = 20.dp,
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // 卡片头部：图标 + 名称 + 今日已用/总限额（及已保存余量） + 右侧高对比度状态胶囊
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ZenAppIconBox(
                    packageName = rule.packageName,
                    appName = rule.appName,
                    store = store,
                )
                Column {
                    Text(
                        text = rule.appName,
                        color = palette.fg,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val usageSubtitle = if (bankedSec > 0) {
                        "已用 $usedMin / $limitMin 分钟 · 存余 ${formatDuration(bankedSec)}"
                    } else {
                        "已用 $usedMin / $limitMin 分钟"
                    }
                    Text(
                        text = usageSubtitle,
                        color = palette.muted,
                        fontSize = 12.sp,
                        letterSpacing = 0.7.sp,
                    )
                }
            }
            ZenPillToggle(
                text = if (rule.enabled) "已开启" else "已关闭",
                active = rule.enabled,
                onClick = onToggleEnabled,
            )
        }

        ZenDivider()

        // 2x2 规则摘要网格
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            RuleSummaryCell(
                label = "受控时段",
                value = rule.scheduleSummary(),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(palette.border),
            )
            RuleSummaryCell(
                label = "拦截方式",
                value = rule.challengeSummary(),
                modifier = Modifier.weight(1f),
            )
        }
        ZenDivider()
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            RuleSummaryCell(
                label = "单次放行",
                value = "$sessionMin 分钟",
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(palette.border),
            )
            RuleSummaryCell(
                label = "今日拦截",
                value = "$intercepts 次",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RuleSummaryCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    Column(modifier = modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 11.sp,
            letterSpacing = 0.9.sp,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = palette.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ZenBottomNavigationBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
) {
    val palette = LocalZenPalette.current
    val items = listOf("主页", "统计", "设置")

    ZenDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .background(palette.bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            val selected = selectedTab == index
            val interaction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onSelectTab(index) },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // 规范铁律：仅包裹当前选中 Tab 图标的胶囊
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) palette.navPill else palette.bg),
                    contentAlignment = Alignment.Center,
                ) {
                    ZenNavIcon(
                        index = index,
                        tint = if (selected) palette.fg else palette.muted,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    color = if (selected) palette.fg else palette.muted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = 0.7.sp,
                )
            }
        }
    }
}

@Composable
private fun ZenNavIcon(index: Int, tint: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 1.7.dp.toPx()
        when (index) {
            0 -> {
                // 2x2 极简方格图标
                val boxSize = size.width * 0.38f
                val gap = size.width - boxSize * 2
                val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                drawRoundRect(tint, Offset(0f, 0f), Size(boxSize, boxSize), r, Stroke(stroke))
                drawRoundRect(tint, Offset(boxSize + gap, 0f), Size(boxSize, boxSize), r, Stroke(stroke))
                drawRoundRect(tint, Offset(0f, boxSize + gap), Size(boxSize, boxSize), r, Stroke(stroke))
                drawRoundRect(tint, Offset(boxSize + gap, boxSize + gap), Size(boxSize, boxSize), r, Stroke(stroke))
            }

            1 -> {
                // 极简三柱统计图标
                val yBottom = size.height * 0.9f
                drawLine(tint, Offset(size.width * 0.2f, yBottom), Offset(size.width * 0.2f, size.height * 0.48f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.5f, yBottom), Offset(size.width * 0.5f, size.height * 0.14f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.8f, yBottom), Offset(size.width * 0.8f, size.height * 0.34f), stroke, StrokeCap.Round)
            }

            else -> {
                // 极简设置圆环与刻度图标
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(tint, radius = size.width * 0.22f, center = center, style = Stroke(stroke))
                drawCircle(tint, radius = size.width * 0.44f, center = center, style = Stroke(stroke * 0.85f))
            }
        }
    }
}

private fun isNotificationGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}
