package io.github.brickystudios.tape

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** A stock on one of Yahoo's day lists (biggest gainers, losers, most traded), with today's volume and the usual day's. */
data class Mover(
    val symbol: String, val name: String, val price: Double, val previousClose: Double, val volume: Long, val avgVolume: Long,
    val currency: String, val time: Long, val zone: String,
) {
    val change: Double get() = (price - previousClose) / previousClose * 100

    /** Today's volume against the 3-month average: 3.0 for "three times the usual", null without an average. */
    val volumeRatio: Double? get() = if (avgVolume > 0) volume.toDouble() / avgVolume else null

    /** Its own price for the row while the stock has no [Quote] from the price request yet. */
    val quote: Quote get() = Quote(symbol, price, previousClose, time, zone, currency)
}

/** A podcast episode: [show] "Alles auf Aktien", [description] its opening paragraph, [link] its Apple Podcasts page, [symbols] the stocks it names. */
data class Episode(val show: String, val title: String, val description: String, val time: Long, val link: String, val symbols: List<String>)

/** Why a stock is on the Hot list, and the [points] that adds to its score. The UI puts each in words. */
sealed interface Reason {
    val points: Double

    /** Named [mentions] times on Reddit in 24 hours, [rank] on ApeWisdom. */
    data class Mentions(val mentions: Int, val rank: Int) : Reason { override val points get() = 3.0 * (31 - rank) / 30 }

    /** Named [factor] times as often as the day before. */
    data class Rising(val factor: Double) : Reason { override val points get() = if (factor >= 4) 3.0 else 2.0 }

    /** Today's move in percent. */
    data class Move(val change: Double) : Reason { override val points get() = if (abs(change) >= 10) 3.0 else 2.0 }

    /** Today's volume as a multiple of the usual day's. */
    data class Volume(val ratio: Double) : Reason { override val points get() = if (ratio >= 4) 2.0 else 1.0 }

    /**
     * Named in an episode of [show] in the last 48 hours: [inTitle] when the title names it, [listed] when only the closing list does
     * ("Außerdem geht es um …" names 15 companies a day, so a name there alone is no reason to bet).
     */
    data class Podcast(val show: String, val inTitle: Boolean, val listed: Boolean = false) : Reason {
        override val points get() = if (inTitle) 3.0 else if (listed) 1.0 else 2.0
    }

    /** Named in [count] videos and posts of the investors on YouTube and X in 24 hours. */
    data class Investors(val count: Int) : Reason { override val points get() = 1.0 }

    /** Named in [count] posts on r/wallstreetbets or r/mauerstrassenwetten. */
    data class Posts(val count: Int) : Reason { override val points get() = 1.0 }

    /** Reports its quarter at [time], within 3 days. */
    data class Earnings(val time: Long) : Reason { override val points get() = 1.0 }
}

/** One stock on the Hot list: its score and the reasons, strongest first; [mover] its entry on Yahoo's day lists, if any. */
data class HotStock(val symbol: String, val name: String, val score: Double, val reasons: List<Reason>, val mover: Mover?)

/** The Hot page's filter chips. */
enum class HotFilter {
    ALL, REDDIT, PODCASTS, MOVERS;

    fun keeps(b: HotStock): Boolean = when (this) {
        ALL -> true
        REDDIT -> b.reasons.any { it is Reason.Mentions || it is Reason.Rising || it is Reason.Posts }
        PODCASTS -> b.reasons.any { it is Reason.Podcast }
        MOVERS -> b.mover != null || b.reasons.any { it is Reason.Move }
    }
}

/**
 * What to gamble on right now, from free sources without a key: Reddit's most named stocks (ApeWisdom), Yahoo's day lists,
 * the companies two German stock podcasts name, the investors on YouTube and X, Reddit posts, and earnings dates. Tested in HotTest.
 */
object Hot {
    /** Yahoo's predefined screeners, without crumb or cookie (checked 21.12.2026). */
    val SCREENERS = listOf("day_gainers", "day_losers", "most_actives")
    const val MOVERS_EVERY = 10 * MINUTE
    /** Small caps out: under 300 million a few trades move the price, and the lists fill with penny stocks. */
    const val MIN_CAP = 300_000_000L

    /** Apple's ids for "Alles auf Aktien" (WELT) and "Hot Bets" (finanzen.net). Their RSS feeds are up to 12.5 MB; Apple's lookup is 40 KB. */
    val SHOWS = listOf(1549709271L, 1552223343L)
    const val PODCASTS_EVERY = 3 * HOUR
    /** New company names asked of Yahoo's search per run; the rest wait for the next. */
    const val LOOKUPS = 12

    fun screenerUrl(id: String) = "https://query2.finance.yahoo.com/v1/finance/screener/predefined/saved?scrIds=$id&count=25"
    fun podcastUrl(id: Long) = "https://itunes.apple.com/lookup?id=$id&entity=podcastEpisode&limit=6"

    fun parseMovers(json: String): List<Mover> {
        val q = JSONObject(json).optJSONObject("finance")?.optJSONArray("result")?.optJSONObject(0)?.optJSONArray("quotes") ?: return emptyList()
        return (0 until q.length()).map(q::getJSONObject).mapNotNull { o ->
            val symbol = o.optString("symbol")
            val price = o.optDouble("regularMarketPrice")
            val close = o.optDouble("regularMarketPreviousClose")
            if (symbol.isEmpty() || !(price > 0) || !(close > 0) || o.optLong("marketCap") < MIN_CAP) return@mapNotNull null
            Mover(
                symbol, o.optString("shortName").ifEmpty { o.optString("longName") }.replace(Regex("\\s+"), " ").trim(), price, close,
                o.optLong("regularMarketVolume"), o.optLong("averageDailyVolume3Month"), o.optString("currency"),
                o.optLong("regularMarketTime") * 1000, o.optString("exchangeTimezoneName", "UTC"),
            )
        }
    }

    private const val LIST_START = "Außerdem geht es um "
    /** The list runs to a full stop before a space or the end ("Merck & Co., …" and "ProSiebenSat.1" go on), a line end, or the end of a cut text. */
    private val LIST = Regex("""${LIST_START}(.+?)(\.(?=\s|$)|\n|$)""")
    private val FUND = Regex("""\b(WKN|ISIN|ETF|ETP|ETC|UCITS)\b""")

    /**
     * The companies an "Alles auf Aktien" episode names at the end of its description: "Außerdem geht es um Nvidia, Micron, … und Amazon."
     * Funds and certificates ("iShares … (WKN: A2DWAW)") stay out. A list Apple cut off loses its last, likely broken name.
     */
    fun companies(description: String): List<String> {
        val m = LIST.find(description) ?: return emptyList()
        val names = m.groupValues[1].split(Regex(""",\s*|\s+und\s+""")).map { it.trim() }
        val whole = if (m.groupValues[2].isEmpty()) names.dropLast(1) else names
        return whole.filter { it.isNotEmpty() && !FUND.containsMatchIn(it) }.distinct()
    }

    // shortcut: a name that starts with a known one takes its symbol ("Siemens Healthineers" → SIE.DE); upgrade to exact names if that bites
    /** A company name's symbol from [Voices.KNOWN]: "Micron Technology" → MU, "Mercedes-Benz" → MBG.DE; the longest name wins, so "Siemens Energy" → ENR.DE. */
    fun known(name: String): String? = Voices.KNOWN.flatMap { (symbol, words) ->
        words.filter { w -> name.equals(w, ignoreCase = true) || name.startsWith("$w ", ignoreCase = true) || name.startsWith("$w-", ignoreCase = true) }.map { it.length to symbol }
    }.maxByOrNull { it.first }?.second

    /** Known names first, then what Yahoo's search answered before ("" when it found no stock). */
    fun symbolFor(name: String, cache: Map<String, String>): String? = known(name) ?: cache[name]?.takeIf { it.isNotEmpty() }

    /** The first stock in Yahoo's search answer, "" when there is none (funds and indices do not count). */
    fun firstEquity(json: String): String {
        val a = JSONObject(json).optJSONArray("quotes") ?: return ""
        return (0 until a.length()).map(a::getJSONObject).firstOrNull { it.optString("quoteType") == "EQUITY" }?.optString("symbol").orEmpty()
    }

    private fun episodes(json: String): List<JSONObject> {
        val a = JSONObject(json).optJSONArray("results") ?: return emptyList()
        // results[0] is the show itself
        return (0 until a.length()).map(a::getJSONObject).filter { it.optString("wrapperType") == "podcastEpisode" }
    }

    private fun text(o: JSONObject) = o.optString("description").ifEmpty { o.optString("shortDescription") }

    /** Every company name in one lookup answer, to resolve the unknown ones before [parseEpisodes]. */
    fun names(json: String): List<String> = episodes(json).flatMap { companies(text(it)) }.distinct()

    /**
     * Apple's lookup answer. Symbols: what the title and the opening paragraph name (your stocks, cashtags, [Voices.KNOWN]), then the
     * listed companies by [symbolFor]. The rest of the description is the show's boilerplate ("… bei WELTplus und Apple Podcasts") and stays out.
     */
    fun parseEpisodes(json: String, cache: Map<String, String>, favorites: List<Favorite> = emptyList()): List<Episode> = episodes(json).mapNotNull { o ->
        val title = o.optString("trackName").trim()
        val link = o.optString("trackViewUrl")
        val time = runCatching { Instant.parse(o.optString("releaseDate")).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
        if (title.isEmpty() || !link.startsWith("https://")) return@mapNotNull null
        val text = text(o)
        val intro = text.substringBefore("\n\n").substringBefore(LIST_START).trim()
        val listed = companies(text).mapNotNull { symbolFor(it, cache) }
        // "Alles auf Aktien – Die täglichen Finanzen-News" → "Alles auf Aktien"
        val show = o.optString("collectionName").split(Regex("""\s[–-]\s""")).first().trim()
        Episode(show, title, intro, time, link, (Voices.symbols(title, favorites) + listed + Voices.symbols(intro, favorites)).distinct())
    }

    /**
     * The Hot list, as the plan scores it: Reddit rank ≤ 30 gives 3 × (31 − rank) / 30, and then 2× as often as yesterday +2, 4× +3;
     * a move of 5 % +2, 10 % +3; volume 2× the usual +1, 4× +2; each podcast that named it in 48 hours +2 (+1 more in the title, only 1 when just its closing list names it);
     * 2 or more videos and posts of the investors +1; Reddit posts +1; earnings within 3 days +1. Score 2 or more, top [top], ties by symbol.
     * [voices] and [posts] only when Setup has them on; [quotes] give today's move, else the mover's own; [names] fill in names nobody else gave.
     */
    /** The share class that stands for a company with two (GOOG and GOOGL), so [rank] shows it once. */
    private val SAME = mapOf("GOOG" to "GOOGL", "BRK-A" to "BRK-B", "FOX" to "FOXA", "NWS" to "NWSA")
    fun one(symbol: String) = SAME[symbol] ?: symbol

    fun rank(
        mentions: List<Mention>, movers: List<Mover>, episodes: List<Episode>, voices: List<Item>, posts: List<Post>, earnings: List<Earning>,
        quotes: Map<String, Quote>, now: Long, zone: ZoneId, favorites: List<Favorite> = emptyList(), names: Map<String, String> = emptyMap(),
        filter: HotFilter = HotFilter.ALL, top: Int = 15,
    ): List<HotStock> {
        // one company, two share classes (GOOG and GOOGL): one row, their Reddit mentions added up
        val ape = mentions.groupBy { one(it.symbol) }.mapValues { (s, m) -> Mention(s, m[0].name, m.sumOf { it.mentions }, m.sumOf { it.before }, m.minOf { it.rank }) }
        val moving = movers.distinctBy { one(it.symbol) }.associateBy { one(it.symbol) }
        val recent = episodes.filter { now - it.time in 0..48 * HOUR }.map { it.copy(symbols = it.symbols.map(::one).distinct()) }
        val titled = recent.associateWith { e -> Voices.symbols(e.title, favorites).map(::one) }
        val spoken = recent.associateWith { e -> Voices.symbols(e.title + " " + e.description, favorites).map(::one) }
        fun count(titles: List<String>) = titles.flatMap { t -> Voices.symbols(t, favorites).map(::one).distinct() }.groupingBy { it }.eachCount()
        val talk = count(voices.filter { now - it.time in 0..24 * HOUR }.map { it.title })
        val posted = count(posts.map { it.title })
        val candidates = ape.keys + moving.keys + recent.flatMap { it.symbols } + talk.keys + posted.keys
        return candidates.map { s ->
            val reasons = buildList {
                ape[s]?.takeIf { it.rank in 1..30 }?.let { m ->
                    add(Reason.Mentions(m.mentions, m.rank))
                    Reddit.factor(m)?.takeIf { it >= 2 }?.let { add(Reason.Rising(it)) }
                }
                (quotes[s]?.change ?: moving[s]?.change)?.takeIf { abs(it) >= 5 }?.let { add(Reason.Move(it)) }
                moving[s]?.volumeRatio?.takeIf { it >= 2 }?.let { add(Reason.Volume(it)) }
                recent.filter { s in it.symbols }.groupBy { it.show }.forEach { (show, eps) -> add(Reason.Podcast(show, eps.any { s in titled.getValue(it) }, eps.none { s in spoken.getValue(it) })) }
                talk[s]?.takeIf { it >= 2 }?.let { add(Reason.Investors(it)) }
                posted[s]?.let { add(Reason.Posts(it)) }
                Agenda.next(earnings, s, now, zone)?.takeIf { it.actual == null && it.time - now <= 3 * 24 * HOUR }?.let { add(Reason.Earnings(it.time)) }
            }.sortedByDescending { it.points }
            val name = favorites.firstOrNull { it.symbol == s }?.name ?: moving[s]?.name ?: ape[s]?.name
                ?: earnings.firstOrNull { it.symbol == s }?.name ?: names[s] ?: Voices.KNOWN[s]?.first() ?: ""
            HotStock(s, name, reasons.sumOf { it.points }, reasons, moving[s])
        }.filter { it.score >= 2 && filter.keeps(it) }.sortedWith(compareByDescending<HotStock> { it.score }.thenBy { it.symbol }).take(top)
    }
}
