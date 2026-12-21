package io.github.brickystudios.tape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class PortfolioTest {
    private val day = 24 * HOUR
    private fun lot(id: Long, symbol: String, shares: Double, price: Double, currency: String = "USD") = Lot(id, symbol, shares, price, currency, id * day)
    private fun q(symbol: String, price: Double, previous: Double = price, currency: String = "USD") = Quote(symbol, price, previous, 0, "UTC", currency)
    private fun map(vararg qs: Quote) = qs.associateBy { it.symbol }

    @Test fun `two buys at different prices average their cost`() {
        val lots = listOf(lot(1, "AAPL", 10.0, 100.0), lot(2, "AAPL", 10.0, 120.0))
        val p = Portfolio.position("AAPL", lots, map(q("AAPL", 130.0, 125.0)), "USD")!!
        assertEquals(20.0, p.shares, 1e-9)
        assertEquals(110.0, p.avg!!, 1e-9)
        assertEquals(2200.0, p.cost!!, 1e-9)
        assertEquals(2600.0, p.value!!, 1e-9)
        assertEquals(400.0, p.gain!!, 1e-9)
        assertEquals(18.1818, p.gainPct!!, 1e-4)
        assertEquals(100.0, p.today!!, 1e-9) // 20 × (130 − 125)
        assertEquals(0.0, p.realized!!, 1e-9)
    }

    @Test fun `a partial sale books its gain at the average price and keeps the average`() {
        val lots = listOf(lot(1, "AAPL", 10.0, 100.0), lot(2, "AAPL", 10.0, 120.0), lot(3, "AAPL", -5.0, 140.0))
        val p = Portfolio.position("AAPL", lots, map(q("AAPL", 130.0)), "USD")!!
        assertEquals(15.0, p.shares, 1e-9)
        assertEquals(110.0, p.avg!!, 1e-9)
        assertEquals(1650.0, p.cost!!, 1e-9)
        assertEquals(150.0, p.realized!!, 1e-9) // 5 × (140 − 110)
    }

    @Test fun `a full sale closes the position and keeps what it booked`() {
        val lots = listOf(lot(1, "MSFT", 0.1, 400.0), lot(2, "MSFT", 0.2, 400.0), lot(3, "MSFT", -0.3, 500.0))
        val p = Portfolio.position("MSFT", lots, map(q("MSFT", 450.0)), "USD")!!
        assertEquals(0.0, p.shares, 0.0)
        assertNull(p.avg)
        assertEquals(0.0, p.cost!!, 0.0)
        assertEquals(0.0, p.value!!, 0.0)
        assertEquals(30.0, p.realized!!, 1e-9) // 0.3 × (500 − 400)
        assertEquals(0.0, Portfolio.shares("MSFT", lots), 0.0)
    }

    @Test fun `a sale never sells more than is held and lots count by date`() {
        // entered later but dated first: the sale comes before the buy and sells nothing
        val lots = listOf(Lot(2, "AAPL", 10.0, 100.0, "USD", 2 * day), Lot(1, "AAPL", -4.0, 90.0, "USD", day), lot(3, "AAPL", -30.0, 110.0))
        val p = Portfolio.position("AAPL", lots, map(q("AAPL", 120.0)), "USD")!!
        assertEquals(0.0, p.shares, 0.0)
        assertEquals(100.0, p.realized!!, 1e-9) // only the 10 held, at 110 − 100
    }

    @Test fun `mixed currencies sum in the home currency with weights`() {
        val quotes = map(q("AAPL", 100.0, 98.0), q("SAP.DE", 200.0, currency = "EUR"), q("USDEUR=X", 0.9, currency = "EUR"))
        val lots = listOf(lot(1, "AAPL", 10.0, 90.0), lot(2, "SAP.DE", 5.0, 180.0, "EUR"))
        val ps = Portfolio.positions(lots, quotes, "EUR")
        assertEquals(listOf("SAP.DE", "AAPL"), ps.map { it.symbol })
        val aapl = ps.first { it.symbol == "AAPL" }
        assertEquals(90.0, aapl.avg!!, 1e-9) // in dollars, the stock's own currency
        assertEquals(810.0, aapl.cost!!, 1e-9)
        assertEquals(900.0, aapl.value!!, 1e-9)
        assertEquals(18.0, aapl.today!!, 1e-9) // 10 × 2 $ × 0.9
        assertEquals(900.0 / 1900, aapl.weight!!, 1e-9)
        val s = Portfolio.summary(ps)
        assertEquals(1900.0, s.value, 1e-9)
        assertEquals(1710.0, s.cost, 1e-9)
        assertEquals(190.0, s.gain, 1e-9)
        assertEquals(18.0 / 1882 * 100, s.todayPct!!, 1e-9)
    }

    @Test fun `a lot entered in the home currency converts at today's rate`() {
        val quotes = map(q("MSFT", 400.0), q("USDEUR=X", 0.9, currency = "EUR"))
        val p = Portfolio.position("MSFT", listOf(lot(1, "MSFT", 1.0, 360.0, "EUR")), quotes, "EUR")!!
        assertEquals(400.0, p.avg!!, 1e-9)
        assertEquals(360.0, p.cost!!, 1e-9)
        assertEquals(0.0, p.gain!!, 1e-9)
    }

    @Test fun `pence are a hundredth of a pound`() {
        val quotes = map(q("VOD.L", 75.0, 74.0, "GBp"), q("GBPEUR=X", 1.2, currency = "EUR"))
        val p = Portfolio.position("VOD.L", listOf(lot(1, "VOD.L", 100.0, 70.0, "GBp")), quotes, "EUR")!!
        assertEquals(70.0, p.avg!!, 1e-9)
        assertEquals(84.0, p.cost!!, 1e-9)
        assertEquals(90.0, p.value!!, 1e-9)
        assertEquals(1.2, p.today!!, 1e-9)
        assertEquals(0.01, Portfolio.rate("GBp", "GBP", emptyMap())!!, 1e-12)
        assertEquals(listOf("GBPEUR=X", "USDEUR=X"), Portfolio.fxSymbols(listOf("GBp", "USD", "EUR", "GBP", ""), "EUR"))
    }

    @Test fun `the reverse pair gives the rate too`() {
        assertEquals(1 / 1.1, Portfolio.rate("USD", "EUR", map(q("EURUSD=X", 1.1)))!!, 1e-12)
        assertNull(Portfolio.rate("JPY", "EUR", map(q("EURUSD=X", 1.1))))
    }

    @Test fun `without a price or rate the money waits and the shares still count`() {
        val lots = listOf(lot(1, "NVDA", 3.0, 150.0), lot(2, "NVDA", 1.0, 140.0, "EUR"))
        val p = Portfolio.position("NVDA", lots, emptyMap(), "EUR")!!
        assertEquals(4.0, p.shares, 1e-9)
        assertNull(p.avg)
        assertNull(p.cost)
        assertNull(p.value)
        assertNull(p.gain)
        val s = Portfolio.summary(listOf(p))
        assertEquals(0.0, s.value, 0.0)
        assertNull(s.gainPct)
        assertNull(Portfolio.position("TSLA", lots, emptyMap(), "EUR"))
    }

    @Test fun `typed amounts take a comma or a point`() {
        assertEquals(1.5, Portfolio.amount(" 1,5 ")!!, 0.0)
        assertEquals(98.4, Portfolio.amount("98.40")!!, 0.0)
        assertNull(Portfolio.amount("0"))
        assertNull(Portfolio.amount("-3"))
        assertNull(Portfolio.amount("1.234,56"))
        assertNull(Portfolio.amount("NaN"))
        assertNull(Portfolio.amount(""))
    }

    @Test fun `leverage multiplies the move and a loss stops at everything`() {
        assertEquals(23.5, Portfolio.lever(4.7, 5), 1e-9)
        assertEquals(-100.0, Portfolio.lever(-12.0, 10), 0.0)
        assertEquals(10.0, Portfolio.wipeout(10), 0.0)
        assertEquals(50.0, Portfolio.wipeout(2), 0.0)
    }

    @Test fun `home currency is the euro for German or a euro country`() {
        assertEquals("EUR", Portfolio.defaultHome(Locale.GERMANY))
        assertEquals("EUR", Portfolio.defaultHome(Locale("de")))
        assertEquals("EUR", Portfolio.defaultHome(Locale("fr", "FR")))
        assertEquals("USD", Portfolio.defaultHome(Locale.US))
        assertEquals("USD", Portfolio.defaultHome(Locale.UK))
        assertEquals("USD", Portfolio.defaultHome(Locale("en")))
    }
}
