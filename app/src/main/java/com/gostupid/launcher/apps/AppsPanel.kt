package com.gostupid.launcher.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.Product
import com.gostupid.launcher.Screen
import com.gostupid.launcher.TopLine
import com.gostupid.launcher.messages.SwipeRow
import com.gostupid.launcher.together.Look
import com.gostupid.launcher.together.TogetherLayout
import com.gostupid.launcher.together.Word
import com.gostupid.launcher.together.WordAction
import com.gostupid.launcher.ui.Notice
import com.gostupid.launcher.underTopLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Big = TextStyle(fontFamily = Outfit, fontSize = 34.sp, letterSpacing = (-.5).sp, color = Look.Ink)
private val AppName = TextStyle(fontFamily = Outfit, fontSize = 22.sp, color = Look.Muted)

/** Counts each time the screen comes back to the front, so what Android's own pages changed is read again. */
@Composable
fun rememberResumes(): Int {
    var count by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) count++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return count
}

/** One of GoStupid's own: a screen, a tool that's been taken off the home screen, or the phone's settings. */
private data class Own(val label: String, val word: Word? = null, val run: () -> Unit)

/**
 * Everything that isn't on the home screen. GoStupid's own extras first, part-way down where a thumb
 * reaches, then every other app on the phone. The line at the bottom narrows the list as you type, and
 * the word beside it changes its order. Swipe an app sideways (or hold it) to put it on the home screen,
 * hide it, see Android's page for it, or uninstall it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MoreTools(onClose: () -> Unit, open: (Screen) -> Unit, apps: List<AppInfo>? = null) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val shelf = AppShelf.version
    // Coming back from Android's uninstall or app page: read the list again.
    val returned = rememberResumes()
    var installed by remember { mutableStateOf(apps ?: emptyList()) }
    LaunchedEffect(shelf, returned) { if (apps == null) installed = withContext(Dispatchers.IO) { AppShelf.load(context) } }

    var query by remember { mutableStateOf("") }
    var onlyHidden by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<String?>(null) }
    val sort = remember(shelf) { AppShelf.sort(context) }
    val hidden = remember(shelf) { AppShelf.hidden(context) }
    val onHome = remember(shelf) { AppShelf.homeApps(context).toSet() }
    val homeWords = remember(shelf) { AppShelf.homeWords(context) }
    val shown = remember(installed, sort, query, hidden, onlyHidden) { arrange(installed, sort, query, hidden, onlyHidden) }
    val hiddenCount = remember(installed, hidden) { installed.count { it.packageName in hidden } }

    fun leave() { focus.clearFocus(); query = ""; held = null; onlyHidden = false; onClose() }
    fun launch(app: AppInfo) { leave(); if (!AppShelf.launch(context, app.packageName)) Notice.show("Can't open ${app.label} here") }
    val own = remember(homeWords, query) {
        val q = query.trim().lowercase()
        val list = Product.words.filterNot { it in homeWords }.map { w -> Own(w.label, w) { leave(); TogetherLayout.wanted = w } } +
            listOf(Screen.Contacts, Screen.Clock, Screen.Calculator, Screen.Markets, Screen.Notifications, Screen.Settings).map { s -> Own(s.title.lowercase()) { leave(); open(s) } } +
            listOfNotNull(Own("phone settings") { leave(); com.gostupid.launcher.system.Privilege.open(context, android.provider.Settings.ACTION_SETTINGS) }.takeIf { !Product.WHOLE_PHONE })
        if (q.isEmpty()) list else list.filter { q in it.label }
    }
    val plain = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().background(Color.Black).underTopLine()) {
        TopLine(if (onlyHidden) "hidden" else "more", if (onlyHidden) ({ onlyHidden = false; held = null }) else ::leave)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val lead = if (query.isBlank() && !onlyHidden) maxHeight * .2f else 8.dp
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                item(key = "lead") { Spacer(Modifier.height(lead)) }
                if (!onlyHidden) items(own, key = { "own-${it.label}" }) { o ->
                    SwipeRow(
                        open = held == "own-${o.label}" && o.word != null,
                        onOpen = { held = if (it && o.word != null) "own-${o.label}" else null },
                        actions = {
                            Row(Modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(o.label, style = Big.copy(color = Look.Muted), maxLines = 1, modifier = Modifier.weight(1f).clickable(interactionSource = plain, indication = null) { held = null })
                                WordAction("+ HOME", modifier = Modifier.testTag("word-home")) {
                                    held = null
                                    if (!AppShelf.setWordOnHome(context, o.word!!, true)) Notice.show("Home is full. Take something off it first.")
                                }
                            }
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(66.dp)
                                .combinedClickable(interactionSource = plain, indication = null, onLongClick = { if (o.word != null) held = "own-${o.label}" }, onClick = o.run),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(o.label, style = Big, maxLines = 1)
                        }
                    }
                }
                if (shown.isNotEmpty() && !onlyHidden) item(key = "apps") { Text("APPS", style = Look.Meta.copy(letterSpacing = 1.4.sp), modifier = Modifier.padding(top = 22.dp, bottom = 4.dp)) }
                items(shown, key = { it.packageName }) { app ->
                    SwipeRow(
                        open = held == app.packageName,
                        onOpen = { held = if (it) app.packageName else null },
                        modifier = Modifier.testTag("app-${app.packageName}"),
                        actions = {
                            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                                Text(app.label.lowercase(), style = Look.Meta, maxLines = 1, modifier = Modifier.clickable(interactionSource = plain, indication = null) { held = null })
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (!onlyHidden) WordAction(if (app.packageName in onHome) "− HOME" else "+ HOME", modifier = Modifier.padding(end = 20.dp).testTag("app-home")) {
                                        held = null
                                        if (!AppShelf.setAppOnHome(context, app.packageName, app.packageName !in onHome)) Notice.show("Home is full. Take something off it first.")
                                    }
                                    WordAction(if (onlyHidden) "SHOW" else "HIDE", modifier = Modifier.padding(end = 20.dp).testTag("app-hide")) {
                                        held = null; AppShelf.setHidden(context, app.packageName, !onlyHidden)
                                    }
                                    WordAction("INFO", modifier = Modifier.padding(end = 20.dp)) { held = null; AppShelf.info(context, app.packageName) }
                                    WordAction("UNINSTALL", modifier = Modifier.testTag("app-uninstall")) { held = null; AppShelf.uninstall(context, app.packageName) }
                                }
                            }
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().combinedClickable(interactionSource = plain, indication = null, onLongClick = { held = app.packageName }) { launch(app) }.padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(app.label.lowercase(), style = AppName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            beside(app, sort).takeIf { it.isNotEmpty() }?.let { Text(it, style = Look.Meta, modifier = Modifier.padding(start = 12.dp)) }
                        }
                    }
                }
                if (shown.isEmpty() && own.isEmpty()) item(key = "none") { Text(if (onlyHidden) "Nothing hidden" else "Nothing by that name", style = Look.Meta, modifier = Modifier.padding(vertical = 12.dp)) }
                if (hiddenCount > 0 && !onlyHidden && query.isBlank()) item(key = "hidden") {
                    WordAction("HIDDEN  $hiddenCount", color = Look.Muted, modifier = Modifier.padding(top = 10.dp).testTag("hidden")) { onlyHidden = true; held = null }
                }
                item(key = "foot") { Spacer(Modifier.height(16.dp)) }
            }
        }
        // By the thumb: find an app, and the order the list is in.
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("find", style = TextStyle(fontFamily = Outfit, fontSize = 22.sp, color = Look.Ghost))
                BasicTextField(
                    value = query, onValueChange = { query = it.lowercase(); held = null }, singleLine = true,
                    textStyle = TextStyle(fontFamily = Outfit, fontSize = 22.sp, color = Look.Ink), cursorBrush = SolidColor(Look.Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { own.firstOrNull()?.run?.invoke() ?: shown.firstOrNull()?.let(::launch) }),
                    modifier = Modifier.fillMaxWidth().testTag("find"),
                )
            }
            WordAction(sort.word, color = Look.Muted, modifier = Modifier.padding(start = 12.dp).testTag("sort")) { AppShelf.setSort(context, sort.next()) }
        }
    }
}
