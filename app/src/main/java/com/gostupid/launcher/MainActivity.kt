package com.gostupid.launcher

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.areStatusBarsVisible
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
import com.gostupid.launcher.lock.RingsLock
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.maps.MapsScreen
import com.gostupid.launcher.messages.EXTRA_ADDRESS
import com.gostupid.launcher.messages.MessagesScreen
import com.gostupid.launcher.music.MusicScreen
import com.gostupid.launcher.together.Flow
import com.gostupid.launcher.together.HaloOverlay
import com.gostupid.launcher.together.TogetherHome
import com.gostupid.launcher.together.TogetherLayout
import com.gostupid.launcher.together.wordFor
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
        // On GoStupidOS, GoStupid draws its own lock screen on top of Android's; unlocking still goes through
        // your PIN. As a launcher it has no lock screen of its own, so it must NEVER be allowed to draw over
        // a locked phone: the home screen, notes and messages would be open to anyone holding it.
        setShowWhenLocked(Product.WHOLE_PHONE)
        if (Product.WHOLE_PHONE && getSystemService(KeyguardManager::class.java).isKeyguardLocked) LockState.locked = true
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        takeTheScreen()
        handle(intent)
        // A cold start (not a rotation or a return): the home screen plays its arrival.
        if (savedInstanceState == null && !LockState.locked) TogetherLayout.freshStart = true
        setContent { GoTheme { App(onUnlock = ::unlock, onBars = ::takeTheScreen) } }
        askOnce()
    }

    /**
     * The whole screen is GoStupid's: Android's status bar and navigation bar are put away, with no
     * shading left where they were. A swipe from the very top or bottom edge still brings Android's own
     * bars back for a moment, which only the OS build can prevent. Android shows them again by itself
     * after a dialog, the keyboard or another app, so this is done every time the screen comes back.
     */
    private fun takeTheScreen() {
        runCatching {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.statusBarColor = android.graphics.Color.TRANSPARENT
        }
        val bars = com.gostupid.launcher.system.Bars
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // White marks on black, whenever the phone's bars are on screen.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            when {
                // The launcher, with the phone's own status bar kept: nothing is hidden, and nothing is shaded.
                !Product.WHOLE_PHONE && bars.phones(this@MainActivity) -> show(WindowInsetsCompat.Type.systemBars())
                // The launcher, bars hidden. A swipe brings them back as ordinary bars over GoStupid's black,
                // not as Android's grey see-through strips; GoStupid puts them away again a moment later.
                !Product.WHOLE_PHONE && bars.gestureNavigation(this@MainActivity) -> {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                    hide(WindowInsetsCompat.Type.systemBars())
                }
                else -> {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) takeTheScreen()
    }

    private val askHome = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { }
    private val askPermissions = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { offerAsHome() }

    /**
     * As a launcher on someone's phone, GoStupid offers itself as the home app once, with Android's own
     * "set as default home app" question. Declined, it can be chosen later in Settings → Android → Home app.
     */
    private fun offerAsHome() {
        if (Product.WHOLE_PHONE) return
        val prefs = getSharedPreferences("layout", MODE_PRIVATE)
        if (prefs.getBoolean("asked_home", false)) return
        runCatching {
            val roles = getSystemService(android.app.role.RoleManager::class.java)
            if (!roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) || roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) return
            prefs.edit().putBoolean("asked_home", true).apply()
            askHome.launch(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME))
        }
    }

    /**
     * On GoStupidOS the tools' permissions are granted for them. Installed as an ordinary launcher,
     * GoStupid asks for them once, the first time it opens; Settings → Android asks again.
     */
    private fun askOnce() {
        if (Lockdown.isActive(this)) return
        val prefs = getSharedPreferences("layout", MODE_PRIVATE)
        val missing = com.gostupid.launcher.system.Privilege.missing(this)
        if (missing.isEmpty() || prefs.getBoolean("asked_permissions", false)) { offerAsHome(); return }
        prefs.edit().putBoolean("asked_permissions", true).apply()
        runCatching { askPermissions.launch(missing.toTypedArray()) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        takeTheScreen()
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun App(onUnlock: () -> Unit, onBars: () -> Unit = {}) {
    val context = LocalContext.current
    // On the launcher the phone's status bar can come back over GoStupid (you swiped for it, or chose to
    // keep it). While it's there GoStupid doesn't draw its own clock; if it's meant to be hidden, it goes again.
    val barsChoice = com.gostupid.launcher.system.Bars.version
    val phoneBars = !Product.WHOLE_PHONE && androidx.compose.foundation.layout.WindowInsets.areStatusBarsVisible
    LaunchedEffect(barsChoice) { if (barsChoice > 0) onBars() }
    LaunchedEffect(phoneBars, barsChoice) {
        if (phoneBars && !com.gostupid.launcher.system.Bars.phones(context)) { kotlinx.coroutines.delay(com.gostupid.launcher.system.Bars.LINGER_MS); onBars() }
    }
    // Where you are: home at the bottom, each screen you open on top of the last one.
    var stack by rememberSaveable { mutableStateOf(arrayListOf(Screen.Home.name)) }
    val screen = runCatching { Screen.valueOf(stack.last()) }.getOrDefault(Screen.Home)
    // Which way the last move went, so the screens slide the right way.
    var forward by remember { mutableStateOf(true) }
    // Open screens for the apps card, most recent first.
    val recents = remember { androidx.compose.runtime.mutableStateListOf<Screen>() }
    var showApps by remember { mutableStateOf(false) }
    val open: (Screen) -> Unit = { target ->
        val inPlace = wordFor(target)
        if (inPlace != null) {
            // Phone, messages, camera, maps and music live on the home screen: go there and open it in place.
            if (screen != Screen.Home) { forward = false; stack = arrayListOf(Screen.Home.name) }
            TogetherLayout.wanted = inPlace
        } else if (target == Screen.Home) {
            forward = false
            stack = arrayListOf(Screen.Home.name)
        } else if (target != screen) {
            forward = true
            stack = ArrayList(stack.filter { it != target.name } + target.name)
            recents.remove(target); recents.add(0, target); while (recents.size > 6) recents.removeAt(recents.lastIndex)
        }
        showApps = false
    }
    val pop: () -> Unit = {
        if (stack.size > 1) { forward = false; stack = ArrayList(stack.dropLast(1)) }
    }
    val status = rememberStatus()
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
            screen != Screen.Home -> chrome.back?.invoke() ?: pop()
            TogetherLayout.closePanel?.invoke() == true -> Unit
            // Inside an open tool, back steps back within it first (a conversation to the inbox), then home.
            TogetherLayout.focused && chrome.back != null -> chrome.back?.invoke()
            else -> TogetherLayout.collapse?.invoke()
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

    CompositionLocalProvider(LocalImmersive provides { immersive = it }, LocalChrome provides chrome, com.gostupid.launcher.system.LocalPhoneBars provides phoneBars) {
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black)
                .edgeGestures(
                    enabled = !LockState.locked,
                    onBack = goBack,
                    onHome = {
                        showApps = false
                        val closed = TogetherLayout.closePanel?.invoke() == true
                        val collapsed = TogetherLayout.collapse?.invoke() == true
                        // Already at rest on home: the home gesture raises the other tools.
                        if (screen == Screen.Home && !closed && !collapsed) TogetherLayout.openDrawer?.invoke() else open(Screen.Home)
                    },
                    onApps = { showApps = true },
                    haptic = gestureHaptic,
                )
        ) {
            QuickPanelHost(
                enabled = screen == Screen.Home && !immersive && !LockState.locked,
                anywhere = !TogetherLayout.focused,
                status = status,
                open = open,
            ) {
                // Every change of screen slides the way you're going; nothing cuts.
                Flow(screen, forward, Modifier.fillMaxSize()) { shown ->
                    when (shown) {
                        Screen.Home -> TogetherHome(status = status, open = open)
                        Screen.Settings -> SettingsScreen(status = status, open = open, onBack = pop)
                        Screen.Display -> DisplayScreen(onBack = pop, status = status)
                        Screen.Wifi -> WifiScreen(onBack = pop)
                        Screen.Bluetooth -> BluetoothScreen(onBack = pop)
                        Screen.Mobile -> MobileScreen(onBack = pop)

                        // Everything else sits under the shared top line
                        else -> AppScreen(
                            title = chrome.title ?: shown.title,
                            onBack = { chrome.back?.invoke() ?: pop() },
                        ) {
                            when (shown) {
                                Screen.Calculator -> CalculatorScreen()
                                Screen.Markets -> MarketsScreen()
                                Screen.Contacts -> ContactsBrowser(
                                    onCall = { placeCall(context, it) },
                                    onMessage = { Router.go(Route.Conversation(it)) },
                                )
                                Screen.Clock -> ClockScreen()
                                Screen.Notifications -> com.gostupid.launcher.notify.NotificationsScreen()
                                else -> Unit
                            }
                        }
                    }
                }
            }

            if (showApps && !LockState.locked) {
                AppSwitcher(
                    apps = recents.map { it.title },
                    onOpen = { open(recents[it]) },
                    onClose = { recents.removeAt(it) },
                    onDismiss = { showApps = false },
                )
            }

            if (LockState.locked || LockState.leaving) {
                if (LockState.camera) CameraScreen(secure = true, onExit = { LockState.camera = false })
                else RingsLock(
                    status = status,
                    leaving = LockState.leaving,
                    onUnlock = onUnlock,
                    onHomeReady = { LockState.unlocked() },
                    onDone = { LockState.left() },
                )
            }

            if (!LockState.camera) {
                HaloOverlay(
                    breathing = (LockState.locked && !LockState.leaving) ||
                        (!LockState.locked && screen == Screen.Home && TogetherLayout.needsYou && !TogetherLayout.focused && !showApps),
                )
            }
            NoticeHost()
        }
    }
}

/** Any tool that isn't the home screen: the shared top line with its name, the tool underneath. */
@Composable
private fun AppScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
            .underTopLine()
    ) {
        TopLine(title = title, onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalAppBar provides true) { content() }
        }
    }
}

/** Lets a screen (e.g. live navigation) take over the whole display. */
val LocalImmersive = staticCompositionLocalOf<(Boolean) -> Unit> { {} }