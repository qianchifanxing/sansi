package com.sansi.app.ui.main

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.sansi.app.data.AppRule
import com.sansi.app.data.ChallengeType
import com.sansi.app.data.InstalledAppInfo
import com.sansi.app.data.LocalGuardStore
import com.sansi.app.data.ScheduleWindow
import com.sansi.app.data.formatMinuteOfDay
import com.sansi.app.ui.components.ZenAppIconBox
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenDivider
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenOptionChip
import com.sansi.app.ui.components.ZenPillToggle
import com.sansi.app.ui.components.ZenPrimaryButton
import com.sansi.app.ui.components.ZenRadioDot
import com.sansi.app.ui.components.ZenRow
import com.sansi.app.ui.components.ZenSectionLabel
import com.sansi.app.ui.theme.LocalZenPalette

private val DAILY_MIN_OPTIONS = listOf(5, 15, 20, 30, 45, 60, 90)
private val SESSION_MIN_OPTIONS = listOf(1, 3, 5, 10, 15)
private val BREATH_SEC_OPTIONS = listOf(5, 10, 15, 20)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleDetailScreen(
    initialRule: AppRule,
    isExisting: Boolean,
    onBack: () -> Unit,
    onSave: (AppRule) -> Unit,
    onDelete: (() -> Unit)?,
    onTestOverlay: (AppRule) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = LocalZenPalette.current

    var dailyMin by remember(initialRule) {
        mutableIntStateOf((initialRule.dailyLimitSec / 60).coerceAtLeast(1))
    }
    var sessionMin by remember(initialRule) {
        mutableIntStateOf((initialRule.sessionLimitSec / 60).coerceAtLeast(1))
    }
    val initialWindow = initialRule.schedules.firstOrNull() ?: ScheduleWindow()
    var startMinute by remember(initialRule) { mutableIntStateOf(initialWindow.startMinute) }
    var endMinute by remember(initialRule) { mutableIntStateOf(initialWindow.endMinute) }
    var challengeType by remember(initialRule) { mutableStateOf(initialRule.challengeType) }
    var breathSec by remember(initialRule) { mutableIntStateOf(initialRule.breathDurationSec) }
    var promptText by remember(initialRule) { mutableStateOf(initialRule.challengePrompt) }

    fun buildDraft(): AppRule {
        return initialRule.copy(
            dailyLimitSec = dailyMin * 60,
            sessionLimitSec = sessionMin * 60,
            challengeType = challengeType,
            breathDurationSec = breathSec,
            challengePrompt = promptText.trim().ifBlank { "我确定要打开这个应用" },
            enabled = true,
            schedules = listOf(
                ScheduleWindow(
                    id = 0L,
                    startMinute = startMinute,
                    endMinute = endMinute,
                ),
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部返回栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clickable(onClick = onBack)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "←  ${initialRule.appName}",
                    color = palette.fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isExisting && onDelete != null) {
                    Text(
                        text = "移除",
                        color = palette.muted,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable(onClick = onDelete)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                ZenPillToggle(
                    text = "测试拦截",
                    active = false,
                    onClick = { onTestOverlay(buildDraft()) },
                )
            }
        }
        ZenDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            ZenSectionLabel(text = "时间规则")
            ZenBox(modifier = Modifier.fillMaxWidth()) {
                // 1. 每日总限额
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("每日总限额", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("$dailyMin 分钟", color = palette.muted, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DAILY_MIN_OPTIONS.forEach { m ->
                            ZenOptionChip(
                                text = "$m 分钟",
                                selected = dailyMin == m,
                                onClick = { dailyMin = m },
                            )
                        }
                    }
                }
                ZenDivider()

                // 2. 管控生效时段
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("受控生效时段", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        val isAllDay = startMinute == 0 && endMinute == 1439
                        ZenPillToggle(
                            text = if (isAllDay) "全天生效" else "设为全天",
                            active = isAllDay,
                            onClick = {
                                startMinute = 0
                                endMinute = 1439
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimeBoxButton(
                            text = formatMinuteOfDay(startMinute),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> startMinute = h * 60 + m },
                                    startMinute / 60,
                                    startMinute % 60,
                                    true,
                                ).show()
                            },
                        )
                        Text("—", color = palette.muted, fontSize = 14.sp)
                        TimeBoxButton(
                            text = formatMinuteOfDay(endMinute),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> endMinute = h * 60 + m },
                                    endMinute / 60,
                                    endMinute % 60,
                                    true,
                                ).show()
                            },
                        )
                    }
                }
                ZenDivider()

                // 3. 单次放行时长
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("单次放行时长", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("$sessionMin 分钟", color = palette.muted, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SESSION_MIN_OPTIONS.forEach { m ->
                            ZenOptionChip(
                                text = "$m 分钟",
                                selected = sessionMin == m,
                                onClick = { sessionMin = m },
                            )
                        }
                    }
                }
            }

            ZenSectionLabel(text = "拦截方式")
            ZenBox(modifier = Modifier.fillMaxWidth()) {
                // 深呼吸
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { challengeType = ChallengeType.BREATH_10S }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("深呼吸", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            ZenMutedDesc(text = "跟随圆环完成呼吸引导后放行")
                        }
                        ZenRadioDot(checked = challengeType == ChallengeType.BREATH_10S)
                    }
                    if (challengeType == ChallengeType.BREATH_10S) {
                        Spacer(modifier = Modifier.height(14.dp))
                        ZenDivider()
                        Spacer(modifier = Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BREATH_SEC_OPTIONS.forEach { sec ->
                                ZenOptionChip(
                                    text = "$sec 秒",
                                    selected = breathSec == sec,
                                    onClick = { breathSec = sec },
                                )
                            }
                        }
                    }
                }
                ZenDivider()

                // 输入指定文案
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { challengeType = ChallengeType.TYPING }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("输入指定文案", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            ZenMutedDesc(text = "逐字手动输入确认句子（禁用粘贴）")
                        }
                        ZenRadioDot(checked = challengeType == ChallengeType.TYPING)
                    }
                    if (challengeType == ChallengeType.TYPING) {
                        Spacer(modifier = Modifier.height(14.dp))
                        ZenDivider()
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            BasicTextField(
                                value = promptText,
                                onValueChange = { promptText = it },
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
                    }
                }
                ZenDivider()

                // 仅弹窗确认
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { challengeType = ChallengeType.CONFIRM_ONLY }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("仅弹窗确认", color = palette.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            ZenMutedDesc(text = "打开时全屏展示额度与视觉刹车提醒")
                        }
                        ZenRadioDot(checked = challengeType == ChallengeType.CONFIRM_ONLY)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        ZenDivider()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bg)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            ZenPrimaryButton(
                text = "保存规则",
                onClick = { onSave(buildDraft()) },
            )
        }
    }
}

@Composable
private fun TimeBoxButton(
    text: String,
    onClick: () -> Unit,
) {
    val palette = LocalZenPalette.current
    Box(
        modifier = Modifier
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
fun AppPickerScreen(
    installedApps: List<InstalledAppInfo>,
    existingRulePackages: Set<String>,
    store: LocalGuardStore,
    onBack: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val palette = LocalZenPalette.current
    var query by remember { mutableStateOf("") }

    val available = remember(installedApps, existingRulePackages, query) {
        val q = query.trim().lowercase()
        installedApps.filter { app ->
            app.packageName !in existingRulePackages &&
                (q.isEmpty() || app.appName.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "←  选择受控应用",
                color = palette.fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                modifier = Modifier
                    .clickable(onClick = onBack)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
            )
        }
        ZenDivider()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (query.isEmpty()) {
                Text("搜索应用名称...", color = palette.muted, fontSize = 13.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(
                    color = palette.fg,
                    fontSize = 14.sp,
                    letterSpacing = 0.7.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
                cursorBrush = SolidColor(palette.fg),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(
                items = available,
                key = { it.packageName },
                contentType = { "app_item" },
            ) { appInfo ->
                ZenBox(
                    cornerRadius = 16.dp,
                    onClick = { onSelectApp(appInfo) },
                ) {
                    ZenRow {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ZenAppIconBox(
                                packageName = appInfo.packageName,
                                appName = appInfo.appName,
                                store = store,
                            )
                            Text(
                                text = appInfo.appName,
                                color = palette.fg,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        ZenPillToggle(
                            text = "+ 添加",
                            active = false,
                            onClick = { onSelectApp(appInfo) },
                        )
                    }
                }
            }
        }
    }
}
