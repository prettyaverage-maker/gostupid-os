package com.gostupid.launcher.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.GoTheme
import com.gostupid.launcher.finance.AUD_USD
import com.gostupid.launcher.finance.DaySeries
import com.gostupid.launcher.finance.Holding
import com.gostupid.launcher.finance.MarketsView
import com.gostupid.launcher.finance.Price
import com.gostupid.launcher.finance.Quote
import com.gostupid.launcher.finance.Showing
import com.gostupid.launcher.finance.Span
import com.gostupid.launcher.finance.Yahoo
import com.gostupid.launcher.finance.clockWords
import com.gostupid.launcher.finance.curveAt
import com.gostupid.launcher.finance.dayWords
import com.gostupid.launcher.finance.linePoints
import com.gostupid.launcher.finance.moveWords
import com.gostupid.launcher.finance.portfolioShowing
import com.gostupid.launcher.finance.readAt
import com.gostupid.launcher.finance.showing
import com.gostupid.launcher.finance.splitMoney
import com.gostupid.launcher.paper.Paper
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * Markets: the day's prices from the same chart the app already asks for, the card that draws them, its pull
 * to refresh, and reading its line back. The recorded answer is CBA.AX's day on Tuesday 15 December 2026,
 * fetched that evening, after the close.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MarketsTest {
    @get:Rule
    val compose = createComposeRule()

    private val sydney = ZoneId.of("Australia/Sydney")
    private val recorded = javaClass.classLoader!!.getResource("markets/chart-CBA.AX-1d-5m.json")!!.readText()
    private val cba by lazy { Yahoo.parseDay(recorded) }
    /** When the answer was fetched: 21:52 in Sydney, the market long shut. */
    private val evening = 1_797_314_770_000L
    private val open = 1_797_289_200_000L
    private val close = 1_797_311_520_000L

    // ---------- The day's prices ----------

    @Test
    fun readsTheRecordedDayStepByStepLeavingOutTheStepWithNoTrade() {
        assertEquals("CBA.AX", cba.symbol)
        assertEquals("AUD", cba.currency)
        assertEquals(167.61, cba.previousClose!!, 1e-9)
        // 75 five-minute steps from 10:00 to 16:10, one of them (16:05) with no trade.
        assertEquals(74, cba.prices.size)
        assertEquals("10:00", clockWords(cba.prices.first().at, sydney))
        assertEquals("16:10", clockWords(cba.prices.last().at, sydney))
        assertFalse(cba.prices.any { clockWords(it.at, sydney) == "16:05" })
        assertEquals(166.13, cba.prices.first().value, .001)
        assertEquals(164.77, cba.prices.last().value, .001)
        assertTrue(cba.prices.zipWithNext().all { (a, b) -> b.at > a.at })
    }

    @Test
    fun knowsWhenTheMarketIsShut() {
        assertEquals(open, cba.opens)
        assertEquals(close, cba.closes)
        assertFalse("the evening it was fetched", cba.trading(evening))
        assertTrue("mid-afternoon", cba.trading(open + 4 * 3_600_000L))
        assertFalse("before the bell", cba.trading(open - 1))
        // A shut market's answer is its last session, and it ends at the close.
        assertTrue(cba.prices.last().at <= close)
    }

    @Test
    fun aDayWithNoTradesYetHasNoPricesButIsStillADay() {
        val none = Yahoo.parseDay("""{"chart":{"result":[{"meta":{"currency":"AUD","symbol":"WES.AX","chartPreviousClose":70.5},
            "indicators":{"quote":[{}]}}],"error":null}}""")
        assertTrue(none.prices.isEmpty())
        assertEquals(70.5, none.previousClose!!, 0.0)
        assertNull(none.opens)
        val nulls = Yahoo.parseDay("""{"chart":{"result":[{"meta":{"currency":"USD","symbol":"AAPL","previousClose":280.0},
            "timestamp":[1797258600,1797258900],"indicators":{"quote":[{"close":[null,null]}]}}],"error":null}}""")
        assertTrue(nulls.prices.isEmpty())
        assertEquals(280.0, nulls.previousClose!!, 0.0)
    }

    @Test
    fun gapsAreLeftOutAndAMomentTwiceKeepsItsLaterPrice() {
        val day = Yahoo.parseDay("""{"chart":{"result":[{"meta":{"currency":"USD","symbol":"NVDA"},
            "timestamp":[100,400,700,1000,1000],"indicators":{"quote":[{"close":[150.5,null,151.25,152.0,152.5]}]}}],"error":null}}""")
        assertEquals(listOf(Price(100_000, 150.5), Price(700_000, 151.25), Price(1_000_000, 152.5)), day.prices)
        assertNull(day.previousClose)
    }

    @Test(expected = JSONException::class)
    fun anUnknownSymbolIsAnErrorNotAnEmptyDay() {
        Yahoo.parseDay("""{"chart":{"result":null,"error":{"code":"Not Found","description":"No data found, symbol may be delisted"}}}""")
    }

    @Test
    fun theSpansAreTailsOfTheOneDay() {
        assertEquals(74, Span.Day.tail(cba.prices).size)
        // From 12:10 and from 15:10, each less the step with no trade.
        val four = Span.Hours.tail(cba.prices)
        assertEquals(48, four.size)
        assertEquals("12:10", clockWords(four.first().at, sydney))
        val one = Span.Hour.tail(cba.prices)
        assertEquals(12, one.size)
        assertEquals("15:10", clockWords(one.first().at, sydney))
        assertEquals(cba.prices.last(), one.last())
        // A day shorter than the span is all of it, and there are always two to draw a line through.
        val short = listOf(Price(0, 1.0), Price(60_000, 2.0))
        assertEquals(short, Span.Hours.tail(short))
        assertEquals(short, Span.Hour.tail(listOf(Price(-7_200_000, 0.5)) + short))
        assertEquals(2, Span.Hour.tail(listOf(Price(0, 1.0), Price(7_200_000, 2.0))).size)
    }

    @Test
    fun eachSpanSaysWhatItCountsFrom() {
        val shown = showing("CBA.AX", null, cba)!!
        // The whole day is counted from the close the day before, as Yahoo itself counts it.
        val day = shown.read(Span.Day)
        assertEquals(164.77, day.value, .001)
        assertEquals(-2.84, day.change, .001)
        assertEquals(-1.694, day.percent, .001)
        assertEquals("−2.84 · 1.7%", moveWords(day.change, day.percent))
        // An hour and four hours are counted from their own first price.
        val hour = shown.read(Span.Hour)
        assertEquals(hour.value - Span.Hour.tail(cba.prices).first().value, hour.change, 1e-9)
        assertEquals(listOf("last hour", "last 4 hours", "today"), Span.entries.map { it.words(cba.prices.last().at, evening, sydney) })
    }

    @Test
    fun theDayIsCalledWhatItWasFromWhereYouAre() {
        val last = cba.prices.last().at
        val day = 86_400_000L
        assertEquals("today", dayWords(last, evening, sydney))
        assertEquals("yesterday", dayWords(last, evening + day, sydney))
        assertEquals("tuesday", dayWords(last, evening + 4 * day, sydney))
    }

    @Test
    fun readingBackIsContinuousInValueAndTime() {
        val prices = listOf(Price(0, 10.0), Price(60_000, 20.0), Price(120_000, 40.0))
        assertEquals(prices.first(), readAt(prices, 0f))
        assertEquals(prices.last(), readAt(prices, 1f))
        assertEquals(Price(30_000, 15.0), readAt(prices, .25f))
        assertEquals(Price(90_000, 30.0), readAt(prices, .75f))
        assertEquals("past the ends, the ends", prices.last(), readAt(prices, 1.4f))
        // On the recorded day, a finger a third of the way along reads a price between the two steps either side of it.
        val tail = Span.Day.tail(cba.prices)
        val third = readAt(tail, 1f / 3f)
        val i = ((tail.size - 1) / 3f).toInt()
        assertTrue(third.at in tail[i].at..tail[i + 1].at)
        assertTrue(third.value in minOf(tail[i].value, tail[i + 1].value)..maxOf(tail[i].value, tail[i + 1].value))
        // And the card says the value and the time there.
        val read = showing("CBA.AX", null, cba)!!.read(Span.Day, 0f)
        assertEquals("10:00", clockWords(read.at!!, sydney))
        assertEquals(166.13 - 167.61, read.change, .001)
    }

    @Test
    fun theLineGoesThroughEveryPriceAndTheDotSitsOnIt() {
        val points = linePoints(listOf(10.0, 30.0, 20.0, 40.0))
        assertEquals(listOf(0f, 1 / 3f, 2 / 3f, 1f), points.map { it.x })
        // The highest a tenth from the top, the lowest a tenth from the bottom.
        assertEquals(.1f, points[3].y, 1e-6f)
        assertEquals(.9f, points[0].y, 1e-6f)
        points.forEachIndexed { i, p -> assertEquals(p.x, curveAt(points, i.toFloat()).x, 1e-5f); assertEquals(p.y, curveAt(points, i.toFloat()).y, 1e-5f) }
        // A day that did not move is drawn across the middle.
        assertEquals(listOf(.5f, .5f), linePoints(listOf(5.0, 5.0)).map { it.y })
    }

    @Test
    fun thePortfolioDayIsEveryHoldingAtEachMomentInAud() {
        val quotes = mapOf(
            "CBA.AX" to Quote("CBA.AX", "CBA", 170.0, 168.0, "AUD"),
            "NVDA" to Quote("NVDA", "NVIDIA", 150.0, 148.0, "USD"),
            AUD_USD to Quote(AUD_USD, "AUD/USD", 0.65, 0.65, "USD"),
        )
        val holdings = listOf(Holding("CBA.AX", 10.0), Holding("NVDA", 13.0))
        val days = mapOf(
            "CBA.AX" to DaySeries("CBA.AX", "AUD", 168.0, listOf(Price(100, 169.0), Price(200, 170.0))),
            "NVDA" to DaySeries("NVDA", "USD", 148.0, listOf(Price(50, 149.0), Price(150, 150.0))),
        )
        val shown = portfolioShowing(holdings, quotes, days)!!
        // Before CBA's first price it counts at the close before; 13 x 149 / 0.65 = 2,980.
        assertEquals(listOf(Price(50, 4660.0), Price(100, 4670.0), Price(150, 4690.0), Price(200, 4700.0)), shown.prices.map { Price(it.at, Math.round(it.value * 100) / 100.0) })
        // It ends where the portfolio is, and its day is counted as the portfolio's day change.
        val day = shown.read(Span.Day)
        assertEquals(4700.0, day.value, 1e-6)
        assertEquals(60.0, day.change, 1e-6)
        assertEquals("A$", shown.prefix)
        // A holding whose day did not come: the portfolio, but no line made up without it.
        val missing = portfolioShowing(holdings, quotes, days - "NVDA")!!
        assertTrue(missing.prices.isEmpty())
        assertEquals(60.0, missing.read(Span.Day).change, 1e-6)
        assertNull(portfolioShowing(emptyList(), quotes, days))
    }

    @Test
    fun moneyIsSetWithItsCentsAndMovesBySign() {
        assertEquals("58,834" to ".75", splitMoney(58834.75))
        assertEquals("0" to ".05", splitMoney(.049))
        assertEquals("+1,204.60 · 2.1%", moveWords(1204.6, 2.1))
        assertEquals("−0.30 · 0.7%", moveWords(-.3, -.68))
        assertEquals("+0.00 · 0.0%", moveWords(-.001, -.0001))
        assertEquals("US$", showing("AAPL", Quote("AAPL", "Apple", 280.0, 279.0, "USD"), null)!!.prefix)
        assertEquals("an index is not money", "", showing("^AXJO", Quote("^AXJO", "ASX 200", 8800.0, 8700.0, "AUD"), null)!!.prefix)
    }

    // ---------- The card ----------

    private val quotes = listOf(
        Quote("CBA.AX", "CBA", 164.77, 167.61, "AUD"),
        Quote("BHP.AX", "BHP", 45.1, 44.6, "AUD"),
        Quote("AAPL", "Apple", 332.67, 338.65, "USD"),
        Quote("NVDA", "NVIDIA", 150.49, 149.3, "USD"),
        Quote(AUD_USD, "AUD/USD", 0.65, 0.65, "USD"),
    ).associateBy { it.symbol }

    private var refreshes = 0
    private var refreshing by mutableStateOf(false)

    @Composable
    private fun Markets(holdings: List<Holding> = emptyList(), message: String? = null) {
        var chosen by remember { mutableStateOf<String?>(null) }
        MarketsView(
            watchlist = listOf("CBA.AX", "BHP.AX", "AAPL", "NVDA"), holdings = holdings, quotes = quotes, days = mapOf("CBA.AX" to cba),
            message = message, refreshing = refreshing, onRefresh = { refreshes++; refreshing = true }, chosen = chosen, onChoose = { chosen = it },
            onAddWatch = {}, onRemoveWatch = {}, onAddHolding = { _, _ -> }, onRemoveHolding = {}, now = evening, zone = sydney,
        )
    }

    private fun show(holdings: List<Holding> = emptyList(), message: String? = null) = compose.setContent {
        GoTheme { Box(Modifier.fillMaxSize().background(Paper.Ground).padding(top = 24.dp)) { Markets(holdings, message) } }
    }

    private fun shot(name: String) = compose.onAllNodes(isRoot())[0].captureRoboImage("screenshots/$name.png")

    /** The portfolio at rest: its value, its day, the line of it and the spans; the watchlist under it. */
    @Test
    fun theCardAtRest() {
        show(holdings = listOf(Holding("CBA.AX", 80.0)))
        compose.onNodeWithText("PORTFOLIO").assertExists()
        compose.onNodeWithText("A$13,181").assertExists()
        compose.onNodeWithText("−227.20 · 1.7%").assertExists()
        compose.onNodeWithText("today").assertExists()
        shot("24-settings-markets")
    }

    @Test
    fun thePullFollowsTheFingerAndRefreshesOnce() {
        show(holdings = listOf(Holding("CBA.AX", 80.0)))
        compose.onNodeWithTag("markets-card").performTouchInput {
            down(Offset(width / 2f, 40.dp.toPx()))
            repeat(4) { moveBy(Offset(0f, 12.dp.toPx()), delayMillis = 16) }
        }
        // Part way: the card has come down with the finger, less, and the ring has wound up, not yet whole.
        assertEquals(0, refreshes)
        shot("24a-markets-pulling")
        compose.onNodeWithTag("markets-card").performTouchInput {
            repeat(4) { moveBy(Offset(0f, 12.dp.toPx()), delayMillis = 16) }
            moveBy(Offset(0f, -40.dp.toPx()), delayMillis = 16)
            moveBy(Offset(0f, 60.dp.toPx()), delayMillis = 16)
            up()
        }
        assertEquals(1, refreshes)
    }

    @Test
    fun readingBackTheLineDoesNotFightThePull() {
        show()
        val line = compose.onNodeWithTag("markets-line")
        line.performTouchInput { down(centerLeft) }
        // At the left end: the first price of the day and when it was.
        compose.onNodeWithText("10:00").assertExists()
        compose.onNodeWithText("A$166").assertExists()
        compose.onNodeWithText("−1.48 · 0.9%").assertExists()
        line.performTouchInput { repeat(10) { moveBy(Offset(width * .065f, 0f), delayMillis = 16) } }
        shot("24b-markets-reading")
        // Past the right end, the last price of the day.
        line.performTouchInput { moveTo(Offset(width + 40f, centerY), delayMillis = 16) }
        compose.onNodeWithText("16:10").assertExists()
        line.performTouchInput { up() }
        compose.onNodeWithText("today").assertExists()
        assertEquals("a sideways drag reads, it does not pull", 0, refreshes)
        // A drag down that starts on the line is a pull, and the reading goes.
        line.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 12.dp.toPx()), delayMillis = 16) }
            up()
        }
        assertEquals(1, refreshes)
        compose.onAllNodesWithText("16:10").assertCountEquals(0)
    }

    @Test
    fun theSpansAreTheLastHourTheLastFourAndTheDay() {
        show()
        compose.onNodeWithText("1H").performClick()
        compose.onNodeWithText("last hour").assertExists()
        shot("24c-markets-1h")
        compose.onNodeWithText("4H").performClick()
        compose.onNodeWithText("last 4 hours").assertExists()
        shot("24d-markets-4h")
        compose.onNodeWithText("1D").performClick()
        compose.onNodeWithText("today").assertExists()
        compose.onNodeWithText("−2.84 · 1.7%").assertExists()
        shot("24e-markets-1d")
    }

    @Test
    fun withoutHoldingsTheCardIsTheSymbolPressed() {
        show()
        compose.onNodeWithText("A$164").assertExists()
        // BHP has no day yet: its value and change, and no line made up for it.
        compose.onNodeWithText("BHP").performClick()
        compose.onNodeWithText("A$45").assertExists()
        compose.onNodeWithText("No prices for the day yet.").assertExists()
        compose.onAllNodesWithText("1H").assertCountEquals(0)
    }

    @Test
    fun aFailedRefreshSaysSoAndKeepsTheNumbers() {
        show(holdings = listOf(Holding("CBA.AX", 80.0)), message = "Couldn't refresh just now. These prices are from 16:12.")
        compose.onNodeWithText("Couldn't refresh just now. These prices are from 16:12.").assertExists()
        compose.onNodeWithText("A$13,181").assertExists()
    }
}
