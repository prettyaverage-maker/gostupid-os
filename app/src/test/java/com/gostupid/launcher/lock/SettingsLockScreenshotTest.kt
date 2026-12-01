package com.gostupid.launcher.lock

import com.gostupid.launcher.GoTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.QuickPanelContent
import com.gostupid.launcher.Status
import com.gostupid.launcher.Tile
import com.gostupid.launcher.finance.Holding
import com.gostupid.launcher.finance.MarketsEditor
import com.gostupid.launcher.finance.Portfolio
import com.gostupid.launcher.finance.Quote
import com.gostupid.launcher.settings.BluetoothList
import com.gostupid.launcher.settings.WifiList
import com.gostupid.launcher.system.BtDevice
import com.gostupid.launcher.system.Security
import com.gostupid.launcher.system.WifiNetwork
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SettingsLockScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val status = Status("22:14", "Saturday, November 28", "5G · Wi-Fi", "87%")

    private val quotes = listOf(
        Quote("^AXJO", "S&P/ASX 200", 8833.6, 8763.8, "AUD"),
        Quote("^GSPC", "S&P 500", 7297.49, 7182.78, "USD"),
        Quote("^IXIC", "NASDAQ", 24518.6, 24372.3, "USD"),
    )
    private val watch = listOf(
        Quote("CBA.AX", "CBA", 169.29, 169.99, "AUD"),
        Quote("BHP.AX", "BHP", 45.1, 44.6, "AUD"),
        Quote("AAPL", "Apple", 280.1, 279.2, "USD"),
        Quote("NVDA", "NVIDIA", 150.49, 149.3, "USD"),
    )

    private fun render(name: String, padded: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(if (padded) Modifier.padding(horizontal = 24.dp, vertical = 16.dp) else Modifier)) {
                    content()
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun lockScreen() = render("20-lock-screen", false) {
        LockContent(
            status = status,
            weather = Weather(24, 1),
            markets = LockMarkets(
                indices = quotes,
                watchlist = watch,
                portfolio = Portfolio(24310.0, 212.0),
                headlines = listOf("ASX 200 closes at record as miners rally", "Fed signals steady rates as tech rallies"),
            ),
            unread = 2,
            torchOn = false,
            onUnlock = {}, onCamera = {}, onTorch = {},
        )
    }

    @Test
    fun lockScreenDefault() = render("20c-lock-screen-default", false) {
        LockContent(
            status = status,
            weather = Weather(24, 1),
            markets = LockMarkets(indices = quotes, watchlist = watch, portfolio = null, headlines = emptyList()),
            unread = 2,
            torchOn = false,
            onUnlock = {}, onCamera = {}, onTorch = {},
            widgets = com.gostupid.launcher.lock.LockWidgetSet(markets = false),
        )
    }

    @Test
    fun lockWidgetsSettings() = render("25-settings-lock-widgets", true) {
        com.gostupid.launcher.settings.LockWidgetsScreen()
    }

    @Test
    fun lockScreenWithMusic() = render("20b-lock-screen-music", false) {
        LockContent(
            status = status,
            weather = Weather(24, 1),
            markets = LockMarkets(indices = quotes, watchlist = watch, portfolio = null, headlines = emptyList()),
            unread = 0,
            torchOn = false,
            onUnlock = {}, onCamera = {}, onTorch = {},
            music = com.gostupid.launcher.music.NowPlaying("u", "Borderline", "Tame Impala", "The Slow Rush", 237_000, 84_000, paused = false),
        )
    }

    @Test
    fun quickPanel() = render("21-quick-panel", false) {
        QuickPanelContent(
            status = status,
            tiles = listOf(
                Tile("Wi-Fi", "The Loft", Icons.Filled.Wifi, true, {}, {}),
                Tile("Bluetooth", "Off", Icons.Filled.Bluetooth, false, {}, {}),
                Tile("Torch", "Off", Icons.Filled.FlashlightOn, false, {}, {}),
                Tile("Sound", "Ring", Icons.Filled.NotificationsActive, true, {}, {}),
                Tile("Auto brightness", "On", Icons.Filled.BrightnessAuto, true, {}, {}),
                Tile("Settings", "All settings", Icons.Filled.Settings, false, {}, {}),
            ),
            brightness = 0.6f,
            onBrightness = {},
        )
    }

    @Test
    fun wifi() = render("22-settings-wifi", true) {
        WifiList(
            enabled = true,
            networks = listOf(
                WifiNetwork("The Loft", 4, Security.Wpa, saved = true, connected = true),
                WifiNetwork("The Loft 2.4G", 3, Security.Wpa, saved = true, connected = false),
                WifiNetwork("Telstra2F4A", 2, Security.Wpa3, saved = false, connected = false),
                WifiNetwork("Cafe Free WiFi", 2, Security.Open, saved = false, connected = false),
                WifiNetwork("CORP-SECURE", 1, Security.Enterprise, saved = false, connected = false),
            ),
            message = null,
            onToggle = {}, onJoin = {}, onForget = {},
        )
    }

    @Test
    fun bluetooth() = render("23-settings-bluetooth", true) {
        BluetoothList(
            available = true,
            enabled = true,
            paired = listOf(
                BtDevice("Nothing Ear (2)", "AA:BB", "Audio", paired = true, connected = true),
                BtDevice("Car Audio", "CC:DD", "Audio", paired = true, connected = false),
            ),
            found = listOf(BtDevice("JBL Flip 6", "EE:FF", "Audio", paired = false, connected = false)),
            scanning = false,
            message = null,
            onToggle = {}, onScan = {}, onPair = {},
        )
    }

    @Test
    fun markets() = render("24-settings-markets", true) {
        MarketsEditor(
            watchlist = watch.map { it.symbol },
            holdings = listOf(Holding("CBA.AX", 80.0), Holding("NVDA", 40.0)),
            quotes = (watch + Quote("AUDUSD=X", "AUD/USD", 0.65, 0.65, "USD")).associateBy { it.symbol },
            message = null,
            onAddWatch = {}, onRemoveWatch = {}, onAddHolding = { _, _ -> }, onRemoveHolding = {},
        )
    }
}
