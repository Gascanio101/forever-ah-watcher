# Forever AH Watcher — Product Backlog

- **App package:** `dev.gabs.foreverahwatcher` (Android — Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Coil)
- **Current version:** `v1.1.0` (`versionCode` 11, 102 unit tests passing)
- **Releases:** https://github.com/Gascanio101/forever-ah-watcher/releases
- **Default AH:** EU PvP — Alliance (`eu-110`, `house_key` `18` on `forever-ah.com/v1`, `eu-2-110` on `auctionhouse.tk.gg`)

---

## Shipped (through v1.1.0)
- Live Auction House search & watchlist with user-created categories + built-in Favourites
- 24h / 7d / 30d median comparison with 4-tier dip color coding (customizable Opportunity `%` threshold, default ≤ −40%)
- Hourly `WorkManager` price-target push alerts (Buy-below / Sell-above, consecutive hours at target, hourly sold count)
- 3-tab Item Detail: Overview, Price History (24h/7d/30d/All with slider scroll & drag-only scrubbing), Trading (Supply 1h/24h with color-coded curved trend arrows, Market & Depth, single Break-even card)
- Professions (1–300) planner for Enchanting, Tailoring, and Leatherworking (`1–75`, `75–150`, `150–225`, `225–300`) with Buy/Wait signals, owned checkboxes, Vendor pills, 1-tap Watchlist bell, and lvl 75/150/225 trainer cards with Classic zone maps + tap-to-zoom pins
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
6. **Zero-login character sync (`Name + Region`)** — Pull a character's current professions, skill points, and recipes via Blizzard's WoW Forever Profile API (`profile-forever-eu`, `firstname-surname`, level 10+) to auto-check completed profession brackets.
7. **Remaining crafting professions + crafted-output recovery** — Expand the 1–300 Professions planner beyond Enchanting, Tailoring, and Leatherworking (Alchemy, Blacksmithing, Engineering, Cooking, First Aid) and show net leveling cost after vendoring or selling crafted outputs.
8. **Merchant's Favor & Craftsman's Writs optimizer (Forever-exclusive)** — Live ranking of the cheapest AH items per point of Merchant's Favor (Waylaid Crates) and Craftsman's Writs reputation.
9. **Crafting profit ranked by daily sales volume** — Live mat-cost vs. sale-price margins after AH cuts, ranked by gold/day or units sold/day using 24h sold volume so crafters avoid illiquid traps.
10. **Vendor-flip & Arcane Salvager (Boosted Disenchanting) scanner** — Dedicated deals feed highlighting items listed below NPC vendor price or below expected disenchant value with a loss-risk indicator.
11. **Hourly live-AH gold farms** — Open-world gold farm rankings repriced hourly from live AH prices.
