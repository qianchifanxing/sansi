package com.sansi.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.sansi.app.keepalive.AccessibilityRestorer
import com.sansi.app.keepalive.RecentsHider
import com.sansi.app.service.GuardForegroundService
import com.sansi.app.ui.main.SansiMainScreen
import com.sansi.app.ui.theme.LocalZenPalette
import com.sansi.app.ui.theme.Theme
import com.sansi.app.ui.theme.resolveIsDarkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyRuntimeGuards()
        val app = application as SansiApplication

        setContent {
            val settings by app.guardStore.settings.collectAsState()
            val isDark = resolveIsDarkTheme(settings.themeMode)

            LaunchedEffect(isDark) {
                if (isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                        navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK),
                        navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK),
                    )
                }
            }

            Theme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = LocalZenPalette.current.bg,
                ) {
                    SansiMainScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyRuntimeGuards()
    }

    private fun applyRuntimeGuards() {
        val app = application as SansiApplication
        app.privilegeBridge.refreshState()
        val settings = app.guardStore.settings.value
        RecentsHider.applyExcludeFromRecents(this, settings.hideFromRecents)
        if (settings.autoRestoreAccessibility && !AccessibilityRestorer.isAccessibilityEnabled(this)) {
            AccessibilityRestorer.tryRestoreAccessibilityService(this)
        }
        if (settings.keepAliveNotification) {
            GuardForegroundService.start(this)
        }
    }
}
