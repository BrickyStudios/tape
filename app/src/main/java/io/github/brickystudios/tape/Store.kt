package io.github.brickystudios.tape

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Check(val time: Long, val error: String?)

/** Everything Tape keeps, in one SharedPreferences file that never leaves the phone (no backup, see data_extraction_rules). */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("tape", Context.MODE_PRIVATE)

    var favorites: List<Favorite>
        get() = array("favorites").map { Favorite(it.getString("s"), it.optString("n"), it.optString("x"), it.optBoolean("o")) }
        set(v) = put("favorites", v.map { JSONObject().put("s", it.symbol).put("n", it.name).put("x", it.exchange).put("o", it.own) })

    /**
     * Watch a stock ([own] false), mark it as owned (true) or take it off the list (null); a stock keeps its place.
     * Taking one off forgets its first answers, so adding it again fills quietly instead of ringing.
     */
    fun follow(f: Favorite, own: Boolean?): List<Favorite> {
        // shares still in the depot keep the stock owned: taking it off would hide the buys entered for it
        val own = if (own != true && Portfolio.shares(f.symbol, lots) > 0) true else own
        val old = favorites
        val v = when {
            own == null -> old.filter { it.symbol != f.symbol }
            old.any { it.symbol == f.symbol } -> old.map { if (it.symbol == f.symbol) it.copy(own = own) else it }
            else -> old + f.copy(own = own)
        }
        if (own == null) primed = primed - "stock:${f.symbol}" - "google:${f.symbol}" - "sa:${f.symbol}" - "price:${f.symbol}"
        favorites = v
        return v
    }

    /** Buys and sales entered for the depot; a stock's lots stay when it leaves the list. See [Portfolio]. */
    var lots: List<Lot>
        get() = array("lots").map { Lot(it.getLong("i"), it.getString("s"), it.getDouble("n"), it.getDouble("p"), it.getString("c"), it.getLong("t")) }
        set(v) = put("lots", v.map { JSONObject().put("i", it.id).put("s", it.symbol).put("n", it.shares).put("p", it.price).put("c", it.currency).put("t", it.time) })

    /** The currency the depot sums up in, switchable on the depot page. */
    var home: String
        get() = p.getString("home", null) ?: Portfolio.defaultHome(java.util.Locale.getDefault())
        set(v) = p.edit().putString("home", v).apply()

    var feeds: List<Feed>
        get() = if (!p.contains("feeds")) News.DEFAULT_FEEDS
        else array("feeds").map { Feed(it.getString("name"), it.getString("url"), it.optBoolean("on", true)) }
        set(v) = put("feeds", v.map { JSONObject().put("name", it.name).put("url", it.url).put("on", it.on) })

    var items: List<Item>
        get() = array("items").map {
            val tk = it.optJSONArray("tk") ?: JSONArray()
            Item(it.getString("id"), it.getString("t"), it.getString("l"), it.getString("s"), it.getLong("at"), (0 until tk.length()).map(tk::getString), it.optBoolean("w"))
        }
        set(v) = put("items", v.map {
            JSONObject().put("id", it.id).put("t", it.title).put("l", it.link).put("s", it.source).put("at", it.time).put("tk", JSONArray(it.tickers)).put("w", it.wire)
        })

    /** Sources answered at least once. A source's first answer fills the screen without ringing. */
    var primed: Set<String>
        get() = p.getStringSet("primed", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("primed", v).apply()

    var lastStocks: Long
        get() = p.getLong("lastStocks", 0)
        set(v) = p.edit().putLong("lastStocks", v).apply()

    var lastCheck: Long
        get() = p.getLong("lastCheck", 0)
        set(v) = p.edit().putLong("lastCheck", v).apply()

    /** Last prices for the chips; kept when a check fails. */
    var quotes: List<Quote>
        get() = quotesAt("quotes")
        set(v) = putQuotes("quotes", v)

    private fun quote(o: JSONObject) = Quote(o.getString("s"), o.getDouble("p"), o.getDouble("c"), o.getLong("t"), o.optString("z", "UTC"), o.optString("cur"))
    private fun json(q: Quote) = JSONObject().put("s", q.symbol).put("p", q.price).put("c", q.previousClose).put("t", q.time).put("z", q.zone).put("cur", q.currency)
    private fun quotesAt(key: String) = array(key).map(::quote)
    private fun putQuotes(key: String, v: List<Quote>) = put(key, v.map(::json))

    /** Market overview prices (indices, gold, oil, bitcoin, euro), kept when a check fails. */
    var market: List<Quote>
        get() = quotesAt("market")
        set(v) = putQuotes("market", v)

    /** Each US stock's German listing ("NVD.F"), "" for none, see [Live.german]; asked once while the stock is on the list. */
    var twinCache: Map<String, String>
        get() = runCatching { JSONObject(p.getString("twinCache", "{}")!!) }.getOrDefault(JSONObject()).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
        set(v) = p.edit().putString("twinCache", JSONObject(v).toString()).apply()

    /** The German listings' last prices in euros, by the US symbol; never favorites, alerts or market rows. */
    var twins: Map<String, Quote>
        get() = runCatching { JSONObject(p.getString("twins", "{}")!!) }.getOrDefault(JSONObject()).let { o -> o.keys().asSequence().associateWith { quote(o.getJSONObject(it)) } }
        set(v) = p.edit().putString("twins", JSONObject(v.mapValues { json(it.value) }).toString()).apply()

    /** Today's 5-minute closes per symbol, for the small lines next to each row. */
    var points: Map<String, List<Double>>
        get() = runCatching { JSONObject(p.getString("points", "{}")!!) }.getOrDefault(JSONObject()).let { o ->
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map(a::getDouble) } }
        }
        set(v) = p.edit().putString("points", JSONObject(v.mapValues { JSONArray(it.value) }).toString()).apply()

    /** US stocks' last pre-market or after-hours trade, replaced with every 5-minute check. */
    var ext: Map<String, Ext>
        get() = runCatching { JSONObject(p.getString("ext", "{}")!!) }.getOrDefault(JSONObject()).let { o ->
            o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Ext(it.getDouble("p"), it.getDouble("b"), it.getLong("t"), it.getBoolean("pre"), it.optJSONArray("l")?.let { a -> List(a.length(), a::getDouble) } ?: emptyList()) } }
        }
        set(v) = p.edit().putString("ext", JSONObject(v.mapValues { (_, e) -> JSONObject().put("p", e.price).put("b", e.base).put("t", e.time).put("pre", e.pre).put("l", JSONArray(e.line)) }).toString()).apply()

    /** When each stock event ("e:NVDA|EARNINGS") and alert word ("w:cpi") last rang, see [Alerts.pause]. */
    var rang: Map<String, Long>
        get() = runCatching { JSONObject(p.getString("rang", "{}")!!) }.getOrDefault(JSONObject()).let { o -> o.keys().asSequence().associateWith { o.getLong(it) } }
        set(v) = p.edit().putString("rang", JSONObject(v).toString()).apply()

    /** The always-updating ticker notification; off by default, it showed every headline. */
    var tickerNote: Boolean
        get() = p.getBoolean("tickerNote", false)
        set(v) = p.edit().putBoolean("tickerNote", v).apply()

    var brief: Boolean
        get() = p.getBoolean("brief", true)
        set(v) = p.edit().putBoolean("brief", v).apply()

    /** The Frankfurt day of the last morning overview, "2026-11-24". */
    var briefDay: String
        get() = p.getString("briefDay", "")!!
        set(v) = p.edit().putString("briefDay", v).apply()

    /** Highest price step that rang, by [Alerts.stepKey]. */
    var rung: Map<String, Int>
        get() = runCatching { JSONObject(p.getString("rung", "{}")!!) }.getOrDefault(JSONObject()).let { o -> o.keys().asSequence().associateWith { o.getInt(it) } }
        set(v) = p.edit().putString("rung", JSONObject(v).toString()).apply()

    var threshold: Int
        get() = p.getInt("threshold", Alerts.DEFAULT_THRESHOLD)
        set(v) = p.edit().putInt("threshold", v).apply()

    var words: List<String>
        get() = if (!p.contains("words")) Alerts.DEFAULT_WORDS
        else runCatching { JSONArray(p.getString("words", "[]")) }.getOrDefault(JSONArray()).let { a -> (0 until a.length()).map(a::getString) }
        set(v) = p.edit().putString("words", JSONArray(v).toString()).apply()

    var quiet: Boolean
        get() = p.getBoolean("quiet", true)
        set(v) = p.edit().putBoolean("quiet", v).apply()

    var squawk: Boolean
        get() = p.getBoolean("squawk", false)
        set(v) = p.edit().putBoolean("squawk", v).apply()

    /** Home's blocks in their order, each on or off: "PORTFOLIO,STOCKS,-MOOD" ("-" is off), read by [Block.read]. */
    var blocks: List<Pair<Block, Boolean>>
        get() = Block.read(p.getString("blocks", null))
        set(v) = p.edit().putString("blocks", v.joinToString(",") { (b, on) -> if (on) b.name else "-" + b.name }).apply()

    /** The chosen chip over the news, Important until changed. */
    var newsFilter: NewsFilter
        get() = NewsFilter.entries.firstOrNull { it.name == p.getString("newsFilter", null) } ?: NewsFilter.IMPORTANT
        set(v) = p.edit().putString("newsFilter", v.name).apply()

    /** When a tab was last open, for its "new" count. */
    fun seen(tab: Int) = p.getLong("seen$tab", 0)
    fun seen(tab: Int, time: Long) = p.edit().putLong("seen$tab", time).apply()

    /** Each source's last result, shown under Setup: null error means it worked. */
    var status: Map<String, Check>
        get() = runCatching { JSONObject(p.getString("status", "{}")!!) }.getOrDefault(JSONObject()).let { o ->
            o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Check(it.getLong("t"), it.optString("e").ifEmpty { null }) } }
        }
        set(v) = p.edit().putString("status", JSONObject(v.mapValues { (_, c) -> JSONObject().put("t", c.time).put("e", c.error ?: "") }).toString()).apply()

    var releases: List<Indicator>
        get() = array("releases").map { Indicator(it.getString("ti"), it.getString("p"), it.getLong("t"), it.optString("f"), it.optString("pr")) }
        set(v) = put("releases", v.map { JSONObject().put("ti", it.title).put("p", it.place).put("t", it.time).put("f", it.forecast).put("pr", it.previous) })

    var earnings: List<Earning>
        get() = array("earnings").map {
            fun num(k: String) = if (it.has(k)) it.getDouble(k) else null
            Earning(it.getString("s"), it.optString("n"), it.getLong("t"), it.optString("sl"), it.optString("q"), num("e"), it.optLong("r"), num("a"), num("sp"), num("b"), num("l"), it.optLong("lt"))
        }
        set(v) = put("earnings", v.map { e ->
            JSONObject().put("s", e.symbol).put("n", e.name).put("t", e.time).put("sl", e.slot).put("q", e.quarter).put("r", e.rank).put("lt", e.lastTime).also { o ->
                e.eps?.let { o.put("e", it) }; e.actual?.let { o.put("a", it) }; e.surprise?.let { o.put("sp", it) }; e.base?.let { o.put("b", it) }; e.last?.let { o.put("l", it) }
            }
        })

    var mentions: List<Mention>
        get() = array("mentions").map { Mention(it.getString("s"), it.optString("n"), it.getInt("m"), it.optInt("b"), it.optInt("r")) }
        set(v) = put("mentions", v.map { JSONObject().put("s", it.symbol).put("n", it.name).put("m", it.mentions).put("b", it.before).put("r", it.rank) })

    var posts: List<Post>
        get() = array("posts").map { Post(it.getString("i"), it.getString("u"), it.getString("ti"), it.optString("f"), it.optInt("sc"), it.optInt("c"), it.getLong("t")) }
        set(v) = put("posts", v.map { JSONObject().put("i", it.id).put("u", it.sub).put("ti", it.title).put("f", it.flair).put("sc", it.score).put("c", it.comments).put("t", it.time) })

    /** Each watched stock's year of daily closes, boiled down for the buying chances. */
    var levels: Map<String, Levels>
        get() = runCatching { JSONObject(p.getString("levels", "{}")!!) }.getOrDefault(JSONObject()).let { o ->
            o.keys().asSequence().associateWith { k ->
                val it = o.getJSONObject(k)
                fun num(n: String) = if (it.has(n)) it.getDouble(n) else null
                Levels(num("a"), it.getDouble("lo"), it.getDouble("hi"), num("r"), num("e"))
            }
        }
        set(v) = p.edit().putString("levels", JSONObject(v.mapValues { (_, l) ->
            JSONObject().put("lo", l.low).put("hi", l.high).also { o -> l.avg200?.let { o.put("a", it) }; l.rsi?.let { o.put("r", it) }; l.eps?.let { o.put("e", it) } }
        }).toString()).apply()

    /** Setup's YouTube and X switches, off by default, and the channels and accounts behind them. */
    var youtubeOn: Boolean
        get() = p.getBoolean("youtubeOn", false)
        set(v) = p.edit().putBoolean("youtubeOn", v).apply()
    var xOn: Boolean
        get() = p.getBoolean("xOn", false)
        set(v) = p.edit().putBoolean("xOn", v).apply()
    var voices: List<Voice>
        get() = if (!p.contains("voices")) Voices.DEFAULT else array("voices").map { Voice(it.getBoolean("y"), it.getString("i"), it.optString("n")) }
        set(v) = put("voices", v.map { JSONObject().put("y", it.youtube).put("i", it.id).put("n", it.name) })
    /** Their newest videos and posts; never mixed into the headlines, so nothing of theirs rings. */
    var voiceItems: List<Item>
        get() = array("voiceItems").map { Item(it.getString("id"), it.getString("t"), it.getString("l"), it.getString("s"), it.getLong("at")) }
        set(v) = put("voiceItems", v.map { JSONObject().put("id", it.id).put("t", it.title).put("l", it.link).put("s", it.source).put("at", it.time) })
    /** The Nitter server that answered last, tried first next time. */
    var nitter: String
        get() = p.getString("nitter", Voices.NITTER.first())!!
        set(v) = p.edit().putString("nitter", v).apply()

    var cot: List<Cot>
        get() = array("cot").map { Cot(it.getString("d"), it.getLong("m"), it.getLong("f")) }
        set(v) = put("cot", v.map { JSONObject().put("d", it.date).put("m", it.managers).put("f", it.funds) })

    /** When each slow source was last asked: calendar and CFTC every few hours, Reddit every 30 minutes. */
    fun last(source: String) = p.getLong("last:$source", 0)
    fun last(source: String, time: Long) = p.edit().putLong("last:$source", time).apply()

    /** Setup's "German sources", see [News.GERMAN_FEEDS]. */
    var german: Boolean
        get() = p.getBoolean("german", false)
        set(v) = p.edit().putBoolean("german", v).apply()

    /** Setup's "Reddit posts": off by default, the posts come from a volunteer-run archive. */
    var redditPosts: Boolean
        get() = p.getBoolean("redditPosts", false)
        set(v) = p.edit().putBoolean("redditPosts", v).apply()

    /** Yahoo's day lists (gainers, losers, most traded) from the last check, for Hot. */
    var movers: List<Mover>
        get() = array("movers").map { Mover(it.getString("s"), it.optString("n"), it.getDouble("p"), it.getDouble("c"), it.optLong("v"), it.optLong("a"), it.optString("cur"), it.optLong("t"), it.optString("z", "UTC")) }
        set(v) = put("movers", v.map {
            JSONObject().put("s", it.symbol).put("n", it.name).put("p", it.price).put("c", it.previousClose).put("v", it.volume).put("a", it.avgVolume).put("cur", it.currency).put("t", it.time).put("z", it.zone)
        })

    /** The podcasts' newest episodes with the stocks they name. */
    var episodes: List<Episode>
        get() = array("episodes").map {
            val sy = it.optJSONArray("sy") ?: JSONArray()
            Episode(it.getString("sh"), it.getString("ti"), it.optString("d"), it.getLong("t"), it.getString("l"), (0 until sy.length()).map(sy::getString))
        }
        set(v) = put("episodes", v.map { JSONObject().put("sh", it.show).put("ti", it.title).put("d", it.description).put("t", it.time).put("l", it.link).put("sy", JSONArray(it.symbols)) })

    // shortcut: grows by at most 12 names a run and never forgets; upgrade to dropping names unseen for a month if it passes a few thousand
    /** Company names from the podcasts and the symbol Yahoo's search gave each, "" for none: each name is asked once. */
    var symbolCache: Map<String, String>
        get() = runCatching { JSONObject(p.getString("symbolCache", "{}")!!) }.getOrDefault(JSONObject()).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
        set(v) = p.edit().putString("symbolCache", JSONObject(v).toString()).apply()

    /** The Hot page's filter chip. */
    var hotFilter: HotFilter
        get() = runCatching { HotFilter.valueOf(p.getString("hotFilter", "")!!) }.getOrDefault(HotFilter.ALL)
        set(v) = p.edit().putString("hotFilter", v.name).apply()

    private fun array(key: String): List<JSONObject> {
        val a = runCatching { JSONArray(p.getString(key, "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map(a::getJSONObject)
    }

    private fun put(key: String, v: List<JSONObject>) = p.edit().putString(key, JSONArray(v).toString()).apply()
}
