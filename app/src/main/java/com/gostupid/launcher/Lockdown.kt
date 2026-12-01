package com.gostupid.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telecom.TelecomManager

class AdminReceiver : DeviceAdminReceiver()

object Lockdown {
    private val autoGranted = listOf(
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.RECEIVE_MMS,
        Manifest.permission.RECEIVE_WAP_PUSH,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG,
        Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.READ_PHONE_NUMBERS,
        Manifest.permission.CAMERA,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    private val features = DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
        DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD or
        DevicePolicyManager.LOCK_TASK_FEATURE_HOME

    fun isActive(context: Context): Boolean =
        context.getSystemService(DevicePolicyManager::class.java).isDeviceOwnerApp(context.packageName)

    /** Pins the device to GoStupid. Does nothing until the app is device owner. */
    fun enforce(activity: Activity) {
        com.gostupid.launcher.system.Roles.claim(activity)
        if (!isActive(activity)) return
        val dpm = activity.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(activity, AdminReceiver::class.java)

        dpm.setLockTaskPackages(admin, allowedPackages(activity).toTypedArray())
        dpm.setLockTaskFeatures(admin, features)
        dpm.addPersistentPreferredActivity(
            admin,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            },
            ComponentName(activity, MainActivity::class.java),
        )
        dpm.setLocationEnabled(admin, true)
        autoGranted.forEach {
            dpm.setPermissionGrantState(admin, activity.packageName, it, DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED)
        }

        val am = activity.getSystemService(ActivityManager::class.java)
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) activity.startLockTask()
    }

    // Stock apps stay reachable only while one of our tools still hands off to them.
    private fun allowedPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val handlers = AllTools.all.filterIsInstance<Tool.External>().mapNotNull {
            pm.resolveActivity(it.intent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }
        val callAndSms = listOfNotNull(
            context.getSystemService(TelecomManager::class.java).defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(context),
        )
        // Android's Bluetooth pairing confirmation dialog lives in the Settings app; nothing in GoStupid opens Settings itself.
        // The role request box and Android's own settings pages live in these packages.
        val pairing = listOf("com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.systemui").filter { runCatching { pm.getPackageInfo(it, 0) }.isSuccess }
        // Music plays through the Spotify app; it opens briefly the first time to approve GoStupid.
        val spotify = listOf(com.gostupid.launcher.music.SpotifyConfig.SPOTIFY_PACKAGE)
            .filter { runCatching { pm.getPackageInfo(it, 0) }.isSuccess }
        return (listOf(context.packageName) + handlers + callAndSms + pairing + spotify).filter { it != "android" }.toSet()
    }
}
