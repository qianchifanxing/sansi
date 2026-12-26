package com.sansi.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sansi.app.ui.components.ZenBox
import com.sansi.app.ui.components.ZenDivider
import com.sansi.app.ui.components.ZenMutedDesc
import com.sansi.app.ui.components.ZenPermCheck
import com.sansi.app.ui.components.ZenPrimaryButton
import com.sansi.app.ui.components.ZenRow
import com.sansi.app.ui.components.ZenSerifTitle
import com.sansi.app.ui.theme.LocalZenPalette

@Composable
fun OnboardingScreen(
    accessibilityGranted: Boolean,
    overlayGranted: Boolean,
    batteryGranted: Boolean,
    notificationGranted: Boolean,
    onGrantAccessibility: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantBattery: () -> Unit,
    onGrantNotification: () -> Unit,
    onEnterMain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalZenPalette.current
    val allGranted = accessibilityGranted && overlayGranted && batteryGranted && notificationGranted

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(20.dp))
            ZenSerifTitle(text = "三思", large = true)
            Spacer(modifier = Modifier.height(10.dp))
            ZenMutedDesc(
                text = "在冲动打开之前，留出三次呼吸的空隙。请逐项点选完成以下基础授权，完成后点击底部按钮进入。",
            )

            Spacer(modifier = Modifier.height(26.dp))

            ZenBox(modifier = Modifier.fillMaxWidth()) {
                OnboardingPermItem(
                    title = "无障碍服务",
                    desc = "识别受控应用打开瞬间，并在限时到期后自动返回桌面",
                    granted = accessibilityGranted,
                    onClick = onGrantAccessibility,
                )
                ZenDivider()
                OnboardingPermItem(
                    title = "悬浮窗权限",
                    desc = "在进入受控应用前展示全屏停顿浮层",
                    granted = overlayGranted,
                    onClick = onGrantOverlay,
                )
                ZenDivider()
                OnboardingPermItem(
                    title = "忽略电池优化",
                    desc = "防止系统在锁屏或后台切换时回收守护服务",
                    granted = batteryGranted,
                    onClick = onGrantBattery,
                )
                ZenDivider()
                OnboardingPermItem(
                    title = "常驻通知权限",
                    desc = "在通知栏显示守护运行状态与放行剩余倒计时",
                    granted = notificationGranted,
                    onClick = onGrantNotification,
                )
            }
        }

        ZenDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bg)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ZenPrimaryButton(
                text = if (allGranted) "进入三思" else "全部授权后点击进入",
                enabled = allGranted,
                onClick = onEnterMain,
            )
            if (!allGranted) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "稍后在设置中开启，先进入主页",
                    color = palette.muted,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier
                        .clickable(onClick = onEnterMain)
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermItem(
    title: String,
    desc: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalZenPalette.current
    ZenRow(onClick = onClick) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = palette.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            ZenMutedDesc(text = desc)
        }
        ZenPermCheck(granted = granted)
    }
}
