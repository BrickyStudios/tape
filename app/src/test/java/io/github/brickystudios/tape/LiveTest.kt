package io.github.brickystudios.tape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class LiveTest {
    private fun at(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    // Friday 18.12.2026: NVDA closed at 141.22 (Thursday 137.77), after hours until 20:00 New York (2:00 Frankfurt)
    private val close = Quote("NVDA", 141.22, 137.77, at("2026-12-18T21:00:01Z"), "America/New_York", "USD")
    private val closeLine = listOf(137.9, 140.0, 141.22)
    private val fridayAfter = Ext(141.60, 141.22, at("2026-12-19T00:59:00Z"), pre = false)
    // Frankfurt's close on Friday at 22:00 was 132.18 €
    private fun frankfurt(price: Double, iso: String) = Quote("NVD.F", price, 132.18, at(iso), "Europe/Berlin", "EUR")
    private val twinLine = listOf(132.5, 133.1, 133.78)
    private val eurusd = 1.0704

    @Test fun `Monday 9 12 Frankfurt, before the pre-market, the German price is the current one`() {
        val twin = frankfurt(133.78, "2026-12-21T08:12:00Z") // 9:12 Frankfurt, shown about 15 minutes late
        val l = Live.of(close, closeLine, fridayAfter, twin, twinLine, eurusd, at("2026-12-21T08:27:00Z"))!!
        assertEquals(133.78 * eurusd, l.quote.price, 1e-9)
        assertEquals(141.22, l.quote.previousClose, 0.0) // the change is against Friday's US close
        assertEquals((133.78 * eurusd - 141.22) / 141.22 * 100, l.quote.change, 1e-9)
        assertEquals(twin.time, l.quote.time)
        assertNull(l.ext)
        assertEquals(twin, l.twin)
        assertEquals(close, l.close)
        // Frankfurt's line in dollars against the US close: it ends at the row's price, so it is coloured like the change tag
        val line = l.line!!
        assertEquals(3, line.size)
        assertEquals(l.quote.price, line.last(), 1e-9)
        assertEquals(132.5 * eurusd, line.first(), 1e-9)
    }

    @Test fun `the line goes the way the change tag goes, even when the euro moved over the weekend`() {
        // Frankfurt closed Friday at 135 €, so in euros it is down this morning; in dollars, after EURUSD rose, it is up
        val twin = Quote("NVD.F", 133.78, 135.0, at("2026-12-21T08:12:00Z"), "Europe/Berlin", "EUR")
        val l = Live.of(close, closeLine, fridayAfter, twin, listOf(134.9, 134.2, 133.78), eurusd, at("2026-12-21T08:27:00Z"))!!
        assertTrue(l.quote.change > 0)
        assertTrue(l.line!!.last() > l.quote.previousClose) // drawn green, like ▲ +1,4 %, not red
    }

    @Test fun `when the pre-market is newest, its own line is the row's line`() {
        val pre = Ext(143.50, 141.22, at("2026-12-21T12:55:00Z"), pre = true, line = listOf(142.0, 142.8, 143.50))
        val l = Live.of(close, closeLine, pre, frankfurt(134.44, "2026-12-21T12:40:00Z"), twinLine, eurusd, at("2026-12-21T12:56:00Z"))!!
        assertEquals(listOf(142.0, 142.8, 143.50), l.line) // in dollars, ends at the row's price
    }

    @Test fun `the depot's value and today's gain move with the German price`() {
        val l = Live.of(close, closeLine, fridayAfter, frankfurt(133.78, "2026-12-21T08:12:00Z"), twinLine, eurusd, at("2026-12-21T08:27:00Z"))!!
        val p = Portfolio.position("NVDA", listOf(Lot(1, "NVDA", 10.0, 120.0, "USD", 0)), mapOf("NVDA" to l.quote), "USD")!!
        assertEquals(10 * 133.78 * eurusd, p.value!!, 1e-9)
        assertEquals(10 * (133.78 * eurusd - 141.22), p.today!!, 1e-9)
    }

    @Test fun `13 55, both trade, the newer one wins`() {
        val pre = Ext(143.50, 141.22, at("2026-12-21T12:55:00Z"), pre = true) // 13:55 Frankfurt, 7:55 New York
        val twin = frankfurt(134.44, "2026-12-21T12:40:00Z") // 13:40, Frankfurt's 15 minutes behind
        val l = Live.of(close, closeLine, pre, twin, twinLine, eurusd, at("2026-12-21T12:56:00Z"))!!
        assertEquals(143.50, l.quote.price, 0.0)
        assertEquals(pre, l.ext)
        assertEquals(twin, l.twin) // Germany traded today, so its line is still the row's line
        assertEquals(133.78 * eurusd, l.line!!.last(), 1e-9)

        val later = frankfurt(134.60, "2026-12-21T12:56:00Z")
        val l2 = Live.of(close, closeLine, pre, later, twinLine, eurusd, at("2026-12-21T13:11:00Z"))!!
        assertEquals(134.60 * eurusd, l2.quote.price, 1e-9)
        assertNull(l2.ext)
    }

    @Test fun `evening after hours on the close's own day keep the close`() {
        val monday = Quote("MSFT", 337.86, 335.10, at("2026-12-21T21:00:01Z"), "America/New_York", "USD")
        val after = Ext(338.20, 337.86, at("2026-12-21T23:30:00Z"), pre = false) // 18:30 New York
        val twin = Quote("MSF.F", 314.0, 312.0, at("2026-12-21T20:59:00Z"), "Europe/Berlin", "EUR") // Frankfurt's last trade, before the US close
        assertNull(Live.of(monday, null, after, twin, null, eurusd, at("2026-12-21T23:45:00Z")))
    }

    @Test fun `weekend keeps Friday, Monday morning moves on`() {
        val fridayFrankfurt = frankfurt(132.18, "2026-12-18T20:59:00Z") // 21:59 Frankfurt, before the US close
        assertNull(Live.of(close, closeLine, fridayAfter, fridayFrankfurt, twinLine, eurusd, at("2026-12-19T12:00:00Z")))
        val monday = frankfurt(133.10, "2026-12-21T07:05:00Z") // 8:05 Frankfurt, 2:05 New York
        assertEquals(133.10 * eurusd, Live.of(close, closeLine, fridayAfter, monday, twinLine, eurusd, at("2026-12-21T07:20:00Z"))!!.quote.price, 1e-9)
    }

    @Test fun `without a German listing the morning keeps the close, the pre-market takes over at 10 00`() {
        val apple = Quote("AAPL", 254.10, 250.30, at("2026-12-18T21:00:01Z"), "America/New_York", "USD")
        val line = listOf(250.9, 252.0, 254.10)
        assertNull(Live.of(apple, line, Ext(254.30, 254.10, at("2026-12-19T00:58:00Z"), pre = false), null, null, eurusd, at("2026-12-21T08:30:00Z")))
        val pre = Ext(256.00, 254.10, at("2026-12-21T12:55:00Z"), pre = true)
        val l = Live.of(apple, line, pre, null, null, null, at("2026-12-21T13:00:00Z"))!!
        assertEquals(256.00, l.quote.price, 0.0)
        assertEquals(254.10, l.quote.previousClose, 0.0)
        assertNull(l.twin)
        // Friday's line as before, against Thursday's close, scaled so Friday's close is the base
        assertEquals((254.10 - 250.30) / 250.30, (l.line!!.last() - 254.10) / 254.10, 1e-12)
    }

    @Test fun `no exchange rate, no German price`() {
        assertNull(Live.of(close, closeLine, fridayAfter, frankfurt(133.78, "2026-12-21T08:12:00Z"), twinLine, null, at("2026-12-21T08:27:00Z")))
    }

    @Test fun `during the US session the row stays as it is`() {
        val twin = frankfurt(134.90, "2026-12-21T14:30:00Z")
        val pre = Ext(143.80, 141.22, at("2026-12-21T14:29:00Z"), pre = true)
        assertNull(Live.of(close, closeLine, pre, twin, twinLine, eurusd, at("2026-12-21T14:45:00Z"))) // 9:45 New York
    }

    @Test fun `only US stocks in dollars`() {
        assertTrue(Live.us(close))
        assertFalse(Live.us(Quote("SAP.DE", 230.0, 228.0, 0, "Europe/Berlin", "EUR")))
        assertFalse(Live.us(Quote("ES=F", 6900.0, 6880.0, 0, "America/Chicago", "USD")))
    }

    @Test fun `German listing by short name, then full name, then symbol`() {
        assertEquals("NVIDIA", Live.shortName("NVIDIA Corporation"))
        assertEquals("Amazon", Live.shortName("Amazon.com, Inc."))
        assertEquals("Tesla", Live.shortName("Tesla, Inc."))
        assertEquals("Meta Platforms", Live.shortName("Meta Platforms, Inc."))
        assertEquals("Coca-Cola", Live.shortName("Coca-Cola Company (The)"))
        assertEquals(listOf("Apple", "Apple Inc.", "AAPL"), Live.queries(Favorite("AAPL", "Apple Inc.")))
        assertEquals(listOf("MSFT"), Live.queries(Favorite("MSFT", "MSFT")))
        val answer = """{"quotes":[{"symbol":"NVDA","exchange":"NMS","quoteType":"EQUITY"},{"symbol":"NVDX","exchange":"BTS","quoteType":"ETF"},
            {"symbol":"NVD.DE","exchange":"GER","quoteType":"EQUITY"},{"symbol":"NVD.F","exchange":"FRA","quoteType":"EQUITY"}]}"""
        assertEquals("NVD.F", Live.german(answer))
        assertNull(Live.german("""{"quotes":[{"symbol":"AAPL","exchange":"NMS","quoteType":"EQUITY"}]}"""))
        assertNull(Live.german("{}"))
        assertEquals(listOf("NVD.F", "NVD.SG"), Live.listings("NVD.F"))
    }

    @Test fun `the fresher of Frankfurt and Stuttgart, and only a price near the US one`() {
        val now = at("2026-12-21T09:00:00Z")
        val f = frankfurt(133.78, "2026-12-21T08:12:00Z")
        val sg = Quote("NVD.SG", 133.90, 132.18, at("2026-12-21T08:40:00Z"), "Europe/Berlin", "EUR")
        assertEquals(sg, Live.pick("NVD.F", mapOf("NVD.F" to f, "NVD.SG" to sg))) // Frankfurt's last trade is older
        assertEquals(f, Live.pick("NVD.F", mapOf("NVD.F" to f, "NVD.SG" to sg.copy(time = f.time)))) // a tie goes to Frankfurt
        assertEquals(f, Live.pick("NVD.F", mapOf("NVD.F" to f)))
        assertNull(Live.pick("NVD.F", emptyMap()))

        assertTrue(Live.plausible(f, close, eurusd)) // 143.20 $ against 141.22 $
        assertFalse(Live.plausible(f.copy(price = 30.0), close, eurusd)) // another share class
        assertFalse(Live.plausible(null, close, eurusd))
        assertNotNull(Live.of(close, null, null, f, null, eurusd, now))
    }
}
