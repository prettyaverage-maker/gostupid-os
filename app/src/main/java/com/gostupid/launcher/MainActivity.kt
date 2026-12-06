package com.gostupid.launcher

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import com.gostupid.launcher.settings.LockWidgetsScreen
import com.gostupid.launcher.phone.PhoneScreen
import com.gostupid.launcher.phone.placeCall
import com.gostupid.launcher.settings.BluetoothScreen
import com.gostupid.launcher.settings.MobileScreen
import com.gostupid.launcher.settings.WifiScreen
import com.gostupid.launcher.system.SystemTheme
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.ui.LocalChrome
import com.gostupid.launcher.ui.NoticeHost
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.ScreenChrome
import com.gostupid.launcher.ui.AppSwitcher
import com.gostupid.launcher.ui.edgeGestures

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // GoStupid draws its own lock screen on top of Android's; unlocking still goes through your PIN.
        setShowWhenLocked(true)
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) LockState.locked = true
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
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
        // Started while Android's lock was still up (e.g. right after the boot PIN)? Catch up once it's gone.
        if (LockState.locked && !getSystemService(KeyguardManager::class.java).isKeyguardLocked) LockState.release()
        LockState.wakes++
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
            LockState.release()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { LockState.release() }
        })
    }
}

@Composable
private fun App(onUnlock: () -> Unit) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var tab by rememberSaveable { mutableStateOf(Screen.Home) }
    // Open apps for the apps card, most recent first.
    val recents = remember { androidx.compose.runtime.mutableStateListOf<Screen>() }
    var showApps by remember { mutableStateOf(false) }
    val open: (Screen) -> Unit = {
        if (it.isTab) tab = it
        else { recents.remove(it); recents.add(0, it); while (recents.size > 6) recents.removeAt(recents.lastIndex) }
        screen = it
        showApps = false
    }
    val status = rememberStatus()
    LaunchedEffect(Unit) { com.gostupid.launcher.together.TogetherLayout.load(context) }
    val togetherHome = com.gostupid.launcher.together.TogetherLayout.on
    LockState.animateExit = togetherHome
    // The lock waits for you: Android is only asked for a fingerprint or PIN when you touch the ring.
    // Locking puts the keyboard away, whatever was being typed.
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(LockState.locked) {
        if (LockState.locked) { keyboardController?.hide(); focusManager.clearFocus(force = true) }
    }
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

    val goBack: () -> Unit = {
        when {
            LockState.locked -> Unit
            showApps -> showApps = false
            !screen.isTab -> chrome.back?.invoke() ?: run { screen = tab }
            screen == Screen.Home && com.gostupid.launcher.together.TogetherLayout.collapse?.invoke() == true -> Unit
            screen != Screen.Home -> open(Screen.Home)
        }
    }
    BackHandler { goBack() }

    val view = androidx.compose.ui.platform.LocalView.current
    // A soft tick when a gesture lands, a firmer one for the apps card.
    val gestureHaptic: (Boolean) -> Unit = { firm ->
        view.performHapticFeedback(
            if (firm) android.view.HapticFeedbackConstants.LONG_PRESS else android.view.HapticFeedbackConstants.CLOCK_TICK
        )
    }

    CompositionLocalProvider(LocalImmersive provides { immersive = it }, LocalChrome provides chrome) {
        Box(
            Modifier
                .fillMaxSize()
                .edgeGestures(
                    enabled = !LockState.locked,
                    onBack = goBack,
                    onHome = { showApps = false; com.gostupid.launcher.together.TogetherLayout.collapse?.invoke(); open(Screen.Home) },
                    onApps = { showApps = true },
                    haptic = gestureHaptic,
                )
        ) {
            QuickPanelHost(
                stripHeight = if (screen == Screen.Home && !togetherHome) 200.dp else if (togetherHome && screen == Screen.Home) 28.dp else 56.dp,
                stripEnabled = !immersive && screen.isTab && !LockState.locked,
                status = status,
                open = open,
                swipeAnywhere = screen == Screen.Home && !togetherHome,
                content = {
                when (screen) {
                    // Tab screens use MobileTabShell
                    Screen.Home -> if (togetherHome) com.gostupid.launcher.together.TogetherHome(status = status, open = open) else HomeScreen(
                        status = status,
                        currentTab = screen,
                        onTabSelect = open,
                        open = open,
                    )
                    Screen.Tools -> ToolsScreen(
                        currentTab = screen,
                        onTabSelect = open,
                        status = status,
                        open = open,
                    )
                    Screen.Notes -> NotesScreen(
                        currentTab = screen,
                        onTabSelect = open,
                        status = status,
                    )
                    Screen.Settings -> SettingsScreen(
                        currentTab = screen,
                        onTabSelect = open,
                        status = status,
                        open = open,
                    )

                    // Stack screens use MobileStackShell
                    Screen.Display -> DisplayScreen(
                        onBack = { screen = tab },
                        status = status,
                    )
                    Screen.Wifi -> WifiScreen(onBack = { screen = tab })
                    Screen.Bluetooth -> BluetoothScreen(onBack = { screen = tab })
                    Screen.Mobile -> MobileScreen(onBack = { screen = tab })

                    // Full-screen, with their own exits
                    Screen.Maps -> MapsScreen(
                        onExit = { screen = tab },
                    )
                    Screen.Camera -> CameraScreen(secure = false, onExit = { screen = tab })

                    // App screens share one back-and-title bar
                    else -> AppScreen(
                        title = chrome.title ?: screen.title,
                        battery = status.battery.filter { it.isDigit() }.toIntOrNull() ?: 0,
                        onBack = { chrome.back?.invoke() ?: run { screen = tab } },
                    ) {
                        when (screen) {
                            Screen.Calculator -> CalculatorScreen()
                            Screen.Markets -> MarketsScreen()
                            Screen.Phone -> PhoneScreen()
                            Screen.Contacts -> ContactsBrowser(
                                onCall = { placeCall(context, it) },
                                onMessage = { Router.go(Route.Conversation(it)) },
                            )
                            Screen.Messages -> MessagesScreen()
                            Screen.Clock -> ClockScreen()
                            Screen.Music -> MusicScreen()
                            Screen.LockWidgets -> LockWidgetsScreen()
                            else -> Unit
                        }
                    }
                }
                },
            )


            if (showApps && !LockState.locked) {
                AppSwitcher(
                    apps = recents.map { it.title },
                    onOpen = { open(recents[it]) },
                    onClose = { recents.removeAt(it) },
                    onDismiss = { showApps = false },
                )
            }

            if (LockState.locked || LockState.leaving) {
                when {
                    LockState.camera -> CameraScreen(secure = true, onExit = { LockState.camera = false })
                    togetherHome -> com.gostupid.launcher.lock.RingsLock(
                        status = status,
                        leaving = LockState.leaving,
                        onUnlock = onUnlock,
                        onHomeReady = { LockState.unlocked() },
                        onDone = { LockState.left() },
                    )
                    else -> LockScreen(status, onUnlock)
                }
            }

            if (togetherHome && !LockState.camera) {
                com.gostupid.launcher.together.HaloOverlay(
                    breathing = (LockState.locked && !LockState.leaving) ||
                        (!LockState.locked && screen == Screen.Home && com.gostupid.launcher.together.TogetherLayout.needsYou && !com.gostupid.launcher.together.TogetherLayout.focused && !showApps),
                )
            }
            NoticeHost()
        }
    }
}

/** An app (Phone, Messages, Music…): back arrow and title on top, the app below. */
@Composable
private fun AppScreen(title: String, battery: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        SubScreenBar(title = title, batteryLevel = battery, onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalAppBar provides true) { content() }
        }
    }
}

/** Lets a screen (e.g. live navigation) take over the whole display. */
val LocalImmersive = staticCompositionLocalOf<(Boolean) -> Unit> { {} }