package com.gostupid.launcher

import android.app.KeyguardManager
import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gostupid.launcher.camera.CameraScreen
import com.gostupid.launcher.clock.ClockScreen
import com.gostupid.launcher.contacts.ContactsBrowser
import com.gostupid.launcher.finance.MarketsScreen
import com.gostupid.launcher.lock.LockScreen
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.maps.MapsScreen
import com.gostupid.launcher.messages.EXTRA_ADDRESS
import com.gostupid.launcher.messages.MessagesScreen
import com.gostupid.launcher.music.MusicScreen
import com.gostupid.launcher.phone.PhoneScreen
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.settings.BluetoothScreen
import com.gostupid.launcher.settings.MobileScreen
import com.gostupid.launcher.settings.WifiScreen
import com.gostupid.launcher.system.SystemTheme
import com.gostupid.launcher.ui.GoTheme
import com.gostupid.launcher.ui.LocalChrome
import com.gostupid.launcher.ui.NoticeHost
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.ScreenChrome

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
        handle(intent)
        setContent { GoTheme { App(onUnlock = ::unlock) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        Lockdown.enforce(this)
        SystemTheme.apply(this)
    }

    /** Dial and message requests from Android or notifications. */
    private fun handle(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_ADDRESS)?.let { Router.go(Route.Conversation(it)); return }
        val data = intent.data
        val target = data?.schemeSpecificPart?.substringBefore('?')?.trim().orEmpty()
        when (intent.action) {
            Intent.ACTION_DIAL -> Router.go(Route.Dial(target))
            Intent.ACTION_VIEW -> if (data?.scheme == "tel") Router.go(Route.Dial(target))
            Intent.ACTION_CALL -> if (target.isNotEmpty()) placeCall(this, target)
            Intent.ACTION_SENDTO, Intent.ACTION_SEND -> if (target.isNotEmpty()) Router.go(Route.Conversation(target))
        }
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
}

@Composable
private fun App(onUnlock: () -> Unit) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var tab by rememberSaveable { mutableStateOf(Screen.Home) }
    val open: (Screen) -> Unit = {
        if (it.isTab) tab = it
        screen = it
    }
    val status = rememberStatus()
    var immersive by remember { mutableStateOf(false) }
    val chrome = remember { ScreenChrome() }

    LaunchedEffect(Router.pending) {
        when (Router.pending) {
            is Route.Dial -> open(Screen.Phone)
            is Route.Conversation -> open(Screen.Messages)
            Route.Camera -> { Router.pending = null; open(Screen.Camera) }
            null -> Unit
        }
    }

    BackHandler {
        when {
            LockState.locked -> Unit
            !screen.isTab -> screen = tab
            screen != Screen.Home -> open(Screen.Home)
        }
    }

    CompositionLocalProvider(LocalImmersive provides { immersive = it }, LocalChrome provides chrome) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Colors.background)
                    .then(if (immersive) Modifier else Modifier.safeDrawingPadding())
            ) {
                when {
                    immersive || screen == Screen.Home -> Unit
                    screen.isTab -> StatusBar(status)
                    else -> SubScreenBar(chrome.title ?: screen.title, status.battery, onBack = { chrome.back?.invoke() ?: run { screen = tab } })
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
                        Screen.Phone -> PhoneScreen()
                        Screen.Contacts -> ContactsBrowser(
                            onCall = { placeCall(context, it) },
                            onMessage = { Router.go(Route.Conversation(it)) },
                        )
                        Screen.Messages -> MessagesScreen()
                        Screen.Camera -> CameraScreen(secure = false, onExit = { screen = tab })
                        Screen.Clock -> ClockScreen()
                        Screen.Music -> MusicScreen()
                    }
                }
                if (screen.isTab && !immersive) BottomNav(current = screen, onSelect = open)
            }
            QuickPanelHost(
                stripHeight = if (screen == Screen.Home) 200.dp else 56.dp,
                stripEnabled = !immersive && screen.isTab && !LockState.locked,
                status = status,
                open = open,
            )
            if (LockState.locked) {
                if (LockState.camera) CameraScreen(secure = true, onExit = { LockState.camera = false })
                else LockScreen(status, onUnlock)
            }
            NoticeHost()
        }
    }
}

/** Lets a screen (e.g. live navigation) take over the whole display. */
val LocalImmersive = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
private fun StatusBar(status: Status) {
    Row(
        Modifier
            .fillMaxWidth()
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
        Text(title.uppercase(), style = Type.label, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
