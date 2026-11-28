package com.gostupid.launcher

import android.app.KeyguardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gostupid.launcher.finance.MarketsScreen
import com.gostupid.launcher.lock.LockScreen
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.maps.MapsScreen
import com.gostupid.launcher.settings.BluetoothScreen
import com.gostupid.launcher.settings.MobileScreen
import com.gostupid.launcher.settings.WifiScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // GoStupid draws its own lock screen on top of Android's; unlocking still goes through your PIN.
        setShowWhenLocked(true)
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) LockState.locked = true
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { App(onUnlock = ::unlock) }
    }

    private fun unlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) {
            LockState.locked = false
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { LockState.locked = false }
        })
    }

    override fun onResume() {
        super.onResume()
        Lockdown.enforce(this)
    }
}

@Composable
private fun App(onUnlock: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var tab by rememberSaveable { mutableStateOf(Screen.Home) }
    val open: (Screen) -> Unit = {
        if (it.isTab) tab = it
        screen = it
    }
    val status = rememberStatus()
    var immersive by remember { mutableStateOf(false) }
    var quickPanel by remember { mutableStateOf(false) }

    BackHandler {
        when {
            LockState.locked -> Unit
            quickPanel -> quickPanel = false
            !screen.isTab -> screen = tab
            screen != Screen.Home -> open(Screen.Home)
        }
    }

    CompositionLocalProvider(LocalImmersive provides { immersive = it }) {
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Colors.background)
            .then(if (immersive) Modifier else Modifier.safeDrawingPadding())
    ) {
        when {
            immersive || screen == Screen.Home -> Unit
            screen.isTab -> StatusBar(status, onTap = { quickPanel = true })
            else -> SubScreenBar(screen.title, status.battery, onBack = { screen = tab })
        }
        if (screen == Screen.Notes || screen == Screen.Settings) {
            Text(screen.title, style = Type.title, modifier = Modifier.padding(horizontal = Space.screen, vertical = 8.dp))
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = if (immersive) 0.dp else Space.screen)
        ) {
            when (screen) {
                Screen.Home -> HomeScreen(status, open)
                Screen.Tools -> ToolsScreen(open)
                Screen.Notes -> NotesScreen()
                Screen.Settings -> SettingsScreen(open)
                Screen.Calculator -> CalculatorScreen()
                Screen.Display -> DisplayScreen()
                Screen.Maps -> MapsScreen(onExit = { screen = tab })
                Screen.Wifi -> WifiScreen()
                Screen.Bluetooth -> BluetoothScreen()
                Screen.Mobile -> MobileScreen()
                Screen.Markets -> MarketsScreen()
            }
        }
        if (screen.isTab && !immersive) BottomNav(current = screen, onSelect = open)
    }
    if (!immersive && screen.isTab) {
        PullDownArea(Modifier.fillMaxWidth().height(if (screen == Screen.Home) 200.dp else 56.dp)) { quickPanel = true }
    }
    if (quickPanel) QuickPanel(status, onClose = { quickPanel = false }, open = open)
    if (LockState.locked) LockScreen(status, onUnlock)
    }
    }
}

/** Lets a screen (e.g. live navigation) take over the whole display. */
val LocalImmersive = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
private fun StatusBar(status: Status, onTap: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(horizontal = Space.screen, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(status.network.uppercase(), style = Type.label, modifier = Modifier.weight(1f))
        Text(status.time, style = Type.value.copy(color = Colors.text, letterSpacing = Type.label.letterSpacing))
        Text(status.battery, style = Type.label, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SubScreenBar(title: String, battery: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "←",
            style = Type.tool.copy(fontSize = Type.row.fontSize, color = Colors.secondary),
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(12.dp)
                .width(24.dp)
        )
        Text(title.uppercase(), style = Type.label, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Text(
            battery,
            style = Type.label,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(60.dp).padding(end = 12.dp),
        )
    }
}

@Composable
private fun BottomNav(current: Screen, onSelect: (Screen) -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(Screen.Home, Screen.Tools, Screen.Notes, Screen.Settings).forEach { tab ->
            Text(
                tab.title.uppercase(),
                style = Type.label.copy(color = if (tab == current) Colors.text else Colors.faint),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(tab) }
                    .padding(vertical = 16.dp)
            )
        }
    }
}
