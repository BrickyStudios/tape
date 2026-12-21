package io.github.brickystudios.tape

import org.json.JSONObject
import java.time.Instant
import kotlin.math.abs

/**
 * A US stock's current price while New York is shut, once a newer trade comes from a later New York day than the last close:
 * Frankfurt and Stuttgart trade US stocks from 8:00 Frankfurt time, the US pre-market starts at 10:00.
 * [quote]: that price in dollars against the last close, for every place that shows "the current price" (rows, depot, the stock's page);
 * [close]: the official quote, which the alerts keep. The newest trade is the pre-market [ext] when set, else the German [twin] (euros).
 * [twin] is also set when the pre-market wins but Germany traded the same day, because its 5-minute line is today's.
 * [line]: the row's day line in dollars against the last close as its dashed base, so its colour says what the change tag says:
 * today's pre-market when that is the newest price, else Germany's line × EURUSD (Friday's line drew AMZN red next to ▲ +1,6 %).
 */
data class Live(val quote: Quote, val close: Quote, val ext: Ext?, val twin: Quote?, val line: List<Double>?) {
    companion object {
        const val EURUSD = "EURUSD=X"
        /** German listings looked up per check; each stock is asked once, see Store.twinCache. */
        const val LOOKUPS = 5

        /** A stock that trades in New York in dollars; "SAP.DE" or "SHEL.L" have their own exchange's hours. */
        fun us(q: Quote) = '.' !in q.symbol && q.currency == "USD" && Market.region(q.symbol, q.zone) == Region.US

        private fun nyDay(time: Long) = Instant.ofEpochMilli(time).atZone(Region.US.zone).toLocalDate()

        private fun scale(points: List<Double>, from: Double, to: Double) = points.map { it / from * to }

        /**
         * What [close]'s row shows instead of the close, or null to keep it: during the US session, and in the evening, when the newest
         * trade is after hours on the close's own day (the row then keeps the close and the after-hours line under it).
         * [eurusd]: dollars per euro. Only trades newer than the close count.
         */
        // shortcut: Yahoo's German prices come about 15 minutes late, so from 8:00 to 10:00 the row trails Frankfurt by that; upgrade if a free real-time German quote turns up
        fun of(close: Quote, closeLine: List<Double>?, ext: Ext?, twin: Quote?, twinLine: List<Double>?, eurusd: Double?, now: Long): Live? {
            if (!us(close) || Market.status(Region.US, now) == MarketStatus.OPEN) return null
            val pre = ext?.takeIf { it.time > close.time }
            val german = twin?.takeIf { eurusd != null && it.time > close.time }
            val time = maxOf(pre?.time ?: 0L, german?.time ?: 0L)
            if (time == 0L || nyDay(time) <= nyDay(close.time)) return null
            val fromExt = pre != null && pre.time == time
            val price = if (fromExt) pre!!.price else german!!.price * eurusd!!
            val today = german?.takeIf { nyDay(it.time) == nyDay(time) }
            val line = if (fromExt && pre!!.line.size >= 2) pre.line
            else if (today != null && twinLine != null) twinLine.map { it * eurusd!! }
            else closeLine?.let { scale(it, close.previousClose, close.price) } // yesterday's line against its own base, as before
            return Live(close.copy(price = price, previousClose = close.price, time = time), close, pre?.takeIf { fromExt }, today, line)
        }

        private val SUFFIXES = listOf(", Inc.", " Inc.", " Inc", " Corporation", " Corp.", " Corp", ".com", " Holdings", " Ltd.", " PLC", " N.V.", " SE", " Co.", " (The)", " Company")

        /** "Amazon.com, Inc." → "Amazon", "NVIDIA Corporation" → "NVIDIA": Yahoo's search finds German listings by the short name. */
        fun shortName(name: String): String {
            var s = name.trim()
            while (true) {
                val next = SUFFIXES.fold(s) { acc, x -> acc.removeSuffix(x) }.trimEnd(',', '.', ' ')
                if (next == s) return s
                s = next
            }
        }

        /** What to search for: the short name finds most ("Tesla"), the full one some ("Apple Inc."), the symbol the rest. */
        fun queries(f: Favorite): List<String> = listOf(shortName(f.name), f.name.trim(), f.symbol).filter { it.isNotEmpty() }.distinct()

        /** The first stock listed in Germany (Xetra "GER", Frankfurt "FRA") in a search answer, as its Frankfurt symbol "NVD.F"; null for none. */
        fun german(json: String): String? {
            val a = JSONObject(json).optJSONArray("quotes") ?: return null
            return (0 until a.length()).map(a::getJSONObject)
                .firstOrNull { it.optString("quoteType") == "EQUITY" && it.optString("exchange") in setOf("GER", "FRA") }
                ?.optString("symbol")?.substringBefore('.')?.takeIf { it.isNotEmpty() }?.plus(".F")
        }

        /** Both listings Tape reads: Frankfurt ("NVD.F") and Stuttgart ("NVD.SG"), one root on every German exchange. Not Xetra: it closes at 17:30. */
        fun listings(twin: String) = listOf(twin, twin.substringBefore('.') + ".SG")

        /** The fresher of the two, Frankfurt on a tie: Frankfurt is thin for some stocks (on 21.12. MSF.F last traded at 14:03, MSF.SG at 14:40). */
        fun pick(twin: String, quotes: Map<String, Quote>): Quote? = listings(twin).mapNotNull { quotes[it] }.maxByOrNull { it.time }

        /** Another share class or a dead listing is off by more than 10 % in dollars. */
        fun plausible(twin: Quote?, us: Quote, eurusd: Double) = twin != null && abs(twin.price * eurusd / us.price - 1) <= 0.10
    }
}
