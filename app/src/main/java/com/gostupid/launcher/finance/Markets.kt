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
import java.util.Locale
import kotlin.math.abs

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

object Yahoo {
    private const val AGENT = "Mozilla/5.0 (Linux; Android 15) GoStupid"

    suspend fun quotes(symbols: Collection<String>): Map<String, Quote> = coroutineScope {
        symbols.distinct().map { s -> async { runCatching { quote(s) }.getOrNull() } }.awaitAll().filterNotNull().associateBy { it.symbol }
    }

    suspend fun quote(symbol: String): Quote = parseChart(
        get("https://query1.finance.yahoo.com/v8/finance/chart/${URLEncoder.encode(symbol, "UTF-8")}?range=1d&interval=1d")
    )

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

    val quotesAge get() = System.currentTimeMillis() - prefs.getLong("quotes_at", 0)
    val headlinesAge get() = System.currentTimeMillis() - prefs.getLong("headlines_at", 0)

    /** Every symbol the lock screen needs: indices, watchlist, holdings and the AUD/USD rate. */
    val allSymbols get() = (indexNames.keys + watchlist + holdings.map { it.symbol } + AUD_USD).distinct()

    /** Fetches fresh prices (and news every 15 minutes); keeps the old ones if offline. */
    suspend fun refresh(force: Boolean = false) {
        if (force || quotesAge > 5 * 60_000) {
            val fresh = Yahoo.quotes(allSymbols)
            if (fresh.isNotEmpty()) quotes = quotes + fresh
        }
        if (force || headlinesAge > 15 * 60_000) {
            runCatching { Yahoo.headlines(indexNames.keys) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { headlines = it }
        }
    }
}
