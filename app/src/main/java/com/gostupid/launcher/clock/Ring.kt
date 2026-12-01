package com.gostupid.launcher.clock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gostupid.launcher.R
import com.gostupid.launcher.rememberStatus
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.GoThemeLockScreen
import com.gostupid.launcher.ui.PillButton

enum class RingKind { Alarm, Timer }

data class RingInfo(val id: Int, val kind: RingKind, val label: String)

/** What is ringing right now, if anything. */
object Ringing {
    var current by mutableStateOf<RingInfo?>(null)
}

/** Plays the alarm sound and vibration in the foreground until dismissed, snoozed or 10 minutes pass. */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val info = Ringing.current
        when (intent?.action) {
            ACTION_RING -> {
                val ring = RingInfo(
                    intent.getIntExtra(EXTRA_ALARM_ID, 0),
                    runCatching { RingKind.valueOf(intent.getStringExtra(EXTRA_KIND).orEmpty()) }.getOrDefault(RingKind.Alarm),
                    intent.getStringExtra(EXTRA_LABEL) ?: "Alarm",
                )
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(ring),
                    if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0)
                Ringing.current = ring
                play()
                handler.removeCallbacks(timeout)
                handler.postDelayed(timeout, 10 * 60_000L)
                // Device owners may open activities from the background; the full-screen notification is the backup.
                runCatching { startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            ACTION_SNOOZE -> { info?.let { if (it.kind == RingKind.Alarm) snooze(this, it.id) }; stopRinging() }
            ACTION_ADD_MINUTE -> { TimerState.addMinute(this); stopRinging() }
            else -> stopRinging()
        }
        return START_NOT_STICKY
    }

    private fun play() {
        player?.release()
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@RingService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
        val pattern = VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(pattern, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") vibrator.vibrate(pattern, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun stopRinging() {
        handler.removeCallbacks(timeout)
        player?.run { runCatching { stop() }; release() }
        player = null
        runCatching { getSystemService(VibratorManager::class.java).defaultVibrator.cancel() }
        Ringing.current = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        player?.release()
        super.onDestroy()
    }

    private fun notification(ring: RingInfo): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Alarms and timers", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val open = PendingIntent.getActivity(this, 1, Intent(this, RingActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun action(label: String, action: String) = NotificationCompat.Action(0, label,
            PendingIntent.getService(this, action.hashCode(), Intent(this, RingService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_gostupid)
            .setContentTitle(ring.label)
            .setContentText(if (ring.kind == RingKind.Timer) "Time's up" else "Alarm")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .addAction(if (ring.kind == RingKind.Alarm) action("Snooze", ACTION_SNOOZE) else action("+1 min", ACTION_ADD_MINUTE))
            .addAction(action(if (ring.kind == RingKind.Alarm) "Dismiss" else "Stop", ACTION_DISMISS))
            .build()
    }

    companion object {
        private const val CHANNEL = "alarms"
        private const val NOTIFICATION_ID = 51
        private const val ACTION_RING = "ring"
        const val ACTION_DISMISS = "dismiss"
        const val ACTION_SNOOZE = "snooze"
        const val ACTION_ADD_MINUTE = "add_minute"
        private const val EXTRA_LABEL = "label"

        fun start(context: Context, id: Int, kind: RingKind, label: String) = Intent(context, RingService::class.java)
            .setAction(ACTION_RING).putExtra(EXTRA_ALARM_ID, id).putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_LABEL, label)

        fun send(context: Context, action: String) {
            context.startService(Intent(context, RingService::class.java).setAction(action))
        }
    }
}

/** Full-screen ringing view, shown over the lock screen. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            GoThemeLockScreen {
                val ring = Ringing.current
                LaunchedEffect(ring) { if (ring == null) finish() }
                val status = rememberStatus()
                ring?.let {
                    RingScreen(it, status.time, status.date,
                        onPrimary = { RingService.send(this, RingService.ACTION_DISMISS) },
                        onSecondary = { RingService.send(this, if (it.kind == RingKind.Alarm) RingService.ACTION_SNOOZE else RingService.ACTION_ADD_MINUTE) })
                }
            }
        }
    }
}

@Composable
fun RingScreen(ring: RingInfo, time: String, date: String, onPrimary: () -> Unit, onSecondary: () -> Unit) {
    GoThemeLockScreen {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Icon(
                if (ring.kind == RingKind.Alarm) Icons.Filled.Alarm else Icons.Filled.Timer,
                null,
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(16.dp))
            Text(
                if (ring.kind == RingKind.Timer) "TIME'S UP" else ring.label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(time, style = MaterialTheme.typography.displayLarge.copy(fontSize = 88.sp, lineHeight = 88.sp))
            Text(date, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1.3f))
            Row(Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (ring.kind == RingKind.Alarm) PillButton("Snooze 10", Icons.Filled.Snooze, onSecondary, filled = false)
                else PillButton("+1 min", null, onSecondary, filled = false)
                PillButton(if (ring.kind == RingKind.Alarm) "Dismiss" else "Stop", null, onPrimary, filled = true)
            }
        }
    }
}
