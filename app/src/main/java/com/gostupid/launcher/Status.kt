package com.gostupid.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Status(val time: String, val date: String, val network: String, val battery: String)

@Composable
fun rememberStatus(): Status {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readStatus(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            status = readStatus(context)
            delay(2_000)
        }
    }
    return status
}

private fun readStatus(context: Context): Status {
    val now = Date()
    return Status(
        time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now),
        date = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now),
        network = networkLabel(context),
        battery = batteryPercent(context)?.let { "$it%" } ?: "—",
    )
}

private fun batteryPercent(context: Context): Int? {
    val capacity = context.getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    if (capacity in 0..100) return capacity
    val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else null
}

private fun networkLabel(context: Context): String {
    val parts = mutableListOf<String>()
    val telephony = context.getSystemService(TelephonyManager::class.java)
    if (telephony.simState == TelephonyManager.SIM_STATE_READY) {
        parts += cellGeneration(context, telephony)
    }
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
    if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) parts += "Wi-Fi"
    return parts.joinToString(" · ").ifEmpty { "No signal" }
}

private fun cellGeneration(context: Context, telephony: TelephonyManager): String {
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
        return "Cell"
    }
    return when (telephony.dataNetworkType) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
        TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Cell"
        else -> "2G"
    }
}
