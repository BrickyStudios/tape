package io.github.brickystudios.tape

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * What the Hot page and Home's Hot block show, from [rememberHot]. [all]: the top 15 of everything (Home's block takes 3);
 * [shown]: the top 15 under the chosen [filter]; [prices]: each stock's quote, else its mover's own price.
 * [posts] is empty while Setup's Reddit posts are off. [choose] switches the filter chip and remembers it.
 */
class HotView(
    val all: List<HotStock>, val shown: List<HotStock>, val filter: HotFilter, val prices: Map<String, Quote>,
    val episodes: List<Episode>, val mentions: List<Mention>, val posts: List<Post>, val choose: (HotFilter) -> Unit,
)

/**
 * Ranks what is hot from [Wire]'s mentions, movers, episodes, earnings, Reddit posts (when on in Setup) and the investors' videos and
 * posts (when YouTube or X is on). [quotes]: the app's prices by symbol; [favorites] tag your stocks by their names; [now] the clock.
 * Ranks again when an input changes, and every 10 minutes for the time windows.
 */
@Composable
fun rememberHot(favorites: List<Favorite>, quotes: Map<String, Quote>, now: Long): HotView {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val mentions by Wire.mentions.collectAsStateWithLifecycle()
    val movers by Wire.movers.collectAsStateWithLifecycle()
    val episodes by Wire.episodes.collectAsStateWithLifecycle()
    val earnings by Wire.earnings.collectAsStateWithLifecycle()
    val posts by Wire.posts.collectAsStateWithLifecycle()
    val voiceItems by Wire.voices.collectAsStateWithLifecycle()
    val checked by Wire.lastCheck.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(store.hotFilter) }
    // Setup's switches, read again after each check like the rest of the app: what is off does not count
    val shownPosts = if (remember(checked) { store.redditPosts }) posts else emptyList()
    val voices = if (remember(checked) { store.youtubeOn || store.xOn }) voiceItems else emptyList()
    val prices = remember(quotes, movers) { movers.associate { it.symbol to it.quote } + quotes }
    val names = remember(episodes) { store.symbolCache.entries.filter { it.value.isNotEmpty() }.associate { it.value to it.key } }
    val zone = remember { ZoneId.systemDefault() }
    // the 30-second clock would rank again for nothing; the windows (48 hours, 3 days) only need the 10 minutes
    val tick = now / (10 * MINUTE)
    fun rank(f: HotFilter) = Hot.rank(mentions, movers, episodes, voices, shownPosts, earnings, prices, now, zone, favorites, names, f)
    val all = remember(mentions, movers, episodes, voices, shownPosts, earnings, prices, favorites, tick) { rank(HotFilter.ALL) }
    val shown = remember(all, filter) { if (filter == HotFilter.ALL) all else rank(filter) }
    return HotView(all, shown, filter, prices, episodes, mentions, shownPosts) { filter = it; store.hotFilter = it }
}

/**
 * The Hot page under its title ([R.string.tab_hot]): the risk line, the filter chips, the ranked rows, the podcasts' latest episodes,
 * then Reddit. [onOpen] opens a stock's page.
 */
fun LazyListScope.hotItems(hot: HotView, now: Long, onOpen: (String) -> Unit) {
    item(key = "hot:risk") { Text(stringResource(R.string.hot_risk), style = MetaStyle.copy(color = Text3), modifier = Modifier.padding(bottom = 8.dp)) }
    item(key = "hot:filters") { Filters(hot.filter, hot.choose) }
    if (hot.shown.isEmpty()) item(key = "hot:empty") { Text(stringResource(R.string.hot_empty), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
    items(hot.shown, key = { "hot:s:" + it.symbol }) { b -> HotRow(b, hot.prices[b.symbol]) { onOpen(b.symbol) } }
    val latest = hot.episodes.groupBy { it.show }.values.map { eps -> eps.maxBy { it.time } }.sortedByDescending { it.time }
    if (latest.isNotEmpty()) {
        item(key = "hot:podcasts") { HotSection(R.string.hot_podcasts) }
        items(latest, key = { "hot:ep:" + it.link }) { EpisodeRow(it, now, onOpen) }
    }
    if (hot.mentions.isNotEmpty()) {
        item(key = "hot:reddit") { HotSection(R.string.section_reddit) }
        item(key = "hot:reddit-note") { Text(stringResource(R.string.reddit_note), style = MetaStyle.copy(color = Text3), modifier = Modifier.padding(bottom = 8.dp)) }
        items(hot.mentions.take(5), key = { "hot:rd:" + it.symbol }) { m -> MentionRow(m, hot.prices[m.symbol]) { onOpen(m.symbol) } }
    }
    if (hot.posts.isNotEmpty()) {
        item(key = "hot:posts") { HotSection(R.string.section_posts) }
        items(Reddit.top(hot.posts, "wallstreetbets") + Reddit.top(hot.posts, "mauerstrassenwetten"), key = { "hot:rp:" + it.id }) { PostRow(it, now) }
    }
}

/** Home's Hot block: the 3 hottest stocks, then "More bets ›" ([onMore], to the Hot tab). [onOpen] opens a stock's page. */
fun LazyListScope.hotBlock(hot: HotView, onOpen: (String) -> Unit, onMore: () -> Unit) {
    if (hot.all.isEmpty()) item(key = "hotb:empty") { Text(stringResource(R.string.hot_empty), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
    items(hot.all.take(3), key = { "hotb:" + it.symbol }) { b -> HotRow(b, hot.prices[b.symbol]) { onOpen(b.symbol) } }
    item(key = "hotb:more") {
        Text(stringResource(R.string.hot_more), Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onMore).padding(vertical = 14.dp), fontSize = 14.sp, color = Text2)
    }
}

@Composable
private fun HotSection(label: Int) = Text(stringResource(label), style = SectionStyle, modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))

/** All · Reddit · Podcasts · Movers, drawn like the chart's range buttons: the chosen one on Raised. */
@Composable
private fun Filters(on: HotFilter, onChoose: (HotFilter) -> Unit) {
    val labels = listOf(HotFilter.ALL to R.string.hot_filter_all, HotFilter.REDDIT to R.string.hot_filter_reddit, HotFilter.PODCASTS to R.string.hot_filter_podcasts, HotFilter.MOVERS to R.string.hot_filter_movers)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { (f, label) ->
            val chosen = f == on
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).background(if (chosen) Raised else Ink).semantics { selected = chosen }
                    .clickable(role = Role.Tab) { onChoose(f) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(label), fontSize = 14.sp, color = if (chosen) Text1 else Text2) }
        }
    }
}

/** Symbol over name | price over change, 72 dp like a quote row; under it why it is hot, the strongest reason in amber. */
@Composable
private fun HotRow(b: HotStock, quote: Quote?, onClick: () -> Unit) {
    val reasons = b.reasons.map { reasonText(it) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).semantics(mergeDescendants = true) {}.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(b.symbol, fontSize = 16.sp, color = Text1, fontFamily = FontFamily.Monospace, maxLines = 1)
                Text(b.name, style = MetaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.widthIn(min = 96.dp), horizontalAlignment = Alignment.End) {
                Text(quote?.let { priceText(it, plain = false) } ?: "—", fontSize = 16.sp, color = Text1, style = Tnum, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                ChangeTag(quote?.change)
            }
        }
        Text(
            buildAnnotatedString {
                reasons.forEachIndexed { i, r ->
                    if (i == 0) withStyle(SpanStyle(color = Amber)) { append(r) } else append("  ·  $r")
                }
            },
            style = MetaStyle.merge(Tnum), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
    HorizontalDivider(color = Hairline)
}

@Composable
private fun reasonText(r: Reason): String = when (r) {
    is Reason.Mentions -> stringResource(R.string.hot_mentions, NumberFormat.getIntegerInstance().format(r.mentions))
    is Reason.Rising -> stringResource(R.string.hot_rising, r.factor.roundToInt())
    is Reason.Move -> (if (r.change > 0) "▲ " else "▼ ") + stringResource(R.string.hot_move, percent(r.change))
    is Reason.Volume -> stringResource(R.string.hot_volume, r.ratio.roundToInt())
    is Reason.Podcast -> r.show
    is Reason.Investors -> pluralStringResource(R.plurals.hot_investors, r.count, r.count)
    is Reason.Posts -> pluralStringResource(R.plurals.hot_posts, r.count, r.count)
    is Reason.Earnings -> stringResource(R.string.hot_earnings, earningsDay(r.time))
}

/** "Thu", or "today". Within the 3 days of the reason, the same weekday is today. */
@Composable
private fun earningsDay(time: Long): String {
    // a date without a time comes as midnight UTC: read in America's time it would be the day before
    val day = SimpleDateFormat("EEE", Locale.getDefault()).apply { if (time % (24 * HOUR) == 0L) timeZone = TimeZone.getTimeZone("UTC") }.format(Date(time))
    return if (day == SimpleDateFormat("EEE", Locale.getDefault()).format(Date())) stringResource(R.string.hot_today) else day
}

/** The latest episode of one show: title and day open it in Apple Podcasts, its stocks as chips below open their pages. */
@Composable
private fun EpisodeRow(e: Episode, now: Long, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = if (e.symbols.isEmpty()) 0.dp else 8.dp)) {
        Column(Modifier.fillMaxWidth().clickable { open(ctx, e.link) }.padding(vertical = 12.dp)) {
            Text(e.title, style = HeadlineStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(e.show + "  ·  " + clock(ctx, e.time, now), style = MetaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.symbols.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            e.symbols.forEach { s ->
                // 40 dp to see, like the talk chips; 48 dp to touch
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(s) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.height(40.dp).clip(RoundedCornerShape(8.dp)).background(Raised).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(s, fontSize = 14.sp, fontFamily = FontFamily.Monospace, color = Text1, maxLines = 1)
                    }
                }
            }
        }
    }
    HorizontalDivider(color = Hairline)
}
