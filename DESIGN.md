# Tape design

The tokens live in `app/src/main/java/io/github/brickystudios/tape/Ui.kt`. This file says what they are for, so new screens use them the same way.

## Direction

- **Product:** prices and the news that moves them, for the stocks you follow, without ads.
- **Principle:** as much as possible at one glance, as plain statements: "beat · 9.45 vs 6.59", "Overbought, RSI 74", "39 % under its high". A number always comes with what it means; a row says one thing, the stock's page says all of it.
- **Character:** calm, exact, a little nocturnal.
- **World:** a trading desk at night: graphite surfaces, one amber lamp.
- **Moment:** the price rows, each with today's line and a coloured change tag.
- **Signature:** an amber clock on headlines younger than 10 minutes.

## Colour

| Token | Value | Use |
|---|---|---|
| `Ink` | `#141415` | page background |
| `Raised` | `#232325` | selected range or filter, the assessment block, inputs |
| `Text1` | `#EDEDED` | prices, headlines, labels |
| `Text2` | `#A1A1A6` | company names, meta lines |
| `Text3` | `#85858B` | old clocks, hints, dashed previous-close line (4.9:1 on Ink) |
| `Hairline` | `Text1` at 8 % | row dividers |
| `Glass` | `Raised` at 80 % | tint of the floating glass; nearly solid on Android 11 and older, which cannot blur |
| `Amber` | `#F2A93B` | fresh clocks, new-item counts, a market that trades right now ("open until 17:30"), the primary action ("Find a stock", "+ Add a buy"), a chosen Watch / I own this button, a buying chance that holds, the strongest reason on a Hot row |
| `Up` | `#7CC45A` | price up, "rather positive" and a beaten estimate (OKLCH hue 137, away from teal) |
| `Down` | `#E5484D` | price down, "rather negative", a sell signal, a missed estimate and source errors |

Colour never carries direction alone: changes always show ▲ or ▼.

## Type

Roboto (system), monospace for symbols and clocks. Sizes: 28 sp page title and detail price, 16 sp body and prices, 14 sp section labels and buttons, 13 sp meta. Weights 400 and 500. Prices and percentages use tabular figures (`Tnum`); percent uses a narrow no-break space ("+31.5 %").

## Spacing and shape

4 dp grid. Page margin 20 dp. Pages end with 104 dp of room (`BAR_ROOM`) so the last line scrolls above the floating tab bar. Rows: quotes 72 dp, settings 56 dp, touch targets at least 48 dp. Sections: 32 dp above the label, 8 dp below. Radii: 6 dp change tag, 8 dp range and filter buttons, 10 dp inputs, 12 dp the assessment block. No shadows, no glow. The one gradient is the fade from transparent to `Ink` under the tab bar, so text never sits half under the glass.

## Glass and motion

Glass only for chrome that floats over content, as in Freehub (Kyant's Liquid Glass, blur 20 dp, refraction at the rim): the tab bar capsule, the search circle beside it, the back capsule on deeper pages and the update card. Never glass on glass, never on content. Shapes are continuous corners (`Pill`, `Card`).

Motion explains where you are: the pill under the tabs follows the pages 1:1 while you swipe, a deeper page (Market, Dates, Setup, Customize home, search, a stock) slides in a quarter width from the right in 320 ms with an iOS-like ease-out (0.32, 0.72, 0, 1) and fades out the way it came, buttons sink to 96 % while pressed (100 ms down, 160 ms back), and Watch / I own this give a haptic tick. "Remove animations" in Android's settings stops all of it.

## Components

- `QuoteRow`: name over company | today's line | price over `ChangeTag`. Used for stocks and market rows alike. A US stock outside the session shows its newest price once that comes from a later New York day than the close (`Live`): Frankfurt or Stuttgart from 8:00, the pre-market from 10:00, whichever traded last. The price and the tag move against the last close, the day line is today's in dollars against the last close (the pre-market's when that is newest, else the German one × EURUSD), so its colour always agrees with the tag, and one `Text3` line under the row says where and when: "Frankfurt 09:12 · 133,78 € · close Fri $141.22" or "pre-market 13:55 · close Fri $141.22". The same price feeds the depot and the stock's page (there without the close, which shows as "Previous close"). In the evening the close stays big and `ExtLine` sits under the row on the right ("after hours $338.20 ▲ +0.1 %"), so the day lines stay in one column.
- Tabs: **Home · Portfolio · News · Hot** (Start · Depot · News · Zocken). Market, Dates, Setup and Customize home are deeper pages: `Deeper` puts the content under a `BackCapsule` (glass, back arrow, the page name in 16 sp, mono for a symbol) with 72 dp room on top and no second title. The same capsule heads a stock's page.
- Home: the blocks in `Store.blocks` order, each under a section label from `Block.label`: Portfolio (`depotBlock`), My stocks (owned, then watched `QuoteRow`s, "+ Add a stock"), Markets (the region that trades now), Important today (5 clustered headlines), Hot (3 rows), Dates (today in one line, then the next 3 with the weekday over the clock), Mood, Voices. Links to the full page are `MoreRow`s: 14 sp `Text2`, 48 dp, "All markets ›"; only the primary action (`AddRow`, "+ Add a stock") is amber. A 48 dp gear in `Text2` at the right of Home's title opens Setup; "Customize home ›" ends the page.
- Customize home: one row per block, name over a meta line, a `Switch` in `Amber`, up and down as 48 dp icon buttons (dimmed at the ends), "Reset" last.
- News: one row of `Chip`s under the title (Important, My stocks, Market, Voices when YouTube or X is on), single choice, the chosen one on `Raised` in weight 500, the others outlined in `Hairline`. Rows under `DayHeader`s, 30 at a time, then "Show more". The same story from several sources shows once (`News.cluster`): the newest stays, its meta line ends with "+2".
- Hot: one risk line in `Text3`, chips All · Reddit · Podcasts · Movers, then the ranked rows: symbol over name | price over `ChangeTag`, and under it the reasons in 13 sp joined by " · " ("Reddit 58× · ▼ −6.2 % today · volume 2× · Alles auf Aktien"), the strongest in `Amber`, the rest `Text2`. Then "From the podcasts" (latest episode per show, its symbols as chips) and "Reddit".
- Portfolio: the summary (value 28 sp, "Today" and "Gain/loss" with money and `ChangeTag`), a Total | Today choice for the right column, position rows (symbol over "10 × 189.56 €", today's line, value over the gain tag), "+ Add a buy", the home currency choice (EUR | USD), then "Watching" with the plain `QuoteRow`s. On a stock's page `PositionBlock` ("10 shares · avg 189.56 € · worth 1,895.60 €", the gain, the lots with a ✕ that asks first, "Add a buy" in amber and "Add a sale") sits under the follow buttons. `TradeSheet` is a bottom sheet: Buy | Sell, shares on the decimal keyboard, the price prefilled with today's, the currency as a suffix, the date ("Today", tap for a date picker), "Save".
- `LeverBlock` ("With leverage", stocks only): ×2, ×5, ×10 with today's move times the lever as a `ChangeTag` and "worthless after −10 %" on the right in `Text2`, one `Text3` line on what it ignores.
- Rows that carry no price stay on the same column grid: `ReleaseRow` and `EarningRow` (Dates page) use the headline clock column; `VixRow` replaces the change tag with a word (calm, normal, nervous in neutral steps, panic in `Down`), because a rising VIX is fear, not a gain. `PositioningBlock` writes the CFTC numbers as two sentences, the group in weight 500. Emoji in Reddit titles are stripped on the way in.
- `RegionHeader`: section label with the session in 13 sp ("Europe · open until 17:30"). Regions sort by what trades now.
- `Sparkline` / chart: line in `Up` or `Down` by direction against yesterday's close (`Text2` when the move rounds to 0.0 %), the close dashed in `Text3`.
- `HeadlineRow`: clock column, headline, meta line `SYMBOL · Event · ▲ rather positive · Source`.
- `BottomBar`: the four tabs in one glass capsule, labels 13 sp, a `Text1`-at-10 % pill under the open tab, the count of new important headlines on News in amber mono 11 sp; the search circle (56 dp) to its right.
- `Search`: field on `Raised` with the hint "Name, symbol or ISIN", results while typing (300 ms pause), rows on the symbol column grid; a stock already on the list says "Watching" or "In my portfolio" in `Text3`.
- `FollowButton`: two pills under the price, `Raised` when off, `Amber` at 16 % with amber text and a ✓ when on.
- `ChanceBlock`: section "Signals", two lines "Buying chance: 2 of 4" (amber when any holds) and "Sell signal: 1 of 3" (`Down` when any holds), a 2 × 3 grid (200-day line, RSI, 52-week low, from the high, P/E, earnings per share) with the level as value and the distance below it, a dot before a rule that holds (amber to buy, `Down` to sell), the rules in `Text3` underneath. The leading rule goes under the stock's row in its colour, the sell signal first for an owned stock.
- `EarningRow` after a report: the verdict word in colour (beat `Up`, missed `Down`, in line `Text1`) and "9.45 vs 6.59" in the meta line, the move since as a `ChangeTag` on the right with "since" under it. Yesterday's reports stay on the Dates page, because today's prices answer them.
- Videos and posts (YouTube, X) use `HeadlineRow` with their symbols in front and "· YouTube" or "· X" after the name, but no event label or tone: they are opinions, kept apart (the Voices chip on News, Home's Voices block, last on a stock's page), never mixed into the news.
- `TalkChips`: "Talked about most today" in meta, then `Chip`s (8 dp radius, 40 dp high) with the symbol in mono `Text1` and the count in `Text3`; a chip opens the stock. Hot's podcast symbols use the same chip.
- `Title`: page title with the market status and last check in monospace below.
