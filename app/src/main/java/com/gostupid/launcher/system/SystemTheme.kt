package com.gostupid.launcher.system

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.Settings

/**
 * Takes the colour out of the parts of Android that GoStupid can't draw itself
 * (keyboard, PIN screen, dialogs, volume panel): a black wallpaper, plus Android's
 * monochrome system palette when WRITE_SECURE_SETTINGS has been granted over adb.
 */
object SystemTheme {
    private const val KEY = "theme_customization_overlay_packages"
    const val MONOCHROME = """{"android.theme.customization.theme_style":"MONOCHROMATIC","android.theme.customization.color_source":"preset"}"""

    fun apply(context: Context) {
        // Only where GoStupid is the phone. As a launcher on someone's other phone it leaves their wallpaper and theme alone.
        if (!Privilege.builtIn(context)) return
        blackWallpaper(context)
        monochromePalette(context)
        blackAndroid(context)
        debuggingOnFirstBoot(context)
    }

    /**
     * Android's own screens (Settings, dialogs, the PIN pad) in black and white: dark mode, with
     * LineageOS's pure-black backgrounds. With the monochrome palette above, the phone's full
     * settings then look like the rest of GoStupid. Dark mode set this way shows after a restart.
     */
    private fun blackAndroid(context: Context) {
        val prefs = context.getSharedPreferences("system_theme", Context.MODE_PRIVATE)
        if (prefs.getBoolean("black", false)) return
        var done = true
        if (canSetPalette(context)) done = runCatching { Settings.Secure.putInt(context.contentResolver, "ui_night_mode", 2) }.isSuccess && done
        // LineageOS keeps "use black for dark mode" in its own settings store.
        done = runCatching {
            context.contentResolver.call(
                android.net.Uri.parse("content://lineagesettings/system"), "PUT_system", "berry_black_theme",
                android.os.Bundle().apply { putString("value", "1"); putInt("_user", android.os.Process.myUserHandle().hashCode()) },
            )
        }.onFailure { android.util.Log.w("GoTheme", "Couldn't switch on the black theme", it) }.isSuccess && done
        if (done) prefs.edit().putBoolean("black", true).apply()
    }

    /**
     * On GoStupidOS (GoStupid built in as a system app), switch on USB debugging once after a fresh
     * install, so updates and the device-owner setup work over adb without Android's Settings app.
     * Your PC still has to be approved on the phone before it can connect.
     */
    private fun debuggingOnFirstBoot(context: Context) {
        val builtIn = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
        if (!builtIn || !canSetPalette(context)) return
        val prefs = context.getSharedPreferences("system_theme", Context.MODE_PRIVATE)
        if (prefs.getBoolean("adb", false)) return
        runCatching {
            Settings.Global.putInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
            Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
            prefs.edit().putBoolean("adb", true).apply()
        }
    }

    fun canSetPalette(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun monochromePalette(context: Context) {
        if (!canSetPalette(context)) return
        val resolver = context.contentResolver
        if (Settings.Secure.getString(resolver, KEY) == MONOCHROME) return
        runCatching { Settings.Secure.putString(resolver, KEY, MONOCHROME) }
    }

    private fun blackWallpaper(context: Context) {
        val prefs = context.getSharedPreferences("system_theme", Context.MODE_PRIVATE)
        if (prefs.getBoolean("wallpaper", false)) return
        runCatching {
            val black = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
            WallpaperManager.getInstance(context).setBitmap(black, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            prefs.edit().putBoolean("wallpaper", true).apply()
        }
    }
}
