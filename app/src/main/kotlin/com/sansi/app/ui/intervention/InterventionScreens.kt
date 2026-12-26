package com.sansi.app.ui.intervention

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.data.ChallengeType
import com.sansi.app.domain.GuardState
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenPrimaryButton
import com.sansi.app.ui.theme.LocalZenPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos

@Composable
fun InterventionOverlayScreen(
    state: GuardState.Intercepting,
    onGiveUp: () -> Unit,
    onContinueOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    val exhausted = state.remainingDailySec <= 0 || state.nextSessionSec <= 0

    var breathLeft by remember(state) { mutableIntStateOf(state.breathDurationSec.coerceAtLeast(5)) }
    var typedInput by remember(state) { mutableStateOf("") }
    var pasteBlocked by remember(state) { mutableStateOf(false) }

    LaunchedEffect(state.challengeType, state.breathDurationSec, exhausted) {
        if (!exhausted && state.challengeType == ChallengeType.BREATH_10S) {
            breathLeft = state.breathDurationSec.coerceAtLeast(5)
            while (breathLeft > 0) {
                delay(1_000L)
                breathLeft -= 1
            }
        }
    }

    val titleText = when {
        exhausted -> "今日额度已满"
        state.challengeType == ChallengeType.BREATH_10S -> "深呼吸"
        state.challengeType == ChallengeType.TYPING -> "清醒确认"
        else -> "三思而后行"
    }

    val canContinue = !exhausted && when (state.challengeType) {
        ChallengeType.BREATH_10S -> breathLeft <= 0
        ChallengeType.TYPING -> typedInput.trim() == state.challengePrompt.trim()
        ChallengeType.CONFIRM_ONLY -> true
    }

    val continueLabel = when {
        exhausted -> "今日额度已耗尽，明日再见"
        state.challengeType == ChallengeType.BREATH_10S && breathLeft > 0 ->
            "继续打开 (${breathLeft}s)"
        state.challengeType == ChallengeType.TYPING && !canContinue ->
            "输入完成后继续"
        else ->
            "继续打开 (${formatDuration(state.nextSessionSec)})"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "三思",
            color = palette.muted,
            fontSize = 12.sp,
            letterSpacing = 2.4.sp,
            fontFamily = FontFamily.SansSerif,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = titleText,
            color = palette.fg,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        ZenMutedDesc(
            text = "${state.appName} · 已用 ${formatDuration(state.usedTodaySec)} / ${formatDuration(state.dailyLimitSec)}",
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(30.dp))

        if (exhausted || state.challengeType == ChallengeType.CONFIRM_ONLY) {
            ZenBox(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text("今日已拦截", color = palette.muted, fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${state.interceptCountToday} 次", color = palette.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(palette.border),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text("本次可放行", color = palette.muted, fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            if (exhausted) "0 秒" else formatDuration(state.nextSessionSec),
                            color = palette.fg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else if (state.challengeType == ChallengeType.BREATH_10S) {
            val infiniteTransition = rememberInfiniteTransition(label = "zen_breath_cycle")
            val cycleTime by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 10f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 10_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "breath_t",
            )

            val finished = breathLeft <= 0
            val breathRatio = if (finished) {
                0.5f
            } else {
                when {
                    cycleTime < 4f -> 0.5f * (1f - cos((cycleTime / 4f) * PI.toFloat()))
                    cycleTime < 6f -> 1f
                    else -> {
                        val u = (cycleTime - 6f) / 4f
                        0.5f * (1f + cos(u * PI.toFloat()))
                    }
                }
            }
            val phase = when {
                finished -> "呼吸完成"
                cycleTime < 4f -> "吸气"
                cycleTime < 6f -> "屏息"
                else -> "呼气"
            }

            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerOffset = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = (size.minDimension / 2f) * 0.92f
                    val minRadius = maxRadius * 0.68f
                    val radius = minRadius + (maxRadius - minRadius) * breathRatio
                    drawCircle(
                        color = palette.primaryBg,
                        radius = radius,
                        center = centerOffset,
                    )
                }
                Text(
                    text = "$breathLeft",
                    color = palette.primaryFg,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.SansSerif,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = phase,
                color = palette.muted,
                fontSize = 14.sp,
                letterSpacing = 2.2.sp,
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                ZenBox(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) {
                        Text("输入以下文字", color = palette.muted, fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.challengePrompt,
                            color = palette.fg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .background(palette.bg, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    if (typedInput.isEmpty()) {
                        Text("手动输入...", color = palette.muted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = typedInput,
                        onValueChange = { next ->
                            if (next.length - typedInput.length > 5) {
                                pasteBlocked = true
                            } else {
                                pasteBlocked = false
                                typedInput = next
                            }
                        },
                        textStyle = TextStyle(
                            color = palette.fg,
                            fontSize = 14.sp,
                            letterSpacing = 0.8.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                        cursorBrush = SolidColor(palette.fg),
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (pasteBlocked) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ZenMutedDesc(text = "已禁用粘贴，请逐字输入")
                }
            }
        }

        Spacer(modifier = Modifier.height(34.dp))

        // 视觉刹车原则：实心主按钮返回桌面 + 极小低对比度纯文字继续链接
        ZenPrimaryButton(
            text = "放下手机 · 返回桌面",
            onClick = onGiveUp,
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = continueLabel,
            color = palette.muted,
            fontSize = 12.sp,
            letterSpacing = 0.8.sp,
            modifier = Modifier
                .alpha(if (canContinue) 1f else 0.45f)
                .then(if (canContinue) Modifier.clickable(onClick = onContinueOpen) else Modifier)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

internal fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return when {
        mins > 0 && secs > 0 -> "${mins} 分 ${secs} 秒"
        mins > 0 -> "${mins} 分钟"
        else -> "${secs} 秒"
    }
}
