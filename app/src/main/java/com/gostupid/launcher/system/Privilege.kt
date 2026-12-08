package com.gostupid.launcher.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Where GoStupid is running. On GoStupidOS it is part of the system and can switch radios, theme
 * Android and take roles itself. Installed as an ordinary launcher on another phone it can't, so it
 * asks for what it needs and hands the rest to Android's own screens.
 */
object Privilege {
    fun builtIn(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0

    /** Everything GoStupid's own tools use. What a build actually asks for is its Product's list. */
    val everything = listOf(
        Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS, Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS,
        Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.POST_NOTIFICATIONS,
    )

    fun missing(context: Context): List<String> = com.gostupid.launcher.Product.permissions.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    /** Opens one of Android's own screens or sheets. Returns false if this phone has nothing for it. */
    fun open(context: Context, action: String): Boolean = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)

    /** Android's own switch for something GoStupid couldn't switch itself. */
    fun switchFor(what: String): String = when (what) {
        "wifi" -> Settings.Panel.ACTION_WIFI
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        else -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
    }
}
