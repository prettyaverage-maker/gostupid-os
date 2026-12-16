package com.gostupid.launcher.finance

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

data class Quote(val symbol: String, val name: String, val price: Double, val previousClose: Double, val currency: String) {
    val change get() = price - previousClose
    val changePercent get() = if (previousClose == 0.0) 0.0 else change / previousClose * 100
}

data class Holding(val symbol: String, val shares: Double)

data class Portfolio(val value: Double, val dayChange: Double) {
    val dayChangePercent get() = if (value - dayChange == 0.0) 0.0 else dayChange / (value - dayChange) * 100
}

const val AUD_USD = "AUDUSD=X"

val indexNames = linkedMapOf("^AXJO" to "ASX 200", "^GSPC" to "S&P 500", "^IXIC" to "NASDAQ")

/** Short label for a symbol: indices get their name, ASX shares drop the ".AX". */
fun label(symbol: String): String = indexNames[symbol] ?: symbol.removeSuffix(".AX")

/** Values everything in AUD; US-dollar holdings are converted at the AUD/USD rate. */
fun portfolio(holdings: List<Holding>, quotes: Map<String, Quote>): Portfolio? {
    if (holdings.isEmpty()) return null
    val usdPerAud = quotes[AUD_USD]?.price
    var value = 0.0
    var change = 0.0
    for (h in holdings) {
        val q = quotes[h.symbol] ?: continue
        val toAud = when (q.currency) {
            "AUD" -> 1.0
            "USD" -> usdPerAud?.let { 1 / it } ?: continue
            else -> continue
        }
        value += h.shares * q.price * toAud
        change += h.shares * q.change * toAud
    }
    return Portfolio(value, change)
}

fun formatPrice(value: Double): String = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = if (value >= 1000) 1 else 2
    maximumFractionDigits = if (value >= 1000) 1 else 2
}.format(value)

fun formatPercent(value: Double): String = "${if (value >= 0) "+" else "−"}${"%.1f".format(Locale.US, abs(value))}%"

fun formatMoney(value: Double): String =
    "${if (value < 0) "−" else ""}A$${NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 }.format(abs(value))}"

/** [value] as money with its cents split off, as the card sets them: "58,834" and ".75". */
fun splitMoney(value: Double): Pair<String, String> {
    val text = NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(value)
    return text.substringBeforeLast('.') to "." + text.substringAfterLast('.')
}

/** How far a value has moved, by sign and never by colour: "+1,204.60 · 2.1%", "−2.84 · 1.7%". */
fun moveWords(change: Double, percent: Double): String {
    val amount = NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(abs(change))
    return "${if (change < 0 && amount != "0.00") "−" else "+"}$amount · ${"%.1f".format(Locale.US, abs(percent))}%"
}

/** A price at a moment, [at] in milliseconds since 1970. */
data class Price(val at: Long, val value: Double)

/**
 * A day of one symbol's prices from the chart: its currency, what it closed at the day before, its prices in
 * time order, and the regular session's hours when the answer gives them.
 */
data class DaySeries(
    val symbol: String,
    val currency: String,
    val previousClose: Double?,
    val prices: List<Price>,
    val opens: Long? = null,
    val closes: Long? = null,
) {
    /** Whether the regular session is on at [now]. */
    fun trading(now: Long): Boolean = opens != null && closes != null && now >= opens && now < closes
}

/** How much of the day the line shows: the last hour of it, the last four, or all of it. */
enum class Span(val label: String, val hours: Int) {
    Hour("1H", 1), Hours("4H", 4), Day("1D", 24);

    /** The tail of [prices] this covers: from this long before the last price on, and never fewer than two. */
    fun tail(prices: List<Price>): List<Price> {
        if (this == Day || prices.size < 2) return prices
        val from = prices.last().at - hours * 3_600_000L
        val start = prices.indexOfFirst { it.at >= from }.coerceIn(0, prices.size - 2)
        return prices.subList(start, prices.size)
    }

    /** What the card says it is showing, when nobody is reading the line back. [last] is when the last price was. */
    fun words(last: Long?, now: Long, zone: ZoneId): String = when (this) {
        Hour -> "last hour"
        Hours -> "last 4 hours"
        Day -> if (last == null) "today" else dayWords(last, now, zone)
    }
}

/** "today", "yesterday", or the weekday, for the day of [at] as seen from [now]. */
fun dayWords(at: Long, now: Long, zone: ZoneId): String {
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (day) {
        today -> "today"
        today.minusDays(1) -> "yesterday"
        else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase()
    }
}

/** "14:05", in [zone]. */
fun clockWords(at: Long, zone: ZoneId): String = DateTimeFormatter.ofPattern("HH:mm", Locale.US).format(Instant.ofEpochMilli(at).atZone(zone))

/**
 * What the line says [fraction] of the way along it, 0 its first price and 1 its last: the price and the
 * moment, in proportion between the two readings either side. The prices are evenly spaced along the line,
 * as they are drawn, so this is continuous: no reading jumps to the next.
 */
fun readAt(prices: List<Price>, fraction: Float): Price {
    if (prices.size < 2) return prices.first()
    val u = fraction.coerceIn(0f, 1f) * (prices.size - 1)
    val lo = floor(u).toInt().coerceAtMost(prices.size - 2)
    val t = u - lo
    val a = prices[lo]
    val b = prices[lo + 1]
    return Price(a.at + ((b.at - a.at) * t).roundToLong(), a.value + (b.value - a.value) * t)
}

/**
 * What the markets card shows: what it is ([title]), the money it is in ([prefix], "A$", or nothing for an
 * index), its latest value and the close the day before, and the day's prices when they are known.
 */
data class Showing(val title: String, val prefix: String, val latest: Double, val previousClose: Double, val prices: List<Price> = emptyList()) {
    /** The value, and its change from where [span] starts: from the day before's close for the whole day, else the span's first price. */
    fun read(span: Span, fraction: Float? = null): Reading {
        val tail = span.tail(prices)
        val start = if (span == Span.Day || tail.isEmpty()) previousClose else tail.first().value
        val point = when {
            tail.isEmpty() -> null
            fraction == null -> tail.last()
            else -> readAt(tail, fraction)
        }
        val value = point?.value ?: latest
        val change = value - start
        return Reading(value, change, if (start == 0.0) 0.0 else change / start * 100, point?.at)
    }
}

/** What the card says at a moment: the [value], how far it has come, and when ([at]) if it is from the line. */
data class Reading(val value: Double, val change: Double, val percent: Double, val at: Long?)

/** One symbol on the card: its quote, and its day if there is one. */
fun showing(symbol: String, quote: Quote?, day: DaySeries?): Showing? {
    val latest = quote?.price ?: day?.prices?.lastOrNull()?.value ?: return null
    val previous = quote?.previousClose ?: day?.previousClose ?: latest
    val prefix = when {
        symbol.startsWith("^") -> ""
        else -> when (quote?.currency ?: day?.currency) { "AUD" -> "A$"; "USD" -> "US$"; else -> "" }
    }
    return Showing(label(symbol), prefix, latest, previous, day?.prices.orEmpty())
}

/**
 * The portfolio on the card, in AUD as [portfolio] values it, with its day when every holding it counts has
 * one: at each moment any of them has a price, the sum of what each was worth then (its latest price by that
 * moment, or the day before's close before its first). A holding whose day has no prices yet counts at its
 * quote. If a counted holding's day did not load, there is no line: a line without it would be a made-up one.
 */
fun portfolioShowing(holdings: List<Holding>, quotes: Map<String, Quote>, days: Map<String, DaySeries>): Showing? {
    val total = portfolio(holdings, quotes) ?: return null
    val usdPerAud = quotes[AUD_USD]?.price
    class Part(val shares: Double, val quote: Quote, val toAud: Double, val day: DaySeries?)
    val parts = holdings.mapNotNull { h ->
        val q = quotes[h.symbol] ?: return@mapNotNull null
        val toAud = when (q.currency) {
            "AUD" -> 1.0
            "USD" -> usdPerAud?.let { 1 / it } ?: return@mapNotNull null
            else -> return@mapNotNull null
        }
        Part(h.shares, q, toAud, days[h.symbol])
    }
    val previous = total.value - total.dayChange
    val showing = Showing("portfolio", "A$", total.value, previous)
    if (parts.isEmpty() || parts.any { it.day == null }) return showing
    val moments = parts.flatMap { part -> part.day!!.prices.map { it.at } }.distinct().sorted()
    val seen = IntArray(parts.size) { -1 }
    val prices = moments.map { at ->
        var sum = 0.0
        parts.forEachIndexed { i, part ->
            val own = part.day!!.prices
            while (seen[i] + 1 < own.size && own[seen[i] + 1].at <= at) seen[i]++
            val price = when {
                own.isEmpty() -> part.quote.price
                seen[i] < 0 -> part.quote.previousClose
                else -> own[seen[i]].value
            }
            sum += part.shares * price * part.toAud
        }
        Price(at, sum)
    }
    return showing.copy(prices = prices)
}

object Yahoo {
    private const val AGENT = "Mozilla/5.0 (Linux; Android 15) GoStupid"

    suspend fun quotes(symbols: Collection<String>): Map<String, Quote> = coroutineScope {
        symbols.distinct().map { s -> async { runCatching { quote(s) }.getOrNull() } }.awaitAll().filterNotNull().associateBy { it.symbol }
    }

    suspend fun quote(symbol: String): Quote = parseChart(
        get("https://query1.finance.yahoo.com/v8/finance/chart/${URLEncoder.encode(symbol, "UTF-8")}?range=1d&interval=1d")
    )

    /** [symbol]'s day so far, in five-minute steps: the same chart, asked for the day's prices. */
    suspend fun day(symbol: String): DaySeries = parseDay(
        get("https://query1.finance.yahoo.com/v8/finance/chart/${URLEncoder.encode(symbol, "UTF-8")}?range=1d&interval=5m")
    )

    /** The days of [symbols] that came; any that did not are left out. */
    suspend fun days(symbols: Collection<String>): Map<String, DaySeries> = coroutineScope {
        symbols.distinct().map { s -> async { runCatching { s to day(s) }.getOrNull() } }.awaitAll().filterNotNull().toMap()
    }

    suspend fun headlines(symbols: Collection<String>): List<String> {
        val s = symbols.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
        return parseHeadlines(get("https://feeds.finance.yahoo.com/rss/2.0/headline?s=$s&region=AU&lang=en-AU"))
    }

    fun parseChart(body: String): Quote {
        val meta = JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta")
        val price = meta.getDouble("regularMarketPrice")
        return Quote(
            symbol = meta.getString("symbol"),
            name = meta.optString("shortName").ifBlank { meta.getString("symbol") },
            price = price,
            previousClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price)),
            currency = meta.optString("currency"),
        )
    }

    /**
     * A day's prices from the chart. A step with no trade is null there and is left out; a symbol with no
     * prices yet (a market not open since) has none; a closed market's answer is its last session. An answer
     * that is not a chart (an unknown symbol) is an error.
     */
    fun parseDay(body: String): DaySeries {
        val result = JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
        val meta = result.getJSONObject("meta")
        val times = result.optJSONArray("timestamp")
        val closes = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
        val prices = ArrayList<Price>()
        if (times != null && closes != null) for (i in 0 until minOf(times.length(), closes.length())) {
            val value = if (closes.isNull(i)) Double.NaN else closes.optDouble(i)
            if (value.isNaN() || value <= 0.0) continue
            val at = times.optLong(i) * 1000
            when {
                prices.isEmpty() || at > prices.last().at -> prices += Price(at, value)
                // The same moment twice: the later answer is the newer price.
                at == prices.last().at -> prices[prices.lastIndex] = Price(at, value)
            }
        }
        val regular = meta.optJSONObject("currentTradingPeriod")?.optJSONObject("regular")
        return DaySeries(
            symbol = meta.getString("symbol"),
            currency = meta.optString("currency"),
            previousClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose")).takeIf { !it.isNaN() },
            prices = prices,
            opens = regular?.optLong("start")?.takeIf { it > 0 }?.times(1000),
            closes = regular?.optLong("end")?.takeIf { it > 0 }?.times(1000),
        )
    }

    fun parseHeadlines(rss: String): List<String> =
        Regex("<item>.*?<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", RegexOption.DOT_MATCHES_ALL)
            .findAll(rss).map { unescape(it.groupValues[1].trim()) }.filter { it.isNotBlank() }.distinct().take(8).toList()

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", AGENT)
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }
}

/** Watchlist, holdings and the last fetched prices, kept on the phone. */
class MarketsStore(context: Context) {
    private val prefs = context.getSharedPreferences("markets", Context.MODE_PRIVATE)

    var watchlist: List<String>
        get() = prefs.getString("watchlist", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("CBA.AX", "BHP.AX", "AAPL", "NVDA")
        set(value) = prefs.edit().putString("watchlist", value.joinToString(",")).apply()

    var holdings: List<Holding>
        get() = prefs.getString("holdings", null)?.let { raw ->
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Holding(o.getString("symbol"), o.getDouble("shares")) } }
        }.orEmpty()
        set(value) = prefs.edit().putString("holdings", JSONArray(value.map { JSONObject().put("symbol", it.symbol).put("shares", it.shares) }).toString()).apply()

    var quotes: Map<String, Quote>
        get() = prefs.getString("quotes", null)?.let { raw ->
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { k ->
                o.getJSONObject(k).let { q -> Quote(k, q.getString("name"), q.getDouble("price"), q.getDouble("prev"), q.getString("cur")) }
            }
        }.orEmpty()
        set(value) {
            val o = JSONObject()
            value.forEach { (k, q) -> o.put(k, JSONObject().put("name", q.name).put("price", q.price).put("prev", q.previousClose).put("cur", q.currency)) }
            prefs.edit().putString("quotes", o.toString()).putLong("quotes_at", System.currentTimeMillis()).apply()
        }

    var headlines: List<String>
        get() = prefs.getString("headlines", null)?.split("\n")?.filter { it.isNotBlank() }.orEmpty()
        set(value) = prefs.edit().putString("headlines", value.joinToString("\n")).putLong("headlines_at", System.currentTimeMillis()).apply()

    /** When the prices were last fetched, in milliseconds since 1970; 0 if never. */
    val quotesAt get() = prefs.getLong("quotes_at", 0)
    val quotesAge get() = System.currentTimeMillis() - quotesAt
    val headlinesAge get() = System.currentTimeMillis() - prefs.getLong("headlines_at", 0)

    /** Every symbol the lock screen needs: indices, watchlist, holdings and the AUD/USD rate. */
    val allSymbols get() = (indexNames.keys + watchlist + holdings.map { it.symbol } + AUD_USD).distinct()

    /**
     * Fetches fresh prices (and news every 15 minutes); keeps the old ones if offline. False if it asked for
     * prices and none came.
     */
    suspend fun refresh(force: Boolean = false): Boolean {
        var fetched = true
        if (force || quotesAge > 5 * 60_000) {
            val fresh = Yahoo.quotes(allSymbols)
            if (fresh.isNotEmpty()) quotes = quotes + fresh else fetched = false
        }
        if (force || headlinesAge > 15 * 60_000) {
            runCatching { Yahoo.headlines(indexNames.keys) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { headlines = it }
        }
        return fetched
    }
}

/** The days fetched while the app has been running, by symbol, and when: a failed refresh keeps the last ones. */
object Days {
    var known: Map<String, DaySeries> = emptyMap()
    var at = 0L
}
