# Forever AH Watcher

Android app (`dev.gabs.foreverahwatcher`) that watches World of Warcraft: Forever auction-house prices and sends a notification each hour a buy or sell target is still met.

Prices come from the free [Forever AH](https://forever-ah.com/api/) API. Hourly sales, supply, and the order book come from [auctionhouse.tk.gg](https://auctionhouse.tk.gg/data/). Both use Blizzard's Battle.net API. No API key. This app is not affiliated with Blizzard, Forever AH, or auctionhouse.tk.gg.

## Setup

- Android Studio (or the command line) with JDK 17+
- Android SDK 35 (`platforms;android-35` and `build-tools;35.0.0`)
- `minSdk` 26, `targetSdk` 35, Jetpack Compose, Material 3, Gradle Kotlin DSL

```bash
export ANDROID_HOME="$HOME/android-sdk"   # or your SDK path
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install it with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. On Android 13+ the watchlist asks for notification permission. Checks still run if you decline; alerts do not.

Debug and sideload builds are signed with `app/forever-ah-watcher-sideload.keystore`, so a newer APK installs over the previous one and keeps the watchlist, categories, and owned profession materials. From 1.1.0 the app can also check `https://api.github.com/repos/Gascanio101/forever-ah-watcher/releases/latest` and install the `.apk` asset from inside the app.

## What you can do

- The house list comes from `GET /v1/houses`. The default is **EU PvP Alliance #110**, website slug `eu-110`, numeric `house_key` **18**.
- Search items by name or id. Icons load from `GET /v1/items/{id}/icon`.
- Open any item from the watchlist or from search. Item detail has three tabs. **Overview** shows the icon, lowest price, snapshot time, and watch controls, including the category. **Price history** charts `GET /v1/houses/{key}/items/{id}/history` and starts loading the default 7d range as soon as the item opens. **24h**, **7d**, and **30d** use `resolution=hour`. **All** uses `resolution=day`, because hourly history is limited to 62 days. A watched item's target is drawn as a dashed line. On 7d the plot is split into 6-hour marks, opens on the latest 3 days, and scrolls sideways for the earlier days, with the price labels pinned on the left. On 24h the plot is split into 2-hour marks labeled with two-digit hours (`00`, `02`, …) and scrolls only when those hour labels would crowd a phone-width screen. 30d and All stay one screen wide. Drag a finger across the chart to read a price; the readout clears when the finger lifts. When the plot is wider than the screen, a slider under the chart moves it, and the chart itself does not scroll from a finger drag. The slider is 70% of the chart width and centered, so a drag near the edge does not trigger the Android back gesture. The highlighted accent segment is the currently visible window; the rest of the track is gray. On 7d that window is 3/7 of the track. **Trading** shows a Buy / Sell / Hold call, last-hour and 24-hour sales (`sold`, and confirmed `sure` on commodities), units listed versus sold, order-book depth near the floor, price versus the 14-day market value, and the resale that breaks even after the auction cut (5% on Alliance and Horde, 15% on Blackwater). Trading data comes from `GET https://auctionhouse.tk.gg/api/m/{key}/item/{id}`. The market key is `{region}-2-{houseId}`, so EU PvP Alliance #110 is `eu-2-110`. Korea, Taiwan, and the combined All Auction Houses views are not on auctionhouse.tk.gg, and the Trading tab says so.
- Item details, stats, trading data, price history, profession quotes, and the item catalog stay reusable while Forever AH `last_snapshot` / market `as_of` is unchanged. A house can keep the same snapshot for longer than an hour, so the app does not refetch just because a client timer expired. Screens render from that local cache first. Check now, item Refresh, and Professions Refresh skip the network and show a toast when the snapshot has not changed. On startup and manual refresh the app first checks the hourly GitHub snapshot manifest. When house `18` is covered and a newer `last_snapshot` is available, it downloads one gzipped file and bulk-inserts the catalog, quotes, and profession 30-day charts into Room. If the local database already matches that snapshot, only the tiny manifest is fetched. If `manifest.json` is missing, fails, or its house `last_snapshot` is older than 70 minutes, the app asks Forever AH `GET /v1/houses` for the live snapshot. A newer live snapshot falls back to paging `GET /v1/houses/{key}/market` and caching 30-day hourly history for every profession material. Manual Refresh is blocked only when the local cache already matches that live snapshot. If the snapshot is missing, fails, or does not cover the selected house, the app uses the same direct Forever AH crawl. A multi-page catalog sync shows a progress dialog with page counts; Hide keeps the sync running in the background. Search uses the local item catalog, so typing does not hit the network on every query. 24h, 7d, and 30d share the same hourly snapshot series, so those charts slice one cached 30d fetch. All still uses a daily history request.
- The watchlist opens from Room immediately, then refreshes in the background when the cache is empty or older than one hour, when an item is added, and when the auction house changes. Cards show the icon, name, colored price, percent versus the selected 24h / 7d / 30d median, and the snapshot time. Purple is at or below the item's opportunity threshold (40% by default), green is cheap, yellow is fair, and red is high. Tapping a card shows 24h sold, listings, the 24h trend, and **Open details**.
- Watches belong to a category. **Favourites** is built in and cannot be renamed or deleted. You can add, rename, and delete other categories, and move an item when you add or edit it. Existing watches from 1.0.5 migrate into Favourites.
- The bottom bar switches between **Watchlist**, **Profit**, and **Professions**. Profit Finder ranks **Craft Flips** and **Top Movers** from the local Room catalog after the hourly snapshot is hydrated, with no extra network calls. Craft Flips compares live material cost with Vendor and AH (−5%) revenue. Top Movers compares current buyout with 14-day market value and drops low-supply, 0-buyout, and −100% noise. Opening a craftable item shows the Break-Even & margin thresholds card, with a shared `5%` / `10%` step preference. Professions (1–300) has a **Crafting (8)** / **Gathering (4)** switcher. Crafting covers Alchemy, Blacksmithing, Enchanting, Engineering, Leatherworking, Tailoring, Cooking, and First Aid from the bundled Forever shopping lists, chosen from a grouped dropdown. It loads auction materials and crafted outputs in `GET /v1/houses/{key}/market?ids=...` chunks of 40, compares the remaining cost with the 24h / 7d / 30d median, and marks owned materials in Room. The summary and each bracket show live material cost plus Vendor and AH (−5% cut, never below vendor) cash-back and net cost. A Current Skill Level control (0–299, saved per profession) scales remaining materials for the unfinished 75 / 150 / 225 / 300 phases, and the summary card can focus totals on the full remaining range or a single phase. Vendor supplies stay labeled as vendor prices. A bell on an auction row adds or removes that item on the watchlist. Each unlock at 75, 150, and 225 shows the trainer, vendor book, or quest giver for the active house faction, with a zone map pin on that NPC's coordinates. Tapping a Crafting level-range card opens a focused bracket guide with the crafts to make, required recipes and their vendors, the remaining materials, and the tier trainer. Every craft in the focused bracket guide has an in-app view plus a Wowhead link. Crafted items with an item id, including Dust to Motes via Strange Dust, open Item Detail. Spell-only enchants and Clamlette Surprise open an in-app note with materials and a Wowhead button. Bind-on-pickup crafts still open Item Detail and show that the item is not listed. `Map ↗` opens a fullscreen zone map that pinches, double-taps, and pans while the pin stays on the NPC. Gathering shows Herbalism, Mining, Skinning, and Fishing trainers for Alliance or Horde, with the same zone maps.
- A watchlist refresh asks Forever AH for `GET /v1/houses/{key}/market?ids=...` in chunks of 40, plus one auctionhouse.tk.gg overview per covered house. Auction rows are fetched only when an enabled watch is at its target. If the batch call fails, the older per-item check still runs.
- Each watch has a gold / silver / copper target and a **Buy** (lowest buyout ≤ target) or **Sell** (lowest buyout ≥ target) mode. Watches are stored in Room and can be edited, paused, or removed.
- **Check now** and pull-to-refresh run an immediate check. A WorkManager job does the same about once an hour when the device has a network connection.
- On startup the app checks GitHub Releases at most once every 30 minutes. A newer tag shows **Update available** and downloads the APK for a 1-tap install. **Check for updates** in the Info dialog does the same check immediately.

## API base URL

The docs live at `https://forever-ah.com/api/`. The JSON routes are **not** under that path: `https://forever-ah.com/api/v1/houses` returns 404. The app calls `https://forever-ah.com/v1/...`.

`house_key` in the JSON is an integer. For EU PvP Alliance #110 it is **18**. The slug `eu-110` is `region` + `house_id` and is rejected in the URL (`Cannot parse eu-110 to i32`). Every request uses the numeric key.

The live list (checked 17 Dec 2026) gives every house `ruleset_id` 2, which the Forever AH site labels **Normal**. That field does not separate PvP from PvE. The Blizzard house id does, and it is the same in each region: 110/113/116 PvP, 111/114/117 PvE, 119–121 Roleplay, 123–125 Roleplay PvP. The picker uses those labels. EU Alliance #110 is PvP.

Requests go through one OkHttp client that waits about a second between network calls and retries HTTP 429 and 503 using `Retry-After`. API responses are not cached. A failed search or house load stays on screen with the error text and a retry action, instead of looking like an empty result.

## Secure connection

`forever-ah.com` presents a Let's Encrypt Generation Y certificate (intermediate YE1, root ISRG Root YE). Root YE is not in Android's trust store yet. The server also sends the longer cross-sign back to ISRG Root X1, which OpenSSL accepts, but Android often reports `Trust anchor for certification path not found` for this chain. The app keeps the system trust store and adds the published ISRG Root X1, X2, and YE certificates, so the short path through Root YE validates on the phone.

`auctionhouse.tk.gg` presents a Google Trust Services certificate (intermediate WE1, root GTS Root R4, cross-signed by GlobalSign Root CA). The app also bundles GTS Root R4 and GlobalSign Root CA, so that chain validates when the phone's store is missing either root. Hostname checks stay enabled.

## Prices

All API prices are copper per unit (`1g = 100s = 10,000c`). The UI shows a compact `12g 34s 56c` form and drops a denomination when it is zero (`1g 5c`, `0c`).

## Hourly checks and the streak

WorkManager enqueues a unique `PeriodicWorkRequest` of 1 hour with a connected-network constraint. Android may defer it under Doze or battery restrictions; Check now is always available.

A check counts as the next hour when it is the first counted check, or at least 50 minutes after the previous one (so a slightly early WorkManager run still counts). While the target is met, the counter goes 1h, 2h, 3h… and a notification is posted **every** such hour, even if the price did not change. A check that misses resets the counter to 0 immediately. If more than 3 hours passed since the last counted check, the next success starts again at 1h, because the hours in between were not observed. Pull-to-refresh inside the same snapshot updates the prices without adding another hour or another notification.

## Sales estimate

Verified hourly history (`resolution=hour`) contains `ts`, `min_unit`, `p10_unit`, `median_unit`, `mean_unit`, `quantity`, and `listings`. It does **not** include a sold or volume field. `mean_unit` is not shown; on the live feed it is not a usable per-unit mean.

The app still reads `sold`, `sold_quantity`, `quantity_sold`, `units_sold`, `hourly_sold`, or `volume` on an hourly point if one shows up later, and prefers that number.

Hourly checks ask auctionhouse.tk.gg for the latest hour first. When that hour has a `sold` count, the notification says `Sold last hr: 420 (310 confirmed)`, or `Sold last hr: 12 (estimated)` for a non-commodity. If the site is unavailable, the house is not covered, or that hour's flow fields are `null` because Blizzard skipped a snapshot, the check falls back to the estimate below.

Otherwise it stores the auction rows and, on the next snapshot about 30–180 minutes later, estimates units sold as listings that disappeared while they still had at least 2 hours left (`LONG` or `VERY_LONG`). Rows are matched on unit price and stack size because the API does not provide auction ids. A stack that only aged into a shorter time-left bucket is not treated as sold. The label says it is an estimate.

If there is no previous snapshot, the row says **First check**. When `/stats` has `sold_per_day`, that first check also shows `sold_per_day / 24`, labeled as a daily estimate. The same daily rate is the fallback when a snapshot diff is not possible. Stats describe `sold_per_day` as an estimate of auctions that disappeared with time remaining.

## Layout

- `domain` — money, buy/sell checks, the hour streak, the sales estimate, categories, the item cache, the Buy / Sell / Hold call, and the 1–300 profession planner. No Android APIs.
- `data` — lenient JSON parsing, OkHttp, Room, the stored listing snapshot, the profession catalog, and the Room migrations through owned materials.
- `check` — a market batch and one tk.gg overview per house, with the per-item path kept as a fallback.
- `work` / `notify` — the hourly worker and the notification text.
- `ui` — Compose watchlist categories, expandable cards, three-tab item detail, price-history chart, house picker, the target editor, and the Professions (1–300) planner.

The hourly snapshot pipeline lives in `scripts/build_snapshot.py` and `.github/workflows/ah-snapshot.yml`. It publishes `manifest.json` and `snapshot-house-18.json.gz` to the orphan `ah-snapshots` branch, served at `https://raw.githubusercontent.com/Gascanio101/forever-ah-watcher/ah-snapshots/`. The workflow runs at `:22`, with backup crons at `:23` and `:47`, and a concurrency group so runs never overlap. The script skips a rebuild when house 18 `last_snapshot` is unchanged, unless a manual run passes `force=true`. Market pages use Forever AH's 200-row limit, requests reuse HTTP connections, and up to four calls stay in flight while starts remain about one second apart. `python3 scripts/test_build_snapshot.py` checks the compact JSON, gzip output, and skip logic.

`./gradlew testDebugUnitTest` covers formatting, triggers, the streak, snapshot sales, auctionhouse.tk.gg mapping and parsers, the trading-insight math, category rules, the Room migrations, caching, local item search, hourly cache hits, 24h/7d history slicing, snapshot hydration and API fallback, crafted-item navigation, the 70% history slider, the batched watchlist refresh, the profession cost, verdict, dip, buy-now, cash-back, and grouping rules, the trainer faction and map-pin mapping for all 12 professions, Profit Finder craft ranking and Top Movers noise filtering from the local Room catalog, craft break-even and 5%/10% margin math, the 360dp Profit tab layout, and the GitHub Release version check. `FOREVER_AH_LIVE=1 ./gradlew testDebugUnitTest --tests dev.gabs.foreverahwatcher.LiveApiSmokeTest` runs the app's client and parsers against `https://forever-ah.com` and `https://auctionhouse.tk.gg`.
