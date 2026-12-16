package com.gostupid.launcher.finance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.Mono
import com.gostupid.launcher.paper.CardHeader
import com.gostupid.launcher.paper.Paper
import com.gostupid.launcher.paper.Pull
import com.gostupid.launcher.paper.Quart
import com.gostupid.launcher.paper.SeekWords
import com.gostupid.launcher.paper.rememberStill
import com.gostupid.launcher.together.WordAction
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun MarketsScreen() {
    val context = LocalContext.current
    val store = remember { MarketsStore(context) }
    val scope = rememberCoroutineScope()
    // What the store holds is read again whenever this changes.
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var days by remember { mutableStateOf(Days.known) }
    var refreshing by remember { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val v = version
    val watchlist = remember(v) { store.watchlist }
    val holdings = remember(v) { store.holdings }
    val quotes = remember(v) { store.quotes }

    // The days the card draws: every holding's, or the watchlist symbol it shows.
    fun drawn() = store.holdings.map { it.symbol }.ifEmpty { listOfNotNull(chosen ?: store.watchlist.firstOrNull()) }

    // The prices and the days the card draws. False if it asked and something did not come.
    suspend fun load(force: Boolean): Boolean {
        val priced = store.refresh(force)
        val wanted = drawn().filter { force || it !in days || System.currentTimeMillis() - Days.at > 5 * 60_000 }
        val fresh = Yahoo.days(wanted)
        days = days + fresh
        Days.known = days
        if (fresh.isNotEmpty()) Days.at = System.currentTimeMillis()
        version++
        return priced && fresh.keys.containsAll(wanted)
    }
    LaunchedEffect(Unit) { runCatching { load(force = false) } }
    LaunchedEffect(chosen) { if (chosen != null && chosen !in days) runCatching { load(force = false) } }

    fun refresh() {
        refreshing = true
        message = null
        scope.launch {
            val ok = runCatching { load(force = true) }.getOrDefault(false)
            refreshing = false
            // The old numbers stay; the page says plainly that they are old.
            if (!ok) message = "Couldn't refresh just now." +
                store.quotesAt.takeIf { it > 0 }?.let { " These prices are from ${clockWords(it, ZoneId.systemDefault())}." }.orEmpty()
        }
    }

    fun checked(input: String, then: (Quote) -> Unit) {
        val symbol = input.trim().uppercase()
        if (symbol.isEmpty()) return
        message = "Checking $symbol…"
        scope.launch {
            runCatching { Yahoo.quote(symbol) }
                .onSuccess { q -> store.quotes = store.quotes + (q.symbol to q); then(q); message = "Added ${q.name}" }
                .onFailure { message = "Couldn't find $symbol. ASX shares end in .AX (e.g. CBA.AX)." }
            version++
            runCatching { load(force = false) }
        }
    }

    MobileBlankShell(
        content = {
            MarketsView(
                watchlist = watchlist,
                holdings = holdings,
                quotes = quotes,
                days = days,
                message = message,
                refreshing = refreshing,
                onRefresh = ::refresh,
                chosen = chosen,
                onChoose = { chosen = it },
                onAddWatch = { s -> checked(s) { q -> store.watchlist = (store.watchlist + q.symbol).distinct() } },
                onRemoveWatch = { s -> store.watchlist = store.watchlist - s; if (chosen == s) chosen = null; version++ },
                onAddHolding = { s, shares -> checked(s) { q -> store.holdings = store.holdings.filter { it.symbol != q.symbol } + Holding(q.symbol, shares) } },
                onRemoveHolding = { s -> store.holdings = store.holdings.filter { it.symbol != s }; version++ },
            )
        },
    )
}

/**
 * Markets: the card, and under it the watchlist and the holdings. The card is the portfolio when there are
 * holdings, and otherwise the watchlist symbol [chosen] (the first, until one is pressed). Pull the card
 * down to [onRefresh]; a [message] says how adding or refreshing went.
 */
@Composable
fun MarketsView(
    watchlist: List<String>,
    holdings: List<Holding>,
    quotes: Map<String, Quote>,
    days: Map<String, DaySeries>,
    message: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    chosen: String?,
    onChoose: (String) -> Unit,
    onAddWatch: (String) -> Unit,
    onRemoveWatch: (String) -> Unit,
    onAddHolding: (String, Double) -> Unit,
    onRemoveHolding: (String) -> Unit,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val scroll = rememberScrollState()
    val symbol = if (holdings.isEmpty()) chosen?.takeIf { it in watchlist } ?: watchlist.firstOrNull() else null
    val shown = if (holdings.isNotEmpty()) portfolioShowing(holdings, quotes, days) else symbol?.let { showing(it, quotes[it], days[it]) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).imePadding().padding(bottom = 24.dp)) {
        if (shown != null) Pull(
            refreshing, onRefresh,
            // Over the lists under it, as it comes down onto them.
            Modifier.zIndex(1f).padding(horizontal = 16.dp).testTag("markets-pull"),
            canPull = { scroll.value == 0 }, label = "Refresh prices",
        ) { MarketsCard(shown, now, zone) }
        message?.let { Text(it, style = Note, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp)) }
        MarketsEditor(
            watchlist, holdings, quotes, onAddWatch, onRemoveWatch, onAddHolding, onRemoveHolding,
            chosen = symbol, onChoose = if (holdings.isEmpty()) onChoose else null,
        )
    }
}

private val Value = Paper.Title.copy(lineHeight = 38.sp, fontFeatureSettings = "tnum")
private val Cents = Value.copy(fontSize = 22.sp, color = Paper.Grey)
private val Move = Paper.Reading.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
private val Note = Paper.Sub.copy(fontSize = 13.sp, lineHeight = 18.sp)

/**
 * The card: what it is, its value with the cents set small, how far it has come over the span shown and
 * since when, the day's line, and the spans 1H, 4H and 1D, which are the tail of that one day. Press the line,
 * or run along it, and the card reads it back: the value and the time there, continuous.
 */
@Composable
fun MarketsCard(shown: Showing, now: Long, zone: ZoneId, modifier: Modifier = Modifier) {
    var span by rememberSaveable { mutableStateOf(Span.Day) }
    var reading by remember { mutableStateOf<Float?>(null) }
    val tail = span.tail(shown.prices)
    val read = shown.read(span, reading.takeIf { tail.size >= 2 })
    val (whole, cents) = splitMoney(read.value)
    Column(modifier.fillMaxWidth().background(Paper.Card, RoundedCornerShape(Paper.Corner)).padding(Paper.Pad).testTag("markets-card")) {
        CardHeader("markets", shown.title)
        Row(Modifier.padding(top = 14.dp)) {
            Text(shown.prefix + whole, style = Value, maxLines = 1, modifier = Modifier.alignByBaseline())
            Text(cents, style = Cents, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(moveWords(read.change, read.percent), style = Move, maxLines = 1)
            Text(
                if (reading != null && read.at != null) clockWords(read.at, zone) else span.words(tail.lastOrNull()?.at, now, zone),
                style = Move.copy(color = Paper.Grey), maxLines = 1,
            )
        }
        if (shown.prices.size >= 2) {
            DayLine(tail, reading, { reading = it }, Modifier.padding(top = 14.dp))
            Spans(span, { reading = null; span = it }, Modifier.padding(top = 12.dp))
        } else {
            Text("No prices for the day yet.", style = Note, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

/** How many places along each line are mixed while one line turns into another. */
private const val SAMPLES = 48

/**
 * Where [values] sit on a line, as shares of its box: evenly across, and up the box with a tenth of it spare
 * above and below (the board's 4 in 40). A day that did not move is drawn across the middle.
 */
internal fun linePoints(values: List<Double>): List<Offset> {
    val lo = values.minOrNull() ?: return emptyList()
    val hi = values.max()
    return values.mapIndexed { i, v ->
        Offset(if (values.size < 2) 0f else i / (values.size - 1f), if (hi == lo) .5f else (.9 - .8 * (v - lo) / (hi - lo)).toFloat())
    }
}

/** One piece of the curve between [points] i and i + 1: a Catmull-Rom curve as a bézier, its controls a sixth of the neighbours' span away. */
private fun piece(points: List<Offset>, i: Int): Array<Offset> {
    val p1 = points[i]
    val p2 = points[i + 1]
    val p0 = points.getOrElse(i - 1) { p1 }
    val p3 = points.getOrElse(i + 2) { p2 }
    return arrayOf(p1, p1 + (p2 - p0) / 6f, p2 - (p3 - p1) / 6f, p2)
}

/**
 * The point on the curve through [points] at [u], a fractional index: on the curve as it is drawn, not on the
 * straight line between two readings, which is beside the curve wherever it bends.
 */
internal fun curveAt(points: List<Offset>, u: Float): Offset {
    if (points.size < 2) return points.firstOrNull() ?: Offset.Zero
    val i = floor(u).toInt().coerceIn(0, points.size - 2)
    val t = (u - i).coerceIn(0f, 1f)
    val (p1, c1, c2, p2) = piece(points, i)
    val m = 1f - t
    return p1 * (m * m * m) + c1 * (3f * m * m * t) + c2 * (3f * m * t * t) + p2 * (t * t * t)
}

/** The curve through [points], scaled from shares of a box to one [w] by [h]. */
private fun curvePath(points: List<Offset>, w: Float, h: Float): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x * w, points[0].y * h)
    for (i in 0 until points.size - 1) {
        val (_, c1, c2, p2) = piece(points, i)
        cubicTo(c1.x * w, c1.y * h, c2.x * w, c2.y * h, p2.x * w, p2.y * h)
    }
}

/** A line that is turning into another: [from], what was on screen when it changed, and how far it has come. */
private class LineMorph(var from: List<Offset>, var to: List<Offset>) {
    val m = Animatable(1f)
    fun now(): List<Offset> = if (m.value >= 1f) to else List(to.size) { from[it] + (to[it] - from[it]) * m.value }
}

/**
 * The day's [prices] as a line, with a dot at its end. While [reading] (a share of the way along), a guide
 * stands at that place and the dot sits there on the line, a little larger; [onRead] hears where a finger is,
 * and null when it lifts. A sideways drag is the line's; a drag up or down is left to the page and the pull.
 * When the prices change (another span, a refresh) the old line turns into the new one.
 */
@Composable
private fun DayLine(prices: List<Price>, reading: Float?, onRead: (Float?) -> Unit, modifier: Modifier = Modifier) {
    val still = rememberStill()
    val points = remember(prices) { linePoints(prices.map { it.value }) }
    val goal = remember(points) { List(SAMPLES) { curveAt(points, it / (SAMPLES - 1f) * (points.size - 1)) } }
    val morph = remember { LineMorph(goal, goal) }
    LaunchedEffect(goal) {
        if (morph.to == goal) return@LaunchedEffect
        // From wherever it is now: a change part way turns the line round rather than snapping it back first.
        morph.from = morph.now()
        morph.to = goal
        if (still) { morph.m.snapTo(1f); return@LaunchedEffect }
        morph.m.snapTo(0f)
        morph.m.animateTo(1f, tween(420, easing = Quart))
    }
    val grow by animateFloatAsState(if (reading != null) 1.18f else 1f, if (still) snap() else tween(160, easing = Travel), label = "tip")
    val guide by animateFloatAsState(if (reading != null) .28f else 0f, if (still) snap() else tween(160), label = "guide")
    Canvas(
        modifier.fillMaxWidth().height(104.dp)
            .pointerInput(prices) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onRead((down.position.x / size.width).coerceIn(0f, 1f))
                    val slop = viewConfiguration.touchSlop
                    var travel = Offset.Zero
                    var mine = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // Lifted, or taken by the pull or the page.
                            if (!change.pressed || change.isConsumed) break
                            travel += change.position - change.previousPosition
                            if (!mine && abs(travel.y) > slop && abs(travel.y) >= abs(travel.x)) break
                            if (!mine && abs(travel.x) > slop) mine = true
                            if (mine) change.consume()
                            onRead((change.position.x / size.width).coerceIn(0f, 1f))
                        }
                    } finally {
                        onRead(null)
                    }
                }
            }
            .semantics { contentDescription = "The line of the day's prices" }
            .testTag("markets-line"),
    ) {
        val pad = 6.dp.toPx()
        val w = size.width
        val h = size.height - pad * 2
        val moving = morph.m.value < 1f && reading == null
        val line = if (moving) curvePath(morph.now(), w, h) else curvePath(points, w, h)
        val dot = if (moving) morph.now().last() else curveAt(points, (reading ?: 1f) * (points.size - 1))
        translate(0f, pad) {
            drawPath(line, Paper.Ink, style = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (guide > 0f) drawLine(Paper.Ink.copy(alpha = guide), Offset(dot.x * w, 0f), Offset(dot.x * w, h), 1.dp.toPx())
            val at = Offset(dot.x * w, dot.y * h)
            drawCircle(Paper.Card, 4.5.dp.toPx() * grow, at)
            drawCircle(Paper.Ink, 3.5.dp.toPx() * grow, at, style = Stroke(2.dp.toPx() * grow))
        }
    }
}

/** The board's curve for the pill and the tip: quick, landing a little past and settling back. */
private val Travel = CubicBezierEasing(.24f, 1.34f, .38f, 1f)
private val PillGround = Color(0xFF1F1F1F)
private val SpanWord = Paper.Word.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = .12.em)

/** 1H, 4H, 1D: three tails of the one day, and one pill that travels between them to the one chosen. */
@Composable
private fun Spans(span: Span, onSpan: (Span) -> Unit, modifier: Modifier = Modifier) {
    val still = rememberStill()
    val place by animateFloatAsState(span.ordinal.toFloat(), if (still) snap() else tween(420, easing = Travel), label = "pill")
    BoxWithConstraints(modifier.fillMaxWidth().height(Paper.Press)) {
        val each = (maxWidth - 8.dp) / 3
        Box(
            Modifier.offset { IntOffset(((each + 4.dp).toPx() * place).roundToInt(), 0) }
                .size(each, Paper.Press).background(PillGround, CircleShape),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Span.entries.forEach { s ->
                val ink by animateColorAsState(if (s == span) Paper.Ink else Paper.Grey, if (still) snap() else tween(220), label = "ink")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(s == span, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { if (s != span) onSpan(s) },
                    contentAlignment = Alignment.Center,
                ) { Text(s.label, style = SpanWord.copy(color = ink), maxLines = 1) }
            }
        }
    }
}

private val Name = Paper.Sub.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-.01f).em, color = Paper.Ink)
private val Figures = Paper.Cell.copy(fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = .04.em)
private val Footer = Paper.Sub.copy(fontSize = 12.sp, lineHeight = 17.sp)

/**
 * The watchlist and the holdings, each a list of symbols with their price and how far they have moved
 * today, by sign, and a way to add one and to remove each. Given [onChoose], a watchlist symbol is pressed to
 * show it on the card; the one shown ([chosen]) is marked.
 */
@Composable
fun MarketsEditor(
    watchlist: List<String>,
    holdings: List<Holding>,
    quotes: Map<String, Quote>,
    onAddWatch: (String) -> Unit,
    onRemoveWatch: (String) -> Unit,
    onAddHolding: (String, Double) -> Unit,
    onRemoveHolding: (String) -> Unit,
    chosen: String? = null,
    onChoose: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var watchInput by remember { mutableStateOf("") }
    var holdSymbol by remember { mutableStateOf("") }
    var holdShares by remember { mutableStateOf("") }

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Heading("watchlist", "delayed 20 min")
        watchlist.forEach { s ->
            SymbolRow(s, quotes[s], null, chosen = onChoose != null && s == chosen, onClick = onChoose?.let { choose -> { choose(s) } }) { onRemoveWatch(s) }
        }
        Row(Modifier.padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SymbolField(watchInput, { watchInput = it }, "Symbol, e.g. BHP.AX or AAPL", Modifier.weight(1f))
            WordAction("ADD", modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)) { onAddWatch(watchInput); watchInput = "" }
        }

        Heading("holdings", if (holdings.isEmpty()) "" else "valued in AUD")
        holdings.forEach { h -> SymbolRow(h.symbol, quotes[h.symbol], h.shares) { onRemoveHolding(h.symbol) } }
        Row(Modifier.padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SymbolField(holdSymbol, { holdSymbol = it }, "Symbol", Modifier.weight(1.3f))
            Spacer(Modifier.width(8.dp))
            SymbolField(holdShares, { holdShares = it.filter { c -> c.isDigit() || c == '.' } }, "Shares", Modifier.weight(1f), KeyboardType.Decimal)
            WordAction("ADD", modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)) {
                holdShares.toDoubleOrNull()?.takeIf { it > 0 }?.let { onAddHolding(holdSymbol, it); holdSymbol = ""; holdShares = "" }
            }
        }
        Text(
            "Prices from Yahoo Finance, delayed up to 20 minutes. US holdings are valued in AUD.",
            style = Footer, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 22.dp),
        )
    }
}

@Composable
private fun Heading(left: String, right: String) {
    CardHeader(left, right, Modifier.padding(start = 12.dp, end = 12.dp, top = 26.dp, bottom = 6.dp))
}

/** A symbol: its name, its price (and how many are held), how far it has moved today, and a cross to remove it. */
@Composable
private fun SymbolRow(symbol: String, quote: Quote?, shares: Double?, chosen: Boolean = false, onClick: (() -> Unit)? = null, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(Paper.Press)
            .clip(RoundedCornerShape(14.dp))
            .background(if (chosen) Paper.Ink.copy(alpha = .07f) else Color.Transparent)
            .then(if (onClick != null) Modifier.selectable(chosen, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label(symbol), style = Name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        quote?.let { q ->
            val held = shares?.let { "${if (it % 1.0 == 0.0) it.toLong() else it} × " }.orEmpty()
            Text(held + formatPrice(q.price), style = Figures, maxLines = 1)
            Text(formatPercent(q.changePercent), style = Figures, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(64.dp))
        }
        Box(
            Modifier.size(Paper.Press)
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = "Remove ${label(symbol)}" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(10.dp)) {
                drawLine(Paper.Grey, Offset.Zero, Offset(size.width, size.height), 1.5.dp.toPx(), StrokeCap.Round)
                drawLine(Paper.Grey, Offset(size.width, 0f), Offset(0f, size.height), 1.5.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** A field for a symbol or a number of shares: a pill on the well, as the search fields are. */
@Composable
private fun SymbolField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, type: KeyboardType = KeyboardType.Ascii) {
    Box(modifier.height(48.dp).clip(CircleShape).background(Paper.Well).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, style = SeekWords.copy(color = Paper.Grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = SeekWords,
            cursorBrush = SolidColor(Paper.Ink),
            keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
