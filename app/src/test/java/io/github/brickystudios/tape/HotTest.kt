package io.github.brickystudios.tape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class HotTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    /** The fixtures were fetched on 21.12.2026 around noon. */
    private val now = Instant.parse("2026-12-21T12:00:00Z").toEpochMilli()
    private val zone = ZoneId.of("Europe/Berlin")
    private val cache = mapOf("Anthropic" to "ANT", "Delta Air Lines" to "DAL", "Smartbroker" to "")

    private fun rank(
        mentions: List<Mention> = emptyList(), movers: List<Mover> = emptyList(), episodes: List<Episode> = emptyList(), voices: List<Item> = emptyList(),
        posts: List<Post> = emptyList(), earnings: List<Earning> = emptyList(), quotes: Map<String, Quote> = emptyMap(), filter: HotFilter = HotFilter.ALL,
    ) = Hot.rank(mentions, movers, episodes, voices, posts, earnings, quotes, now, zone, filter = filter)

    private fun mover(symbol: String, change: Double, volume: Long = 1_000_000) = Mover(symbol, "$symbol Inc", 100 + change, 100.0, volume, 1_000_000, "USD", now, "America/New_York")

    @Test fun `movers from the screener, small caps and missing caps dropped`() {
        val m = Hot.parseMovers(res("movers.json"))
        assertEquals(listOf("LBTYB", "RGTI", "ANT", "QBTS"), m.map { it.symbol })
        assertEquals("Liberty Global Ltd.", m[0].name)
        assertEquals(22.3, m[0].change, 0.01)
        assertEquals(2.36, m[0].volumeRatio!!, 0.01)
        assertEquals(17.0, m[0].quote.price, 0.0)
        val penny = """{"finance":{"result":[{"quotes":[
            {"symbol":"PNY","regularMarketPrice":0.8,"regularMarketPreviousClose":0.5,"marketCap":120000000},
            {"symbol":"NOC","regularMarketPrice":5.0,"regularMarketPreviousClose":4.0},
            {"symbol":"BIG","regularMarketPrice":50.0,"regularMarketPreviousClose":40.0,"marketCap":900000000}]}]}}"""
        assertEquals(listOf("BIG"), Hot.parseMovers(penny).map { it.symbol })
        assertNull(Hot.parseMovers(penny)[0].volumeRatio)
    }

    @Test fun `company list without funds, a cut-off end loses its fragment`() {
        val names = Hot.names(res("aaa.json"))
        assertEquals(listOf("Nvidia", "Micron", "Intel"), names.take(3))
        assertTrue("Merck & Co" in names.joinToString())
        assertTrue("Amazon" in names)
        assertFalse(names.any { "WKN" in it || "iShares" in it })
        assertEquals("Taysha Gene Therapies", names.last())
        // Apple's short description stops mid-name
        assertEquals(listOf("Micron Technology"), Hot.companies("Sturz einer Sportartikelikone. Außerdem geht es um Micron Technology, App"))
        assertEquals(listOf("Nvidia", "Micron"), Hot.companies("Außerdem geht es um Nvidia, Micron, In…"))
        assertEquals(listOf("ProSiebenSat.1", "Nike"), Hot.companies("Außerdem geht es um ProSiebenSat.1 und Nike.\n\nMehr"))
        assertEquals(emptyList<String>(), Hot.companies("Ein Gespräch über die Rente."))
    }

    @Test fun `names map to symbols, known first, the longest name wins`() {
        assertEquals("MU", Hot.known("Micron Technology"))
        assertEquals("ENR.DE", Hot.known("Siemens Energy"))
        assertEquals("SIE.DE", Hot.known("Siemens"))
        assertEquals("MBG.DE", Hot.known("Mercedes-Benz"))
        assertEquals("BRK-B", Hot.known("Berkshire Hathaway"))
        assertEquals("CRWD", Hot.known("Crowdstrike"))
        assertNull(Hot.known("Delta Air Lines"))
        assertNull(Hot.known("Intelligent Bio Solutions"))
        assertEquals("DAL", Hot.symbolFor("Delta Air Lines", cache))
        assertNull(Hot.symbolFor("Smartbroker", cache))
        assertEquals("DAL", Hot.firstEquity("""{"quotes":[{"symbol":"JETS","quoteType":"ETF"},{"symbol":"DAL","quoteType":"EQUITY"}]}"""))
        assertEquals("", Hot.firstEquity("""{"quotes":[{"symbol":"X","quoteType":"MUTUALFUND"}]}"""))
    }

    @Test fun `episodes from Apple's lookup with the stocks they name`() {
        val e = Hot.parseEpisodes(res("aaa.json"), cache)
        assertEquals(3, e.size)
        assertEquals("Alles auf Aktien", e[0].show)
        assertEquals(Instant.parse("2026-12-21T03:45:00Z").toEpochMilli(), e[0].time)
        assertTrue(e[0].link.startsWith("https://podcasts.apple.com/"))
        assertEquals(listOf("NVDA", "MU", "INTC", "ASML", "ANT", "GOOGL", "BRK-B", "DAL", "MSFT", "PLTR", "AAPL", "CRWD", "AMZN"), e[0].symbols)
        // the interview names no company: "Apple Podcasts" in the boilerplate is no stock
        assertEquals(emptyList<String>(), e[1].symbols)
        assertFalse("Apple Podcasts" in e[1].description)
        assertEquals(listOf("MU", "AAPL", "NKE", "IFX.DE", "AIXA.DE"), e[2].symbols)
        val h = Hot.parseEpisodes(res("hotbets.json"), cache)
        assertEquals("Hot Bets", h[0].show)
        assertEquals(listOf("GOOGL"), h[0].symbols)
        assertEquals(listOf("NVDA", "ORCL"), h[1].symbols)
    }

    @Test fun `the fixtures ranked`() {
        val episodes = Hot.parseEpisodes(res("aaa.json"), cache) + Hot.parseEpisodes(res("hotbets.json"), cache)
        val b = Hot.rank(emptyList(), Hot.parseMovers(res("movers.json")), episodes, emptyList(), emptyList(), emptyList(), emptyMap(), now, zone, names = mapOf("DAL" to "Delta Air Lines"))
        // NVDA only from today's Alles auf Aktien: the Hot Bets episode naming it is 68 hours old
        // a name only in Alles auf Aktien's closing list is 1 point: alone it stays off the list, with a move it adds up
        assertEquals(listOf("ANT", "GOOGL", "LBTYB", "QBTS", "RGTI"), b.map { it.symbol })
        assertEquals(5.0, b[0].score, 1e-9)
        assertTrue(b[0].reasons[0] is Reason.Move)
        assertEquals(listOf(Reason.Volume(565757769.0 / 238013176), Reason.Podcast("Alles auf Aktien", false, listed = true)), b[0].reasons.drop(1))
        assertEquals("Anthropic, PBC", b[0].name)
        assertEquals(listOf(Reason.Podcast("Hot Bets", true), Reason.Podcast("Alles auf Aktien", false, listed = true)), b[1].reasons)
        assertEquals("Alphabet", b[1].name)
    }

    @Test fun `a stock only Reddit talks about`() {
        val b = rank(mentions = listOf(Mention("TSLA", "Tesla", 1240, 300, 1), Mention("AMZN", "Amazon", 90, 90, 25), Mention("META", "Meta", 40, 8, 31)))
        // AMZN at rank 25 without a rise is 0.6 points, META's fivefold rise counts only inside the top 30
        assertEquals(listOf("TSLA"), b.map { it.symbol })
        assertEquals(listOf(Reason.Mentions(1240, 1), Reason.Rising(1240.0 / 300)), b[0].reasons)
        assertEquals(6.0, b[0].score, 1e-9)
    }

    @Test fun `a mover with a volume spike, today's quote before the list's price`() {
        val b = rank(movers = listOf(mover("NVDA", 12.0, volume = 5_000_000), mover("MSFT", 3.0)))
        assertEquals(listOf("NVDA"), b.map { it.symbol })
        assertEquals(5.0, b[0].score, 1e-9)
        assertTrue(b[0].reasons[0] is Reason.Move)
        assertEquals(Reason.Volume(5.0), b[0].reasons[1])
        assertEquals("NVDA Inc", b[0].name)
        val later = rank(movers = listOf(mover("NVDA", 12.0, volume = 5_000_000)), quotes = mapOf("NVDA" to Quote("NVDA", 104.0, 100.0, now, "America/New_York", "USD")))
        assertEquals(listOf(Reason.Volume(5.0)), later[0].reasons)
    }

    @Test fun `a podcast mention, more in the title, old episodes do not count`() {
        val today = Episode("Alles auf Aktien", "SAP bricht ein", "Dazu neue Aufträge für Rheinmetall.", now - 10 * HOUR, "https://a", listOf("SAP.DE", "RHM.DE", "BMW.DE"))
        val old = Episode("Hot Bets", "Rheinmetall vor dem Ausbruch", "", now - 60 * HOUR, "https://b", listOf("RHM.DE"))
        val b = rank(episodes = listOf(today, old))
        // BMW.DE stands only in the closing list: 1 point, not enough on its own
        assertEquals(listOf("SAP.DE", "RHM.DE"), b.map { it.symbol })
        assertEquals(listOf(Reason.Podcast("Alles auf Aktien", true)), b[0].reasons)
        assertEquals(listOf(Reason.Podcast("Alles auf Aktien", false)), b[1].reasons)
        assertEquals("SAP", b[0].name)
    }

    @Test fun `earnings tomorrow add a point, but make no candidate`() {
        val tsla = Earning("TSLA", "Tesla", now + 30 * HOUR, "AMC", "Q4", 0.5, 1)
        val amd = Earning("AMD", "AMD", now + 20 * HOUR, "AMC", "Q4", 0.9, 2)
        val b = rank(mentions = listOf(Mention("TSLA", "Tesla", 500, 400, 11)), earnings = listOf(amd, tsla))
        assertEquals(listOf("TSLA"), b.map { it.symbol })
        assertEquals(listOf(Reason.Mentions(500, 11), Reason.Earnings(tsla.time)), b[0].reasons)
        assertEquals(3.0, b[0].score, 1e-9)
        val later = rank(mentions = listOf(Mention("TSLA", "Tesla", 500, 400, 11)), earnings = listOf(tsla.copy(time = now + 5 * 24 * HOUR)))
        assertEquals(listOf(Reason.Mentions(500, 11)), later[0].reasons)
    }

    @Test fun `investors and posts, each a point`() {
        val voices = listOf(
            Item("yt:1", "Warum Nvidia jetzt?", "https://a", "Kanal", now - HOUR),
            Item("x:2", "Nvidia beat again", "https://b", "Konto", now - 2 * HOUR),
            Item("x:3", "Nvidia, last week", "https://c", "Konto", now - 30 * HOUR),
        )
        val posts = listOf(Post("p1", "wallstreetbets", "Calls on ${'$'}NVDA into the close", "DD", 10, 5, now - HOUR))
        val b = rank(mentions = listOf(Mention("NVDA", "NVIDIA", 100, 100, 21)), voices = voices, posts = posts)
        assertEquals(listOf(Reason.Mentions(100, 21), Reason.Investors(2), Reason.Posts(1)), b[0].reasons)
        assertEquals(3.0, b[0].score, 1e-9)
    }

    @Test fun `two share classes of one company make one row`() {
        val b = rank(mentions = listOf(Mention("GOOGL", "Alphabet", 26, 12, 9), Mention("GOOG", "Alphabet", 35, 9, 6)))
        assertEquals(listOf("GOOGL"), b.map { it.symbol })
        assertEquals(listOf(Reason.Mentions(61, 6), Reason.Rising(61.0 / 21)), b[0].reasons)
    }

    @Test fun `ties go by symbol, filters keep their kind`() {
        assertEquals(listOf("AAPL", "AMZN", "TSLA"), rank(movers = listOf(mover("TSLA", -6.0), mover("AAPL", 6.0), mover("AMZN", 7.0))).map { it.symbol })
        val mentions = listOf(Mention("TSLA", "Tesla", 1240, 300, 1))
        val movers = listOf(mover("NVDA", 12.0))
        val episodes = listOf(Episode("Alles auf Aktien", "Ein Tag", "Heute geht es um SAP.", now - HOUR, "https://a", listOf("SAP.DE")))
        assertEquals(listOf("TSLA", "NVDA", "SAP.DE"), rank(mentions, movers, episodes).map { it.symbol })
        assertEquals(listOf("TSLA"), rank(mentions, movers, episodes, filter = HotFilter.REDDIT).map { it.symbol })
        assertEquals(listOf("SAP.DE"), rank(mentions, movers, episodes, filter = HotFilter.PODCASTS).map { it.symbol })
        assertEquals(listOf("NVDA"), rank(mentions, movers, episodes, filter = HotFilter.MOVERS).map { it.symbol })
    }
}
