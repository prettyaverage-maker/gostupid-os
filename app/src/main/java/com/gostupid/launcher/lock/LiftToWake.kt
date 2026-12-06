package com.gostupid.launcher.lock

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.PowerManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Wakes the screen when you pick the phone up, so the lock screen is there as you look at it.
 *
 * Uses the phone's low-power "wake-up" motion sensors, which run on their own chip while the phone
 * sleeps and cost almost nothing: the pick-up gesture if the phone has one, otherwise the wake
 * gesture or the tilt detector. Phones with none of those simply don't get lift to wake.
 */
object LiftToWake {
    private const val TAG = "LiftToWake"
    private const val PREFS = "layout"
    private const val TYPE_PICK_UP_GESTURE = 25    // Sensor.TYPE_PICK_UP_GESTURE (system API)
    private const val TYPE_WAKE_GESTURE = 23       // Sensor.TYPE_WAKE_GESTURE (system API)
    private const val TYPE_TILT_DETECTOR = 22      // Sensor.TYPE_TILT_DETECTOR (system API)

    var enabled by mutableStateOf(true)
        private set
    private var loaded = false
    private var armed: Sensor? = null
    private var trigger: TriggerEventListener? = null
    private var listener: SensorEventListener? = null

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        enabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("lift_to_wake", true)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("lift_to_wake", value).apply()
        if (!value) disarm(context)
    }

    /** The best sensor this phone has for the job, most specific first. Only wake-up sensors count. */
    internal fun pick(sensors: SensorManager): Sensor? =
        sensors.getDefaultSensor(TYPE_PICK_UP_GESTURE, true)
            ?: sensors.getDefaultSensor(TYPE_WAKE_GESTURE, true)
            ?: sensors.getSensorList(Sensor.TYPE_ALL).firstOrNull { it.isWakeUpSensor && it.stringType.orEmpty().contains("pick", ignoreCase = true) }
            ?: sensors.getDefaultSensor(TYPE_TILT_DETECTOR, true)

    fun describe(context: Context): String {
        val s = pick(context.getSystemService(SensorManager::class.java))
        return when {
            s == null -> "This phone has no low-power pick-up sensor"
            enabled -> "Picking the phone up wakes the lock screen (${s.name})"
            else -> "The screen stays off until you press the power button"
        }
    }

    /** Screen went off: start waiting for a lift. */
    fun arm(context: Context) {
        load(context)
        disarm(context)
        if (!enabled) return
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = pick(sensors) ?: return
        val app = context.applicationContext
        val ok = if (sensor.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT) {
            val t = object : TriggerEventListener() {
                override fun onTrigger(event: TriggerEvent?) { trigger = null; armed = null; wake(app) }
            }
            trigger = t
            sensors.requestTriggerSensor(t, sensor)
        } else {
            val l = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) { wake(app) }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            listener = l
            sensors.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        armed = if (ok) sensor else null
        Log.i(TAG, "Armed ${sensor.name}: $ok")
    }

    /** Screen is on (or the feature is off): stop listening. */
    fun disarm(context: Context) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = armed
        trigger?.let { t -> sensor?.let { runCatching { sensors.cancelTriggerSensor(t, it) } } }
        listener?.let { runCatching { sensors.unregisterListener(it) } }
        trigger = null; listener = null; armed = null
    }

    @Suppress("DEPRECATION")
    private fun wake(context: Context) {
        val power = context.getSystemService(PowerManager::class.java)
        if (power.isInteractive) return
        Log.i(TAG, "Lifted: waking the screen")
        // A brief wake lock that turns the screen on; Android's normal screen timeout takes over from there.
        runCatching {
            power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "gostupid:lift").acquire(3_000)
        }.onFailure { Log.w(TAG, "Couldn't wake the screen", it) }
    }
}
