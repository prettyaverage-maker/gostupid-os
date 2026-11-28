package com.gostupid.launcher

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore

enum class Screen(val title: String, val isTab: Boolean) {
    Home("Home", true),
    Tools("Tools", true),
    Notes("Notes", true),
    Settings("Settings", true),
    Calculator("Calculator", false),
    Display("Display", false),
    Maps("Maps", false),
    Wifi("Wi-Fi", false),
    Bluetooth("Bluetooth", false),
    Mobile("Mobile network", false),
    Markets("Markets", false),
}

sealed interface Tool {
    val label: String

    data class Internal(override val label: String, val screen: Screen) : Tool

    // Still opens the LineageOS app until our own version is built.
    data class External(override val label: String, val intent: () -> Intent) : Tool
}

private fun category(category: String) =
    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)

object AllTools {
    val phone = Tool.External("Phone") { Intent(Intent.ACTION_DIAL) }
    val messages = Tool.External("Messages") { category(Intent.CATEGORY_APP_MESSAGING) }
    val alarm = Tool.External("Alarm") { Intent(AlarmClock.ACTION_SHOW_ALARMS) }
    val timer = Tool.External("Timer") { Intent(AlarmClock.ACTION_SHOW_TIMERS) }
    val music = Tool.External("Music") { category(Intent.CATEGORY_APP_MUSIC) }
    val camera = Tool.External("Camera") { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
    val calculator = Tool.Internal("Calculator", Screen.Calculator)
    val maps = Tool.Internal("Maps", Screen.Maps)
    val notes = Tool.Internal("Notes", Screen.Notes)
    val settings = Tool.Internal("Settings", Screen.Settings)

    val home = listOf(phone, messages, music, notes, settings)
    val all = listOf(phone, messages, maps, alarm, timer, calculator, music, camera, notes, settings)
}

fun Context.launch(tool: Tool.External): Boolean = try {
    startActivity(tool.intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: Exception) {
    false
}
