package io.github.brickystudios.tape

import java.util.Currency
import java.util.Locale

/** One buy ([shares] > 0) or sale ([shares] < 0) of [symbol] at [price] per share in [currency], on [time]. */
data class Lot(val id: Long, val symbol: String, val shares: Double, val price: Double, val currency: String, val time: Long)

/**
 * One stock's holding after all its lots, by the average-cost method.
 * [avg] is in the stock's own [currency]; every other amount is in the home currency and null while a price or an exchange rate is missing.
 */
data class Position(
    val symbol: String,
    val shares: Double,
    val currency: String,
    val avg: Double?,
    val cost: Double?,
    val value: Double?,
    /** shares × (price − yesterday's close) */
    val today: Double?,
    /** gain or loss booked by sales */
    val realized: Double?,
    /** share of the depot's value, 0..1 */
    val weight: Double? = null,
) {
    val gain: Double? get() = if (value != null && cost != null) value - cost else null
    val gainPct: Double? get() = gain?.let { g -> cost?.takeIf { it > 0 }?.let { g / it * 100 } }
}

/** The whole depot in the home currency. Only priced positions count, so a stock still waiting for its price does not read as a loss. */
data class Summary(val value: Double, val cost: Double, val today: Double, val realized: Double) {
    val gain: Double get() = value - cost
    val gainPct: Double? get() = if (cost > 0) gain / cost * 100 else null
    /** today's gain against yesterday's value */
    val todayPct: Double? get() = (value - today).takeIf { it > 0 }?.let { today / it * 100 }
}

/** The depot's arithmetic, no phone needed. Tested in PortfolioTest. */
object Portfolio {
    /** Yahoo quotes some markets in their minor unit: London in pence ("GBp"), Johannesburg in cents, Tel Aviv in agorot. */
    private val MINOR = mapOf("GBp" to "GBP", "GBX" to "GBP", "ZAc" to "ZAR", "ILA" to "ILS")

    private fun major(c: String) = MINOR[c] ?: c
    private fun units(c: String) = if (c in MINOR) 100.0 else 1.0

    /** "EUR" when the phone speaks German or its country pays in euro, otherwise "USD". */
    fun defaultHome(locale: Locale): String =
        if (locale.language == "de" || runCatching { Currency.getInstance(locale).currencyCode }.getOrNull() == "EUR") "EUR" else "USD"

    /** Yahoo's exchange-rate symbols for these currencies into [home]: "USDEUR=X" is the price of 1 USD in EUR. Pence ask for the pound. */
    fun fxSymbols(currencies: Collection<String>, home: String): List<String> =
        currencies.map(::major).filter { it.isNotEmpty() && it != major(home) }.distinct().map { "$it${major(home)}=X" }

    /** What 1 [from] is worth in [to], from the "USDEUR=X" quotes (or the reverse pair); null while the rate has not come in. */
    fun rate(from: String, to: String, quotes: Map<String, Quote>): Double? {
        val scale = units(to) / units(from)
        val f = major(from)
        val t = major(to)
        if (f == t) return scale
        val r = quotes["$f$t=X"]?.price ?: quotes["$t$f=X"]?.price?.let { 1 / it } ?: return null
        return r * scale
    }

    /** A typed amount, "1,5" or "1.5"; null unless it is a positive number. */
    fun amount(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /**
     * [symbol]'s holding from its lots, oldest first. A sale lowers shares and cost at the average price and books the difference
     * as realized gain; it never sells more than is held. Null when the stock has no lots.
     */
    fun position(symbol: String, lots: List<Lot>, quotes: Map<String, Quote>, home: String): Position? {
        val mine = lots.filter { it.symbol == symbol }.sortedWith(compareBy({ it.time }, { it.id }))
        if (mine.isEmpty()) return null
        val q = quotes[symbol]
        val cur = q?.currency?.ifEmpty { null } ?: mine.first().currency
        var shares = 0.0
        var cost = 0.0
        var realized = 0.0
        for (l in mine) {
            // shortcut: a lot in another currency converts at today's rate, so currency gains since the buy are left out; upgrade with Yahoo's daily FX history when someone asks
            // a missing rate turns the money into NaN, which ends up as null below; the shares still count
            val price = l.price * (rate(l.currency, cur, quotes) ?: Double.NaN)
            if (l.shares > 0) {
                shares += l.shares
                cost += l.shares * price
            } else {
                val sold = minOf(-l.shares, shares)
                val avg = if (shares > 0) cost / shares else 0.0
                realized += sold * (price - avg)
                cost -= sold * avg
                shares -= sold
            }
        }
        // 0.1 + 0.2 − 0.3 is not quite 0: a position sold in fractions closes
        if (shares < 1e-9) { shares = 0.0; cost = 0.0 }
        val fx = rate(cur, home, quotes)
        fun Double.known() = takeUnless { it.isNaN() }
        return Position(
            symbol, shares, cur,
            avg = if (shares > 0) (cost / shares).known() else null,
            cost = fx?.let { cost * it }?.known(),
            value = if (q != null && fx != null) shares * q.price * fx else null,
            // shortcut: a lot bought today counts from yesterday's close, not from its own price; upgrade when someone asks
            today = if (q != null && fx != null) shares * (q.price - q.previousClose) * fx else null,
            realized = fx?.let { realized * it }?.known(),
        )
    }

    /** Shares of [symbol] held now: 0 after everything was sold. */
    fun shares(symbol: String, lots: List<Lot>): Double = position(symbol, lots, emptyMap(), "")?.shares ?: 0.0

    /** Every stock with lots, open ones by value (biggest first), then those sold off; each with its weight in the depot. */
    fun positions(lots: List<Lot>, quotes: Map<String, Quote>, home: String): List<Position> {
        val all = lots.map { it.symbol }.distinct().mapNotNull { position(it, lots, quotes, home) }
        val total = all.sumOf { it.value ?: 0.0 }
        return all.map { p -> p.copy(weight = p.value?.takeIf { total > 0 }?.let { it / total }) }
            .sortedWith(compareByDescending<Position> { it.shares > 0 }.thenByDescending { it.value ?: 0.0 })
    }

    fun summary(positions: List<Position>): Summary {
        val priced = positions.filter { it.value != null && it.cost != null }
        return Summary(priced.sumOf { it.value!! }, priced.sumOf { it.cost!! }, priced.sumOf { it.today ?: 0.0 }, positions.sumOf { it.realized ?: 0.0 })
    }

    /** Today's move of a long position with this leverage: a loss stops at −100 %, the money is gone. */
    fun lever(change: Double, times: Int): Double = maxOf(change * times, -100.0)

    /** The fall that wipes out a long position with this leverage: −10 % at ×10. */
    fun wipeout(times: Int): Double = 100.0 / times
}
