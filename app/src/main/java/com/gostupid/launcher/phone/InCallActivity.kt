package com.gostupid.launcher.phone

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.rememberStatus
import com.gostupid.launcher.ui.PillButton
import com.gostupid.launcher.ui.RoundAction
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.Mono
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "gostupid:call")
        }
        setContent { GoTheme { InCall(onFinished = ::finish, onActive = ::nearEar) } }
    }

    /** Screen goes dark against your ear once the call is connected. */
    private fun nearEar(active: Boolean) {
        val lock = proximity ?: return
        if (active && !lock.isHeld) lock.acquire(60 * 60 * 1000L)
        if (!active && lock.isHeld) lock.release()
    }

    override fun onDestroy() {
        nearEar(false)
        super.onDestroy()
    }
}

@Composable
private fun InCall(onFinished: () -> Unit, onActive: (Boolean) -> Unit) {
    val context = LocalContext.current
    val version = CallManager.version
    val call = CallManager.current
    val status = rememberStatus()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }

    LaunchedEffect(call == null) {
        if (call == null) {
            delay(600)
            onFinished()
        }
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(500) }
    }
    if (call == null) {
        CallScreen("Call ended", "", "", incoming = false, ended = true, battery = status.battery)
        return
    }

    val state = remember(version) { call.details.state }
    LaunchedEffect(state) { onActive(state == Call.STATE_ACTIVE) }
    val number = call.number()
    val name = remember(number) { ContactsRepository(context).nameFor(number) } ?: number.ifBlank { "Unknown" }
    val label = when (state) {
        Call.STATE_RINGING -> "INCOMING CALL"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "CALLING…"
        Call.STATE_HOLDING -> "ON HOLD"
        Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "ENDING…"
        Call.STATE_ACTIVE -> formatCallTimer(((now - call.details.connectTimeMillis) / 1000).coerceAtLeast(0))
        else -> ""
    }

    CallScreen(
        name = name,
        number = if (name != number) number else "",
        timer = label,
        incoming = state == Call.STATE_RINGING,
        ended = false,
        battery = status.battery,
        muted = CallManager.muted,
        speaker = CallManager.speaker,
        keypad = keypad,
        digits = digits,
        held = state == Call.STATE_HOLDING,
        onHold = CallManager::toggleHold,
        onAddCall = {
            context.startActivity(Intent(Intent.ACTION_DIAL).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onAnswer = CallManager::answer,
        onDecline = CallManager::decline,
        onEnd = CallManager::hangUp,
        onMute = CallManager::toggleMute,
        onSpeaker = CallManager::toggleSpeaker,
        onKeypad = { keypad = !keypad },
        onDigit = { digits += it; CallManager.tone(it) },
    )
}

@Composable
fun CallScreen(
    name: String,
    number: String,
    timer: String,
    incoming: Boolean,
    ended: Boolean,
    battery: String,
    muted: Boolean = false,
    speaker: Boolean = false,
    keypad: Boolean = false,
    digits: String = "",
    held: Boolean = false,
    onHold: () -> Unit = {},
    onAddCall: () -> Unit = {},
    onAnswer: () -> Unit = {},
    onDecline: () -> Unit = {},
    onEnd: () -> Unit = {},
    onMute: () -> Unit = {},
    onSpeaker: () -> Unit = {},
    onKeypad: () -> Unit = {},
    onDigit: (Char) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Text("GOSTUPID", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = colors.onSurfaceVariant))
            Text(battery, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }

        Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (keypad && !incoming) {
                Text(digits.ifEmpty { name }, style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp), textAlign = TextAlign.Center, maxLines = 1)
                Spacer(Modifier.height(24.dp))
                DtmfPad(onDigit)
            } else {
                Text(name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 34.sp, lineHeight = 40.sp), textAlign = TextAlign.Center, maxLines = 2)
                if (number.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(number, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontFamily = Mono))
                }
                Spacer(Modifier.height(12.dp))
                Text(timer, style = MaterialTheme.typography.labelSmall.copy(fontSize = 14.sp, color = colors.onSurfaceVariant))
            }
        }

        if (incoming) {
            Row(Modifier.fillMaxWidth().padding(bottom = 48.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                PillButton("Decline", Icons.Filled.CallEnd, onDecline, filled = false)
                PillButton("Answer", Icons.Filled.Call, onAnswer, filled = true)
            }
        } else if (!ended) {
            // Round controls, as on a normal phone: mute, keypad, speaker, then add call and hold.
            Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundAction(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, if (muted) "Muted" else "Mute", onMute, active = muted)
                    RoundAction(Icons.Filled.Dialpad, "Keypad", onKeypad, active = keypad)
                    RoundAction(Icons.AutoMirrored.Filled.VolumeUp, "Speaker", onSpeaker, active = speaker)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundAction(Icons.Filled.PersonAdd, "Add call", onAddCall)
                    RoundAction(Icons.Filled.Pause, if (held) "Resume" else "Hold", onHold, active = held)
                    Spacer(Modifier.width(64.dp))
                }
            }
            Box(Modifier.fillMaxWidth().padding(bottom = 40.dp), contentAlignment = Alignment.Center) {
                PillButton("End call", Icons.Filled.CallEnd, onEnd, filled = true, modifier = Modifier.fillMaxWidth(0.6f))
            }
        }
    }
}

private val padKeys = listOf("123", "456", "789", "*0#")

@Composable
private fun DtmfPad(onDigit: (Char) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        padKeys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                row.forEach { key ->
                    Text(
                        key.toString(),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, fontFamily = Mono),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(56.dp).clickable { onDigit(key) }.padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}
