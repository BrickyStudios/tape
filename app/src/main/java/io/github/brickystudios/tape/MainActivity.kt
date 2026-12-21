package io.github.brickystudios.tape

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// the tabs; Notify opens them by these numbers
const val HOME = 0
const val PORTFOLIO = 1
const val NEWS = 2
const val HOT = 3

// the deeper pages over the tabs (the Market page is Notify.PAGE_MARKET, a push opens it)
private const val DATES_PAGE = "dates"
private const val SETUP_PAGE = "setup"
private const val CUSTOMIZE_PAGE = "customize"

class MainActivity : ComponentActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val tab = mutableIntStateOf(HOME)
    private val opened = mutableStateOf<String?>(null)
    private val page = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notify.channels(this)
        Wire.load(this)
        Tick.arm(this)
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        follow(intent)
        // release builds only: a debug build carries another key and could never install the update
        if (!BuildConfig.DEBUG) lifecycleScope.launch { Updater.check(this@MainActivity, manual = false) }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Raised, primary = Amber, onPrimary = Ink), typography = AppType) {
                Box(Modifier.fillMaxSize().background(Ink).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                    // phones fill the width; tablets keep a readable column
                    Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) { App(tab, opened, page) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    /** A push says where to go: a tab, a deeper page over it (the morning overview: Market), or a stock's page. */
    private fun follow(intent: Intent) {
        if (intent.hasExtra(Notify.EXTRA_TAB)) {
            tab.intValue = intent.getIntExtra(Notify.EXTRA_TAB, HOME)
            page.value = intent.getStringExtra(Notify.EXTRA_PAGE)
        }
        intent.getStringExtra(Notify.EXTRA_SYMBOL)?.let { opened.value = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(tab: MutableIntState, opened: MutableState<String?>, page: MutableState<String?>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by Wire.items.collectAsStateWithLifecycle()
    val checked by Wire.lastCheck.collectAsStateWithLifecycle()
    val checking by Wire.checking.collectAsStateWithLifecycle()
    val quotes by Wire.quotes.collectAsStateWithLifecycle()
    val market by Wire.market.collectAsStateWithLifecycle()
    val dayLines by Wire.points.collectAsStateWithLifecycle()
    val ext by Wire.ext.collectAsStateWithLifecycle()
    val twins by Wire.twins.collectAsStateWithLifecycle()
    val releases by Wire.releases.collectAsStateWithLifecycle()
    val earnings by Wire.earnings.collectAsStateWithLifecycle()
    val mentions by Wire.mentions.collectAsStateWithLifecycle()
    val cot by Wire.cot.collectAsStateWithLifecycle()
    val levels by Wire.levels.collectAsStateWithLifecycle()
    val voiceItems by Wire.voices.collectAsStateWithLifecycle()
    val store = remember { Store(ctx) }
    var favorites by remember { mutableStateOf(store.favorites) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pulled by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    // search opened from "+ Add a buy": the stock picked there opens with the buy sheet (trade)
    var buying by remember { mutableStateOf(false) }
    var trade by remember { mutableStateOf(false) }
    var newsFilter by remember { mutableStateOf(store.newsFilter) }
    var newsRows by remember { mutableIntStateOf(NEWS_ROWS) }
    val search = remember { SearchState() }
    val still = reducedMotion()
    val pager = rememberPagerState(initialPage = tab.intValue) { 4 }
    // only News counts new headlines; before 0.10.0 the Watchlist's "seen" (0) did, so its count carries over once
    val seen = remember { mutableLongStateOf(store.seen(NEWS).takeIf { it > 0 } ?: store.seen(0)) }
    fun markSeen(t: Int) { if (t == NEWS) { val n = System.currentTimeMillis(); seen.longValue = n; store.seen(NEWS, n) } }

    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        favorites = store.favorites
        Wire.foreground = true
        val job = scope.launch { Squawk.say(ctx, Wire.check(ctx)) }
        onPauseOrDispose { Wire.foreground = false; job.cancel(); markSeen(tab.intValue) }
    }
    // a tap on a tab or a push moves the pages; a swipe that settles moves the tab
    LaunchedEffect(tab.intValue) { if (pager.currentPage != tab.intValue) { if (still) pager.scrollToPage(tab.intValue) else pager.animateScrollToPage(tab.intValue) } }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { tab.intValue = it } }
    // leaving a tab marks what was on it as seen, so its count starts again from zero
    var shownTab by remember { mutableIntStateOf(tab.intValue) }
    LaunchedEffect(tab.intValue) { markSeen(shownTab); shownTab = tab.intValue }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } } // clocks turn from amber to grey
    fun refresh() = scope.launch { pulled = true; val say = Wire.check(ctx, stocksNow = true); pulled = false; Squawk.say(ctx, say) }
    fun follow(f: Favorite, own: Boolean?) {
        val adding = own != null && favorites.none { it.symbol == f.symbol }
        favorites = store.follow(f, own)
        if (adding) scope.launch { Wire.check(ctx, stocksNow = true) } // news, prices and levels for it right away
    }
    fun openStock(symbol: String, withTrade: Boolean = false) { trade = withTrade; opened.value = symbol }

    // tagging 600 headlines against every stock is the heaviest work on screen: only when headlines or stocks change, never per frame
    val all = items.orEmpty()
    val watchlist = remember(all, favorites) { all.map { News.tag(it, favorites) }.filter { it.tickers.isNotEmpty() } }
    val wire = remember(all, favorites) { all.filter { it.wire }.map { News.tag(it, favorites) } }
    // videos and posts are opinions, kept apart from the news: tagged to any stock they name, shown in their own sections, never ringing
    val voicesTagged = remember(voiceItems, favorites) { voiceItems.map { it.copy(tickers = Voices.symbols(it.title, favorites)) } }
    val voicesMine = remember(voicesTagged, favorites) { favorites.mapTo(HashSet()) { it.symbol }.let { mine -> voicesTagged.filter { v -> v.tickers.any { it in mine } } } }
    val voicesOn = remember(checked) { store.youtubeOn || store.xOn }
    val words = remember(checked) { store.words }
    // the News tab counts what its Important and My stocks chips would show new
    val newsCount = remember(watchlist, wire, words, seen.longValue) {
        Alerts.newCount((watchlist + wire.filter { Alerts.alertWord(it.title, words) != null }).distinctBy { it.id }, seen.longValue)
    }
    val counts = listOf(0, 0, newsCount, 0)
    // the 48-hour window only needs the minute
    val minute = now / MINUTE
    val homeNews = remember(watchlist, wire, words, minute) { News.cluster(importantNews(watchlist, wire, words, now)).take(5) }
    val zone = remember { java.time.ZoneId.systemDefault() }
    // a US stock's newest price while New York is shut (Frankfurt from 8:00, then the pre-market), wherever its current price shows;
    // Wire's quotes keep the official close for the alerts. The minute: the session opening ends it.
    val live = remember(quotes, ext, twins, market, dayLines, minute) {
        val eurusd = market.firstOrNull { it.symbol == Live.EURUSD }?.price
        // market carries the Hot stocks too: their pre-market price is the news on the Zocken page (German listings are looked up for yours only)
        (quotes + market).distinctBy { it.symbol }.mapNotNull { q -> val t = twins[q.symbol]; Live.of(q, dayLines[q.symbol], ext[q.symbol], t, t?.let { dayLines[it.symbol] }, eurusd, now)?.let { q.symbol to it } }.toMap()
    }
    val points = remember(dayLines, live) { dayLines + live.mapNotNull { (s, l) -> l.line?.let { s to it } } }
    val byQuote = remember(quotes, market, live) { (quotes + market).associateBy { it.symbol } + live.mapValues { it.value.quote } }
    val depot = rememberDepot(favorites, byQuote)
    val hot = rememberHot(favorites, byQuote, now)
    // read again when a deeper page closes: Customize home writes it
    val blocks = remember(page.value) { store.blocks.filter { it.second }.map { it.first } }
    val pricesError = remember(checked) { store.status[Wire.PRICES]?.error }
    val status = statusLine(now, checked, checking)
    val wordTag = stringResource(R.string.alert_word_tag)
    fun tag(i: Item) = if (i.wire) Alerts.alertWord(i.title, words)?.let { "$wordTag $it" } else null

    /** A stock's row as on the old Watchlist: price, today's line, and under it a stale price, the earnings date or a signal. */
    @Composable
    fun StockRow(f: Favorite) {
        val q = byQuote[f.symbol]
        QuoteRow(
            f.symbol, f.name, q, points[f.symbol], plain = false, mono = true, stale = stale(f.symbol, q, now), ext = ext[f.symbol],
            hint = earningHint(Agenda.next(earnings, f.symbol, now, zone), now), signal = signalHint(levels[f.symbol], q, f.own), live = live[f.symbol],
        ) { openStock(f.symbol) }
    }

    // the page you are on: the tabs, a deeper page (Market, Dates, Setup, Customize home), the search over them, or one stock over all;
    // deeper pages slide in from the right
    val screen = opened.value?.let { "d:$it" } ?: if (searching) "search" else page.value?.let { "p:$it" } ?: "tabs"
    fun depth(s: String) = when { s.startsWith("d:") -> 3; s == "search" -> 2; s.startsWith("p:") -> 1; else -> 0 }
    val closePage = { page.value = null }
    // the tabs keep their scroll position while a deeper page, the search or a stock is shown over them
    val tabsState = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val ease = CubicBezierEasing(0.32f, 0.72f, 0f, 1f) // iOS-like ease-out: quick start, long soft landing
            when {
                still -> EnterTransition.None togetherWith ExitTransition.None
                depth(targetState) > depth(initialState) ->
                    (slideInHorizontally(tween(320, easing = ease)) { it / 4 } + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                else -> fadeIn(tween(220)) togetherWith (slideOutHorizontally(tween(280, easing = ease)) { it / 4 } + fadeOut(tween(200)))
            }
        },
        label = "screen",
    ) { shown ->
        when {
            shown.startsWith("d:") -> {
                val detail = shown.removePrefix("d:")
                val fav = favorites.firstOrNull { it.symbol == detail }
                Detail(
                    symbol = detail,
                    name = fav?.name ?: MARKET_NAMES[detail]?.let { stringResource(it.first) } ?: search.found.firstOrNull { it.symbol == detail }?.name
                        ?: mentions.firstOrNull { it.symbol == detail }?.name ?: hot.all.firstOrNull { it.symbol == detail }?.name
                        ?: earnings.firstOrNull { it.symbol == detail }?.name.orEmpty(),
                    quote = byQuote[detail],
                    ext = ext[detail],
                    live = live[detail],
                    earning = Agenda.next(earnings, detail, now, zone),
                    mention = mentions.firstOrNull { it.symbol == detail },
                    follow = fav,
                    plain = detail in MARKET,
                    news = if (fav != null) watchlist.filter { detail in it.tickers } else emptyList(),
                    voices = voicesTagged.filter { detail in it.tickers },
                    levels = levels[detail],
                    now = now,
                    threshold = store.threshold,
                    onFollow = ::follow,
                    openTrade = trade,
                ) { opened.value = null; trade = false }
            }
            shown == "search" -> Search(search, favorites, onOpen = { openStock(it.symbol, withTrade = buying) }) { searching = false; buying = false }
            shown == "p:" + Notify.PAGE_MARKET -> Deeper(stringResource(R.string.tab_market), closePage, pulled, { refresh() }) {
                if (pricesError != null) item { ErrorLine(pricesError) { page.value = SETUP_PAGE } }
                // what trades now on top: Europe in the morning, the US in the afternoon, Asia at night
                Market.order(now).forEachIndexed { i, region ->
                    item(key = "rg:" + region) { RegionHeader(region, now, first = i == 0) }
                    items(MARKET_GROUPS.getValue(region), key = { "mk:" + it }) { s -> MarketRow(s, byQuote[s], points[s], now) { openStock(s) } }
                }
                item { Section(R.string.region_other) }
                items(MARKET_OTHER, key = { "mk:" + it }) { s -> MarketRow(s, byQuote[s], points[s], now) { openStock(s) } }
                // what MSW built into its own app: a fear gauge; how the pros bet
                item { Section(R.string.section_mood) }
                item { VixRow(byQuote[VIX]) { openStock(VIX) } }
                if (cot.isNotEmpty()) item { PositioningBlock(cot) }
            }
            shown == "p:$DATES_PAGE" -> Deeper(stringResource(R.string.tab_agenda), closePage, pulled, { refresh() }) {
                agendaItems(releases, earnings, favorites, byQuote, now) { openStock(it) }
            }
            shown == "p:$SETUP_PAGE" -> Setup(now, favorites, onFavorites = { favorites = it }, pulled, { refresh() }, closePage) { searching = true }
            shown == "p:$CUSTOMIZE_PAGE" -> CustomizeHome(closePage)
            else -> tabsState.SaveableStateProvider("tabs") { Glassed(Modifier.fillMaxSize(), chrome = {
                UpdateBanner(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp))
                BottomBar(
                    pager, counts,
                    Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    onTab = { tab.intValue = it },
                ) { searching = true }
            }) {
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { p ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        when (p) {
                            HOME -> Page(stringResource(R.string.tab_home), status, pulled, { refresh() }, onSetup = { page.value = SETUP_PAGE }) {
                                if (pricesError != null) item { ErrorLine(pricesError) { page.value = SETUP_PAGE } }
                                // the blocks in the order Customize home gave them, each under its name
                                blocks.filter { it != Block.VOICES || voicesOn }.forEachIndexed { i, b ->
                                    if (b != Block.PORTFOLIO) item(key = "hl:" + b.name) { Section(b.label, first = i == 0) }
                                    when (b) {
                                        Block.PORTFOLIO -> depotBlock(depot, first = i == 0) { tab.intValue = PORTFOLIO }
                                        Block.STOCKS -> {
                                            if (favorites.isEmpty()) item(key = "h:empty") { Text(stringResource(R.string.empty_watchlist), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
                                            // what you own first, then what you only watch; each row says when a rule of thumb sees a buying chance
                                            items(favorites.sortedByDescending { it.own }, key = { "q:" + it.symbol }) { StockRow(it) }
                                            item(key = "h:add") { AddRow(R.string.add_stock) { searching = true } }
                                        }
                                        Block.MARKETS -> {
                                            items(MARKET_GROUPS.getValue(Market.order(now).first()), key = { "mk:" + it }) { s -> MarketRow(s, byQuote[s], points[s], now) { openStock(s) } }
                                            item(key = "h:markets") { MoreRow(R.string.all_markets) { page.value = Notify.PAGE_MARKET } }
                                        }
                                        Block.IMPORTANT -> {
                                            if (homeNews.isEmpty()) item(key = "h:quiet") { Text(stringResource(R.string.news_empty_important), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
                                            items(homeNews, key = { "i:" + it.first.id }) { (h, others) -> HeadlineRow(h, now, tag(h), others) }
                                            item(key = "h:news") { MoreRow(R.string.all_news) { tab.intValue = NEWS } }
                                        }
                                        Block.HOT -> hotBlock(hot, { openStock(it) }) { tab.intValue = HOT }
                                        Block.DATES -> {
                                            agendaNext(releases, earnings, favorites, byQuote, now, 3) { openStock(it) }
                                            item(key = "h:dates") { MoreRow(R.string.all_dates) { page.value = DATES_PAGE } }
                                        }
                                        Block.MOOD -> {
                                            item(key = "h:vix") { VixRow(byQuote[VIX]) { openStock(VIX) } }
                                            if (cot.isNotEmpty()) item(key = "h:cot") { PositioningBlock(cot) }
                                        }
                                        Block.VOICES -> {
                                            val talk = Voices.talk(voicesTagged, now)
                                            if (talk.isNotEmpty()) item(key = "h:talk") { TalkChips(talk) { openStock(it) } }
                                            if (talk.isEmpty() && voicesMine.isEmpty()) item(key = "h:novoices") { Text(stringResource(R.string.news_empty_voices), style = MetaStyle, modifier = Modifier.padding(vertical = 12.dp)) }
                                            items(voicesMine.take(3), key = { "vm:" + it.id }) { HeadlineRow(it, now) }
                                        }
                                    }
                                }
                                item(key = "h:customize") { MoreRow(R.string.customize_home_link, Modifier.padding(top = 24.dp)) { page.value = CUSTOMIZE_PAGE } }
                            }
                            PORTFOLIO -> Page(stringResource(R.string.depot_title), status, pulled, { refresh() }) {
                                if (pricesError != null) item { ErrorLine(pricesError) { page.value = SETUP_PAGE } }
                                depotItems(depot, points, onOpen = { s, withTrade -> openStock(s, withTrade) }) { buying = true; searching = true }
                                val watched = favorites.filter { !it.own }
                                if (watched.isNotEmpty()) item(key = "g:watching") { Section(R.string.section_watching) }
                                items(watched, key = { "q:" + it.symbol }) { StockRow(it) }
                            }
                            NEWS -> Page(stringResource(R.string.tab_news), status, pulled, { refresh() }) {
                                newsItems(
                                    watchlist, wire, voicesTagged, voicesOn, now, words, newsFilter,
                                    onFilter = { newsFilter = it; store.newsFilter = it; newsRows = NEWS_ROWS },
                                    rows = newsRows, onMore = { newsRows += NEWS_ROWS },
                                ) { openStock(it) }
                            }
                            else -> Page(stringResource(R.string.tab_hot), status, pulled, { refresh() }) { hotItems(hot, now) { openStock(it) } }
                        }
                    }
                }
                // content fades out before it reaches the floating tabs, so they stay readable
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = 0.92f)))))
            } }
        }
    }
}

/** Room under each page's last line, so it can scroll up past the floating tab bar. */
val BAR_ROOM = 104.dp

/** Page title, the market/check line, then the content; pull down to check everything now. [onSetup]: a gear beside the title (Home). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(title: String, status: String, refreshing: Boolean, onRefresh: () -> Unit, onSetup: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BAR_ROOM)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    Title(title, status)
                    // centred on the title's line (24 dp above it, 36 sp high), so the status line below keeps the full width
                    if (onSetup != null) IconButton(onClick = onSetup, modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp)) { Icon(Icons.Filled.Settings, stringResource(R.string.tab_setup), tint = Text2) }
                }
            }
            content()
        }
    }
}

/**
 * A deeper page (Market, Dates, Setup, Customize home) over the tabs: the glass back capsule with its name floats over the list,
 * no second title under it; system back closes it like the capsule. [onRefresh]: pull down to check everything now; null for none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Deeper(title: String, onBack: () -> Unit, refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Glassed(Modifier.fillMaxSize(), chrome = { BackCapsule(title, onBack = onBack) }) {
        val list = @Composable {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(top = 72.dp, bottom = 32.dp), content = content)
        }
        if (onRefresh == null) list() else PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) { list() }
    }
}

@Composable
fun Section(label: Int, first: Boolean = false) = Text(stringResource(label), style = SectionStyle, modifier = Modifier.padding(top = if (first) 8.dp else 32.dp, bottom = 8.dp))

/** "All markets ›": a quiet link at the end of a Home block to the page with all of it; 48 dp to touch. */
@Composable
fun MoreRow(label: Int, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Text(stringResource(label), modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp), fontSize = 14.sp, color = Text2)

/** "+  Find a stock": the primary action of a list, in amber. */
@Composable
private fun AddRow(label: Int, onClick: () -> Unit) {
    Text("+  " + stringResource(label), Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 16.dp), fontSize = 16.sp, color = Amber)
    HorizontalDivider(color = Hairline)
}

/** Prices could not be fetched: say why in one line; tapping it opens the Setup page, where Sources shows each source. */
@Composable
private fun ErrorLine(error: String, onClick: () -> Unit) {
    Text(
        stringResource(R.string.prices_stale, error),
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 12.dp),
        style = MetaStyle.copy(color = Down), maxLines = 2,
    )
}

/** "Price from 14:02" when the stock's market is open but the price is over 30 minutes old (Yahoo's European prices lag 15). */
@Composable
private fun stale(symbol: String, q: Quote?, now: Long): String? {
    val region = q?.let { Market.region(symbol, it.zone) } ?: return null
    if (Market.status(region, now) != MarketStatus.OPEN || now - q.time < 30 * MINUTE) return null
    return stringResource(R.string.price_from, clock(LocalContext.current, q.time, now))
}

/** "Earnings Thu 22:00" under a stock that reports within a week. */
@Composable
private fun earningHint(e: Earning?, now: Long): String? {
    if (e == null || e.time - now > 7 * 24 * HOUR) return null
    val ctx = LocalContext.current
    val day = whenText(ctx, e.time, now).let { if (slotText(ctx, e) == null) it.substringBefore(' ') else it }
    return stringResource(R.string.earnings_hint, day)
}

@Composable
private fun MarketRow(symbol: String, quote: Quote?, points: List<Double>?, now: Long, onClick: () -> Unit) {
    val (name, sub) = MARKET_NAMES.getValue(symbol)
    QuoteRow(stringResource(name), stringResource(sub), quote, points, plain = true, mono = false, stale = stale(symbol, quote, now), onClick = onClick)
}

/**
 * A floating glass capsule with the four tabs, as in Freehub; the pill under the labels follows the pages 1:1 while you swipe.
 * A tab that is not open shows how many headlines came since you last looked, in amber like a fresh clock.
 * Search sits beside it in its own glass circle, reachable from every tab.
 */
@Composable
private fun BottomBar(pager: PagerState, counts: List<Int>, modifier: Modifier, onTab: (Int) -> Unit, onSearch: () -> Unit) {
    // the pager is read here, not in App: a swipe recomposes only the bar, and the pill moves in the layout phase alone
    val current = pager.currentPage
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).height(56.dp).glass()) {
            val quarter = maxWidth / 4
            Box(Modifier.offset { IntOffset((quarter * (pager.currentPage + pager.currentPageOffsetFraction)).roundToPx(), 0) }.width(quarter).fillMaxHeight().padding(4.dp).background(Text1.copy(alpha = 0.10f), Pill))
            Row(Modifier.fillMaxSize()) {
                listOf(R.string.tab_home, R.string.depot_title, R.string.tab_news, R.string.tab_hot).forEachIndexed { i, label ->
                    val on = current == i
                    val count = if (on) 0 else counts.getOrElse(i) { 0 }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics { selected = on }
                            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onTab(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            buildAnnotatedString {
                                append(stringResource(label))
                                if (count > 0) withStyle(SpanStyle(color = Amber, fontFamily = FontFamily.Monospace, fontSize = 11.sp)) { append(" " + if (count > 99) "99+" else count.toString()) }
                            },
                            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) Text1 else Text2, maxLines = 1, softWrap = false,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.size(56.dp).pressable(source).glass().clickable(source, indication = null, role = Role.Button, onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Search, stringResource(R.string.search), tint = Text1) }
    }
}

/** A new version: a glass card over the top of the page until installed or put off. */
@Composable
private fun UpdateBanner(modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val u by Updater.state.collectAsStateWithLifecycle()
    val update = u ?: return
    Row(modifier.fillMaxWidth().glass(Card).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                update.failed -> stringResource(R.string.update_download_failed)
                update.progress != null -> stringResource(R.string.update_loading, (update.progress * 100).toInt())
                else -> stringResource(R.string.update_ready, update.release.version)
            },
            Modifier.weight(1f).padding(vertical = 12.dp), style = MetaStyle.copy(color = Text1),
        )
        if (update.progress == null) {
            TextButton(onClick = Updater::later) { Text(stringResource(R.string.update_later), color = Text2) }
            TextButton(onClick = { scope.launch { Updater.install(ctx) } }) { Text(stringResource(R.string.update_install), color = Amber) }
        }
    }
}
