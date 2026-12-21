package io.github.brickystudios.tape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class NewsTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun at(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    private val watchlist = listOf(
        Favorite("INTC", "Intel Corporation"),
        Favorite("NOW", "ServiceNow, Inc."),
        Favorite("AMZN", "Amazon.com, Inc."),
        Favorite("GOOGL", "Alphabet Inc."),
        Favorite("PYPL", "PayPal Holdings, Inc."),
        Favorite("MSFT", "Microsoft Corporation"),
        Favorite("LMT", "Lockheed Martin Corporation"),
        Favorite("PG", "Procter & Gamble Company (The)"),
    )
    private fun fav(symbol: String) = watchlist.first { it.symbol == symbol }

    @Test fun `company keyword from Yahoo's short names`() {
        assertEquals(
            listOf("Intel", "ServiceNow", "Amazon", "Alphabet", "PayPal", "Microsoft", "Lockheed", "Procter"),
            watchlist.map { it.keyword },
        )
        assertEquals("XYZ", Favorite("XYZ", "").keyword)
    }

    @Test fun `wire feed parses, strips the FinancialJuice prefix and the Google publisher suffix`() {
        val items = News.parseRss(res("wire.xml"), "FinancialJuice")
        assertEquals(3, items.size) // no date and javascript: link are dropped
        assertEquals("Amazon shares rise 3% after cloud revenue beats estimates", items[0].title)
        assertEquals("FinancialJuice:101", items[0].id)
        assertEquals(at("2026-11-23T18:41:19Z"), items[0].time)
        assertEquals("FinancialJuice", items[0].source)
        assertTrue(items.all { it.wire })
        assertEquals("Nvidia stock soars as CEO returns", items[2].title)
        assertEquals("Example Wire", items[2].source)
    }

    @Test fun `Seeking Alpha keeps news items, drops opinion articles`() {
        val items = News.parseSeekingAlpha(res("sa.xml"))
        assertEquals(1, items.size)
        assertEquals("Example Corp upgraded to Buy at a broker", items[0].title)
        assertEquals("Seeking Alpha:https://seekingalpha.com/MarketCurrent:111", items[0].id)
        assertEquals(at("2026-11-23T20:09:08Z"), items[0].time)
        assertEquals("Seeking Alpha", items[0].source)
        assertFalse(items[0].wire)
    }

    @Test fun `feed with a DOCTYPE is refused`() {
        val evil = """<?xml version="1.0"?><!DOCTYPE r [<!ENTITY x SYSTEM "file:///etc/passwd">]><rss><channel><item><title>&x;</title>
            <link>https://e.com</link><pubDate>Mon, 23 Nov 2026 17:00:00 GMT</pubDate></item></channel></rss>"""
        val parsed = runCatching { News.parseRss(evil, "x") }.getOrNull().orEmpty()
        assertTrue(parsed.none { "root:" in it.title })
    }

    @Test fun `stock news from Yahoo parses, and only headlines naming the stock count for it`() {
        val items = News.parseStock(res("stock.json"))
        assertEquals(2, items.size) // the one without a title is dropped
        assertEquals("yahoo:a1", items[0].id)
        assertEquals(emptyList<String>(), News.tag(items[0], watchlist).tickers) // "Who is buying AI chips": brushes AMZN only
        assertEquals(listOf("AMZN"), News.tag(items[1], watchlist).tickers)
        assertEquals(1795458967000L, items[0].time)
        assertEquals("Yahoo Finance", items[1].source) // empty publisher
        assertFalse(items[0].wire)
    }

    @Test fun `lookup keeps stocks and funds, drops options`() {
        assertEquals(listOf("AMZN", "AMZW"), News.parseLookup(res("stock.json")).map { it.symbol })
        assertEquals(listOf("NASDAQ", ""), News.parseLookup(res("stock.json")).map { it.exchange })
        assertEquals("Amazon.com, Inc.", News.parseLookup(res("stock.json"))[0].name)
    }

    @Test fun `wire headlines name stocks by company word or capital symbol`() {
        assertTrue(News.mentions("Amazon shares rise 3%", fav("AMZN")))
        assertTrue(News.mentions("AMZN, MSFT lead the Nasdaq higher", fav("AMZN")))
        assertTrue(News.mentions("NOW raises subscription guidance", fav("NOW")))
        assertTrue(News.mentions("\$PYPL jumps premarket", fav("PYPL")))
        assertTrue(News.mentions("Procter & Gamble cuts outlook", fav("PG")))
        assertTrue(News.mentions("Lockheed wins Army drone contract", fav("LMT")))
        assertTrue(News.mentions("Jim Cramer sees a Google bargain", fav("GOOGL")))
        assertTrue(News.mentions("P&G plans to cut factory jobs", fav("PG")))
        assertFalse(News.mentions("Markets now price two Fed cuts", fav("NOW")))
        assertFalse(News.mentions("PG&E files for rate increase", fav("PG")))
        assertFalse(News.mentions("Intelligence agencies warn of cyber attack", fav("INTC")))
        assertFalse(News.mentions("MSFTX fund rebalances", fav("MSFT")))
    }

    @Test fun `tag lists every stock a headline names`() {
        val wire = Item("w", "Alphabet and Amazon expand AI pact", "https://e.com", "FJ", 0, wire = true)
        assertEquals(listOf("AMZN", "GOOGL"), News.tag(wire, watchlist).tickers)
        assertEquals(emptyList<String>(), News.tag(wire.copy(title = "Fed holds rates"), watchlist).tickers)
    }

    @Test fun `merge keeps one copy per article, newest first`() {
        val a = Item("yahoo:1", "Chips", "https://e.com/1", "Y", 1000)
        val c = Item("yahoo:2", "Later", "https://e.com/2", "Y", 2000)
        assertEquals(listOf("yahoo:2", "yahoo:1"), News.merge(listOf(a), listOf(a, c)).map { it.id })
        assertEquals(1, News.merge(emptyList(), listOf(a, c), cap = 1).size)
    }

    @Test fun `lookup names lose Yahoo's padding`() {
        val json = """{"quotes":[{"quoteType":"EQUITY","symbol":"TCS.HA","shortname":"Example Holdings Inc.        R"}]}"""
        assertEquals("Example Holdings Inc. R", News.parseLookup(json)[0].name)
    }

    @Test fun `fresh skips what is on screen and what is old`() {
        val now = at("2026-11-23T18:45:00Z")
        val new = Item("n", "New", "https://e.com", "FJ", now - 3 * MINUTE)
        val known = Item("k", "Known", "https://e.com", "FJ", now - MINUTE)
        val old = Item("o", "Old", "https://e.com", "FJ", now - 3 * HOUR)
        assertEquals(listOf("n"), News.fresh(listOf(new, known, old), setOf("k"), now).map { it.id })
    }

    @Test fun `every minute on weekdays while markets move, every 15 minutes otherwise`() {
        val monday = at("2026-11-23T18:41:00Z") // 13:41 in New York
        assertTrue(News.busy(monday))
        assertEquals(monday + MINUTE, News.nextCheck(monday))
        assertFalse(News.busy(at("2026-11-23T23:30:00Z"))) // 18:30 in New York
        assertFalse(News.busy(at("2026-11-28T15:00:00Z"))) // Saturday
        assertEquals(at("2026-11-28T15:15:00Z"), News.nextCheck(at("2026-11-28T15:00:00Z")))
    }

    @Test fun `after HTTP 429 a server rests for its Retry-After, 5 minutes by default, 1 to 30 minutes`() {
        assertEquals(300_000L, News.pause(null))
        assertEquals(120_000L, News.pause(" 120 "))
        assertEquals(60_000L, News.pause("5"))
        assertEquals(1_800_000L, News.pause("86400"))
        assertEquals(300_000L, News.pause("Wed, 21 Oct 2026 07:28:00 GMT")) // date form: default
    }

    private fun story(title: String, source: String, iso: String, wire: Boolean = false) = Item("$source:$iso", title, "https://e.com", source, at(iso), wire = wire)

    @Test fun `three outlets on the same earnings beat show once, newest first, with 2 more sources`() {
        val reuters = story("Nvidia beats estimates as data center revenue soars", "Reuters", "2026-11-19T21:12:00Z")
        val cnbc = story("Nvidia earnings beat estimates, data center revenue jumps 94%", "CNBC", "2026-11-19T21:08:00Z")
        // shares only 4 of 10 words with Reuters, but 5 of 10 with CNBC: one headline of the story is enough
        val bloomberg = story("Nvidia tops earnings estimates on data center demand", "Bloomberg", "2026-11-19T21:05:00Z")
        assertEquals(listOf(reuters to 2), News.cluster(listOf(bloomberg, reuters, cnbc)))
    }

    @Test fun `two stories about the same company stay apart`() {
        val recall = story("Tesla recalls 120,000 Model S and X cars over seat belt fault", "Reuters", "2026-11-19T15:00:00Z")
        val deliveries = story("Tesla deliveries beat estimates as Model Y demand rebounds", "CNBC", "2026-11-19T14:00:00Z")
        assertEquals(listOf(recall to 0, deliveries to 0), News.cluster(listOf(recall, deliveries)))
        // "stock" says nothing about the story
        val apple = story("Apple stock rises", "Reuters", "2026-11-19T15:00:00Z")
        val amazon = story("Amazon stock rises", "CNBC", "2026-11-19T14:00:00Z")
        assertEquals(2, News.cluster(listOf(apple, amazon)).size)
        // one template, two stocks: half the words match, the tags tell them apart
        val aapl = story("What's Going On With Apple Stock Friday?", "Benzinga", "2026-12-18T16:00:00Z").copy(tickers = listOf("AAPL"))
        val nvda = story("What Is Going On With Nvidia Stock On Friday?", "TradingView", "2026-12-18T15:00:00Z").copy(tickers = listOf("NVDA"))
        assertEquals(2, News.cluster(listOf(aapl, nvda)).size)
        assertEquals(1, News.cluster(listOf(aapl, nvda.copy(tickers = emptyList()))).size)
    }

    @Test fun `two press releases of one deal, worded apart, show once`() {
        val globe = story("X-energy, Amazon, Vistra Announce 1 GW Advanced SMR Project in Pennsylvania", "GlobeNewswire", "2026-12-21T11:00:00Z").copy(tickers = listOf("AMZN"))
        val prn = story("Vistra, Amazon, and X-energy Partner to Advance Development of 1-Gigawatt Advanced Nuclear Project in PJM", "PR Newswire", "2026-12-21T11:00:30Z").copy(tickers = listOf("AMZN"))
        assertEquals(listOf(prn to 1), News.cluster(listOf(globe, prn)))
        // the same names a day later are a new story, and beat and miss share too few words
        assertEquals(2, News.cluster(listOf(globe, prn.copy(time = globe.time + 24 * HOUR))).size)
        val beat = story("Nvidia stock rises after earnings beat estimates", "Reuters", "2026-11-19T21:00:00Z")
        val miss = story("Nvidia stock falls after earnings miss estimates", "CNBC", "2026-11-19T21:30:00Z")
        assertEquals(2, News.cluster(listOf(beat, miss)).size)
    }

    @Test fun `German headlines cluster among themselves, a German and an English one stay apart`() {
        val onvista = story("Rheinmetall erhöht Umsatzprognose nach Großauftrag der Bundeswehr", "onvista", "2026-11-19T09:10:00Z")
        val hb = story("Großauftrag der Bundeswehr: Rheinmetall erhöht Umsatzprognose", "Handelsblatt", "2026-11-19T09:05:00Z")
        assertEquals(listOf(onvista to 1), News.cluster(listOf(onvista, hb)))
        val de = story("SAP hebt Jahresprognose nach starkem Cloud-Geschäft an", "Handelsblatt", "2026-11-19T08:00:00Z")
        val en = story("SAP raises full-year outlook on strong cloud business", "Reuters", "2026-11-19T07:55:00Z")
        assertEquals(2, News.cluster(listOf(de, en)).size)
    }

    @Test fun `one source's follow-ups stay apart, the same story 13 hours later starts again`() {
        val yoy = story("US CPI YoY Actual 2.9% (Forecast 3.0%, Previous 3.1%)", "FinancialJuice", "2026-11-13T13:30:00Z", wire = true)
        val mom = story("US CPI MoM Actual 0.3% (Forecast 0.3%, Previous 0.2%)", "FinancialJuice", "2026-11-13T13:30:01Z", wire = true)
        assertEquals(2, News.cluster(listOf(yoy, mom)).size)
        val evening = story("Fed holds rates steady, signals two cuts next year", "Reuters", "2026-12-16T20:00:00Z")
        val morning = story("Fed holds rates steady, signals two cuts next year", "Bloomberg", "2026-12-16T07:00:00Z")
        assertEquals(2, News.cluster(listOf(evening, morning)).size)
        assertEquals(1, News.cluster(listOf(evening, morning.copy(time = evening.time - 12 * HOUR))).size)
        assertEquals(emptyList<Pair<Item, Int>>(), News.cluster(emptyList()))
    }

    @Test fun `important is stock events and alert words from the last 48 hours, each once, newest first`() {
        val now = at("2026-11-20T12:00:00Z")
        val beat = story("Apple beats estimates as iPhone sales jump", "Reuters", "2026-11-20T11:00:00Z").copy(tickers = listOf("AAPL"))
        val listicle = story("3 Growth Stocks To Watch: Apple, Microsoft and Nvidia", "Motley Fool", "2026-11-20T10:00:00Z").copy(tickers = listOf("AAPL"))
        val old = story("Microsoft upgraded to Buy at a broker", "Seeking Alpha", "2026-11-18T09:00:00Z").copy(tickers = listOf("MSFT"))
        val cpi = story("US CPI YoY Actual 2.9% (Forecast 3.0%, Previous 3.1%)", "FinancialJuice", "2026-11-20T09:30:00Z", wire = true)
        val oil = story("Oil rises on supply worries", "FinancialJuice", "2026-11-20T09:00:00Z", wire = true)
        // a wire headline naming a stock is in both lists
        val both = story("Amazon to acquire a robotics maker in CPI week", "Bloomberg", "2026-11-20T08:00:00Z", wire = true).copy(tickers = listOf("AMZN"))
        assertEquals(
            listOf(beat, cpi, both),
            importantNews(listOf(beat, listicle, old, both), listOf(cpi, oil, both), listOf("CPI", "FOMC"), now),
        )
    }

    @Test fun `release versions compare by number`() {
        assertTrue(Releases.isNewer("v0.10.0", "0.9.2"))
        assertFalse(Releases.isNewer("v0.1.0", "0.1.0"))
    }
}
