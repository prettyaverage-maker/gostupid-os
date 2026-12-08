package com.gostupid.launcher

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.finance.MarketsStore
import com.gostupid.launcher.settings.SettingRow
import com.gostupid.launcher.settings.SystemPages
import com.gostupid.launcher.settings.rememberRefresh
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.system.mobileInfo

@Composable
fun SettingsScreen(
    status: Status,
    open: (Screen) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()
    val wifi = remember { Wifi(context) }
    val bluetooth = remember { Bluetooth(context) }
    DisposableEffect(Unit) { onDispose { bluetooth.close() } }

    MobileStackShell(
        title = "Settings",
        onBack = onBack,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
            ) {
                key(tick) {
                    // GoStupid's own, where it is the whole phone; the launcher leaves this to the phone.
                    if (Product.WHOLE_PHONE) SettingsSection("Connectivity") {
                        SettingRow("Wi-Fi", when {
                            !wifi.enabled -> "Off"
                            else -> wifi.connectedSsid ?: "On"
                        }) { open(Screen.Wifi) }

                        SettingRow("Bluetooth", when {
                            !bluetooth.enabled -> "Off"
                            bluetooth.connectedCount() > 0 -> "${bluetooth.connectedCount()} connected"
                            else -> "On"
                        }) { open(Screen.Bluetooth) }

                        val mobile = mobileInfo(context)
                        SettingRow("Mobile Network", if (mobile.simReady) "${mobile.carrier} · ${mobile.network}" else "No SIM") { open(Screen.Mobile) }
                    }

                    // From here down to Say it, and again after the keyboard, these are the phone's own settings in
                    // GoStupid's words. The launcher leaves the phone to the phone: its settings are about the launcher.
                    if (Product.WHOLE_PHONE) SettingsSection("Network") {
                        SystemPages.network.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    // GoStupid's own, where it is the whole phone; the launcher leaves this to the phone.
                    if (Product.WHOLE_PHONE) SettingsSection("Unlock") {
                        com.gostupid.launcher.lock.DirectUnlock.load(context)
                        val direct = com.gostupid.launcher.lock.DirectUnlock
                        SettingRow(
                            "Fingerprint on the ring",
                            when { direct.unsafe -> "Off (safety)"; direct.enabled -> "Direct"; else -> "Android prompt" },
                            detail = when {
                                direct.unsafe -> "Turned itself off because the phone didn't lock. Tap to try again"
                                direct.enabled -> "Your finger on the ring unlocks straight away. Tap for Android's prompt instead"
                                else -> "Touching the ring brings up Android's fingerprint and PIN. Tap for direct"
                            },
                        ) { direct.setEnabled(context, direct.unsafe || !direct.enabled) }
                        if (direct.active) SettingRow("Direct unlock status", "", detail = direct.status(context)) { refresh() }
                        com.gostupid.launcher.lock.LiftToWake.load(context)
                        SettingRow(
                            "Lift to wake",
                            if (com.gostupid.launcher.lock.LiftToWake.enabled) "On" else "Off",
                            detail = com.gostupid.launcher.lock.LiftToWake.describe(context),
                        ) { com.gostupid.launcher.lock.LiftToWake.setEnabled(context, !com.gostupid.launcher.lock.LiftToWake.enabled) }
                    }

                    SettingsSection("Home screen") {
                        val shelf = com.gostupid.launcher.apps.AppShelf
                        val onHome = remember(tick, shelf.version) { shelf.homeWords(context) }
                        val homeApps = remember(tick, shelf.version) {
                            val labels = com.gostupid.launcher.together.installedApps(context).associate { it.packageName to it.label }
                            shelf.homeApps(context).mapNotNull { p -> labels[p]?.let { p to it } }
                        }
                        Product.words.forEach { w ->
                            val on = w in onHome
                            SettingRow(w.label.replaceFirstChar { it.uppercase() }, if (on) "On home" else "Off") {
                                if (!shelf.setWordOnHome(context, w, !on)) com.gostupid.launcher.ui.Notice.show("Home is full. Take something off it first.")
                            }
                        }
                        homeApps.forEach { (name, label) ->
                            SettingRow(label, "On home", detail = "Tap to take it off the home screen") { shelf.setAppOnHome(context, name, false) }
                        }
                        SettingRow("Add an app", "${onHome.size + homeApps.size} of ${shelf.HOME_MAX}", detail = "Push up on the home screen, then swipe an app sideways and choose + HOME")
                    }

                    if (!Product.WHOLE_PHONE) SettingsSection("Status bar") {
                        val bars = com.gostupid.launcher.system.Bars
                        val phones = remember(tick, bars.version) { bars.phones(context) }
                        SettingRow(
                            "Status bar", if (phones) "The phone's" else "GoStupid's",
                            detail = if (phones) "The phone's own bar stays at the top, as under any launcher. Tap for GoStupid's own clock and battery instead"
                            else "GoStupid shows its own clock and battery. The phone's bar appears when you swipe down from the top edge, then goes again. Tap to keep the phone's bar instead",
                        ) { bars.setPhones(context, !phones); refresh() }
                    }

                    SettingsSection("Notifications") {
                        val filter = com.gostupid.launcher.notify.Filter
                        val allowed = remember(tick) { filter.allowed(context) }
                        SettingRow("Notification filter", if (!allowed) "Needs access" else if (filter.on(context)) "On" else "Off",
                            detail = "Hold back what can wait, and bring other chat apps into Messages") { open(Screen.Notifications) }
                    }

                    SettingsSection("Say it") {
                        val model = com.gostupid.launcher.sayit.SayModel
                        val file = com.gostupid.launcher.sayit.ModelFile
                        val have = remember(file.version) { file.present(context) }
                        val fetching = file.progress
                        LaunchedEffect(file.version) { model.refresh(context) }
                        SettingRow(
                            "Understands sentences",
                            when {
                                !have -> "Rules"
                                !model.enabled(context) -> "Rules"
                                else -> when (model.state) {
                                    com.gostupid.launcher.sayit.SayModel.State.Awake -> "Model · awake"
                                    com.gostupid.launcher.sayit.SayModel.State.Waking -> "Model · waking"
                                    com.gostupid.launcher.sayit.SayModel.State.Failed -> "Model · failed"
                                    else -> "Model"
                                }
                            },
                            detail = if (have) "Rules answer at once. ${file.NAME} on the phone takes the sentences they miss" +
                                (model.lastAnswerMs?.let { " · last answer %.1f s".format(it / 1000f) } ?: "")
                            else "Rules answer at once. Add the model for sentences they miss. It runs on the phone; nothing you type leaves it",
                        )
                        when {
                            fetching != null -> SettingRow("Getting ${file.NAME}", "${(fetching * 100).toInt()}% · stop", detail = "1.1 GB over Wi-Fi. You can leave this page") { file.cancel() }
                            !have -> SettingRow("Get ${file.NAME}", "1.1 GB", detail = "Once, over Wi-Fi. Checked against its fingerprint before it's used") {
                                if (!file.adopt(context)) file.download(context) { said -> com.gostupid.launcher.ui.Notice.show(said) }
                            }
                            else -> {
                                com.gostupid.launcher.settings.ToggleRow("Use the model", model.enabled(context), detail = "Wakes as you type, sleeps 90 seconds after") { model.setEnabled(context, it); refresh() }
                                var sure by remember { mutableStateOf(false) }
                                SettingRow("Remove the model", if (sure) "Sure?" else "", detail = "Frees 1.1 GB. Rules keep working") { if (sure) { file.remove(context); sure = false } else sure = true }
                            }
                        }
                    }

                    SettingsSection("Keyboard") {
                        val keys = com.gostupid.launcher.keyboard.KeyboardSetup
                        val mine = keys.isCurrent(context)
                        SettingRow(
                            "Keyboard",
                            if (mine) "GoStupid" else "Android",
                            detail = if (mine) "Round keys in black and white. Tap for Android's keyboard" else "Tap for GoStupid's round keys",
                        ) {
                            // On another phone GoStupid can't change the keyboard itself: Android's list opens for you to switch it on.
                            if (!keys.apply(context, !mine) || (!mine && !keys.isCurrent(context))) {
                                if (com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
                                    com.gostupid.launcher.ui.Notice.show("Switch on GoStupid in the list, then pick it from the keyboard button")
                            }
                            refresh()
                        }
                        if (mine) {
                            com.gostupid.launcher.settings.ToggleRow("Suggest words", keys.suggestions(context), detail = "Three words above the keys as you type") { keys.setSuggestions(context, it); refresh() }
                            com.gostupid.launcher.settings.ToggleRow("Fix slips", keys.fixes(context), detail = "On space. Backspace straight after puts back what you typed") { keys.setFixes(context, it); refresh() }
                        }
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("Display & Sound") {
                        SettingRow("Display & Brightness", if (Brightness.auto(context)) "Auto" else "${Brightness.percent(context)}%") {
                            open(Screen.Display)
                        }

                        SettingRow("Sound & Haptics", Sound.mode(context).label, detail = "Tap to change") {
                            Sound.cycle(context)
                            refresh()
                        }
                        SystemPages.sound.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("Security") {
                        SystemPages.security.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("Phone") {
                        SystemPages.device.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("System") {
                        SystemPages.system.forEach { page -> SettingRow(page.label, "", detail = page.detail) { SystemPages.open(context, page) } }
                    }

                    if (!Product.WHOLE_PHONE) SettingsSection("Launcher") {
                        val missing = remember(tick) { com.gostupid.launcher.system.Privilege.missing(context) }
                        val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
                        SettingRow("Home app", "", detail = "Make GoStupid what the home gesture opens, or hand that back to another launcher") {
                            com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_HOME_SETTINGS)
                        }
                        SettingRow("Calling and messaging app", "", detail = "Whether Phone and Messages here are the phone's own, in Android's default apps") {
                            com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                        }
                        if (missing.isNotEmpty()) SettingRow("Permissions", "${missing.size} to allow", detail = "Contacts, calls, texts, camera, location: what the tools need") {
                            runCatching { ask.launch(missing.toTypedArray()) }
                        }
                        SettingRow("GoStupid's app page", "", detail = "Permissions, restricted settings, storage, uninstall") { com.gostupid.launcher.apps.AppShelf.info(context, context.packageName) }
                        SettingRow("Phone settings", "", detail = "Everything about the phone itself is in the phone's own settings") {
                            com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_SETTINGS)
                        }
                        SettingRow("GoStupid version", deviceSummary(context))
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("Android") {
                        val missing = remember(tick) { com.gostupid.launcher.system.Privilege.missing(context) }
                        val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
                        if (missing.isNotEmpty()) SettingRow("Permissions", "${missing.size} to allow", detail = "Contacts, calls, texts, camera, location: what the tools need") {
                            runCatching { ask.launch(missing.toTypedArray()) }
                        }
                        SettingRow("All of Android's settings", "", detail = if (com.gostupid.launcher.system.Privilege.builtIn(context)) "Everything the phone can do, in the same black and white" else "Everything this phone can do") {
                            SystemPages.open(context, com.gostupid.launcher.settings.SystemPage("All of Android's settings", "", android.provider.Settings.ACTION_SETTINGS))
                        }
                        if (!com.gostupid.launcher.system.Privilege.builtIn(context)) SettingRow("Home app", "", detail = "Make GoStupid what the home gesture opens") {
                            com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_HOME_SETTINGS)
                        }
                    }

                    if (Product.WHOLE_PHONE) SettingsSection("Data & Storage") {
                        val markets = remember(tick) { MarketsStore(context) }
                        SettingRow("Markets", "${markets.watchlist.size} watching · ${markets.holdings.size} held") { open(Screen.Markets) }
                        SettingRow("Free space", storageSummary())
                        SettingRow("GoStupid version", deviceSummary(context))
                    }
                }
            }
        },
    )
}

private fun storageSummary(): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    if (stat.totalBytes == 0L) return "—"
    return "${stat.availableBytes * 100 / stat.totalBytes}% Free"
}

private fun deviceSummary(context: Context): String {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    return if (Product.WHOLE_PHONE) "OS $version · A${Build.VERSION.RELEASE}" else "$version · Android ${Build.VERSION.RELEASE}"
}

@Composable
fun DisplayScreen(
    onBack: () -> Unit,
    status: Status,
) {
    val context = LocalContext.current
    val (tick, refresh) = rememberRefresh()

    // Extract battery level from status string (e.g., "85%" -> 85)
    val batteryLevel = status.battery.removeSuffix("%").toIntOrNull() ?: 85

    if (!Brightness.canWrite(context)) {
        MobileStackShell(
            title = "Display & Brightness",
            batteryLevel = batteryLevel,
            isCharging = false,
            onBack = onBack,
            content = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Brightness control needs a one-time permission.", style = MaterialTheme.typography.bodyLarge)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                    Text(
                        "adb shell appops set com.gostupid.launcher WRITE_SETTINGS allow",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    )
                }
            },
        )
        return
    }

    key(tick) {
        val auto = Brightness.auto(context)
        val percent = Brightness.percent(context)

        MobileStackShell(
            title = "Display & Brightness",
            batteryLevel = batteryLevel,
            isCharging = false,
            onBack = onBack,
            content = {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

                    Text(
                        if (auto) "AUTO" else "$percent%",
                        style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StepButton("−") { Brightness.setPercent(context, percent - 10); refresh() }
                        StepButton("+") { Brightness.setPercent(context, percent + 10); refresh() }
                    }

                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

                    SettingRow("Automatic Brightness", if (auto) "On" else "Off") {
                        Brightness.setAuto(context, !auto)
                        refresh()
                    }

                    androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
                }
            },
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
        textAlign = TextAlign.Center,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 32.dp, vertical = 8.dp),
    )
}

@Composable
fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        com.gostupid.launcher.settings.Section(title)
        content()
    }
}
