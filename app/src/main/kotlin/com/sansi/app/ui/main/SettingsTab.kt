package com.sansi.app.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.data.DreamFitMode
import com.sansi.app.data.DreamOrientation
import com.sansi.app.data.DreamTone
import com.sansi.app.data.GuardSettings
import com.sansi.app.data.LocalGuardStore
import com.sansi.app.data.ThemeMode
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.keepalive.RecentsHider
import com.sansi.app.privilege.PrivilegeState
import com.sansi.app.privilege.ShizukuPrivilegeBridge
import com.sansi.app.service.GuardForegroundService
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenDivider
import com.sansi.app.ui.components.ZenDreamFrame
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenOptionChip
import com.sansi.app.ui.components.ZenOutlineButton
import com.sansi.app.ui.components.ZenPillToggle
import com.sansi.app.ui.components.ZenPrimaryButton
import com.sansi.app.ui.components.ZenRow
import com.sansi.app.ui.components.ZenSectionLabel
import com.sansi.app.ui.components.ZenSerifTitle
import com.sansi.app.ui.theme.LocalZenPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val QUICK_MOTTOS = listOf(
    "此刻的克制，是为了去见想见的风景。",
    "一念既定，万山无阻。岸上见。",
    "别让五分钟的休息，变成一小时的放纵。",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    store: LocalGuardStore,
    settings: GuardSettings,
    privilegeBridge: ShizukuPrivilegeBridge,
    privilegeState: PrivilegeState,
    privilegeUid: Int?,
    accessibilityEnabled: Boolean,
    writeSecureGranted: Boolean,
    batteryIgnored: Boolean,
    notificationEnabled: Boolean,
    overlayEnabled: Boolean,
    lastDetectedPackage: String?,
    lastDetectionSource: String?,
    lastError: String?,
    onUpdateSettings: ((GuardSettings) -> GuardSettings) -> Unit,
    onPreviewInspiration: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onRequestNotification: () -> Unit,
    onOpenOverlay: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalZenPalette.current
    val scope = rememberCoroutineScope()
    var shizukuFeedback by remember { mutableStateOf<String?>(null) }

    val dreamBitmap = remember(settings.hasInspirationImage, settings.inspirationImageVersion) {
        if (settings.hasInspirationImage) store.getDreamBitmap() else null
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = store.importDreamImage(uri)
                res.onFailure { err ->
                    Toast.makeText(context, "读取图片失败：${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(palette.bg)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            ZenSerifTitle(text = "设置")
            Spacer(modifier = Modifier.height(4.dp))
            ZenMutedDesc(text = "初心激励、权限与偏好")
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        ) {
            // 0. 初心与激励（拦截页展示梦想图片与格言）
            item {
                ZenSectionLabel(text = "初心与激励（拦截页展示）")
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    ZenSettingToggleRow(
                        title = "拦截页展示梦想与格言",
                        desc = "被拦截时呈现你的目标画面与激励话语，唤醒克制动力",
                        checked = settings.inspirationEnabled,
                        onToggle = {
                            onUpdateSettings { s -> s.copy(inspirationEnabled = !s.inspirationEnabled) }
                        },
                    )

                    if (settings.inspirationEnabled) {
                        ZenDivider()

                        // 梦想图片选择与横竖装裱预览
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "梦想图片（自动适配横版 / 竖版）",
                                    color = palette.fg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (settings.hasInspirationImage) {
                                        Text(
                                            text = "移除",
                                            color = palette.muted,
                                            fontSize = 12.sp,
                                            modifier = Modifier
                                                .clickable { store.clearDreamImage() }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                    }
                                    ZenPillToggle(
                                        text = if (settings.hasInspirationImage) "更换图片" else "选择图片",
                                        active = false,
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        },
                                    )
                                }
                            }

                            if (dreamBitmap != null) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ZenDreamFrame(
                                        bitmap = dreamBitmap,
                                        motto = "",
                                        orientation = settings.inspirationOrientation,
                                        fitMode = settings.inspirationFitMode,
                                        focalY = settings.inspirationFocalY,
                                        tone = settings.inspirationTone,
                                        showMotto = false,
                                    )
                                }

                                ZenMutedDesc(text = "画幅装裱（竖拍风景推荐自适应拍立得框，长截图推荐完整不裁切）")
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DreamFitMode.entries.forEach { mode ->
                                        ZenOptionChip(
                                            text = mode.label,
                                            selected = settings.inspirationFitMode == mode,
                                            onClick = {
                                                onUpdateSettings { it.copy(inspirationFitMode = mode) }
                                            },
                                        )
                                    }
                                }

                                if (settings.inspirationFitMode == DreamFitMode.FRAME &&
                                    settings.inspirationOrientation == DreamOrientation.PORTRAIT
                                ) {
                                    Column {
                                        ZenMutedDesc(text = "竖图上下取景位置")
                                        Slider(
                                            value = settings.inspirationFocalY.toFloat(),
                                            onValueChange = { v ->
                                                onUpdateSettings { it.copy(inspirationFocalY = v.roundToInt()) }
                                            },
                                            valueRange = 0f..100f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = palette.fg,
                                                activeTrackColor = palette.fg,
                                                inactiveTrackColor = palette.border,
                                            ),
                                        )
                                    }
                                }

                                ZenMutedDesc(text = "图片色调（降低高饱和杂色，融入极简界面）")
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DreamTone.entries.forEach { tone ->
                                        ZenOptionChip(
                                            text = tone.label,
                                            selected = settings.inspirationTone == tone,
                                            onClick = {
                                                onUpdateSettings { it.copy(inspirationTone = tone) }
                                            },
                                        )
                                    }
                                }
                            } else {
                                ZenMutedDesc(text = "未选择图片时，拦截页将以纯文字衬线体排版展示下方格言")
                            }
                        }

                        ZenDivider()

                        // 激励格言编辑与一键预览
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "激励格言（衬线体呈现）",
                                    color = palette.fg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (settings.inspirationMotto.isNotBlank()) {
                                    Text(
                                        text = "清空",
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .clickable { onUpdateSettings { it.copy(inspirationMotto = "") } }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                if (settings.inspirationMotto.isEmpty()) {
                                    Text(
                                        text = "输入你的目标、倒计时或座右铭...",
                                        color = palette.muted,
                                        fontSize = 13.sp,
                                    )
                                }
                                BasicTextField(
                                    value = settings.inspirationMotto,
                                    onValueChange = { text ->
                                        onUpdateSettings { it.copy(inspirationMotto = text) }
                                    },
                                    textStyle = TextStyle(
                                        color = palette.fg,
                                        fontSize = 13.sp,
                                        letterSpacing = 0.8.sp,
                                        fontFamily = FontFamily.SansSerif,
                                    ),
                                    cursorBrush = SolidColor(palette.fg),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                QUICK_MOTTOS.forEachIndexed { idx, preset ->
                                    val shortLabel = when (idx) {
                                        0 -> "去见想见的风景"
                                        1 -> "岸上见"
                                        else -> "别让休息变放纵"
                                    }
                                    ZenOptionChip(
                                        text = shortLabel,
                                        selected = settings.inspirationMotto == preset,
                                        onClick = {
                                            onUpdateSettings { it.copy(inspirationMotto = preset) }
                                        },
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))
                            ZenOutlineButton(
                                text = "立即预览拦截页效果",
                                onClick = onPreviewInspiration,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // 1. 进阶授权专区 (Shizuku)
            item {
                ZenSectionLabel(text = "进阶授权")
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Shizuku 特权引擎",
                                    color = palette.fg,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val statusLine = when (privilegeState) {
                                    PrivilegeState.UNAVAILABLE -> "未连接 · 可选进阶增强"
                                    PrivilegeState.UNAUTHORIZED -> "运行中 · 待授权「三思」"
                                    PrivilegeState.READY -> {
                                        val mode = when (privilegeUid) {
                                            0 -> "Root (UID 0)"
                                            2000 -> "ADB Shell (UID 2000)"
                                            null -> "已连接"
                                            else -> "UID $privilegeUid"
                                        }
                                        "$mode 已连接"
                                    }
                                }
                                ZenMutedDesc(text = statusLine)
                            }
                            ZenPillToggle(
                                text = if (privilegeState == PrivilegeState.READY) "已就绪" else "未授权",
                                active = privilegeState == PrivilegeState.READY,
                                onClick = {
                                    if (privilegeState == PrivilegeState.UNAUTHORIZED) {
                                        privilegeBridge.requestPermission()
                                    } else {
                                        privilegeBridge.refreshState()
                                        onRefreshPermissions()
                                    }
                                },
                            )
                        }

                        ZenDivider()

                        ZenMutedDesc(
                            text = "授权后可免电脑实现无障碍掉线自动恢复、前台任务栈双通道防漏检，以及限时到期直接终止后台音视频。",
                        )

                        when (privilegeState) {
                            PrivilegeState.UNAVAILABLE -> {
                                ZenOutlineButton(
                                    text = "刷新 Shizuku 连接状态",
                                    onClick = {
                                        privilegeBridge.refreshState()
                                        onRefreshPermissions()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            PrivilegeState.UNAUTHORIZED -> {
                                ZenPrimaryButton(
                                    text = "一键授权 Shizuku",
                                    height = 42.dp,
                                    onClick = { privilegeBridge.requestPermission() },
                                )
                            }

                            PrivilegeState.READY -> {
                                if (!writeSecureGranted) {
                                    ZenPrimaryButton(
                                        text = "一键授予无障碍永久自愈权限",
                                        height = 42.dp,
                                        onClick = {
                                            scope.launch {
                                                shizukuFeedback = "正在授予自愈权限..."
                                                val res = privilegeBridge.grantWriteSecureSettings()
                                                onRefreshPermissions()
                                                shizukuFeedback = res.fold(
                                                    onSuccess = { "已授予 WRITE_SECURE_SETTINGS 永久自愈权限" },
                                                    onFailure = { "授权失败：${it.message}" },
                                                )
                                            }
                                        },
                                    )
                                } else {
                                    ZenOutlineButton(
                                        text = "测试任务栈前台检测",
                                        onClick = {
                                            scope.launch {
                                                val top = privilegeBridge.getTopPackageName()
                                                shizukuFeedback = if (!top.isNullOrBlank()) {
                                                    "检测正常，当前前台：$top"
                                                } else {
                                                    "未读取到任务栈"
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        if (!shizukuFeedback.isNullOrBlank()) {
                            ZenMutedDesc(text = shizukuFeedback!!)
                        }
                    }
                }
            }

            // 2. 权限与保活中心
            item {
                ZenSectionLabel(text = "权限与保活")
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    ZenPermCenterRow(
                        title = "无障碍服务",
                        desc = "识别受控应用打开瞬间，并在限时到期后自动返回桌面",
                        granted = accessibilityEnabled,
                        actionText = if (accessibilityEnabled) "已开启" else if (writeSecureGranted) "一键恢复" else "去开启",
                        onClick = {
                            if (!accessibilityEnabled && writeSecureGranted) {
                                val ok = AccessibilityRestorer.tryRestoreAccessibilityService(context)
                                onRefreshPermissions()
                                if (!ok) onOpenAccessibility()
                            } else {
                                onOpenAccessibility()
                            }
                        },
                    )
                    ZenDivider()

                    ZenPermCenterRow(
                        title = "悬浮窗权限",
                        desc = "在进入受控应用前展示全屏停顿浮层",
                        granted = overlayEnabled,
                        actionText = if (overlayEnabled) "已开启" else "去开启",
                        onClick = onOpenOverlay,
                    )
                    ZenDivider()

                    ZenPermCenterRow(
                        title = "忽略电池优化",
                        desc = "防止系统在锁屏或后台切换时回收守护服务",
                        granted = batteryIgnored,
                        actionText = if (batteryIgnored) "已开启" else "去开启",
                        onClick = {
                            runCatching {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                    )
                    ZenDivider()

                    ZenPermCenterRow(
                        title = "常驻通知权限",
                        desc = "保持守护前台服务存活并在状态栏展示放行倒计时",
                        granted = notificationEnabled,
                        actionText = if (notificationEnabled) "已开启" else "去开启",
                        onClick = onRequestNotification,
                    )
                    ZenDivider()

                    ZenPermCenterRow(
                        title = "无障碍掉线自愈权限",
                        desc = if (writeSecureGranted) {
                            "已永久授权，无障碍被杀后可自动写回开启"
                        } else {
                            "未授权，可用上方 Shizuku 授予或复制电脑 ADB 命令"
                        },
                        granted = writeSecureGranted,
                        actionText = if (writeSecureGranted) "已授权" else "复制 ADB",
                        onClick = {
                            if (!writeSecureGranted) {
                                val cmd = AccessibilityRestorer.buildAdbGrantCommand(context.packageName)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("adb_grant", cmd))
                                Toast.makeText(context, "已复制 ADB 授权命令", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            // 3. 通用设置与保活微调
            item {
                ZenSectionLabel(text = "通用设置")
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Text(
                            text = "外观主题",
                            color = palette.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ZenOptionChip(
                                    text = mode.label,
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                )
                            }
                        }
                    }
                    ZenDivider()

                    ZenSettingToggleRow(
                        title = "Shizuku 到期强力终止",
                        desc = "开启且 Shizuku 就绪时，限时到期直接彻底终止受控应用及后台声音",
                        checked = settings.shizukuForceStopOnExpire,
                        onToggle = {
                            onUpdateSettings { s -> s.copy(shizukuForceStopOnExpire = !s.shizukuForceStopOnExpire) }
                        },
                    )
                    ZenDivider()

                    ZenSettingToggleRow(
                        title = "Shizuku 双通道前台防漏检",
                        desc = "亮屏时通过任务栈校对真实前台应用，防止全屏游戏或特殊窗口漏报",
                        checked = settings.shizukuTaskPolling,
                        onToggle = {
                            onUpdateSettings { s -> s.copy(shizukuTaskPolling = !s.shizukuTaskPolling) }
                        },
                    )
                    ZenDivider()

                    ZenSettingToggleRow(
                        title = "常驻保活与隐形窗守护",
                        desc = "启用 specialUse 前台服务与 1×1 像素无障碍保活窗，提升后台存活率",
                        checked = settings.keepAliveNotification && settings.keepAlive1x1Overlay,
                        onToggle = {
                            val next = !(settings.keepAliveNotification && settings.keepAlive1x1Overlay)
                            onUpdateSettings { s ->
                                s.copy(
                                    keepAliveNotification = next,
                                    keepAlive1x1Overlay = next,
                                )
                            }
                            if (next) GuardForegroundService.start(context) else GuardForegroundService.stop(context)
                        },
                    )
                    ZenDivider()

                    ZenSettingToggleRow(
                        title = "后台最近任务隐藏",
                        desc = "按返回键退出主界面时隐藏多任务卡片，防止清后台时误划掉",
                        checked = settings.hideFromRecents,
                        onToggle = {
                            val next = !settings.hideFromRecents
                            onUpdateSettings { s -> s.copy(hideFromRecents = next) }
                            RecentsHider.applyExcludeFromRecents(context, next)
                        },
                    )
                    ZenDivider()

                    ZenSettingToggleRow(
                        title = "防冲动修改保护",
                        desc = "管控生效期间关闭规则或移除应用前，需先完成一次深呼吸停顿",
                        checked = settings.antiImpulseProtect,
                        onToggle = {
                            onUpdateSettings { s -> s.copy(antiImpulseProtect = !s.antiImpulseProtect) }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                if (!lastDetectedPackage.isNullOrBlank() || !lastError.isNullOrBlank()) {
                    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                        if (!lastDetectedPackage.isNullOrBlank()) {
                            ZenMutedDesc(
                                text = "最近检测：$lastDetectedPackage（${lastDetectionSource ?: "无障碍"}）",
                            )
                        }
                        if (!lastError.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ZenMutedDesc(
                                    text = "异常记录：$lastError",
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "清除",
                                    color = palette.fg,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clickable(onClick = onClearError)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun ZenPermCenterRow(
    title: String,
    desc: String,
    granted: Boolean,
    actionText: String,
    onClick: () -> Unit,
) {
    val palette = LocalZenPalette.current
    ZenRow(onClick = onClick) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = palette.fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            ZenMutedDesc(text = desc)
        }
        ZenPillToggle(
            text = actionText,
            active = granted,
            onClick = onClick,
        )
    }
}

@Composable
private fun ZenSettingToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val palette = LocalZenPalette.current
    ZenRow(onClick = onToggle) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = palette.fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            ZenMutedDesc(text = desc)
        }
        ZenPillToggle(
            text = if (checked) "已开启" else "已关闭",
            active = checked,
            onClick = onToggle,
        )
    }
}
