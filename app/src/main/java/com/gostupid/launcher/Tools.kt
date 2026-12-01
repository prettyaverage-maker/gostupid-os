package com.gostupid.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.MusicNote

enum class Screen(val title: String, val isTab: Boolean, val tabIndex: Int = -1) {
    Home("Home", true, 0),
    Tools("Tools", true, 1),
    Notes("Notes", true, 2),
    Settings("Settings", true, 3),
    Calculator("Calculator", false),
    Display("Display", false),
    Maps("Maps", false),
    Wifi("Wi-Fi", false),
    Bluetooth("Bluetooth", false),
    Mobile("Mobile network", false),
    Markets("Markets", false),
    Phone("Phone", false),
    Contacts("Contacts", false),
    Messages("Messages", false),
    Camera("Camera", false),
    Clock("Clock", false),
    Music("Music", false),
    LockWidgets("Lock screen", false),
}

sealed interface Tool {
    val label: String
    val icon: ImageVector?

    data class Internal(override val label: String, val screen: Screen, override val icon: ImageVector?) : Tool

    // Opens another installed app. Every tool is built in now; kept for future add-ons.
    data class External(override val label: String, val intent: () -> Intent, override val icon: ImageVector?) : Tool
}

private fun category(category: String) =
    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)

object AllTools {
    val phone = Tool.Internal("Phone", Screen.Phone, Icons.Filled.Phone)
    val contacts = Tool.Internal("Contacts", Screen.Contacts, Icons.Filled.Contacts)
    val messages = Tool.Internal("Messages", Screen.Messages, Icons.Filled.Message)
    val clock = Tool.Internal("Clock", Screen.Clock, Icons.Filled.AccessTime)
    val music = Tool.Internal("Music", Screen.Music, Icons.Filled.MusicNote)
    val camera = Tool.Internal("Camera", Screen.Camera, Icons.Filled.CameraAlt)
    val calculator = Tool.Internal("Calculator", Screen.Calculator, Icons.Filled.Calculate)
    val maps = Tool.Internal("Maps", Screen.Maps, Icons.Filled.Map)
    val notes = Tool.Internal("Notes", Screen.Notes, Icons.Filled.Note)
    val settings = Tool.Internal("Settings", Screen.Settings, Icons.Filled.Settings)

    val home = listOf(phone, messages, music, notes, settings)
    val all = listOf(phone, messages, contacts, camera, maps, clock, calculator, music, notes, settings)
}

fun Context.launch(tool: Tool.External): Boolean = try {
    startActivity(tool.intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: Exception) {
    false
}