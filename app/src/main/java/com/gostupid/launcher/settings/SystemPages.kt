package com.gostupid.launcher.settings

import android.app.Activity
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.gostupid.launcher.ui.Notice

/**
 * The rest of a standard phone's settings. GoStupid draws the common ones itself (Wi-Fi, Bluetooth,
 * display…); these open Android's own pages, which GoStupidOS already shows in black and white.
 */
data class SystemPage(val label: String, val detail: String, val action: String? = null, val component: ComponentName? = null)

private val settingsApp = "com.android.settings"

object SystemPages {
    val network = listOf(
        SystemPage("Hotspot & tethering", "Share your connection", component = ComponentName(settingsApp, "com.android.settings.TetherSettings")),
        SystemPage("VPN", "Private connections", "android.settings.VPN_SETTINGS"),
        SystemPage("Data usage", "Mobile and Wi-Fi data", "android.settings.DATA_USAGE_SETTINGS"),
    )
    val sound = listOf(
        SystemPage("Sound & volume", "Ringtone, alarms, media", "android.settings.SOUND_SETTINGS"),
        SystemPage("Notifications", "Which apps can notify you", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"),
    )
    val device = listOf(
        SystemPage("Battery", "Usage and battery saver", "android.intent.action.POWER_USAGE_SUMMARY"),
        SystemPage("Storage", "Space and files", "android.settings.INTERNAL_STORAGE_SETTINGS"),
        SystemPage("Apps", "Installed apps and permissions", "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS"),
        SystemPage("Location", "Which apps can see where you are", "android.settings.LOCATION_SOURCE_SETTINGS"),
    )
    val security = listOf(
        SystemPage("Screen lock & PIN", "How the phone unlocks", "android.settings.SECURITY_SETTINGS"),
        SystemPage("Fingerprint", "Add or remove fingerprints", "android.settings.FINGERPRINT_SETTINGS"),
        SystemPage("Privacy", "Permissions and what's shared", "android.settings.PRIVACY_SETTINGS"),
    )
    val system = listOf(
        SystemPage("Date & time", "Time zone and format", "android.settings.DATE_SETTINGS"),
        SystemPage("Language", "Language and region", "android.settings.LOCALE_SETTINGS"),
        SystemPage("Keyboard", "Typing and languages", "android.settings.INPUT_METHOD_SETTINGS"),
        SystemPage("Accessibility", "Text size, screen reader", "android.settings.ACCESSIBILITY_SETTINGS"),
        SystemPage("About phone", "Model, versions, legal", "android.settings.DEVICE_INFO_SETTINGS"),
        SystemPage("Developer options", "USB debugging", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),
    )

    fun open(context: Context, page: SystemPage) {
        val intent = if (page.component != null) Intent().setComponent(page.component) else Intent(page.action)
        // Android's own flows (screen lock, fingerprint setup) hop between several system screens that the
        // kiosk pin blocks, so lift the pin while they're open. GoStupid pins again as soon as you're back.
        context.findActivity()?.let { activity ->
            val am = activity.getSystemService(ActivityManager::class.java)
            if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) runCatching { activity.stopLockTask() }
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Notice.show("${page.label} isn't available on this phone")
        } catch (e: SecurityException) {
            Notice.show("${page.label} is blocked by the lockdown")
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
