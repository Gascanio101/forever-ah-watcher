# Forever AH Watcher — Product Backlog

- **App package:** `dev.gabs.foreverahwatcher` (Android — Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Coil)
- **Current version:** `v1.7.2` (`versionCode` 21)
- **Releases:** https://github.com/Gascanio101/forever-ah-watcher/releases
- **Default AH:** EU PvP — Alliance (`eu-110`, `house_key` `18` on `forever-ah.com/v1`, `eu-2-110` on `auctionhouse.tk.gg`)

---

## Shipped (through v1.7.2)
- Material 3 edge-to-edge layout no longer double-counts the status bar. Nested `TopAppBar`s consume the root `Scaffold` insets, list padding is 8.dp top / 24.dp bottom (96.dp on Watchlist for the FAB), and 16.dp horizontal screen margins stay in place.

## Shipped (through v1.7.1)
- 24h Price History x-axis labels use two-digit hours and stay inside the plot without overlapping. A stale GitHub `manifest.json` no longer blocks Refresh: after 70 minutes the app checks live `/v1/houses` and falls back to Forever AH when that snapshot is newer. Hourly snapshots page 200 market rows, reuse connections, and fetch with a small in-flight window; backup crons at `:23` and `:47` cover a skipped `:22` run.

## Shipped (through v1.7.0)
- Profit Finder bottom tab next to Professions: Craft Flips ranked from the local Room catalog and bundled recipes, Top Movers vs 14-day market value, and a Break-Even & margin thresholds card on every craftable Item Detail. Margin step (`5%` / `10%`) is shared and persisted. Hourly EU snapshots run at `:22`.

## Shipped (through v1.6.0)
- Hourly GitHub Actions snapshot for house 18, published to the orphan `ah-snapshots` branch. The app hydrates Room from one gzipped file in a couple of HTTP calls, skips the download when `last_snapshot` is unchanged, and falls back to the direct Forever AH catalog crawl when the snapshot is missing or the selected house is not covered.

## Shipped (through v1.5.1)
- Snapshot-aware local cache: item detail, charts, catalog quotes, and profession materials reuse Room data until Forever AH `last_snapshot` changes. Catalog sync stores current prices, 24h/7d/30d slice one hourly 30d series, and re-entering an item on the same snapshot does not refetch.

## Shipped (through v1.5.0)
- Hourly local cache for item detail, price history, trading data, profession quotes, and a Room item catalog so search is local. Manual refresh still forces a sync. 24h ↔ 7d switching slices cached history instead of refetching.
- Price-history pan slider is 70% wide, centered, and shows the visible window in the accent color against a gray remainder.
- Focused-bracket crafted items with an item id open in-app Item Detail. Spell-only enchants show an in-app note with a secondary Wowhead link.

## Shipped (through v1.4.0)
- Focused Crafting bracket guide: tapping a 1–75 / 75–150 / 150–225 / 225–300 range hides the rest of the Professions UI and opens a step-by-step Items to Craft list with Wowhead links, Required Recipes in the trainer-card layout, grouped Materials, the tier trainer, and a shared fullscreen zoomable zone-map viewer (pinch, double-tap, drag pan, 1.0×–4.0×) for every Crafting, Recipe, and Gathering `Map ↗` button.
- Professions (1–300) phone layout cleanup: compact Crafting/Gathering switcher, grouped dropdown, single-row Current Skill Level bar, cash-back meters, 4-column phase tiles, and Gathering trainer cards that stay single-line on 360–412dp screens.
- Crafting summary phase breakdown for 75 / 150 / 225 / 300, selectable remaining-scope pills, and a per-profession Current Skill Level (0–299) that scales remaining materials, costs, and Vendor/AH cash-back. Completed brackets collapse to Done, the active partial bracket scales with `ceil(quantity × remaining fraction)`, and each profession keeps its saved skill level across switches and restarts.
- Live Auction House search & watchlist with user-created categories + built-in Favourites
- 24h / 7d / 30d median comparison with 4-tier dip color coding (customizable Opportunity `%` threshold, default ≤ −40%)
- Hourly `WorkManager` price-target push alerts (Buy-below / Sell-above, consecutive hours at target, hourly sold count)
- 3-tab Item Detail: Overview, Price History (24h/7d/30d/All with slider scroll & drag-only scrubbing), Trading (Supply 1h/24h with color-coded curved trend arrows, Market & Depth, single Break-even card)
- Professions (1–300) planner for all 8 crafting & secondary professions (Alchemy, Blacksmithing, Enchanting, Engineering, Leatherworking, Tailoring, Cooking, First Aid) with a grouped Material 3 dropdown, live material cost, Vendor / AH (−5% cut, vendor floor) cash-back %, owned checkboxes, Buy/Wait signals, Vendor pills, 1-tap Watchlist bell, and lvl 75/150/225 trainer cards with Classic zone maps + tap-to-zoom pins
- Gathering (4) trainer tab for Herbalism, Mining, Skinning, and Fishing, defaulting to the active AH faction, with Journeyman / Expert / Artisan cards, unlock badges, and zone maps
- 1-tap in-app GitHub Releases updater with consistent sideload signing key

---

## Backlog — Quick Wins
1. **Bait-listing / manipulation protection** — Flag a subtle "Thin floor / possible bait" badge when the cheapest buyout tier only has 1–2 units, protecting against 1-unit bot undercuts on the mega-server AH.
2. **Raid consumables cost tracker & "buy the dip" lists** — Add a **Raid Prep** preset (flasks, elixirs, potions, food, runes by spec/role) with live AH totals, 4-tier dip colors, and owned checkboxes so players can stock up on cheap days.
3. **Opportunity `% below median` push alerts** — Extend the existing hourly `WorkManager` alerts so users can trigger notifications directly from an item's Opportunity `%` threshold (not just fixed gold targets).
4. **Cross-AH spread comparison (Alliance / Horde / Blackwater)** — Add a compact cross-AH row on the Trading tab showing side-by-side faction prices and net spread after the 15% Blackwater cut, plus time-of-day dip patterns.
5. **NPC vendor sell value on Item Detail** — Show NPC vendor price on item cards to instantly spot below-vendor deals.

---

## Backlog — Core Expansions & Differentiators
6. **Battle.net / WoW: Forever Account & Character Sync (`profile-forever-eu`)** — Pull a character's current professions, skill points, and recipes via Blizzard's WoW Forever Profile API (`profile-forever-eu`, `firstname-surname`, level 10+) to auto-check completed profession brackets.
7. **Merchant's Favor & Craftsman's Writs optimizer (Forever-exclusive)** — Live ranking of the cheapest AH items per point of Merchant's Favor (Waylaid Crates) and Craftsman's Writs reputation.
8. **Crafting profit ranked by daily sales volume** — Live mat-cost vs. sale-price margins after AH cuts, ranked by gold/day or units sold/day using 24h sold volume so crafters avoid illiquid traps.
9. **Vendor-flip & Arcane Salvager (Boosted Disenchanting) scanner** — Dedicated deals feed highlighting items listed below NPC vendor price or below expected disenchant value with a loss-risk indicator.
10. **Hourly live-AH gold farms** — Open-world gold farm rankings repriced hourly from live AH prices.
