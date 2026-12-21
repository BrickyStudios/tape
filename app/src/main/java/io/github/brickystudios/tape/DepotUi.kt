package io.github.brickystudios.tape

import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the depot tab and Home's depot block show, from [rememberDepot]. */
class Depot(
    /** open positions, biggest value first */
    val positions: List<Position>,
    /** all positions, sold-off ones included for what their sales booked */
    val summary: Summary,
    /** the currency the sums are in */
    val home: String,
    /** stocks marked "I own this" without shares entered */
    val bare: List<Favorite>,
    val quotes: Map<String, Quote>,
    /** the rows' right column shows today's move instead of the total gain */
    val today: Boolean,
    val onToday: (Boolean) -> Unit,
    val onHome: (String) -> Unit,
)

/**
 * The depot from the stored lots. [favorites]: the list, for owned stocks without lots. [quotes]: prices of the stocks and the
 * exchange rates ("USDEUR=X"), as MainActivity's `byQuote` (quotes + market). Remembers the Total | Today choice; switching the
 * home currency saves it and checks prices right away, so its rates come in.
 */
@Composable
fun rememberDepot(favorites: List<Favorite>, quotes: Map<String, Quote>): Depot {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    val lots by Wire.lots.collectAsStateWithLifecycle()
    var home by remember { mutableStateOf(store.home) }
    var today by rememberSaveable { mutableStateOf(false) }
    val all = remember(lots, quotes, home) { Portfolio.positions(lots, quotes, home) }
    val open = all.filter { it.shares > 0 }
    return Depot(
        open, remember(all) { Portfolio.summary(all) }, home,
        favorites.filter { f -> f.own && open.none { it.symbol == f.symbol } }, quotes, today,
        onToday = { today = it },
        onHome = { home = it; store.home = it; scope.launch { Squawk.say(ctx, Wire.check(ctx)) } },
    )
}

/**
 * The depot tab's content under its title: the summary, Total | Today and the home currency, a row per position
 * (symbol over "12 × 98.40 $", today's line, value over the gain), owned stocks without a buy, then "+ Add a buy".
 * The watched stocks follow in MainActivity. [onOpen]: a stock's page, with the buy sheet open when `trade` is true.
 * [onAdd]: "+ Add a buy", meant to open search.
 */
fun LazyListScope.depotItems(d: Depot, points: Map<String, List<Double>>, onOpen: (symbol: String, trade: Boolean) -> Unit, onAdd: () -> Unit) {
    if (d.positions.isEmpty()) {
        item(key = "dp:empty") { Text(stringResource(R.string.depot_empty), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
    } else {
        item(key = "dp:sum") { SummaryBlock(d, big = true) }
        item(key = "dp:view") {
            Choice(listOf(stringResource(R.string.depot_total), stringResource(R.string.depot_today)), if (d.today) 1 else 0, Modifier.padding(top = 16.dp, bottom = 8.dp)) { d.onToday(it == 1) }
            HorizontalDivider(color = Hairline)
        }
    }
    items(d.positions, key = { "pos:" + it.symbol }) { p -> PositionRow(p, d.quotes[p.symbol], points[p.symbol], d.today, d.home) { onOpen(p.symbol, false) } }
    items(d.bare, key = { "db:" + it.symbol }) { f ->
        QuoteRow(f.symbol, f.name, d.quotes[f.symbol], points[f.symbol], plain = false, mono = true, stale = null, signal = stringResource(R.string.depot_bare) to Amber) { onOpen(f.symbol, true) }
    }
    item(key = "dp:add") {
        Text(
            "+  " + stringResource(R.string.depot_add_buy),
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onAdd).padding(vertical = 16.dp),
            fontSize = 16.sp, color = Amber,
        )
        HorizontalDivider(color = Hairline)
    }
    if (d.positions.isNotEmpty()) item(key = "dp:home") {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.depot_currency), Modifier.weight(1f), style = MetaStyle)
            Choice(listOf("EUR", "USD"), if (d.home == "USD") 1 else 0) { d.onHome(if (it == 1) "USD" else "EUR") }
        }
    }
}

/**
 * Home's depot block: its label, then value, today and the total gain; without lots one line inviting the first buy.
 * The whole block opens [onClick] (the depot tab). [first]: the top block, so less room above its label.
 */
fun LazyListScope.depotBlock(d: Depot, first: Boolean = false, onClick: () -> Unit) {
    item(key = "hb:depot") {
        Text(stringResource(R.string.depot_title), style = SectionStyle, modifier = Modifier.padding(top = if (first) 8.dp else 32.dp, bottom = 8.dp))
        Box(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
            if (d.positions.isEmpty()) Text(stringResource(R.string.depot_invite), Modifier.heightIn(min = 32.dp), style = MetaStyle.copy(color = Amber))
            else SummaryBlock(d, big = false)
        }
        HorizontalDivider(color = Hairline)
    }
}

/** Value (28 sp on the depot tab), then today and the total gain as money and a change tag, then what sales booked. */
@Composable
private fun SummaryBlock(d: Depot, big: Boolean) {
    val s = d.summary
    Column(Modifier.fillMaxWidth()) {
        if (big) Text(stringResource(R.string.depot_value), style = MetaStyle)
        val priced = d.positions.any { it.value != null }
        Text(
            if (priced) Market.money(s.value, d.home) else "—",
            fontSize = if (big) 28.sp else 16.sp, lineHeight = if (big) 36.sp else 22.sp, fontWeight = if (big) FontWeight.Medium else FontWeight.Normal,
            color = Text1, style = Tnum, maxLines = 1,
        )
        if (!priced) { Text(stringResource(R.string.depot_waiting), style = MetaStyle); return@Column }
        Spacer(Modifier.height(4.dp))
        GainLine(R.string.depot_today, s.today, s.todayPct, d.home)
        GainLine(R.string.depot_gain, s.gain, s.gainPct, d.home)
        if (abs(s.realized) >= 0.005) Text(stringResource(R.string.depot_realized, signed(s.realized, d.home)), style = MetaStyle.merge(Tnum))
    }
}

/** "Today   +340,00 €  ▲ +1,2 %" */
@Composable
private fun GainLine(label: Int, amount: Double, pct: Double?, home: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MetaStyle)
        Text(signed(amount, home), fontSize = 14.sp, color = Text1, style = Tnum, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        ChangeTag(pct)
    }
}

/** One position on the QuoteRow grid: symbol over "12 × 98.40 $" | today's line | value over the total gain or today's move. */
@Composable
private fun PositionRow(p: Position, q: Quote?, points: List<Double>?, today: Boolean, home: String, onClick: () -> Unit) {
    val sub = sharesText(p.shares) + " × " + (p.avg?.let { Market.money(it, p.currency) } ?: "—")
    val value = p.value?.let { Market.money(it, home) } ?: "—"
    val change = if (today) q?.change else p.gainPct
    val spoken = "${p.symbol}, $sub, $value, " + (change?.let { (if (it >= 0) "▲ " else "▼ ") + percent(it) } ?: "")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(vertical = 8.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.symbol, fontSize = 16.sp, color = Text1, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MetaStyle.merge(Tnum), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Sparkline(points, q?.previousClose, Modifier.width(72.dp).height(28.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.widthIn(min = 96.dp), horizontalAlignment = Alignment.End) {
            Text(value, fontSize = 16.sp, color = Text1, style = Tnum, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            ChangeTag(change)
        }
    }
    HorizontalDivider(color = Hairline)
}

/**
 * "Your position" on a stock's page: "12 shares · avg 98.40 $ · worth 1,420 €", the gain, the lots newest first (each removable
 * after a confirm), then Add a buy / Add a sale. Without lots only the Add a buy button. [onTrade] opens the sheet (true: a buy).
 */
@Composable
fun PositionBlock(position: Position?, lots: List<Lot>, home: String, onTrade: (buy: Boolean) -> Unit, onRemove: (Lot) -> Unit) {
    if (lots.isEmpty()) { ActionButton(R.string.depot_add_buy, Amber, Modifier.fillMaxWidth()) { onTrade(true) }; return }
    var removing by remember { mutableStateOf<Lot?>(null) }
    val p = position
    val held = (p?.shares ?: 0.0) > 0
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.depot_position), style = SectionStyle, modifier = Modifier.padding(bottom = 8.dp))
        if (p != null && held) {
            Text(
                listOfNotNull(
                    pluralStringResource(R.plurals.depot_shares, if (p.shares == 1.0) 1 else 2, sharesText(p.shares)),
                    p.avg?.let { stringResource(R.string.depot_avg, Market.money(it, p.currency)) },
                    p.value?.let { stringResource(R.string.depot_worth, Market.money(it, home)) },
                ).joinToString("  ·  "),
                fontSize = 16.sp, lineHeight = 22.sp, color = Text1, style = Tnum,
            )
            p.gain?.let { g ->
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChangeTag(p.gainPct)
                    Spacer(Modifier.width(8.dp))
                    Text(signed(g, home), style = MetaStyle.copy(color = Text1).merge(Tnum))
                }
            }
        }
        p?.realized?.takeIf { abs(it) >= 0.005 }?.let { Text(stringResource(R.string.depot_realized, signed(it, home)), style = MetaStyle.merge(Tnum), modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(8.dp))
        lots.sortedByDescending { it.time }.forEach { l ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(day(l.time), Modifier.width(104.dp), style = MetaStyle.merge(Tnum), maxLines = 1)
                Text(lotText(l), Modifier.weight(1f), fontSize = 16.sp, color = Text1, style = Tnum, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { removing = l }) { Icon(Icons.Filled.Close, stringResource(R.string.remove), tint = Text3) }
            }
            HorizontalDivider(color = Hairline)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(R.string.depot_add_buy, Amber, Modifier.weight(1f)) { onTrade(true) }
            if (held) ActionButton(R.string.depot_add_sale, Text1, Modifier.weight(1f)) { onTrade(false) }
        }
    }
    removing?.let { l ->
        AlertDialog(
            onDismissRequest = { removing = null },
            confirmButton = { TextButton(onClick = { onRemove(l); removing = null }) { Text(stringResource(R.string.remove), color = Down) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.depot_cancel), color = Text2) } },
            title = { Text(stringResource(if (l.shares > 0) R.string.depot_remove_buy else R.string.depot_remove_sale)) },
            text = { Text(day(l.time) + "  ·  " + lotText(l)) },
            // Raised is the theme's surface: without 0 dp, Material tints it with the amber primary
            containerColor = Raised, titleContentColor = Text1, textContentColor = Text2, tonalElevation = 0.dp,
        )
    }
}

/**
 * "With leverage" on a stock's page: today's move ([change], percent) × 2, × 5 and × 10 for a long, a loss stopping at −100 %,
 * the fall that makes each worthless, and one line on what the sum leaves out. Nothing while there is no price.
 */
@Composable
fun LeverBlock(change: Double?) {
    if (change == null || change.isNaN()) return
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.lever_title), style = SectionStyle, modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))
        listOf(2, 5, 10).forEach { x ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("×$x", Modifier.width(48.dp), fontSize = 16.sp, color = Text1, style = Tnum)
                ChangeTag(Portfolio.lever(change, x))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.lever_today), Modifier.weight(1f), style = MetaStyle)
                Text(stringResource(R.string.lever_wipeout, Portfolio.wipeout(x).roundToInt()), style = MetaStyle.merge(Tnum), maxLines = 1)
            }
        }
        Text(stringResource(R.string.lever_note), style = MetaStyle.copy(color = Text3), modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * The sheet to enter a buy or a sale of [symbol]: Buy | Sell, shares (fractions, "," or "."), price per share prefilled with
 * [price] in the stock's [currency], switchable to the [home] currency (the prefill converts with it), and the day, today unless
 * picked. A sale cannot exceed [held]. [quotes] carry the exchange rates. [onSave] gets the new lot; saving is the caller's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeSheet(
    symbol: String, buy: Boolean, price: Double?, currency: String, home: String, quotes: Map<String, Quote>, held: Double,
    onSave: (Lot) -> Unit, onDismiss: () -> Unit,
) {
    val own = currency.ifEmpty { home }
    fun prefill(c: String) = price?.let { p -> Portfolio.rate(own, c, quotes)?.let { plain(p * it) } }.orEmpty()
    var isBuy by remember { mutableStateOf(buy) }
    var cur by remember { mutableStateOf(own) }
    var shares by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf(prefill(own)) }
    var edited by remember { mutableStateOf(false) }
    // UTC midnight of a picked day, as the DatePicker gives it; null is today
    var picked by remember { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf(false) }
    val n = Portfolio.amount(shares)
    val px = Portfolio.amount(priceText)
    val tooMany = !isBuy && n != null && n > held + 1e-9
    val ok = n != null && px != null && !tooMany
    val focus = remember { FocusRequester() }

    // fully open from the start: half open, the keyboard covered the Save button
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink, contentColor = Text1, dragHandle = { BottomSheetDefaults.DragHandle(color = Text3) }) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        fun save() {
            val now = System.currentTimeMillis()
            onSave(Lot(now, symbol, if (isBuy) n!! else -n!!, px!!, cur, picked?.let(::noon) ?: now))
        }
        // imePadding: with the keyboard open, Save stays above it instead of under it
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(symbol, fontSize = 16.sp, fontFamily = FontFamily.Monospace, color = Text1)
            Choice(listOf(stringResource(R.string.depot_buy), stringResource(R.string.depot_sell)), if (isBuy) 0 else 1) { isBuy = it == 0 }
            Field(shares, { shares = it }, stringResource(R.string.depot_shares_label), null, Modifier.focusRequester(focus))
            if (tooMany) Text(stringResource(R.string.depot_too_many, sharesText(held)), style = MetaStyle.copy(color = Down))
            Field(priceText, { priceText = it; edited = true }, stringResource(R.string.depot_price_label), cur, onDone = { if (ok) save() })
            if (own != home) Choice(listOf(own, home), if (cur == own) 0 else 1) {
                val c = if (it == 0) own else home
                if (!edited) priceText = prefill(c)
                cur = c
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { picking = true }, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.depot_date), Modifier.weight(1f), style = MetaStyle)
                Text(picked?.let { day(noon(it)) } ?: stringResource(R.string.depot_today), fontSize = 16.sp, color = Text1, style = Tnum)
            }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Pill).background(if (ok) Amber else Raised)
                    .clickable(enabled = ok, role = Role.Button, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.depot_save), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (ok) Ink else Text3) }
        }
    }
    if (picking) {
        val today = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = picked ?: today,
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { picked = state.selectedDateMillis?.takeIf { it != today }; picking = false }) { Text(stringResource(R.string.depot_ok), color = Amber) } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.depot_cancel), color = Text2) } },
            colors = DatePickerDefaults.colors(containerColor = Raised), tonalElevation = 0.dp,
        ) { DatePicker(state, colors = DatePickerDefaults.colors(containerColor = Raised)) }
    }
}

/** A choice of two or three, like the chart's ranges: the chosen one on Raised, 48 dp high. */
@Composable
private fun Choice(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Raised else Ink)
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, fontSize = 14.sp, color = if (on) Text1 else Text2) }
        }
    }
}

/** A number field on Raised like search, decimal keyboard; only digits and a separator get in. */
@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, suffix: String?, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) },
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        // the last field saves from the keyboard's own key
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Text1, unfocusedTextColor = Text1, cursorColor = Amber,
            focusedContainerColor = Raised, unfocusedContainerColor = Raised,
            focusedBorderColor = Hairline, unfocusedBorderColor = Hairline,
            focusedLabelColor = Text2, unfocusedLabelColor = Text2, focusedSuffixColor = Text2, unfocusedSuffixColor = Text2,
        ),
    )
}

/** A pill like the follow buttons: Raised, the label in [color] (amber for the main action), sinks while pressed. */
@Composable
private fun ActionButton(label: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 48.dp).pressable(source).clip(Pill).background(Raised).clickable(source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(label), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = color) }
}

/** "12" or "0.5": shares as typed, up to 6 places. */
private fun sharesText(n: Double): String = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 6 }.format(n)

/** A price to edit: no grouping, the phone's separator, 4 places under 10 like [Market.number]. */
private fun plain(v: Double): String = NumberFormat.getNumberInstance().apply { isGroupingUsed = false; maximumFractionDigits = if (abs(v) < 10) 4 else 2 }.format(v)

/** "+219,00 €" / "−42,10 €" */
private fun signed(v: Double, currency: String): String = (if (v >= 0.005) "+" else if (v <= -0.005) "−" else "") + Market.money(abs(v), currency)

/** "+10 @ 98,40 $" for a buy, "−5 @ 120,00 $" for a sale. */
private fun lotText(l: Lot): String = (if (l.shares > 0) "+" else "−") + sharesText(abs(l.shares)) + " @ " + Market.money(l.price, l.currency)

private fun day(time: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

/** The picked day at noon on the phone's clock, so it stays that day in any time zone and sorts after the morning's lots. */
private fun noon(utcDay: Long): Long =
    Instant.ofEpochMilli(utcDay).atZone(ZoneOffset.UTC).toLocalDate().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
