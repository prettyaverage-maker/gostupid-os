// WifiConfiguration is deprecated, but it is the one API that still lets a device owner add networks.
@file:Suppress("DEPRECATION")

package com.gostupid.launcher.system

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.provider.Settings
import android.telephony.TelephonyManager

enum class Security { Open, Wpa, Wpa3, Enterprise }

data class WifiNetwork(
    val ssid: String,
    val level: Int,
    val security: Security,
    val saved: Boolean,
    val connected: Boolean,
)

/** Wi-Fi control. Joining and forgetting networks only works while GoStupid is device owner. */
@Suppress("DEPRECATION")
@SuppressLint("MissingPermission")
class Wifi(context: Context) {
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)

    val enabled: Boolean get() = wifi.isWifiEnabled

    val connectedSsid: String?
        get() = wifi.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != WifiManager.UNKNOWN_SSID.trim('<', '>') && it != "<unknown ssid>" }

    fun setEnabled(on: Boolean): Boolean = wifi.setWifiEnabled(on)

    fun scan() = runCatching { wifi.startScan() }

    fun networks(): List<WifiNetwork> {
        val saved = savedIds().keys
        val current = connectedSsid
        return (runCatching { wifi.scanResults }.getOrNull() ?: emptyList())
            .filter { it.SSID.isNotBlank() }
            .groupBy { it.SSID }
            .map { (ssid, results) ->
                val best = results.maxBy { it.level }
                WifiNetwork(ssid, wifi.calculateSignalLevel(best.level).coerceIn(0, 4), securityOf(best.capabilities), ssid in saved, ssid == current)
            }
            .sortedWith(compareByDescending<WifiNetwork> { it.connected }.thenByDescending { it.saved }.thenByDescending { it.level })
    }

    /** Joins a network; [password] is ignored for open networks and for ones already saved. */
    fun connect(network: WifiNetwork, password: String?): Boolean {
        val existing = savedIds()[network.ssid]
        val id = existing ?: wifi.addNetwork(WifiConfiguration().apply {
            SSID = "\"${network.ssid}\""
            when (network.security) {
                Security.Open -> setSecurityParams(WifiConfiguration.SECURITY_TYPE_OPEN)
                Security.Wpa -> { setSecurityParams(WifiConfiguration.SECURITY_TYPE_PSK); preSharedKey = "\"$password\"" }
                Security.Wpa3 -> { setSecurityParams(WifiConfiguration.SECURITY_TYPE_SAE); preSharedKey = "\"$password\"" }
                Security.Enterprise -> return false
            }
        })
        if (id == -1) return false
        wifi.disconnect()
        return wifi.enableNetwork(id, true) && wifi.reconnect()
    }

    fun forget(ssid: String): Boolean = savedIds()[ssid]?.let { wifi.removeNetwork(it) } ?: false

    private fun savedIds(): Map<String, Int> =
        runCatching { wifi.configuredNetworks }.getOrNull().orEmpty().associate { it.SSID.trim('"') to it.networkId }

    companion object {
        fun securityOf(capabilities: String): Security = when {
            "EAP" in capabilities -> Security.Enterprise
            "SAE" in capabilities && "PSK" !in capabilities -> Security.Wpa3
            "PSK" in capabilities || "WEP" in capabilities -> Security.Wpa
            else -> Security.Open
        }
    }
}

data class BtDevice(val name: String, val address: String, val kind: String, val paired: Boolean, val connected: Boolean)

@SuppressLint("MissingPermission")
class Bluetooth(context: Context) {
    private val app = context.applicationContext
    private val adapter: BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java).adapter
    private val profiles = mutableMapOf<Int, BluetoothProfile>()

    init {
        listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).forEach { type ->
            runCatching {
                adapter?.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) { profiles[profile] = proxy }
                    override fun onServiceDisconnected(profile: Int) { profiles.remove(profile) }
                }, type)
            }
        }
    }

    val available get() = adapter != null
    val enabled: Boolean get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun setEnabled(on: Boolean): Boolean = runCatching { if (on) adapter?.enable() == true else adapter?.disable() == true }.getOrDefault(false)

    fun paired(): List<BtDevice> {
        val connected = connectedAddresses()
        return runCatching { adapter?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
            .map { it.toBt(paired = true, connected = it.address in connected) }
            .sortedByDescending { it.connected }
    }

    fun connectedCount() = connectedAddresses().size

    fun startDiscovery() = runCatching { adapter?.startDiscovery() }
    fun stopDiscovery() = runCatching { adapter?.cancelDiscovery() }

    fun pair(address: String): Boolean = runCatching { adapter?.getRemoteDevice(address)?.createBond() == true }.getOrDefault(false)

    private fun connectedAddresses(): Set<String> =
        profiles.values.flatMap { runCatching { it.connectedDevices }.getOrDefault(emptyList()) }.map { it.address }.toSet()

    fun close() = profiles.forEach { (type, proxy) -> runCatching { adapter?.closeProfileProxy(type, proxy) } }

    companion object {
        @SuppressLint("MissingPermission")
        fun BluetoothDevice.toBt(paired: Boolean, connected: Boolean = false) = BtDevice(
            name = runCatching { name }.getOrNull() ?: address,
            address = address,
            kind = when (runCatching { bluetoothClass?.majorDeviceClass }.getOrNull()) {
                BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio"
                BluetoothClass.Device.Major.PHONE -> "Phone"
                BluetoothClass.Device.Major.COMPUTER -> "Computer"
                BluetoothClass.Device.Major.WEARABLE -> "Wearable"
                BluetoothClass.Device.Major.PERIPHERAL -> "Accessory"
                else -> "Device"
            },
            paired = paired,
            connected = connected,
        )
    }
}

object Torch {
    private var on = false

    fun toggle(context: Context): Boolean {
        val cm = context.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return false
        on = !on
        runCatching { cm.setTorchMode(id, on) }.onFailure { on = false }
        return on
    }

    val isOn get() = on
}

enum class SoundMode(val label: String) { Ring("Ring"), Vibrate("Vibrate"), Silent("Silent") }

object Sound {
    fun mode(context: Context): SoundMode = when (context.getSystemService(AudioManager::class.java).ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> SoundMode.Silent
        AudioManager.RINGER_MODE_VIBRATE -> SoundMode.Vibrate
        else -> SoundMode.Ring
    }

    /** Ring → Vibrate → (Silent, if do-not-disturb access was granted) → Ring. */
    fun cycle(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val canSilence = context.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted
        runCatching {
            audio.ringerMode = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> if (canSilence) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
                else -> AudioManager.RINGER_MODE_NORMAL
            }
        }
    }

    /** Sets the ringer. Silent needs do-not-disturb access; without it the phone goes to vibrate instead. */
    fun set(context: Context, mode: SoundMode): SoundMode {
        val audio = context.getSystemService(AudioManager::class.java)
        val canSilence = context.getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted
        runCatching {
            audio.ringerMode = when (mode) {
                SoundMode.Ring -> AudioManager.RINGER_MODE_NORMAL
                SoundMode.Vibrate -> AudioManager.RINGER_MODE_VIBRATE
                SoundMode.Silent -> if (canSilence) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
            }
        }
        return mode(context)
    }

    /** True while a call or ringtone has the audio, so the lock screen shouldn't jump in. */
    fun inCall(context: Context): Boolean = context.getSystemService(AudioManager::class.java).mode in
        setOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)
}

/** Media volume: what the side keys change while something plays. It needs no permission. */
object Volume {
    private fun audio(context: Context) = context.getSystemService(AudioManager::class.java)

    /** How many steps the phone's media volume has. */
    fun steps(context: Context): Int = audio(context).getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    /** 0 to 1, or null on a phone whose volume is fixed. */
    fun level(context: Context): Float? = audio(context).run { if (isVolumeFixed) null else getStreamVolume(AudioManager.STREAM_MUSIC) / steps(context).toFloat() }

    fun set(context: Context, level: Float) {
        runCatching { audio(context).setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(level.coerceIn(0f, 1f) * steps(context)), 0) }
    }
}

object Brightness {
    fun canWrite(context: Context) = Settings.System.canWrite(context)

    fun auto(context: Context) = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

    // Percent and the phone's 0 to 255 are each rounded to the nearest, so what was set is what is read back.
    internal fun percentOf(raw: Int) = (raw * 100 + 127) / 255
    internal fun rawOf(percent: Int) = (percent.coerceIn(2, 100) * 255 + 50) / 100

    fun percent(context: Context): Int = percentOf(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128))

    fun setPercent(context: Context, value: Int) {
        if (!canWrite(context)) return
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, rawOf(value))
    }

    fun setAuto(context: Context, on: Boolean) {
        if (!canWrite(context)) return
        Settings.System.putInt(
            context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
    }
}

data class MobileInfo(val carrier: String, val network: String, val bars: Int, val dataOn: Boolean, val roaming: Boolean, val simReady: Boolean)

@SuppressLint("MissingPermission")
fun mobileInfo(context: Context): MobileInfo {
    val tm = context.getSystemService(TelephonyManager::class.java)
    val ready = tm.simState == TelephonyManager.SIM_STATE_READY
    return MobileInfo(
        carrier = tm.networkOperatorName.orEmpty().ifBlank { tm.simOperatorName.orEmpty() }.ifBlank { if (ready) "Unknown carrier" else "No SIM" },
        network = runCatching {
            when (tm.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_UNKNOWN -> "—"
                else -> "3G"
            }
        }.getOrDefault("—"),
        bars = runCatching { tm.signalStrength?.level ?: 0 }.getOrDefault(0),
        dataOn = runCatching { tm.isDataEnabled }.getOrDefault(false),
        roaming = runCatching { tm.isNetworkRoaming }.getOrDefault(false),
        simReady = ready,
    )
}

/**
 * Switches Android keeps for system apps. They work when GoStupid is built into GoStupidOS as a
 * privileged app; on a normal install [canSet] is false and the UI explains why.
 */
object Airplane {
    fun isOn(context: Context) =
        android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1

    fun canSet(context: Context) =
        context.checkSelfPermission("android.permission.NETWORK_AIRPLANE_MODE") == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun set(context: Context, on: Boolean): Boolean = canSet(context) && runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        android.net.ConnectivityManager::class.java.getMethod("setAirplaneMode", Boolean::class.javaPrimitiveType).invoke(cm, on)
    }.isSuccess
}

object MobileData {
    fun isOn(context: Context) = runCatching {
        context.getSystemService(android.telephony.TelephonyManager::class.java).isDataEnabled
    }.getOrDefault(false)

    fun canSet(context: Context) =
        context.checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun set(context: Context, on: Boolean): Boolean = canSet(context) && runCatching {
        context.getSystemService(android.telephony.TelephonyManager::class.java)
            .setDataEnabledForReason(android.telephony.TelephonyManager.DATA_ENABLED_REASON_USER, on)
    }.isSuccess
}
