package dev.gabs.foreverahwatcher

import android.content.Context
import dev.gabs.foreverahwatcher.check.PriceChecker
import dev.gabs.foreverahwatcher.BuildConfig
import androidx.room.withTransaction
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.api.GitHubReleaseApi
import dev.gabs.foreverahwatcher.data.api.SnapshotApi
import dev.gabs.foreverahwatcher.data.api.TkApi
import dev.gabs.foreverahwatcher.data.api.parseHouses
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.LocalMarketStore
import dev.gabs.foreverahwatcher.data.SnapshotHydrator
import dev.gabs.foreverahwatcher.data.loadCraftRecipes
import dev.gabs.foreverahwatcher.data.loadProfessionCatalog
import dev.gabs.foreverahwatcher.data.loadTrainerCatalog
import dev.gabs.foreverahwatcher.domain.CraftRecipe
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.data.db.AppDatabase
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.data.network.createOkHttp
import dev.gabs.foreverahwatcher.data.prefs.SettingsStore
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemMemoryCache
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.TkItemHistory
import dev.gabs.foreverahwatcher.domain.houseLabel
import dev.gabs.foreverahwatcher.notify.AlertNotifier
import okhttp3.OkHttpClient

class AppContainer(
    context: Context,
    http: OkHttpClient = createOkHttp(context),
) {
    val appContext = context.applicationContext
    val httpClient: OkHttpClient = http
    val api = ForeverAhApi(httpClient)
    val tkApi = TkApi(httpClient)
    val snapshots = SnapshotApi(httpClient)
    val updates = GitHubReleaseApi(httpClient, BuildConfig.VERSION_NAME)
    val cacheDir = appContext.cacheDir
    val database = AppDatabase.create(appContext)
    val settings = SettingsStore(appContext)
    val notifier = AlertNotifier(appContext)

    @Volatile
    var houseLabels: Map<Int, String> = emptyMap()

    @Volatile
    var housesByKey: Map<Int, House> = emptyMap()

    val latestCache = ItemMemoryCache<String, CachedLatest>()
    val statsCache = ItemMemoryCache<String, ItemStats>()
    val historyCache = ItemMemoryCache<String, HistorySeries>()
    val tkCache = ItemMemoryCache<String, TkItemHistory>()
    val professions: List<Profession> = loadProfessionCatalog(appContext)
    val trainers: List<TrainerUnlock> = loadTrainerCatalog(appContext)
    val craftRecipes: List<CraftRecipe> = loadCraftRecipes(appContext)
    val craftRecipesById: Map<Long, CraftRecipe> = craftRecipes.associateBy { it.itemId }
    val localStore = LocalMarketStore(
        dao = database.catalogDao(),
        api = api,
        professionDao = database.professionDao(),
        transact = { work -> database.withTransaction { work() } },
    )
    val snapshotHydrator = SnapshotHydrator(
        api = snapshots,
        store = localStore,
        settings = settings,
        professions = { professions },
        liveApi = api,
    )

    val checker = PriceChecker(
        api = api,
        tkApi = tkApi,
        dao = database.watchDao(),
        notifier = notifier,
        houseLabelFor = { key -> houseLabels[key] ?: labelFromCache(key) },
        houseFor = { key -> housesByKey[key] ?: houseFromCache(key) },
    )

    private fun labelFromCache(key: Int): String {
        return houseFromCache(key)?.let(::houseLabel) ?: "House $key"
    }

    fun houseFromCache(key: Int): House? {
        housesByKey[key]?.let { return it }
        val raw = settings.cachedHousesJson() ?: return null
        val houses = runCatching { parseHouses(parseJsonBody(raw)) }.getOrNull().orEmpty()
        return houses.firstOrNull { it.houseKey == key }
    }

    fun rememberHouses(houses: List<House>) {
        housesByKey = houses.associateBy { it.houseKey }
        houseLabels = houses.associate { it.houseKey to houseLabel(it) }
    }
}

fun labelsFor(houses: List<House>): Map<Int, String> {
    return houses.associate { it.houseKey to houseLabel(it) }
}

data class CachedLatest(val copper: Long?, val ts: String?)
