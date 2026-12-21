<h1 align="center">Tape: stock prices and the news that moves them (Android, open source)</h1>

<p align="center"><strong>A home page you arrange yourself, a portfolio with your buy prices and your gain today and in total, calmer news in four filters, and a Hot tab with what Reddit, two podcasts and the day's biggest movers talk about. Your stocks with price, today's line and change, the ones you own on top. Search any stock or ETF by name, symbol or ISIN, and see its chart, its news and its signals: a buying chance near the 200-day line or the 52-week low, a sell signal when the RSI runs over 70 or the P/E over 40. Tap one for a one-sentence note on what the latest news means. A push comes when a stock moves 5 % or reports earnings, a deal or a management change, and Fed decisions and inflation data ring too. The Market page shows Europe, the US with its futures and Asia, with whatever trades right now on top. US stocks also show their pre-market and after-hours move. The Dates page lists the week's earnings and economic releases, and once a company has reported, whether it beat, met or missed the estimate and how the stock has moved since; and the Market page reads the mood: the VIX and how professionals are positioned. Headlines go straight from Yahoo Finance, Seeking Alpha, Google News, FinancialJuice and Bloomberg to your phone, and from onvista, Handelsblatt, FAZ and Der Aktionär if you switch on German sources. Videos from investors on YouTube and their posts on X can join, off by default. No ads, no account, no server. Free, open source, English and German.</strong></p>

<p align="center">
  <a href="https://kotlinlang.org/"><img alt="Made with Kotlin" src="https://img.shields.io/badge/made_with-Kotlin-121212?style=for-the-badge&logo=kotlin&logoColor=F2A93B"></a>
  <br>
  <a href="#install"><img alt="Android 8.0 or newer" src="https://img.shields.io/badge/Android-8.0%2B-F2A93B?logo=android&logoColor=F2A93B&labelColor=121212"></a>
  <a href="#privacy"><img alt="No account, no server" src="https://img.shields.io/badge/account-none-F2A93B?labelColor=121212"></a>
  <a href="https://developer.android.com/compose"><img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack_Compose-F2A93B?logo=jetpackcompose&logoColor=F2A93B&labelColor=121212"></a>
  <a href="https://github.com/BrickyStudios/tape/actions/workflows/ci.yml"><img alt="Tests" src="https://img.shields.io/github/actions/workflow/status/BrickyStudios/tape/ci.yml?label=tests&color=F2A93B&labelColor=121212"></a>
  <a href="LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-F2A93B?labelColor=121212"></a>
</p>

<p align="center">
  <a href="https://github.com/BrickyStudios/tape/releases/latest/download/Tape.apk"><img alt="Download Tape.apk" src="https://img.shields.io/badge/Download-Tape.apk-F2A93B?style=for-the-badge&logo=android&logoColor=121212&labelColor=F2A93B&color=121212"></a>
</p>

<p align="center">
  <img src="docs/bilder/1-watchlist.png" width="200" alt="Watchlist at 10:06 Frankfurt time: each US stock with yesterday's price, line and change tag, and under it the pre-market move">
  <img src="docs/bilder/2-detail.png" width="200" alt="Detail page: price, one-day chart with yesterday's close dashed, day range, 52 weeks, volume and an assessment of the latest event">
  <img src="docs/bilder/3-market.png" width="200" alt="Market in the morning: Europe open on top with DAX, Euro Stoxx 50, FTSE 100, CAC 40 and SMI, then Asia and the US with its futures">
  <img src="docs/bilder/4-setup.png" width="200" alt="Setup: alert words for market headlines, quiet hours at night and reading alerts aloud">
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#sources">Sources</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#limits">Limits</a> ·
  <a href="#build-it-yourself">Build</a> ·
  <a href="#auf-deutsch">Deutsch</a>
</p>

Four tabs: **Home** shows the blocks you switch on, in your order: your portfolio, your stocks, the market that trades now, the important news, the hot bets, the next dates, and on request the mood and investors' videos. **Portfolio** adds up what you bought. **News** shows what matters first. **Hot** ranks what is moving and talked about. Tap a stock for its **detail page**: chart over 1 day to 1 year (hold a finger on it to read any point), day range, 52 weeks, volume, an **assessment** that says in one sentence what the latest event means, and all its news. **Market** ("All markets ›" on Home) groups indices by region: Europe (DAX, Euro Stoxx 50, FTSE 100, CAC 40, SMI), the US (S&P 500, Nasdaq, Dow Jones and the S&P 500 and Nasdaq 100 futures) and Asia (Nikkei 225, Hang Seng, Shanghai). Whatever trades now is on top, with its closing time; then gold, oil, bitcoin and EUR/USD. Three things ring: a price move past your threshold, an event about one of your stocks, or a market headline with one of your alert words.

## Install

Download [Tape.apk](https://github.com/BrickyStudios/tape/releases/latest/download/Tape.apk) and open it. Android asks once whether your browser may install apps. Tape needs Android 8.0 or newer and no Google services.

Tape updates itself. When a newer release is on GitHub, a bar at the top offers to install it. Android only accepts the update when it carries the same signing key.

## How it works

1. **Find stocks** with the search button beside the tabs, by name, symbol or ISIN (`AAPL`, `apple`, `US0378331005`). The search comes from Yahoo Finance. A stock's page works before you add it: chart, news, buying chance. **Watch** puts it under My stocks, **I own this** puts it in your portfolio, on top.
2. **Tape checks** the ticker feeds every minute on weekdays from 2:00 to 18:00 New York time and every 15 minutes otherwise. It searches news for each stock every 5 minutes, and right away when you pull down.
3. **A headline counts for a stock** when it names the company or the symbol: `Amazon`, `AMZN`, `$AMZN`. Yahoo's search also returns fund lists and market wraps that only mention a stock in passing. In a test with 8 stocks, fewer than half of its results named the company, so Tape drops the rest.
4. **Price moves ring** when a stock crosses ±5 % against yesterday's close, then again at ±10 %, ±15 % and so on, once a day per step. You can set 3, 5 or 10 % under Setup. A stock you just added starts quietly.
5. **Stock headlines ring** only for events: earnings and guidance, analyst up- or downgrades, deals, management changes, lawsuits and regulators, trading halts, buybacks and dividend changes, and press releases from Business Wire, PR Newswire or GlobeNewswire. Each stock rings once per kind of event in 12 hours: when Reuters, Seeking Alpha and Bloomberg report the same CEO change, the first one rings and the others wait in the list. Headlines about a big move get a label but no sound, because the price alert covers the move. Questions ("Can revenue accelerate?") and lists ("3 stocks to buy") stay in the list without a sound, and the event shows as a label next to the headline.
6. **Market headlines ring** when they contain an alert word. The defaults are FOMC, Rate Decision, CPI, PCE, Nonfarm Payrolls, GDP, Tariff, Recession and Circuit Breaker, and you can add or remove words. Several matches in one check, like the CPI lines, arrive as one notification, and each word rings at most once an hour.
7. **At night** (22:00 to 07:00 phone time) alerts arrive without sound. You can switch that off.
8. **Read alerts aloud** is off by default. When it is on, Tape speaks up to 3 alerts per check in English ("NVDA up 31.5 percent").
9. **Only alerts make noise.** The ticker in the notification shade, which always showed the newest headline, is off by default; switch it on under Setup.
10. **The clock column** turns amber for headlines younger than 10 minutes, and the News tab shows how many important headlines came since you last looked.
11. **In the morning** Europe sits on top of the Market page and the US futures show how Wall Street is set to open. From 8:00 Frankfurt time a US stock shows its price in Frankfurt (or Stuttgart) in dollars, from 10:00 its pre-market price when that is newer, each against the last New York close and with where and when it traded under the row; in the evening its after-hours price. German prices come about 15 minutes late and, like pre-market prices, do not ring. On weekdays around 9:25 Frankfurt time a silent **morning overview** sums it up: DAX, Euro Stoxx 50, FTSE 100, the US futures, Nikkei and Hang Seng. Switch it off under Setup.
12. **Dates** is the weekly calendar that r/wallstreetbets ("Most Anticipated Earnings") and r/mauerstrassenwetten ("Erntenkalender") post by hand: per day the economic releases in plain words ("Core inflation (PCE)", not "Core PCE Price Index m/m") and the earnings, your stocks first. A stock on your watchlist shows "Earnings Thu 22:00" in its row a week ahead.
13. **Mood** on the Market page, and on Home if you switch it on: the VIX with a word for its level (calm, normal, nervous, panic) and two sentences on how asset managers and hedge funds are positioned in the S&P 500 future according to the CFTC's weekly report.
14. **Signals** on each stock's page check rules of thumb against today's price. A buying chance: within 5 % under and 3 % over the 200-day line, at most 5 % above the 52-week low, at least 20 % under the 52-week high, or an RSI under 30 over 14 days. A sell signal: an RSI over 70, at least 25 % over the 200-day line, or a P/E over 40. The P/E divides the price by the adjusted earnings per share of the last four reports. Each rule shows its number and a dot when it holds, amber to buy and red to sell; the leading one also shows in the stock's row, the sell signal first for a stock you own ("Overbought, RSI 74"). A stock far under its 200-day line is in a falling trend, so that rule only counts near the line. These are rules of thumb, not advice.
15. **German sources** under Setup (off by default) add onvista, Handelsblatt, FAZ and Der Aktionär to the ticker. Their headlines count for your stocks the same way, by company name, and get an event and a tone from German keywords. Ads that slip into a feed ("50 % Rabatt") are dropped.
16. **Investors on YouTube and X** under Setup, both off by default: new videos from Maxim Investiert, Finanzfluss, Aktien mit Kopf, Tim Schäfer, aktienlust, DER AKTIONÄR TV, Meet Kevin, Andrei Jikh and Tom Nash, and posts from @MaximInvestiert, @KobeissiLetter, @unusual_whales, @LizAnnSonders and @charliebilello. Add a channel by link or @name, an account by @handle, remove any. Each video and post is tagged to the stocks it names: yours by their names, any stock by its cashtag (`$AXON`), and about 70 big names such as Nvidia, Rheinmetall or Allianz. The Voices filter on News opens with the symbols named most in the last day ("NVDA 12 · DELL 3", tap one for its page), Home can show a Voices block, and each stock's page lists them in a section of their own, after the news. They are opinions, so they get no event label or tone, and they never ring. Links, emoji and ads are stripped. X gives nothing out without an account, so posts come through volunteer-run Nitter servers; X acts against them, and posts can stop for a while.
17. **Home** is yours to arrange: "Customize home ›" at its end switches each block on or off and moves it up or down. The gear beside the title opens Setup.
18. **News** opens on Important: events about your stocks and market headlines with one of your alert words, from the last 48 hours, under day headers. My stocks, Market (the ticker) and Voices are one tap away. When several sources report the same story, it shows once, with "+2" for the others.
19. **Hot** ranks up to 15 stocks by what is happening to them right now: named often on Reddit (ApeWisdom) or more often than yesterday, among the day's biggest gainers, losers or most traded US stocks (Yahoo, 300 million market value or more), named in the last two days of the podcasts Alles auf Aktien and Hot Bets, discussed by the investors you follow, or reporting within 3 days. Each row says why ("Reddit 58× · ▼ −6.2 % today · volume 2× · Alles auf Aktien"). Below: the latest episode of each podcast with its stocks, and Reddit's most named stocks. **Reddit posts** (off by default) adds the 3 most discussed research, news, strategy and discussion posts from r/wallstreetbets and r/mauerstrassenwetten, without memes. Big moves are big risk; Hot is not advice.
20. **Portfolio**: on a stock's page, **Add a buy** opens a sheet with the price already filled in; type the number of shares and save. Sales work the same way. Tape uses the average-cost method and shows each position's value, today's gain and the total gain, in euros or dollars, converted at today's rate. A stock's page also shows **With leverage**: today's move at ×2, ×5 and ×10, and the fall that would wipe out each.

On Android 13 and newer, checks on the minute work out of the box. On Android 12, allow **Exact timing** under Setup. If your phone's battery saver is aggressive, set **Battery** to unrestricted. **Sources** under Setup shows when each source last answered and why one failed. After an HTTP 429, Tape leaves that server alone for as long as it asks, 5 minutes by default.

## Sources

| Source | What | Notes |
|---|---|---|
| Yahoo Finance search | News per stock, stock lookup | Unofficial endpoint, can change or refuse at any time |
| Yahoo Finance spark | Today's price, yesterday's close, the day's line, pre-market and after-hours trades, exchange rates for the portfolio | Unofficial endpoint, one request per 20 symbols. European index prices lag about 15 minutes |
| Seeking Alpha RSS | News per stock: analyst ratings, insider trades, company news | One feed per US stock, every 5 minutes. Skips opinion articles |
| Google News RSS | News per stock when Yahoo fails | |
| Yahoo Finance chart | Detail page chart and day figures | Unofficial endpoint, loaded when you open a stock, kept 5 minutes |
| Yahoo Finance calendar, one year back | Earnings per share of the last four reports, for the P/E | Unofficial endpoint, with the levels below |
| Yahoo Finance spark, 1 month daily | How a stock moved since its report | Unofficial endpoint, with the earnings calendar |
| YouTube channel feeds | Videos from investors | Only when switched on; every 30 minutes |
| Nitter RSS | Posts on X | Only when switched on; every 15 minutes, through volunteer-run servers, the last one that answered first |
| Yahoo Finance spark, 1 year daily | 200-day line, 52-week range and RSI for the signals | Unofficial endpoint, every 6 hours for your stocks, once an hour for a stock you look up |
| FinancialJuice RSS | Ticker | On by default, switch it off under Setup |
| Bloomberg RSS | Ticker | Bloomberg's public headline feed; articles open on bloomberg.com |
| CNBC Markets RSS | Ticker | Off by default, switch it on under Setup |
| onvista, Handelsblatt, FAZ, Der Aktionär RSS | Ticker in German | Off by default, switch on German sources under Setup. finanzen.net refuses apps |
| Any RSS feed | Ticker | Add an https address under Setup |
| ForexFactory calendar export | Economic releases of the week | Public JSON, every 3 hours |
| Yahoo Finance calendar | Earnings dates and estimates | Unofficial endpoint, every 3 hours; a date shows once the company has announced it |
| CFTC Traders in Financial Futures | Positioning in the S&P 500 E-mini future | The US regulator's open data, weekly, checked every 6 hours |
| ApeWisdom | Most named stocks on Reddit | Every 30 minutes |
| Yahoo Finance screeners | The day's gainers, losers and most traded US stocks, for Hot | Unofficial endpoint, at most every 10 minutes, while Tape is open or with the stock news check |
| Apple Podcasts lookup | The latest episodes of Alles auf Aktien and Hot Bets, for Hot | Every 3 hours; company names map to symbols through Yahoo's search, cached on the phone |
| Arctic Shift | Reddit posts | Only when switched on; a free, volunteer-run Reddit archive, because Reddit blocks apps without a login |

Tape shows the headline and links to the source. It copies no articles and keeps no archive beyond the last 600 headlines on your phone. Tape is not affiliated with Yahoo, Seeking Alpha, Google, FinancialJuice, Bloomberg, CNBC, onvista, Handelsblatt, FAZ or Der Aktionär.

## Privacy

- No account, no analytics, no server of our own.
- Your watchlist and settings stay on the phone and are excluded from Android backups.
- The phone talks directly to Yahoo Finance, Seeking Alpha, Google News, ForexFactory, the CFTC, ApeWisdom, Apple's podcast directory, your feeds and GitHub (update check), to Arctic Shift when Reddit posts are on, to onvista, Handelsblatt, FAZ and Der Aktionär when German sources are on, and to YouTube and the Nitter servers when those are on (they see which channels and accounts you follow). None of them gets your watchlist except Yahoo (prices and earnings dates) and Seeking Alpha. Those services see your IP address. Yahoo and Seeking Alpha see your symbols: Yahoo's price check asks for all of them every minute while markets are open (the market rows every 5 minutes while Tape is in the background), Seeking Alpha gets one request per US stock every 5 minutes.
- Reading aloud uses the text-to-speech engine on your phone.

## Limits

- Fixed market hours, no exchange holidays, lunch breaks in Asia ignored. Price alerts cover the regular session: pre-market and after-hours moves show, but do not ring.
- The assessment ("rather positive", "rather negative") reads keywords and phrases in the headline. On 74 hand-labelled headlines from 25.11.2026 it read all of them the way a person would; the list before 0.7.0 got 35 of the first 68. It describes the wording and predicts nothing about the price.
- Event detection uses English and German keyword lists. An unusually worded headline can slip through quietly; it still shows in the list.
- A headline that never names the company is missed, even when the article is about it.
- No earnings or dividend calendar yet: Yahoo's endpoint for it needs a login token.
- Symbols with one or two letters (`PG`, `GE`) only match by company name, because the letters turn up in too many abbreviations. Tape knows a few other names: `Google` for Alphabet, `P&G` for Procter & Gamble, `Facebook` for Meta.
- Without German sources the feeds are English-language, so news on European stocks may be sparse.
- The economic calendar has no actual figures; they arrive as FinancialJuice headlines. CNN's Fear & Greed Index refuses apps, so Tape shows the VIX instead. The CFTC figures are a week old when they come out. Reddit mention counts cover English-speaking forums; r/mauerstrassenwetten only appears through its posts.
- The P/E uses the adjusted earnings companies report, which usually come out higher than the legal (GAAP) figure, so the P/E reads lower than in some apps. Funds and companies with fewer than four reports have none.
- Posts on X depend on volunteer-run Nitter servers; when X shuts them down, the posts stop until a server is back or Tape lists a new one.
- Nothing in Tape is investment advice.

## Build it yourself

JDK 17 and the Android SDK:

```
./gradlew testDebugUnitTest assembleDebug
```

The tests in `app/src/test` cover parsing, matching, event detection, tone, price steps, charts, market hours, number formats, quiet hours, timing, the portfolio's arithmetic, the Hot ranking and news clustering with sample feeds.

## Auf Deutsch

Seit 0.10.0 hat Tape vier Tabs: Start, das du selbst zusammenstellst, Depot mit Kaufkursen und Gewinn heute und insgesamt, News mit vier ruhigen Filtern und Zocken mit dem, worüber Reddit, die Podcasts Alles auf Aktien und Hot Bets und die Tagesgewinner gerade reden. Tape zeigt deine Aktien mit Kurs, Tagesverlauf und Änderung, pro Aktie eine Detailseite mit Chart und einer Einordnung der letzten Meldung in einem Satz, dazu Indizes aus Europa, den USA (mit Futures) und Asien, Gold, Öl, Bitcoin, EUR/USD und einen Live-Ticker. Was gerade handelt, steht oben. US-Aktien zeigen ihren vor- und nachbörslichen Kurs. Werktags gegen 9:25 Uhr fasst ein stiller Morgenüberblick zusammen, wie Europa gestartet ist. Über die Lupe neben den Tabs findest du jede Aktie und jeden ETF nach Name, Symbol oder ISIN, mit Chart, Nachrichten und Kaufchance: 200-Tage-Linie, 52-Wochen-Tief, Abstand zum Jahreshoch und RSI, jeweils mit Zahl. Mit Merken oder Hab ich landet sie unter Meine Aktien, was du besitzt, steht oben und im Depot. Signale zeigen dazu Verkaufszeichen: RSI über 70, Kurs mindestens 25 % über der 200-Tage-Linie, KGV über 40. Unter Termine steht nach den Zahlen, ob die Firma die Erwartung übertroffen, getroffen oder verfehlt hat, und wie sich der Kurs seither bewegt hat. Auf Wunsch kommen Videos von Finanz-YouTubern (Maxim Investiert, Finanzfluss, Aktien mit Kopf, aktienlust, DER AKTIONÄR TV und andere) und Posts auf X dazu. Die Seite Termine zeigt die Quartalszahlen und Wirtschaftsdaten der Woche in Klartext, die Seite Markt die Stimmung: den VIX und wie Fondsmanager und Hedgefonds laut US-Aufsicht CFTC positioniert sind. Auf Wunsch kommen fundierte Beiträge aus r/wallstreetbets und r/mauerstrassenwetten dazu, ohne Memes, und deutsche Quellen: onvista, Handelsblatt, FAZ und Der Aktionär. Ohne Werbung, ohne Konto, ohne Server. Eine Meldung zählt für eine Aktie, wenn die Schlagzeile Firma oder Symbol nennt. Laut wird es nur bei einer Kursbewegung ab ±5 % (einstellbar), bei Ereignissen wie Quartalszahlen, Übernahmen oder Führungswechseln und bei Marktmeldungen mit deinen Alarmwörtern, etwa Fed-Zinsentscheid oder Inflationsdaten. Dieselbe Meldung von mehreren Quellen klingelt nur einmal, jedes Alarmwort höchstens einmal pro Stunde. Nachts kommen Alarme ohne Ton. Die App ist auf Deutsch und Englisch, Download über [Tape.apk](https://github.com/BrickyStudios/tape/releases/latest/download/Tape.apk). Keine Anlageberatung.

## License

[GPL-3.0](LICENSE)
