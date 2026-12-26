package com.sansi.app.keepalive

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.sansi.app.service.GuardAccessibilityService

/**
 * WRITE_SECURE_SETTINGS accessibility self-healing & permission diagnostics.
 */
object AccessibilityRestorer {

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledList = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedClass = GuardAccessibilityService::class.java.name
        val activeInManager = enabledList.any { info ->
            val si = info.resolveInfo?.serviceInfo
            si?.packageName == context.packageName && si.name == expectedClass
        }
        if (activeInManager) return true

        val comp = ComponentName(context, GuardAccessibilityService::class.java)
        val shortFlat = comp.flattenToShortString()
        val fullFlat = comp.flattenToString()
        val raw = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
        }.getOrDefault("")
        val entries = raw.split(':').filter { it.isNotBlank() }
        return entries.contains(shortFlat) || entries.contains(fullFlat)
    }

    fun tryRestoreAccessibilityService(context: Context): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        return runCatching {
            val resolver = context.contentResolver
            val component = ComponentName(context, GuardAccessibilityService::class.java)
            val fullName = component.flattenToString()
            val shortName = component.flattenToShortString()

            val currentRaw = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()

            val existing = currentRaw.split(':').filter { it.isNotBlank() }
            val alreadyPresent = existing.contains(fullName) || existing.contains(shortName)
            val updatedValue = if (alreadyPresent) {
                existing.joinToString(":")
            } else {
                (existing + fullName).joinToString(":")
            }

            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                updatedValue,
            )
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        }.getOrDefault(false)
    }

    fun buildAdbGrantCommand(packageName: String): String {
        return "adb shell \"pm grant $packageName android.permission.WRITE_SECURE_SETTINGS; " +
            "appops set $packageName ACCESS_RESTRICTED_SETTINGS allow\""
    }
}
