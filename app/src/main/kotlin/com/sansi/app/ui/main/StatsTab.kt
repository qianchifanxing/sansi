package com.sansi.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.data.AppRule
import com.sansi.app.data.DailyUsage
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenDivider
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenSectionLabel
import com.sansi.app.ui.components.ZenSerifTitle
import com.sansi.app.ui.intervention.formatDuration
import com.sansi.app.ui.theme.LocalZenPalette
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun StatsTab(
    rules: Map<String, AppRule>,
    usageMap: Map<String, DailyUsage>,
    historyBlocks: Map<String, Int>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current

    val totalBlocksToday = usageMap.values.sumOf { it.interceptCount }
    val totalUnlocksToday = usageMap.values.sumOf { it.unlockCount }
    val totalUsedSec = usageMap.values.sumOf { it.usedSeconds }
    val restrainedRate = if (totalBlocksToday > 0) {
        (((totalBlocksToday - totalUnlocksToday).coerceAtLeast(0) * 100) / totalBlocksToday)
    } else {
        100
    }

    val last7Days = remember(historyBlocks, totalBlocksToday) {
        val today = LocalDate.now()
        (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val key = date.toString()
            val count = if (offset == 0) {
                maxOf(totalBlocksToday, historyBlocks[key] ?: 0)
            } else {
                historyBlocks[key] ?: 0
            }
            dayLabel(date.dayOfWeek) to count
        }
    }
    val maxDayCount = (last7Days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxSize().background(palette.bg)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            ZenSerifTitle(text = "统计")
            Spacer(modifier = Modifier.height(4.dp))
            ZenMutedDesc(text = "今日专注记录")
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        ) {
            item {
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        StatCell(
                            label = "触发拦截",
                            value = "$totalBlocksToday 次",
                            large = true,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalLine()
                        StatCell(
                            label = "主动放下",
                            value = "$restrainedRate%",
                            large = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    ZenDivider()
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        StatCell(
                            label = "累计使用",
                            value = formatDuration(totalUsedSec),
                            large = false,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalLine()
                        StatCell(
                            label = "守护应用",
                            value = "${rules.values.count { it.enabled }} 个",
                            large = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                ZenSectionLabel(text = "近七日拦截")
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        last7Days.forEach { (label, count) ->
                            val ratio = if (count == 0) 0.04f else (count.toFloat() / maxDayCount).coerceIn(0.12f, 1f)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(14.dp)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(50))
                                        .border(1.dp, palette.border, RoundedCornerShape(50)),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(ratio)
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.fg),
                                    )
                                }
                                Text(
                                    text = label,
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }

            item {
                ZenSectionLabel(text = "应用明细")
                val ruleList = rules.values.toList()
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    if (ruleList.isEmpty()) {
                        Box(modifier = Modifier.padding(18.dp)) {
                            ZenMutedDesc(text = "暂未添加受控应用")
                        }
                    } else {
                        ruleList.forEachIndexed { index, rule ->
                            if (index > 0) ZenDivider()
                            val u = usageMap[rule.packageName]
                            val used = u?.usedSeconds ?: 0
                            val blocks = u?.interceptCount ?: 0
                            val pct = (used.toFloat() / rule.dailyLimitSec.coerceAtLeast(1)).coerceIn(0f, 1f)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 15.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = rule.appName,
                                        color = palette.fg,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${used / 60} / ${rule.dailyLimitSec / 60} 分钟 · 拦截 $blocks 次",
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .border(1.dp, palette.border, RoundedCornerShape(50)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pct)
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.fg),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    large: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    Column(modifier = modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 11.sp,
            letterSpacing = 1.0.sp,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = palette.fg,
            fontSize = if (large) 20.sp else 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun VerticalLine() {
    val palette = LocalZenPalette.current
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(1.dp)
            .background(palette.border),
    )
}

private fun dayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "一"
    DayOfWeek.TUESDAY -> "二"
    DayOfWeek.WEDNESDAY -> "三"
    DayOfWeek.THURSDAY -> "四"
    DayOfWeek.FRIDAY -> "五"
    DayOfWeek.SATURDAY -> "六"
    DayOfWeek.SUNDAY -> "日"
}
