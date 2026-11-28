package com.gostupid.launcher.lock

import androidx.test.core.app.ApplicationProvider
import com.gostupid.launcher.finance.AUD_USD
import com.gostupid.launcher.finance.Holding
import com.gostupid.launcher.finance.MarketsStore
import com.gostupid.launcher.finance.Quote
import com.gostupid.launcher.finance.Yahoo
import com.gostupid.launcher.finance.formatMoney
import com.gostupid.launcher.finance.formatPercent
import com.gostupid.launcher.finance.formatPrice
import com.gostupid.launcher.finance.label
import com.gostupid.launcher.finance.portfolio
import com.gostupid.launcher.system.Security
import com.gostupid.launcher.system.Wifi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsLockLogicTest {

    @Test
    fun parsesYahooChart() {
        val body = """{"chart":{"result":[{"meta":{"currency":"AUD","symbol":"CBA.AX","regularMarketPrice":169.29,
            "chartPreviousClose":169.99,"shortName":"CWLTH BANK FPO [CBA]"}}],"error":null}}"""
        val q = Yahoo.parseChart(body)
        assertEquals("CBA.AX", q.symbol)
        assertEquals("AUD", q.currency)
        assertEquals(-0.70, q.change, 1e-9)
        assertEquals("−0.4%", formatPercent(q.changePercent))
    }

    @Test
    fun parsesHeadlinesWithAndWithoutCdata() {
        val rss = """<rss><channel><title>Yahoo! Finance: ^AXJO News</title>
            <item><title>ASX hits record &amp; miners rally</title></item>
            <item><title><![CDATA[Fed holds rates steady]]></title></item>
            <item><title>ASX hits record &amp; miners rally</title></item></channel></rss>"""
        assertEquals(listOf("ASX hits record & miners rally", "Fed holds rates steady"), Yahoo.parseHeadlines(rss))
    }

    @Test
    fun valuesPortfolioInAud() {
        val quotes = mapOf(
            "CBA.AX" to Quote("CBA.AX", "CBA", 170.0, 168.0, "AUD"),
            "NVDA" to Quote("NVDA", "NVIDIA", 150.0, 148.0, "USD"),
            AUD_USD to Quote(AUD_USD, "AUD/USD", 0.65, 0.65, "USD"),
        )
        val p = portfolio(listOf(Holding("CBA.AX", 10.0), Holding("NVDA", 13.0), Holding("MISSING", 5.0)), quotes)!!
        // 10 × 170 = 1,700 AUD; 13 × 150 / 0.65 = 3,000 AUD
        assertEquals(4700.0, p.value, 1e-6)
        // 10 × 2 = 20 AUD; 13 × 2 / 0.65 = 40 AUD
        assertEquals(60.0, p.dayChange, 1e-6)
        assertEquals("A$4,700", formatMoney(p.value))
        assertNull(portfolio(emptyList(), quotes))
    }

    @Test
    fun formatsLabelsAndPrices() {
        assertEquals("ASX 200", label("^AXJO"))
        assertEquals("BHP", label("BHP.AX"))
        assertEquals("AAPL", label("AAPL"))
        assertEquals("8,833.6", formatPrice(8833.6))
        assertEquals("169.29", formatPrice(169.29))
        assertEquals("+1.6%", formatPercent(1.597))
    }

    @Test
    fun detectsWifiSecurity() {
        assertEquals(Security.Wpa, Wifi.securityOf("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
        assertEquals(Security.Wpa, Wifi.securityOf("[WPA2-PSK-CCMP][RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals(Security.Wpa3, Wifi.securityOf("[RSN-SAE-CCMP][ESS]"))
        assertEquals(Security.Enterprise, Wifi.securityOf("[WPA2-EAP-CCMP][ESS]"))
        assertEquals(Security.Open, Wifi.securityOf("[ESS]"))
    }

    @Test
    fun parsesWeather() {
        val w = WeatherSource.parse("""{"current":{"time":"2026-11-28T14:00","temperature_2m":23.6,"weather_code":2}}""")
        assertEquals(24, w.celsius)
        assertEquals("Partly cloudy", w.label)
        assertEquals("Rain", weatherLabel(63))
    }

    @Test
    fun storesWatchlistHoldingsAndQuotes() {
        val store = MarketsStore(ApplicationProvider.getApplicationContext())
        assertEquals(listOf("CBA.AX", "BHP.AX", "AAPL", "NVDA"), store.watchlist)
        store.watchlist = listOf("WES.AX", "MSFT")
        store.holdings = listOf(Holding("WES.AX", 12.5))
        store.quotes = mapOf("MSFT" to Quote("MSFT", "Microsoft", 500.0, 495.0, "USD"))
        val again = MarketsStore(ApplicationProvider.getApplicationContext())
        assertEquals(listOf("WES.AX", "MSFT"), again.watchlist)
        assertEquals(listOf(Holding("WES.AX", 12.5)), again.holdings)
        assertEquals(500.0, again.quotes["MSFT"]!!.price, 0.0)
        assertEquals(listOf("^AXJO", "^GSPC", "^IXIC", "WES.AX", "MSFT", AUD_USD), again.allSymbols)
    }
}
