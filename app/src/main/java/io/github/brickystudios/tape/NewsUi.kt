package io.github.brickystudios.tape

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import kotlin.math.roundToLong

/** The chips over the news, one chosen at a time and kept in [Store.newsFilter]. */
enum class NewsFilter(val label: Int) {
    IMPORTANT(R.string.news_important), MINE(R.string.news_mine), MARKET(R.string.news_market), VOICES(R.string.news_voices),
}

/** Rows the news shows at first, and how many each "Show more" adds. */
const val NEWS_ROWS = 30

/**
 * What matters from the last 48 hours, newest first: headlines about your stocks that report an event ([Alerts.kind]) and market
 * headlines with one of your alert [words]. The News tab's "Important" and Home's IMPORTANT block (first 5 of [News.cluster]) both use it.
 * [stock]: headlines tagged to your stocks, [wire]: the market feeds, as MainActivity tags them.
 */
fun importantNews(stock: List<Item>, wire: List<Item>, words: List<String>, now: Long): List<Item> =
    (stock.filter { Alerts.kind(it.title, it.source) != null } + wire.filter { Alerts.alertWord(it.title, words) != null })
        .filter { it.time >= now - 48 * HOUR }.distinctBy { it.id }.sortedByDescending { it.time }

/**
 * The News tab's content under its title: the filter chips, then the chosen headlines under day headers ("Today", "Yesterday", a date),
 * each story once with its other sources as "+2" ([News.cluster]), at most [rows] of them and then "Show more".
 *
 * [stock]: headlines tagged to your stocks (MainActivity's `watchlist`); [wire]: the market feeds, tagged; [voices]: videos and posts
 * tagged by [Voices.symbols] (`voicesTagged`). [voicesOn]: YouTube or X is on, else the Voices chip is gone and a stored Voices
 * shows Important. [words]: the alert words. [filter]: the chosen chip; [onFilter] should save it in [Store.newsFilter].
 * [rows]: start at [NEWS_ROWS]; [onMore] should add [NEWS_ROWS], and a new filter start again at [NEWS_ROWS].
 * [onOpen]: a symbol chip above the videos opens that stock.
 */
fun LazyListScope.newsItems(
    stock: List<Item>, wire: List<Item>, voices: List<Item>, voicesOn: Boolean, now: Long, words: List<String>,
    filter: NewsFilter, onFilter: (NewsFilter) -> Unit, rows: Int, onMore: () -> Unit, onOpen: (String) -> Unit,
) {
    val chosen = if (filter == NewsFilter.VOICES && !voicesOn) NewsFilter.IMPORTANT else filter
    item(key = "news:filter") { FilterRow(chosen, voicesOn, onFilter) }
    val stories = when (chosen) {
        NewsFilter.IMPORTANT -> News.cluster(importantNews(stock, wire, words, now))
        NewsFilter.MINE -> News.cluster(stock)
        NewsFilter.MARKET -> News.cluster(wire)
        // videos and posts are opinions: each stands on its own, never folded into another
        NewsFilter.VOICES -> voices.map { it to 0 }
    }
    if (chosen == NewsFilter.VOICES) Voices.talk(voices, now).takeIf { it.isNotEmpty() }?.let { talk -> item(key = "news:talk") { TalkChips(talk, onOpen) } }
    if (stories.isEmpty()) {
        val empty = when (chosen) {
            NewsFilter.IMPORTANT -> R.string.news_empty_important
            NewsFilter.MINE -> R.string.news_empty_mine
            NewsFilter.MARKET -> R.string.empty_news
            NewsFilter.VOICES -> R.string.news_empty_voices
        }
        item(key = "news:empty") { Text(stringResource(empty), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
        return
    }
    val zone = ZoneId.systemDefault()
    val today = Agenda.dayStart(now, zone)
    stories.take(rows).groupBy { Agenda.dayStart(it.first.time, zone) }.entries.forEachIndexed { i, (day, group) ->
        // rounded: a day with a clock change has 23 or 25 hours
        item(key = "news:day:$day") { DayHeader(day, ((day - today) / (24.0 * HOUR)).roundToLong(), first = i == 0) }
        items(group, key = { "news:" + it.first.id }) { (headline, others) ->
            // a market headline says which alert word brought it, as on the old Market tab
            val tag = if (headline.wire) Alerts.alertWord(headline.title, words)?.let { stringResource(R.string.alert_word_tag) + " " + it } else null
            HeadlineRow(headline, now, tag, others)
        }
    }
    if (stories.size > rows) item(key = "news:more") {
        Text(
            stringResource(R.string.news_more),
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onMore).padding(vertical = 16.dp),
            fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Text1,
        )
        HorizontalDivider(color = Hairline)
    }
}

/** Important · My stocks · Market · Voices: single choice, read as tabs; the chosen one filled and in weight 500, so it shows without colour. */
@Composable
private fun FilterRow(chosen: NewsFilter, voicesOn: Boolean, onFilter: (NewsFilter) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NewsFilter.entries.filter { it != NewsFilter.VOICES || voicesOn }.forEach { f ->
            val on = f == chosen
            Chip(on, { onFilter(f) }) {
                Text(stringResource(f.label), fontSize = 14.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) Text1 else Text2, maxLines = 1)
            }
        }
    }
}

/**
 * "Talked about most today: NVDA 4 · TSLA 2", the symbols in mono, each opens its stock, the counts muted.
 * The same look as MainActivity's TalkRow, which can go once the Voices sections move here.
 */
@Composable
fun TalkChips(talk: List<Pair<String, Int>>, onOpen: (String) -> Unit) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(stringResource(R.string.voices_talk), style = MetaStyle)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            talk.forEach { (symbol, n) ->
                Chip(null, { onOpen(symbol) }) {
                    Text(symbol, fontSize = 14.sp, fontFamily = FontFamily.Monospace, color = Text1)
                    Spacer(Modifier.width(6.dp))
                    Text(n.toString(), fontSize = 13.sp, color = Text3, style = Tnum)
                }
            }
        }
    }
}

/**
 * A chip as in the voices row: 8 dp corners, 40 dp to see, 48 dp to touch. [on] null: a button on `Raised`.
 * true / false: a filter, chosen on `Raised`, not chosen only outlined.
 */
@Composable
private fun Chip(on: Boolean?, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).clip(shape)
            .then(if (on == false) Modifier.border(1.dp, Hairline, shape) else Modifier.background(Raised))
            .then(if (on == null) Modifier.clickable(onClick = onClick) else Modifier.selectable(on, role = Role.Tab, onClick = onClick))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
