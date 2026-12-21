package dev.gabs.foreverahwatcher.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.gabs.foreverahwatcher.AppContainer
import dev.gabs.foreverahwatcher.CachedLatest
import dev.gabs.foreverahwatcher.data.api.TkNotFoundException
import dev.gabs.foreverahwatcher.data.api.describeFailure
import dev.gabs.foreverahwatcher.data.api.parseHouses
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.db.CategoryEntity
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import dev.gabs.foreverahwatcher.data.db.triggerMode
import dev.gabs.foreverahwatcher.domain.DEFAULT_HISTORY_RANGE
import dev.gabs.foreverahwatcher.domain.DEFAULT_MEDIAN_WINDOW
import dev.gabs.foreverahwatcher.domain.DEFAULT_OPPORTUNITY_THRESHOLD_PCT
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.DetailFetch
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_ID
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_NAME
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import dev.gabs.foreverahwatcher.domain.TradingInsights
import dev.gabs.foreverahwatcher.domain.TriggerMode
import dev.gabs.foreverahwatcher.domain.WatchCategory
import dev.gabs.foreverahwatcher.domain.buildTradingInsights
import dev.gabs.foreverahwatcher.domain.canDeleteCategory
import dev.gabs.foreverahwatcher.domain.canRenameCategory
import dev.gabs.foreverahwatcher.domain.categoryNameTaken
import dev.gabs.foreverahwatcher.domain.cleanCategoryName
import dev.gabs.foreverahwatcher.domain.fetchesWhenOpeningDetail
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.historyCacheKey
import dev.gabs.foreverahwatcher.domain.itemCacheKey
import dev.gabs.foreverahwatcher.domain.selectHouse
import dev.gabs.foreverahwatcher.domain.splitCopper
import dev.gabs.foreverahwatcher.domain.tkMarketKey
import dev.gabs.foreverahwatcher.data.db.OwnedMatEntity
import dev.gabs.foreverahwatcher.data.db.ProfessionQuoteEntity
import dev.gabs.foreverahwatcher.data.syncCatalogQuietly
import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress
import dev.gabs.foreverahwatcher.domain.ITEM_CACHE_TTL_MS
import dev.gabs.foreverahwatcher.domain.alreadyUpToDateToast
import dev.gabs.foreverahwatcher.domain.latestFetchEpochMs
import dev.gabs.foreverahwatcher.domain.manualRefreshAllowed
import dev.gabs.foreverahwatcher.domain.searchQueryReady
import dev.gabs.foreverahwatcher.domain.BracketGuideSection
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.ProfessionQuote
import dev.gabs.foreverahwatcher.domain.coerceBracketSection
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.cleanOpportunityThreshold
import dev.gabs.foreverahwatcher.domain.ownedKey
import dev.gabs.foreverahwatcher.domain.periodMedianCopper
import dev.gabs.foreverahwatcher.domain.DEFAULT_CRAFTING_PROFESSION_ID
import dev.gabs.foreverahwatcher.domain.DEFAULT_GATHERING_PROFESSION_ID
import dev.gabs.foreverahwatcher.domain.DEFAULT_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.CRAFTING_PROFESSION_IDS
import dev.gabs.foreverahwatcher.domain.activeBracketId
import dev.gabs.foreverahwatcher.domain.clampSkillLevel
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.ProfessionSection
import dev.gabs.foreverahwatcher.domain.chunkItemIds
import dev.gabs.foreverahwatcher.domain.professionAhIds
import dev.gabs.foreverahwatcher.domain.professionMaterialAhIds
import dev.gabs.foreverahwatcher.domain.toCopper
import dev.gabs.foreverahwatcher.domain.watchlistNeedsRefresh
import android.content.pm.PackageManager
import android.os.Build
import dev.gabs.foreverahwatcher.BuildConfig
import dev.gabs.foreverahwatcher.domain.AppRelease
import dev.gabs.foreverahwatcher.domain.isNewerVersion
import dev.gabs.foreverahwatcher.domain.shouldCheckForUpdates
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UserMessage(val id: Long, val text: String)

data class EditDraft(
    val existingId: Long?,
    val itemId: Long,
    val name: String,
    val quality: String?,
    val houseKey: Int,
    val mode: TriggerMode,
    val gold: String,
    val silver: String,
    val copper: String,
    val enabled: Boolean,
    val priceHint: String?,
    val loadingPrice: Boolean,
    val categoryId: Long = FAVOURITES_CATEGORY_ID,
    val opportunityThresholdPct: Int = DEFAULT_OPPORTUNITY_THRESHOLD_PCT,
)

data class CategoryEditor(
    val id: Long?,
    val name: String,
)

data class UiState(
    val loadingHouses: Boolean = true,
    val houses: List<House> = emptyList(),
    val house: House? = null,
    val watches: List<WatchEntity> = emptyList(),
    val medianWindow: MedianWindow = DEFAULT_MEDIAN_WINDOW,
    val categories: List<WatchCategory> = emptyList(),
    val selectedCategoryId: Long = FAVOURITES_CATEGORY_ID,
    val categoryEditor: CategoryEditor? = null,
    val confirmDeleteCategory: WatchCategory? = null,
    val checking: Boolean = false,
    val message: UserMessage? = null,
    val notificationsEnabled: Boolean = true,
    val showHouses: Boolean = false,
    val showAbout: Boolean = false,
    val showSearch: Boolean = false,
    val houseError: String? = null,
    val searchQuery: String = "",
    val searchResults: List<ItemSummary> = emptyList(),
    val searchError: String? = null,
    val searchSettled: Boolean = false,
    val searching: Boolean = false,
    val editing: EditDraft? = null,
    val confirmDelete: Boolean = false,
    val detail: ItemDetailState? = null,
    val mainTab: MainTab = MainTab.WATCHLIST,
    val professions: List<Profession> = emptyList(),
    val trainers: List<TrainerUnlock> = emptyList(),
    val selectedProfessionId: String = DEFAULT_CRAFTING_PROFESSION_ID,
    val skillLevel: Int = DEFAULT_SKILL_LEVEL,
    val skillLevels: Map<String, Int> = emptyMap(),
    val professionSection: ProfessionSection = ProfessionSection.CRAFTING,
    val selectedGatheringId: String = DEFAULT_GATHERING_PROFESSION_ID,
    val gatheringFactionOverride: HouseFaction? = null,
    val professionFilter: ProfessionFilter = ProfessionFilter.ALL,
    val expandedBrackets: Set<String> = setOf("1-75"),
    val focusedBracketId: String? = null,
    val focusedBracketSection: BracketGuideSection = BracketGuideSection.ALL,
    val ownedKeys: Set<String> = emptySet(),
    val professionQuotes: Map<Long, ProfessionQuote> = emptyMap(),
    val professionsLoading: Boolean = false,
    val professionsError: String? = null,
    val updateChecking: Boolean = false,
    val updateStatus: String? = null,
    val availableUpdate: AppRelease? = null,
    val updateBannerDismissed: Boolean = false,
    val updateDownloading: Boolean = false,
    val updateProgress: Int? = null,
    val updateError: String? = null,
    val catalogCount: Int = 0,
    val catalogSyncing: Boolean = false,
    val catalogUpdatedAtEpochMs: Long? = null,
    val lastSyncEpochMs: Long? = null,
    val catalogProgress: CatalogSyncProgress = CatalogSyncProgress(),
)

sealed class UpdateCommand {
    data object RequestInstallPermission : UpdateCommand()
    data class InstallApk(val file: File) : UpdateCommand()
}

enum class MainTab { WATCHLIST, PROFESSIONS }

enum class DetailTab { OVERVIEW, HISTORY, TRADING }

data class ItemDetailState(
    val itemId: Long,
    val name: String,
    val quality: String?,
    val subtitle: String?,
    val houseKey: Int,
    val watchId: Long? = null,
    val targetCopper: Long? = null,
    val targetMode: TriggerMode? = null,
    val categoryId: Long = FAVOURITES_CATEGORY_ID,
    val watchEnabled: Boolean = true,
    val consecutiveHours: Int = 0,
    val tab: DetailTab = DetailTab.OVERVIEW,
    val range: HistoryRange = DEFAULT_HISTORY_RANGE,
    val latestCopper: Long? = null,
    val latestTs: String? = null,
    val latestLoading: Boolean = false,
    val latestError: String? = null,
    val historyLoading: Boolean = false,
    val historyError: String? = null,
    val history: HistorySeries? = null,
    val marketValue: Long? = null,
    val selectedIndex: Int? = null,
    val insightsLoading: Boolean = false,
    val insightsError: String? = null,
    val insightsNote: String? = null,
    val insights: TradingInsights? = null,
    val tkHistory: TkItemHistory? = null,
)

class WatchlistViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(UiState())
    val state = _state
    private val _updateCommands = MutableSharedFlow<UpdateCommand>(extraBufferCapacity = 1)
    val updateCommands = _updateCommands.asSharedFlow()
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toasts = _toasts.asSharedFlow()

    private var searchJob: Job? = null
    private var historyJob: Job? = null
    private var latestJob: Job? = null
    private var statsJob: Job? = null
    private var insightsJob: Job? = null
    private var nextMessageId = 0L
    private var autoRefreshHouse: Int? = null
    private var professionJob: Job? = null
    private var updateJob: Job? = null
    private var downloadJob: Job? = null
    private var catalogJob: Job? = null

    init {
        val savedMedian = MedianWindow.entries.firstOrNull { it.label == container.settings.medianWindow() }
        val savedSkillLevels = CRAFTING_PROFESSION_IDS.associateWith { container.settings.skillLevel(it) }
        val selectedId = DEFAULT_CRAFTING_PROFESSION_ID
        val selectedSkill = savedSkillLevels[selectedId] ?: DEFAULT_SKILL_LEVEL
        _state.update {
            it.copy(
                professions = container.professions,
                trainers = container.trainers,
                medianWindow = savedMedian ?: it.medianWindow,
                skillLevels = savedSkillLevels,
                skillLevel = selectedSkill,
                expandedBrackets = setOf(activeBracketId(selectedSkill)),
            )
        }
        viewModelScope.launch {
            container.database.professionDao().observeOwned().collect { rows ->
                _state.update { state ->
                    state.copy(ownedKeys = rows.map { ownedKey(it.professionId, it.bracketId, it.itemId) }.toSet())
                }
            }
        }
        viewModelScope.launch {
            ensureFavourites()
            container.database.watchDao().observeAll().collect { watches ->
                _state.update { state ->
                    state.copy(watches = watches, detail = state.detail?.withWatch(watches))
                }
                maybeAutoRefresh()
            }
        }
        viewModelScope.launch {
            container.database.categoryDao().observeAll().collect { rows ->
                val categories = rows.map { it.toModel() }.ifEmpty {
                    listOf(WatchCategory(FAVOURITES_CATEGORY_ID, FAVOURITES_CATEGORY_NAME, builtIn = true, sortOrder = 0))
                }
                _state.update { state ->
                    val selected = if (categories.any { it.id == state.selectedCategoryId }) {
                        state.selectedCategoryId
                    } else {
                        FAVOURITES_CATEGORY_ID
                    }
                    state.copy(categories = categories, selectedCategoryId = selected)
                }
            }
        }
        viewModelScope.launch {
            container.localStore.seedProfessionCatalog(container.professions)
            _state.update { it.copy(catalogCount = container.localStore.catalogCount()) }
        }
        refreshHouses()
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!shouldCheckForUpdates(container.settings.lastUpdateCheckEpochMs(), now, force = manual)) return
        if (_state.value.updateChecking) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    updateChecking = true,
                    updateStatus = if (manual) "Checking for updates…" else it.updateStatus,
                    updateError = null,
                )
            }
            try {
                val release = container.updates.latestRelease()
                container.settings.setLastUpdateCheckEpochMs(System.currentTimeMillis())
                val newer = release?.takeIf { isNewerVersion(it.tagName, BuildConfig.VERSION_NAME) }
                _state.update {
                    it.copy(
                        updateChecking = false,
                        availableUpdate = newer,
                        updateBannerDismissed = if (newer != null) false else it.updateBannerDismissed,
                        updateStatus = when {
                            newer != null -> "Update to v${newer.versionName}"
                            manual -> "You're up to date"
                            else -> it.updateStatus
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        updateChecking = false,
                        updateStatus = if (manual) describeFailure(e) else it.updateStatus,
                    )
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        _state.update { it.copy(updateBannerDismissed = true) }
    }

    fun startUpdate() {
        val release = _state.value.availableUpdate ?: return
        if (_state.value.updateDownloading) return
        if (!canInstallPackages()) {
            message("Allow Forever AH Watcher to install updates, then come back and tap Update")
            _updateCommands.tryEmit(UpdateCommand.RequestInstallPermission)
            return
        }
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _state.update { it.copy(updateDownloading = true, updateProgress = 0, updateError = null) }
            try {
                val dir = File(container.cacheDir, "updates")
                dir.mkdirs()
                dir.listFiles()?.forEach { it.delete() }
                val apk = File(dir, "forever-ah-watcher-update.apk")
                container.updates.downloadApk(release.apkUrl, apk) { downloaded, total ->
                    val knownTotal = total ?: release.apkSize
                    val percent = if (knownTotal != null && knownTotal > 0L) {
                        ((downloaded * 100L) / knownTotal).toInt().coerceIn(0, 100)
                    } else {
                        null
                    }
                    _state.update { it.copy(updateProgress = percent) }
                }
                _state.update { it.copy(updateDownloading = false, updateProgress = 100) }
                _updateCommands.emit(UpdateCommand.InstallApk(apk))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        updateDownloading = false,
                        updateError = describeFailure(e),
                        updateStatus = describeFailure(e),
                    )
                }
            }
        }
    }

    private fun canInstallPackages(): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        return container.appContext.packageManager.canRequestPackageInstalls()
    }

    fun refreshHouses() {
        viewModelScope.launch {
            _state.update { it.copy(loadingHouses = true) }
            val cached = container.settings.cachedHousesJson()
            if (!cached.isNullOrBlank() && _state.value.houses.isEmpty()) {
                val parsed = runCatching { parseHouses(parseJsonBody(cached)) }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) applyHouses(parsed)
            }
            try {
                val document = container.api.fetchHouses()
                container.settings.setCachedHousesJson(document.raw)
                applyHouses(document.houses)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val text = describeFailure(e)
                if (_state.value.houses.isEmpty()) {
                    _state.update { it.copy(houseError = text) }
                    message(text)
                }
            } finally {
                _state.update { it.copy(loadingHouses = false) }
            }
        }
    }

    private fun applyHouses(houses: List<House>) {
        container.rememberHouses(houses)
        val selected = selectHouse(houses, container.settings.houseKey())
        if (selected != null) container.settings.setHouseKey(selected.houseKey)
        _state.update { it.copy(houses = houses, house = selected, houseError = null) }
        maybeAutoRefresh()
        selected?.let { syncCatalog(it.houseKey, force = false) }
        if (_state.value.mainTab == MainTab.PROFESSIONS) refreshProfessions(force = false)
    }

    private fun syncCatalog(houseKey: Int, force: Boolean, manual: Boolean = false) {
        if (catalogJob?.isActive == true) {
            _state.update { state ->
                state.copy(catalogProgress = state.catalogProgress.copy(visible = true, running = true))
            }
            return
        }
        catalogJob = viewModelScope.launch {
            val sync = container.localStore.catalogSync(houseKey)
            _state.update {
                it.copy(
                    catalogCount = container.localStore.catalogCount(),
                    catalogUpdatedAtEpochMs = sync?.fetchedAtEpochMs,
                    catalogSyncing = force || sync?.complete != true,
                )
            }
            if (!force && container.localStore.catalogIsFresh(houseKey)) {
                _state.update { it.copy(catalogSyncing = false) }
                return@launch
            }
            if (manual && !manualRefreshAllowed(sync?.fetchedAtEpochMs, System.currentTimeMillis()) && sync?.complete == true) {
                toastAlreadyUpToDate(sync.fetchedAtEpochMs)
                _state.update { it.copy(catalogSyncing = false) }
                return@launch
            }
            _state.update {
                it.copy(
                    catalogSyncing = true,
                    catalogProgress = CatalogSyncProgress(running = true, visible = true, itemsCached = it.catalogCount),
                )
            }
            container.localStore.syncCatalogQuietly(houseKey, force) { progress ->
                _state.update { state ->
                    state.copy(
                        catalogSyncing = true,
                        catalogCount = progress.itemsCached,
                        catalogProgress = progress.copy(visible = state.catalogProgress.visible),
                    )
                }
            }
            val updated = container.localStore.catalogSync(houseKey)
            _state.update {
                it.copy(
                    catalogSyncing = false,
                    catalogCount = container.localStore.catalogCount(),
                    catalogUpdatedAtEpochMs = updated?.fetchedAtEpochMs,
                    lastSyncEpochMs = updated?.fetchedAtEpochMs ?: it.lastSyncEpochMs,
                    catalogProgress = it.catalogProgress.copy(running = false, visible = false),
                )
            }
        }
    }

    fun hideCatalogProgress() {
        _state.update { it.copy(catalogProgress = it.catalogProgress.copy(visible = false)) }
    }

    private fun toastAlreadyUpToDate(fetchedAtEpochMs: Long) {
        _toasts.tryEmit(alreadyUpToDateToast(fetchedAtEpochMs, System.currentTimeMillis()))
    }

    fun selectHouse(house: House) {
        container.settings.setHouseKey(house.houseKey)
        val detail = _state.value.detail
        _state.update {
            it.copy(
                house = house,
                showHouses = false,
                professionQuotes = emptyMap(),
                gatheringFactionOverride = null,
            )
        }
        autoRefreshHouse = null
        refreshHouse(house.houseKey, force = true)
        syncCatalog(house.houseKey, force = true)
        if (_state.value.mainTab == MainTab.PROFESSIONS) refreshProfessions(force = true)
        if (detail != null && detail.houseKey != house.houseKey) {
            _state.update {
                it.copy(
                    detail = detail.copy(
                        houseKey = house.houseKey,
                        history = null,
                        historyError = null,
                        marketValue = null,
                        latestCopper = null,
                        latestTs = null,
                        selectedIndex = null,
                        insights = null,
                        tkHistory = null,
                        insightsError = null,
                        insightsNote = null,
                    ).withWatch(_state.value.watches),
                )
            }
            startDetailLoads(force = true)
        }
    }

    fun openHouses() = _state.update { it.copy(showHouses = true) }
    fun dismissHouses() = _state.update { it.copy(showHouses = false) }
    fun openAbout() = _state.update { it.copy(showAbout = true) }
    fun dismissAbout() = _state.update { it.copy(showAbout = false) }

    fun openSearch() = _state.update { it.copy(showSearch = true) }

    fun closeSearch() {
        searchJob?.cancel()
        _state.update {
            it.copy(
                showSearch = false,
                searchQuery = "",
                searchResults = emptyList(),
                searchError = null,
                searchSettled = false,
                searching = false,
            )
        }
    }

    fun onSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query, searchError = null, searchSettled = false) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val trimmed = query.trim()
            if (!searchQueryReady(trimmed)) {
                _state.update { it.copy(searchResults = emptyList(), searching = false, searchError = null, searchSettled = false) }
                return@launch
            }
            val local = container.localStore.searchLocal(trimmed)
            if (local.isNotEmpty()) {
                _state.update { state ->
                    if (state.searchQuery.trim() == trimmed) {
                        state.copy(searchResults = local, searching = false, searchError = null, searchSettled = true)
                    } else {
                        state
                    }
                }
                return@launch
            }
            _state.update { it.copy(searching = true, searchError = null) }
            delay(200)
            try {
                val results = container.api.searchItems(trimmed)
                container.localStore.rememberItems(results)
                if (!isActive) return@launch
                _state.update { state ->
                    if (state.searchQuery.trim() == trimmed) {
                        state.copy(
                            searchResults = results.ifEmpty { local },
                            searching = false,
                            searchError = null,
                            searchSettled = true,
                            catalogCount = container.localStore.catalogCount(),
                        )
                    } else {
                        state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                val text = describeFailure(e)
                _state.update { state ->
                    if (state.searchQuery.trim() == trimmed) {
                        state.copy(
                            searchResults = local,
                            searching = false,
                            searchError = if (local.isEmpty()) text else null,
                            searchSettled = true,
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun beginAdd(item: ItemSummary) {
        val house = _state.value.house ?: run {
            message("Choose an auction house first.")
            return
        }
        viewModelScope.launch {
            val existing = container.database.watchDao().find(item.itemId, house.houseKey)
            if (existing != null) {
                _state.update { it.copy(editing = existing.toDraft(), confirmDelete = false) }
                return@launch
            }
            _state.update {
                it.copy(
                    editing = EditDraft(
                        existingId = null,
                        itemId = item.itemId,
                        name = item.name,
                        quality = item.quality,
                        houseKey = house.houseKey,
                        mode = TriggerMode.BUY,
                        gold = "",
                        silver = "",
                        copper = "",
                        enabled = true,
                        priceHint = "Looking up the current lowest price…",
                        loadingPrice = true,
                        categoryId = it.selectedCategoryId,
                        opportunityThresholdPct = DEFAULT_OPPORTUNITY_THRESHOLD_PCT,
                    ),
                    confirmDelete = false,
                )
            }
            val hintAndPrice = try {
                val lowest = container.api.latestMin(house.houseKey, item.itemId)
                if (lowest == null) {
                    null to "Not listed in this house right now."
                } else {
                    lowest to "Current lowest buyout ${formatCopper(lowest)}."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null to "Couldn't load the current price."
            }
            _state.update { state ->
                val editing = state.editing
                if (editing == null || editing.itemId != item.itemId || editing.existingId != null) {
                    return@update state
                }
                val untouched = editing.gold.isBlank() && editing.silver.isBlank() && editing.copper.isBlank()
                val priced = hintAndPrice.first
                val filled = if (untouched && priced != null) {
                    val gsc = splitCopper(priced)
                    editing.copy(
                        gold = gsc.gold.toString(),
                        silver = gsc.silver.toString(),
                        copper = gsc.copper.toString(),
                    )
                } else {
                    editing
                }
                state.copy(editing = filled.copy(priceHint = hintAndPrice.second, loadingPrice = false))
            }
        }
    }

    fun beginEdit(watch: WatchEntity) {
        _state.update { it.copy(editing = watch.toDraft(), confirmDelete = false) }
    }

    fun dismissEditor() = _state.update { it.copy(editing = null, confirmDelete = false) }

    fun updateDraft(block: (EditDraft) -> EditDraft) {
        _state.update { state ->
            val editing = state.editing ?: return@update state
            state.copy(editing = block(editing))
        }
    }

    fun saveDraft() {
        val draft = _state.value.editing ?: return
        viewModelScope.launch {
            val copper = toCopper(
                parseAmount(draft.gold),
                parseAmount(draft.silver),
                parseAmount(draft.copper),
            )
            val categoryId = draft.categoryId.takeIf { id -> _state.value.categories.any { it.id == id } }
                ?: FAVOURITES_CATEGORY_ID
            val threshold = cleanOpportunityThreshold(draft.opportunityThresholdPct)
            val dao = container.database.watchDao()
            val existing = dao.find(draft.itemId, draft.houseKey)
            if (existing == null) {
                dao.insert(
                    WatchEntity(
                        itemId = draft.itemId,
                        name = draft.name,
                        quality = draft.quality,
                        houseKey = draft.houseKey,
                        targetCopper = copper,
                        mode = draft.mode.name,
                        enabled = draft.enabled,
                        categoryId = categoryId,
                        opportunityThresholdPct = threshold,
                    ),
                )
                message("Watching ${draft.name}")
                refreshHouse(draft.houseKey, force = true)
            } else {
                val reset = existing.targetCopper != copper || existing.triggerMode() != draft.mode
                if (reset || !draft.enabled) container.notifier.cancel(existing.id)
                dao.update(
                    existing.copy(
                        name = draft.name,
                        quality = draft.quality ?: existing.quality,
                        targetCopper = copper,
                        mode = draft.mode.name,
                        enabled = draft.enabled,
                        categoryId = categoryId,
                        opportunityThresholdPct = threshold,
                        consecutiveHours = if (reset) 0 else existing.consecutiveHours,
                        lastTickAtEpochMs = if (reset) null else existing.lastTickAtEpochMs,
                        lastNotifiedSnapshot = if (reset) null else existing.lastNotifiedSnapshot,
                    ),
                )
            }
            _state.update { it.copy(editing = null, confirmDelete = false) }
        }
    }

    fun requestDelete() = _state.update { it.copy(confirmDelete = true) }

    fun dismissDelete() = _state.update { it.copy(confirmDelete = false) }

    fun deleteEditing() {
        val draft = _state.value.editing ?: return
        val id = draft.existingId ?: return
        viewModelScope.launch {
            val dao = container.database.watchDao()
            val existing = dao.find(draft.itemId, draft.houseKey) ?: return@launch
            if (existing.id != id) return@launch
            dao.delete(existing)
            container.notifier.cancel(existing.id)
            _state.update { it.copy(editing = null, confirmDelete = false) }
        }
    }

    fun toggle(watch: WatchEntity, enabled: Boolean) {
        viewModelScope.launch {
            container.database.watchDao().update(watch.copy(enabled = enabled))
            if (!enabled) container.notifier.cancel(watch.id)
        }
    }

    fun checkNow() {
        val house = _state.value.house ?: run {
            message("Choose an auction house first.")
            return
        }
        val count = _state.value.watches.count { it.houseKey == house.houseKey }
        if (count == 0) {
            message("Add an item to watch first.")
            return
        }
        val watches = _state.value.watches.filter { it.houseKey == house.houseKey }
        val fetchedAt = latestFetchEpochMs(watches.map { it.lastCheckedAtEpochMs })
        val missingCheck = watches.any { it.lastCheckedAtEpochMs == null }
        if (!missingCheck && !manualRefreshAllowed(fetchedAt, System.currentTimeMillis())) {
            toastAlreadyUpToDate(fetchedAt!!)
            return
        }
        refreshHouse(house.houseKey, force = true, announceFailure = true)
        syncCatalog(house.houseKey, force = true, manual = true)
        refreshHouses()
    }

    fun selectMedianWindow(window: MedianWindow) {
        container.settings.setMedianWindow(window.label)
        _state.update { it.copy(medianWindow = window) }
    }

    fun setDetailOpportunityThreshold(percent: Int) {
        val watch = detailWatch() ?: return
        val threshold = cleanOpportunityThreshold(percent)
        viewModelScope.launch {
            container.database.watchDao().update(watch.copy(opportunityThresholdPct = threshold))
        }
    }

    private fun maybeAutoRefresh() {
        val house = _state.value.house ?: return
        val watches = _state.value.watches.filter { it.houseKey == house.houseKey }
        if (!watchlistNeedsRefresh(watches.map { it.lastCheckedAtEpochMs }, System.currentTimeMillis())) return
        if (autoRefreshHouse == house.houseKey && _state.value.checking) return
        refreshHouse(house.houseKey, force = false, announceFailure = false)
    }

    private fun refreshHouse(houseKey: Int, force: Boolean, announceFailure: Boolean = false) {
        if (_state.value.checking) return
        val watches = _state.value.watches.filter { it.houseKey == houseKey }
        if (!force && watches.isEmpty()) return
        if (!force && !watchlistNeedsRefresh(watches.map { it.lastCheckedAtEpochMs }, System.currentTimeMillis())) return
        autoRefreshHouse = houseKey
        viewModelScope.launch {
            _state.update { it.copy(checking = true) }
            try {
                val run = container.checker.checkHouse(houseKey)
                if (announceFailure && run.attempted > 0 && run.retryableFailures == run.attempted) {
                    message("Couldn't reach Forever AH. Try again in a moment.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (announceFailure) message(e.message ?: "Check failed")
            } finally {
                _state.update { it.copy(checking = false) }
            }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _state.update { it.copy(notificationsEnabled = enabled) }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun selectCategory(id: Long) = _state.update { it.copy(selectedCategoryId = id) }

    fun beginCreateCategory() = _state.update { it.copy(categoryEditor = CategoryEditor(null, "")) }

    fun beginRenameCategory(category: WatchCategory) {
        if (!canRenameCategory(category)) {
            message("Favourites stays as it is.")
            return
        }
        _state.update { it.copy(categoryEditor = CategoryEditor(category.id, category.name)) }
    }

    fun updateCategoryName(name: String) {
        _state.update { state ->
            val editor = state.categoryEditor ?: return@update state
            state.copy(categoryEditor = editor.copy(name = name))
        }
    }

    fun dismissCategoryEditor() = _state.update { it.copy(categoryEditor = null) }

    fun saveCategory() {
        val editor = _state.value.categoryEditor ?: return
        val name = cleanCategoryName(editor.name)
        if (name == null) {
            message("Use a category name of 1 to 32 characters.")
            return
        }
        if (categoryNameTaken(name, _state.value.categories, ignoreId = editor.id)) {
            message("That category name is already used.")
            return
        }
        viewModelScope.launch {
            val dao = container.database.categoryDao()
            if (editor.id == null) {
                val order = (_state.value.categories.maxOfOrNull { it.sortOrder } ?: 0) + 1
                val id = dao.insert(CategoryEntity(name = name, builtIn = false, sortOrder = order))
                _state.update { it.copy(categoryEditor = null, selectedCategoryId = id) }
            } else {
                val existing = dao.find(editor.id) ?: return@launch
                if (existing.builtIn) {
                    message("Favourites stays as it is.")
                    return@launch
                }
                dao.update(existing.copy(name = name))
                _state.update { it.copy(categoryEditor = null) }
            }
        }
    }

    fun requestDeleteCategory(category: WatchCategory) {
        if (!canDeleteCategory(category)) {
            message("Favourites cannot be deleted.")
            return
        }
        _state.update { it.copy(confirmDeleteCategory = category) }
    }

    fun dismissDeleteCategory() = _state.update { it.copy(confirmDeleteCategory = null) }

    fun deleteCategory() {
        val category = _state.value.confirmDeleteCategory ?: return
        if (!canDeleteCategory(category)) {
            _state.update { it.copy(confirmDeleteCategory = null) }
            return
        }
        viewModelScope.launch {
            val dao = container.database.categoryDao()
            dao.moveWatches(category.id, FAVOURITES_CATEGORY_ID)
            dao.deleteCustom(category.id)
            _state.update {
                it.copy(
                    confirmDeleteCategory = null,
                    selectedCategoryId = if (it.selectedCategoryId == category.id) FAVOURITES_CATEGORY_ID else it.selectedCategoryId,
                )
            }
        }
    }

    fun moveWatch(watch: WatchEntity, categoryId: Long) {
        if (_state.value.categories.none { it.id == categoryId }) return
        viewModelScope.launch {
            container.database.watchDao().setCategory(watch.id, categoryId)
        }
    }

    fun openWatchDetail(watch: WatchEntity) {
        openDetail(
            itemId = watch.itemId,
            name = watch.name,
            quality = watch.quality,
            subtitle = null,
            houseKey = watch.houseKey,
        )
    }

    fun openItemDetail(item: ItemSummary) {
        val house = _state.value.house ?: run {
            message("Choose an auction house first.")
            return
        }
        val subtitle = listOfNotNull(item.itemClass, item.itemSubclass).joinToString(" · ").ifBlank { null }
        openDetail(
            itemId = item.itemId,
            name = item.name,
            quality = item.quality,
            subtitle = subtitle,
            houseKey = house.houseKey,
        )
    }

    fun closeDetail() {
        historyJob?.cancel()
        latestJob?.cancel()
        statsJob?.cancel()
        insightsJob?.cancel()
        _state.update { it.copy(detail = null) }
    }

    fun showDetailTab(tab: DetailTab) {
        val detail = _state.value.detail ?: return
        _state.update { it.copy(detail = detail.copy(tab = tab)) }
    }

    fun selectHistoryRange(range: HistoryRange) {
        val detail = _state.value.detail ?: return
        if (detail.range == range && detail.history != null) return
        _state.update {
            it.copy(
                detail = detail.copy(
                    range = range,
                    tab = DetailTab.HISTORY,
                    historyError = null,
                    selectedIndex = null,
                ),
            )
        }
        loadHistory()
    }

    fun selectHistoryPoint(index: Int?) {
        val detail = _state.value.detail ?: return
        _state.update { it.copy(detail = detail.copy(selectedIndex = index)) }
    }

    fun retryHistory() = loadHistory(force = true)

    fun refreshDetail() {
        val detail = _state.value.detail ?: return
        viewModelScope.launch {
            val fetchedAt = container.localStore.detailFetchedAt(detail.houseKey, detail.itemId)
            if (!manualRefreshAllowed(fetchedAt, System.currentTimeMillis())) {
                toastAlreadyUpToDate(fetchedAt!!)
                return@launch
            }
            startDetailLoads(force = true)
        }
    }

    fun editDetailItem() {
        val detail = _state.value.detail ?: return
        val watch = _state.value.watches.firstOrNull { it.id == detail.watchId }
        if (watch != null) {
            beginEdit(watch)
        } else {
            beginAdd(
                ItemSummary(
                    itemId = detail.itemId,
                    name = detail.name,
                    quality = detail.quality,
                    itemClass = null,
                    itemSubclass = null,
                    hasIcon = true,
                ),
            )
        }
    }

    fun toggleDetailWatch(enabled: Boolean) {
        val watch = detailWatch() ?: return
        toggle(watch, enabled)
    }

    fun removeDetailWatch() {
        val watch = detailWatch() ?: return
        beginEdit(watch)
        requestDelete()
    }

    fun setDetailCategory(categoryId: Long) {
        val watch = detailWatch() ?: return
        moveWatch(watch, categoryId)
    }

    fun iconUrl(itemId: Long): String = container.api.iconUrl(itemId)

    private fun detailWatch(): WatchEntity? {
        val detail = _state.value.detail ?: return null
        return _state.value.watches.firstOrNull { it.id == detail.watchId }
    }

    private fun openDetail(
        itemId: Long,
        name: String,
        quality: String?,
        subtitle: String?,
        houseKey: Int,
    ) {
        historyJob?.cancel()
        latestJob?.cancel()
        statsJob?.cancel()
        insightsJob?.cancel()
        val key = itemCacheKey(houseKey, itemId)
        val cachedLatest = container.latestCache.get(key)
        val cachedStats = container.statsCache.get(key, cachedLatest?.ts)
        val cachedHistory = container.historyCache.get(historyCacheKey(houseKey, itemId, DEFAULT_HISTORY_RANGE.name), cachedLatest?.ts)
        val detail = ItemDetailState(
            itemId = itemId,
            name = name,
            quality = quality,
            subtitle = subtitle,
            houseKey = houseKey,
            latestCopper = cachedLatest?.copper,
            latestTs = cachedLatest?.ts,
            history = cachedHistory,
            marketValue = cachedStats?.marketValue,
        ).withWatch(_state.value.watches)
        _state.update { it.copy(detail = detail) }
        startDetailLoads(force = false)
    }

    private fun startDetailLoads(force: Boolean) {
        for (fetch in fetchesWhenOpeningDetail()) {
            when (fetch) {
                DetailFetch.LATEST -> loadLatest(force)
                DetailFetch.STATS -> loadStats(force)
                DetailFetch.INSIGHTS -> loadInsights(force)
                DetailFetch.HISTORY -> loadHistory(force)
            }
        }
    }

    private fun loadLatest(force: Boolean = false) {
        val detail = _state.value.detail ?: return
        val key = itemCacheKey(detail.houseKey, detail.itemId)
        latestJob?.cancel()
        latestJob = viewModelScope.launch {
            if (!force) {
                val cached = container.latestCache.get(key)
                    ?: container.localStore.latest(detail.houseKey, detail.itemId, detail.latestTs, force = false)?.also {
                        container.latestCache.put(key, it, it.ts)
                    }
                if (cached != null) {
                    _state.update { state ->
                        val current = state.detail ?: return@update state
                        if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                        state.copy(detail = current.copy(latestCopper = cached.copper, latestTs = cached.ts, latestLoading = false, latestError = null))
                    }
                    cached.copper?.let(::refreshInsightPrice)
                    return@launch
                }
            }
            _state.update { state ->
                val current = state.detail ?: return@update state
                state.copy(detail = current.copy(latestLoading = true, latestError = null))
            }
            val result = try {
                container.api.latest(detail.houseKey, detail.itemId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                    state.copy(detail = current.copy(latestLoading = false, latestError = describeFailure(e)))
                }
                return@launch
            }
            val cachedLatest = CachedLatest(result.first, result.second)
            container.latestCache.put(key, cachedLatest, result.second)
            container.localStore.saveLatest(detail.houseKey, detail.itemId, cachedLatest, result.second)
            _state.update { state ->
                val current = state.detail ?: return@update state
                if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                state.copy(
                    detail = current.copy(
                        latestCopper = result.first,
                        latestTs = result.second,
                        latestLoading = false,
                        latestError = null,
                    ),
                )
            }
            result.first?.let(::refreshInsightPrice)
        }
    }

    private fun loadStats(force: Boolean = false) {
        val detail = _state.value.detail ?: return
        val key = itemCacheKey(detail.houseKey, detail.itemId)
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            if (!force) {
                val cached = container.statsCache.get(key, detail.latestTs)
                    ?: container.localStore.stats(detail.houseKey, detail.itemId, detail.latestTs, force = false)?.also {
                        container.statsCache.put(key, it, detail.latestTs)
                    }
                if (cached != null) {
                    _state.update { state ->
                        val current = state.detail ?: return@update state
                        if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                        state.copy(detail = current.copy(marketValue = cached.marketValue ?: current.marketValue))
                    }
                    return@launch
                }
            }
            val stats = try {
                container.api.stats(detail.houseKey, detail.itemId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            container.statsCache.put(key, stats, _state.value.detail?.latestTs)
            container.localStore.saveStats(detail.houseKey, detail.itemId, stats, _state.value.detail?.latestTs)
            _state.update { state ->
                val current = state.detail ?: return@update state
                if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                state.copy(detail = current.copy(marketValue = stats.marketValue ?: current.marketValue))
            }
        }
    }

    fun retryInsights() = loadInsights(force = true)

    private fun refreshInsightPrice(price: Long) {
        _state.update { state ->
            val detail = state.detail ?: return@update state
            val history = detail.tkHistory ?: return@update state
            val house = state.houses.firstOrNull { it.houseKey == detail.houseKey }
                ?: container.houseFromCache(detail.houseKey)
                ?: return@update state
            state.copy(detail = detail.copy(insights = buildTradingInsights(history, house.houseId, price)))
        }
    }

    private fun loadInsights(force: Boolean = false) {
        val detail = _state.value.detail ?: return
        insightsJob?.cancel()
        insightsJob = viewModelScope.launch {
            val house = _state.value.houses.firstOrNull { it.houseKey == detail.houseKey }
                ?: container.houseFromCache(detail.houseKey)
            val marketKey = house?.let(::tkMarketKey)
            if (house == null || marketKey == null) {
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                    state.copy(
                        detail = current.copy(
                            insightsLoading = false,
                            insights = null,
                            tkHistory = null,
                            insightsError = null,
                            insightsNote = "auctionhouse.tk.gg covers EU and US auction houses. This house has no trading data there.",
                        ),
                    )
                }
                return@launch
            }
            val cacheKey = "$marketKey:${detail.itemId}"
            if (!force) {
                val cached = container.tkCache.get(cacheKey, detail.latestTs)
                    ?: container.localStore.tkHistory(cacheKey, marketKey, detail.itemId, detail.latestTs, force = false)?.also {
                        container.tkCache.put(cacheKey, it, detail.latestTs)
                    }
                if (cached != null) {
                    val price = _state.value.detail?.latestCopper
                    val insights = if (!cached.hasHistory) null else buildTradingInsights(cached, house.houseId, price)
                    _state.update { state ->
                        val current = state.detail ?: return@update state
                        if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                        state.copy(
                            detail = current.copy(
                                insightsLoading = false,
                                insightsError = null,
                                tkHistory = cached.takeIf { it.hasHistory },
                                insights = insights,
                                insightsNote = if (insights == null) {
                                    "No auctionhouse.tk.gg history for this item in this house."
                                } else {
                                    null
                                },
                            ),
                        )
                    }
                    return@launch
                }
            }
            _state.update { state ->
                val current = state.detail ?: return@update state
                state.copy(detail = current.copy(insightsLoading = current.insights == null, insightsError = null, insightsNote = null))
            }
            try {
                val (raw, history) = container.tkApi.itemHistoryRaw(marketKey, detail.itemId, hours = 24)
                if (!isActive) return@launch
                container.tkCache.put(cacheKey, history, _state.value.detail?.latestTs)
                container.localStore.saveTkHistory(cacheKey, raw, _state.value.detail?.latestTs)
                val price = _state.value.detail?.latestCopper
                val insights = if (!history.hasHistory) null else buildTradingInsights(history, house.houseId, price)
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                    state.copy(
                        detail = current.copy(
                            insightsLoading = false,
                            insightsError = null,
                            tkHistory = history.takeIf { it.hasHistory },
                            insights = insights,
                            insightsNote = if (insights == null) {
                                "No auctionhouse.tk.gg history for this item in this house."
                            } else {
                                null
                            },
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: TkNotFoundException) {
                if (!isActive) return@launch
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                    state.copy(
                        detail = current.copy(
                            insightsLoading = false,
                            insights = null,
                            tkHistory = null,
                            insightsError = null,
                            insightsNote = "auctionhouse.tk.gg has no market for this house.",
                        ),
                    )
                }
            } catch (e: Exception) {
                if (!isActive) return@launch
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey) return@update state
                    state.copy(
                        detail = current.copy(
                            insightsLoading = false,
                            insightsError = describeFailure(e),
                        ),
                    )
                }
            }
        }
    }

    private fun loadHistory(force: Boolean = false) {
        val detail = _state.value.detail ?: return
        val key = historyCacheKey(detail.houseKey, detail.itemId, detail.range.name)
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            if (!force) {
                val cached = container.historyCache.get(key, detail.latestTs)
                    ?: container.localStore.history(
                        detail.houseKey,
                        detail.itemId,
                        detail.range,
                        detail.latestTs,
                        force = false,
                    )?.also { container.historyCache.put(key, it, detail.latestTs) }
                if (cached != null) {
                    _state.update { state ->
                        val current = state.detail ?: return@update state
                        if (current.itemId != detail.itemId || current.houseKey != detail.houseKey || current.range != detail.range) {
                            return@update state
                        }
                        state.copy(detail = current.copy(history = cached, historyLoading = false, historyError = null))
                    }
                    return@launch
                }
            }
            _state.update { state ->
                val current = state.detail ?: return@update state
                state.copy(detail = current.copy(history = null, historyLoading = true, historyError = null))
            }
            try {
                val series = container.api.history(detail.houseKey, detail.itemId, detail.range)
                if (!isActive) return@launch
                container.historyCache.put(key, series, _state.value.detail?.latestTs)
                container.localStore.saveHistory(detail.houseKey, detail.itemId, detail.range, series, _state.value.detail?.latestTs)
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey || current.range != detail.range) {
                        return@update state
                    }
                    state.copy(
                        detail = current.copy(
                            history = series,
                            historyLoading = false,
                            historyError = null,
                            selectedIndex = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                _state.update { state ->
                    val current = state.detail ?: return@update state
                    if (current.itemId != detail.itemId || current.houseKey != detail.houseKey || current.range != detail.range) {
                        return@update state
                    }
                    state.copy(
                        detail = current.copy(
                            historyLoading = false,
                            historyError = describeFailure(e),
                            history = current.history,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun ensureFavourites() {
        val dao = container.database.categoryDao()
        if (dao.favourites() == null) {
            dao.insertIgnore(
                CategoryEntity(
                    id = FAVOURITES_CATEGORY_ID,
                    name = FAVOURITES_CATEGORY_NAME,
                    builtIn = true,
                    sortOrder = 0,
                ),
            )
        }
    }

    fun selectMainTab(tab: MainTab) {
        _state.update {
            it.copy(
                mainTab = tab,
                focusedBracketId = if (tab == MainTab.PROFESSIONS) it.focusedBracketId else null,
            )
        }
        if (tab == MainTab.PROFESSIONS) refreshProfessions(force = false)
    }

    fun selectProfessionSection(section: ProfessionSection) {
        _state.update {
            it.copy(
                professionSection = section,
                focusedBracketId = if (section == ProfessionSection.CRAFTING) it.focusedBracketId else null,
            )
        }
        if (section == ProfessionSection.CRAFTING) refreshProfessions(force = false)
    }

    fun selectProfession(id: String) {
        val level = _state.value.skillLevels[id] ?: container.settings.skillLevel(id)
        _state.update {
            it.copy(
                selectedProfessionId = id,
                skillLevel = level,
                expandedBrackets = setOf(activeBracketId(level)),
                focusedBracketId = null,
                focusedBracketSection = BracketGuideSection.ALL,
            )
        }
        refreshProfessions(force = false)
    }

    fun openFocusedBracket(bracketId: String) {
        _state.update {
            it.copy(
                focusedBracketId = bracketId,
                focusedBracketSection = BracketGuideSection.ALL,
            )
        }
    }

    fun closeFocusedBracket() {
        _state.update {
            it.copy(
                focusedBracketId = null,
                focusedBracketSection = BracketGuideSection.ALL,
            )
        }
    }

    fun selectFocusedBracketSection(section: BracketGuideSection) {
        val profession = _state.value.professions.firstOrNull { it.id == _state.value.selectedProfessionId }
        val bracket = profession?.brackets?.firstOrNull { it.id == _state.value.focusedBracketId }
        val hasRecipes = !bracket?.recipes.isNullOrEmpty()
        _state.update { it.copy(focusedBracketSection = coerceBracketSection(section, hasRecipes)) }
    }

    fun setSkillLevel(level: Int) {
        val professionId = _state.value.selectedProfessionId
        val clamped = clampSkillLevel(level)
        container.settings.setSkillLevel(professionId, clamped)
        _state.update { state ->
            state.copy(
                skillLevel = clamped,
                skillLevels = state.skillLevels + (professionId to clamped),
                expandedBrackets = state.expandedBrackets + activeBracketId(clamped),
            )
        }
    }

    fun selectGathering(id: String) {
        _state.update { it.copy(selectedGatheringId = id) }
    }

    fun selectGatheringFaction(faction: HouseFaction) {
        if (faction != HouseFaction.ALLIANCE && faction != HouseFaction.HORDE) return
        _state.update { it.copy(gatheringFactionOverride = faction) }
    }

    fun selectProfessionFilter(filter: ProfessionFilter) {
        _state.update { it.copy(professionFilter = filter) }
    }

    fun toggleBracket(bracketId: String) {
        _state.update { state ->
            val next = state.expandedBrackets.toMutableSet()
            if (!next.add(bracketId)) next.remove(bracketId)
            state.copy(expandedBrackets = next)
        }
    }

    fun toggleOwned(bracketId: String, itemId: Long, owned: Boolean) {
        val professionId = _state.value.selectedProfessionId
        val key = ownedKey(professionId, bracketId, itemId)
        _state.update { state ->
            val next = state.ownedKeys.toMutableSet()
            if (owned) next.add(key) else next.remove(key)
            state.copy(ownedKeys = next)
        }
        viewModelScope.launch {
            val dao = container.database.professionDao()
            if (owned) dao.markOwned(OwnedMatEntity(professionId, bracketId, itemId))
            else dao.clearOwned(professionId, bracketId, itemId)
        }
    }

    fun refreshProfessions(force: Boolean = true) {
        val house = _state.value.house ?: return
        if (_state.value.professionSection != ProfessionSection.CRAFTING) return
        val profession = _state.value.professions.firstOrNull { it.id == _state.value.selectedProfessionId } ?: return
        professionJob?.cancel()
        professionJob = viewModelScope.launch {
            val ids = professionAhIds(profession)
            val materialIds = professionMaterialAhIds(profession)
            val dao = container.database.professionDao()
            val cached = dao.quotes(house.houseKey).filter { it.itemId in ids }
            val now = System.currentTimeMillis()
            val fetchedAt = latestFetchEpochMs(cached.map { it.fetchedAtEpochMs })
            if (force && cached.size == ids.size && !manualRefreshAllowed(fetchedAt, now)) {
                toastAlreadyUpToDate(fetchedAt!!)
                _state.update { it.copy(professionQuotes = cached.associate { row -> row.itemId to row.toQuote() }, professionsError = null) }
                return@launch
            }
            if (force) syncCatalog(house.houseKey, force = true, manual = true)
            val fresh = cached.isNotEmpty() && cached.all { now - it.fetchedAtEpochMs <= ITEM_CACHE_TTL_MS } && cached.size == ids.size
            if (!force && fresh) {
                _state.update { it.copy(professionQuotes = cached.associate { row -> row.itemId to row.toQuote() }, professionsError = null) }
                return@launch
            }
            if (cached.isNotEmpty()) {
                _state.update { it.copy(professionQuotes = cached.associate { row -> row.itemId to row.toQuote() }) }
            }
            _state.update { it.copy(professionsLoading = true, professionsError = null) }
            try {
                val marketQuotes = mutableMapOf<Long, dev.gabs.foreverahwatcher.domain.MarketQuote>()
                var asOf: String? = null
                for (chunk in chunkItemIds(ids)) {
                    val batch = container.api.market(house.houseKey, chunk)
                    marketQuotes.putAll(batch.quotes)
                    asOf = batch.asOf ?: asOf
                }
                val quotes = ids.associateWith { itemId ->
                    val quote = marketQuotes[itemId]
                    val previous = _state.value.professionQuotes[itemId]
                    ProfessionQuote(
                        itemId = itemId,
                        minUnit = quote?.minUnit,
                        median24 = previous?.median24 ?: quote?.medianUnit,
                        median7d = previous?.median7d ?: quote?.medianUnit,
                        median30d = previous?.median30d ?: quote?.medianUnit,
                        snapshot = quote?.ts ?: asOf,
                    )
                }
                _state.update { it.copy(professionQuotes = quotes, professionsLoading = false) }
                persistProfessionQuotes(house.houseKey, quotes, now)
                for (itemId in materialIds) {
                    val cachedHistory = if (!force) {
                        container.localStore.history(house.houseKey, itemId, HistoryRange.DAYS_30, asOf, force = false)
                    } else {
                        null
                    }
                    val series = cachedHistory ?: try {
                        container.api.history(house.houseKey, itemId, HistoryRange.DAYS_30).also { fetched ->
                            container.localStore.saveHistory(house.houseKey, itemId, HistoryRange.DAYS_30, fetched, asOf)
                            container.historyCache.put(historyCacheKey(house.houseKey, itemId, HistoryRange.DAYS_30.name), fetched, asOf)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    val end = series.points.mapNotNull { point ->
                        point.ts?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                    }.maxOrNull() ?: continue
                    val current = _state.value.professionQuotes[itemId] ?: continue
                    val updated = current.copy(
                        median24 = periodMedianCopper(series.points, end, 24) ?: current.median24,
                        median7d = periodMedianCopper(series.points, end, 24 * 7) ?: current.median7d,
                        median30d = periodMedianCopper(series.points, end, 24 * 30) ?: current.median30d,
                    )
                    _state.update { state ->
                        state.copy(professionQuotes = state.professionQuotes + (itemId to updated))
                    }
                }
                persistProfessionQuotes(house.houseKey, _state.value.professionQuotes, System.currentTimeMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(professionsLoading = false, professionsError = describeFailure(e)) }
            }
        }
    }

    fun openProfessionItem(itemId: Long, name: String) {
        val house = _state.value.house ?: run {
            message("Choose an auction house first.")
            return
        }
        viewModelScope.launch {
            val cached = container.localStore.searchLocal(itemId.toString()).firstOrNull { it.itemId == itemId }
            val remote = if (cached?.quality != null) cached else runCatching { container.api.item(itemId) }.getOrNull()
            val summary = remote ?: cached
            if (summary != null) container.localStore.rememberItems(listOf(summary))
            val subtitle = listOfNotNull(summary?.itemClass, summary?.itemSubclass).joinToString(" · ").ifBlank { null }
            openDetail(
                itemId = itemId,
                name = summary?.name ?: name,
                quality = summary?.quality,
                subtitle = subtitle,
                houseKey = house.houseKey,
            )
        }
    }

    fun toggleProfessionWatch(itemId: Long, name: String) {
        val house = _state.value.house ?: run {
            message("Choose an auction house first.")
            return
        }
        viewModelScope.launch {
            val watches = container.database.watchDao()
            val existing = watches.find(itemId, house.houseKey)
            if (existing != null) {
                watches.delete(existing)
                container.notifier.cancel(existing.id)
                return@launch
            }
            val crafting = container.database.categoryDao().findByName("Crafting")
            val price = _state.value.professionQuotes[itemId]?.minUnit ?: 1L
            watches.insert(
                WatchEntity(
                    itemId = itemId,
                    name = name,
                    quality = null,
                    houseKey = house.houseKey,
                    targetCopper = price,
                    mode = TriggerMode.BUY.name,
                    enabled = true,
                    categoryId = crafting?.id ?: FAVOURITES_CATEGORY_ID,
                ),
            )
            message("Watching $name")
        }
    }

    private suspend fun persistProfessionQuotes(houseKey: Int, quotes: Map<Long, ProfessionQuote>, fetchedAt: Long) {
        container.database.professionDao().saveQuotes(
            quotes.values.map { quote ->
                ProfessionQuoteEntity(
                    houseKey = houseKey,
                    itemId = quote.itemId,
                    minUnit = quote.minUnit,
                    median24 = quote.median24,
                    median7d = quote.median7d,
                    median30d = quote.median30d,
                    snapshot = quote.snapshot,
                    fetchedAtEpochMs = fetchedAt,
                )
            },
        )
    }

    private fun message(text: String) {
        nextMessageId += 1
        val id = nextMessageId
        _state.update { it.copy(message = UserMessage(id, text)) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WatchlistViewModel(container) as T
                }
            }
        }
    }
}

private fun WatchEntity.toDraft(): EditDraft {
    val gsc = splitCopper(targetCopper)
    val hint = lastLowestCopper?.let { "Last lowest ${formatCopper(it)}." }
    return EditDraft(
        existingId = id,
        itemId = itemId,
        name = name,
        quality = quality,
        houseKey = houseKey,
        mode = triggerMode(),
        gold = gsc.gold.toString(),
        silver = gsc.silver.toString(),
        copper = gsc.copper.toString(),
        enabled = enabled,
        priceHint = hint,
        loadingPrice = false,
        categoryId = categoryId,
        opportunityThresholdPct = opportunityThresholdPct,
    )
}

private fun parseAmount(raw: String): Long {
    return raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
}

private fun ItemDetailState.withWatch(watches: List<WatchEntity>): ItemDetailState {
    val watch = watches.firstOrNull { it.itemId == itemId && it.houseKey == houseKey }
    return copy(
        watchId = watch?.id,
        targetCopper = watch?.targetCopper,
        targetMode = watch?.triggerMode(),
        categoryId = watch?.categoryId ?: FAVOURITES_CATEGORY_ID,
        watchEnabled = watch?.enabled ?: true,
        consecutiveHours = watch?.consecutiveHours ?: 0,
    )
}

private fun CategoryEntity.toModel(): WatchCategory {
    return WatchCategory(id = id, name = name, builtIn = builtIn, sortOrder = sortOrder)
}

private fun ProfessionQuoteEntity.toQuote(): ProfessionQuote {
    return ProfessionQuote(itemId, minUnit, median24, median7d, median30d, snapshot)
}
