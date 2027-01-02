package dev.jdtech.jellyfin.film.presentation.home

import android.content.SharedPreferences
import dev.jdtech.jellyfin.application.catalog.port.ItemCatalog
import dev.jdtech.jellyfin.application.catalog.port.ItemLists
import dev.jdtech.jellyfin.application.catalog.port.ItemsResult
import dev.jdtech.jellyfin.application.server.port.CurrentAccount
import dev.jdtech.jellyfin.application.server.port.StoredServers
import dev.jdtech.jellyfin.application.server.port.StoredUsers
import dev.jdtech.jellyfin.di.AppPreferencesCurrentServerId
import dev.jdtech.jellyfin.di.AppPreferencesHomeSettings
import dev.jdtech.jellyfin.domain.catalog.model.CollectionType
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.ItemImages
import dev.jdtech.jellyfin.domain.catalog.model.Library
import dev.jdtech.jellyfin.domain.common.model.ServerId
import dev.jdtech.jellyfin.domain.common.model.UserId
import dev.jdtech.jellyfin.domain.common.model.toItemId
import dev.jdtech.jellyfin.domain.common.model.toServerId
import dev.jdtech.jellyfin.domain.common.model.toUserId
import dev.jdtech.jellyfin.domain.server.model.Server
import dev.jdtech.jellyfin.domain.server.model.ServerInfo
import dev.jdtech.jellyfin.domain.server.model.User
import dev.jdtech.jellyfin.film.domain.homerows.HomeRowsStore
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.testing.FakeRoles
import dev.jdtech.jellyfin.testing.fakeProxy
import dev.jdtech.jellyfin.testing.kotlinName
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeSuggestionsDailyCacheTest {
    private val zone = ZoneId.of("UTC")
    private val serverId = SERVER_ID.toServerId()
    private val userId = USER_ID.toUserId()
    private val server = Server(id = serverId, name = "Demo", null, userId)
    private val user = User(id = userId, name = "Alice", serverId = serverId)
    private val library =
        Library(
            id = UUID.randomUUID().toString().toItemId(),
            name = "Movies",
            type = CollectionType.Movies,
            images = ItemImages(),
        )

    private var nowMillis = epochMillis(2027, 1, 2, 9, 0)
    private var suggestionBatch = 0
    private var suggestionRequests = 0
    private var resumeRequests = 0
    private var serverAway = false
    private val storedCache = mutableMapOf<Pair<ServerId, UserId>, HomeCache.Rows>()

    private val memoryCache =
        object : HomeCache(File(".")) {
            override suspend fun read(serverId: ServerId, userId: UserId): Rows? =
                storedCache[serverId to userId]

            override suspend fun write(serverId: ServerId, userId: UserId, state: HomeState) {
                storedCache[serverId to userId] =
                    Rows(
                        suggestions = state.suggestionsSection,
                        resume = state.resumeSection,
                        nextUp = state.nextUpSection,
                        views = state.views,
                        rowOrder = state.rowOrder,
                        suggestionsFetchedAt = state.suggestionsFetchedAt,
                    )
            }

            override suspend fun clear() {
                storedCache.clear()
            }
        }

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `daily freshness window resets at 6am local time`() {
        val jan2At0800 = epochMillis(2027, 1, 2, 8, 0)
        val jan2At2359 = epochMillis(2027, 1, 2, 23, 59)
        val jan3At0559 = epochMillis(2027, 1, 3, 5, 59)
        val jan3At0600 = epochMillis(2027, 1, 3, 6, 0)

        assertTrue(HomeViewModel.isSuggestionsFreshForToday(jan2At0800, jan2At2359, zone))
        assertTrue(HomeViewModel.isSuggestionsFreshForToday(jan2At0800, jan3At0559, zone))
        assertFalse(HomeViewModel.isSuggestionsFreshForToday(jan2At0800, jan3At0600, zone))

        // Fetched at 03:00 belongs to the previous day's 6am window, so it expires at 06:00 same morning.
        val jan2At0300 = epochMillis(2027, 1, 2, 3, 0)
        val jan2At0559 = epochMillis(2027, 1, 2, 5, 59)
        val jan2At0600 = epochMillis(2027, 1, 2, 6, 0)
        assertTrue(HomeViewModel.isSuggestionsFreshForToday(jan2At0300, jan2At0559, zone))
        assertFalse(HomeViewModel.isSuggestionsFreshForToday(jan2At0300, jan2At0600, zone))

        // Missing or future timestamps are treated as stale.
        assertFalse(HomeViewModel.isSuggestionsFreshForToday(null, jan2At0800, zone))
        assertFalse(HomeViewModel.isSuggestionsFreshForToday(jan2At2359, jan2At0800, zone))
    }

    @Test
    fun `suggestions stay cached across reloads and cold starts until 6am the next day`() =
        runTest(dispatcher) {
            // 1. First launch at 09:00 on Jan 2 fetches suggestions and writes them to HomeCache.
            nowMillis = epochMillis(2027, 1, 2, 9, 0)
            val firstVm = createViewModel()
            firstVm.onServerAwayChanged(false)
            firstVm.loadData()
            advanceUntilIdle()

            assertEquals(1, suggestionRequests)
            assertEquals(1, resumeRequests)
            val dayOneItems = firstVm.state.value.suggestionsSection!!.items
            assertEquals(nowMillis, firstVm.state.value.suggestionsFetchedAt)

            // 2. Same-session reload at 14:00 refreshes other rows but keeps today's suggestions.
            nowMillis = epochMillis(2027, 1, 2, 14, 0)
            firstVm.loadData()
            advanceUntilIdle()

            assertEquals(1, suggestionRequests)
            assertEquals(2, resumeRequests)
            assertEquals(dayOneItems, firstVm.state.value.suggestionsSection!!.items)

            // 3. Cold start (new ViewModel) at 05:30 on Jan 3 (still before 6am) reuses HomeCache.
            nowMillis = epochMillis(2027, 1, 3, 5, 30)
            val beforeResetVm = createViewModel()
            beforeResetVm.onServerAwayChanged(false)
            beforeResetVm.loadData()
            advanceUntilIdle()

            assertEquals(1, suggestionRequests)
            assertEquals(3, resumeRequests)
            assertEquals(dayOneItems, beforeResetVm.state.value.suggestionsSection!!.items)

            // 4. Cold start at 06:00 on Jan 3 rolls over and fetches a new batch of suggestions.
            nowMillis = epochMillis(2027, 1, 3, 6, 0)
            val afterResetVm = createViewModel()
            afterResetVm.onServerAwayChanged(false)
            afterResetVm.loadData()
            advanceUntilIdle()

            assertEquals(2, suggestionRequests)
            assertEquals(4, resumeRequests)
            val dayTwoItems = afterResetVm.state.value.suggestionsSection!!.items
            assertNotEquals(dayOneItems, dayTwoItems)
            assertEquals(nowMillis, afterResetVm.state.value.suggestionsFetchedAt)
        }

    @Test
    fun `offline downloads fallback still runs when server is away without overwriting daily cache`() =
        runTest(dispatcher) {
            nowMillis = epochMillis(2027, 1, 2, 9, 0)
            val vm = createViewModel()
            vm.onServerAwayChanged(false)
            vm.loadData()
            advanceUntilIdle()
            val onlineItems = vm.state.value.suggestionsSection!!.items
            assertEquals(1, suggestionRequests)

            // Server goes away: downloads fallback must still be requested.
            serverAway = true
            vm.onServerAwayChanged(true)
            advanceUntilIdle()
            assertEquals(2, suggestionRequests)
            assertTrue(vm.state.value.downloadsOnly)

            // Server returns on the same day: restores today's cached online suggestions.
            serverAway = false
            vm.onServerAwayChanged(false)
            advanceUntilIdle()
            assertEquals(2, suggestionRequests)
            assertFalse(vm.state.value.downloadsOnly)
            assertEquals(onlineItems, vm.state.value.suggestionsSection!!.items)
        }

    private fun epochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun createViewModel() =
        HomeViewModel(
            lists = repository.role(),
            catalog = repository.role(),
            account = repository.role(),
            homeSettings = AppPreferencesHomeSettings(AppPreferences(sharedPreferences())),
            currentServer = AppPreferencesCurrentServerId(AppPreferences(sharedPreferences())),
            homeRowsStore = HomeRowsStore(AppPreferences(sharedPreferences()), database.role()),
            storedServers = database.role(),
            storedUsers = database.role(),
            homeCache = memoryCache,
            loadDispatcher = dispatcher,
            clock = { nowMillis },
            zoneId = { zone },
        )

    private val repository: FakeRoles =
        FakeRoles(ItemLists::class, ItemCatalog::class, CurrentAccount::class) { _, method, _ ->
            when (method.kotlinName) {
                "getUserId" -> userId
                "getSuggestions" -> {
                    suggestionRequests++
                    if (serverAway) {
                        ItemsResult(listOf(item("offline-suggestion")), fromStore = true)
                    } else {
                        suggestionBatch++
                        ItemsResult(listOf(item("batch-$suggestionBatch")), fromStore = false)
                    }
                }
                "getResumeItems" -> {
                    resumeRequests++
                    ItemsResult(listOf(item("resume")), fromStore = serverAway)
                }
                "getNextUpItems" -> ItemsResult(listOf(item("next-up")), fromStore = serverAway)
                "getHomeLibraries" -> ItemsResult(listOf(library), fromStore = serverAway)
                "getLatestMedia" -> listOf(item("latest"))
                "refreshCurrentUserImage" -> Unit
                "getServerInfo" -> ServerInfo(serverId, "Demo", null, null)
                else ->
                    throw NotImplementedError(
                        "${method.declaringClass.simpleName}.${method.kotlinName}",
                    )
            }
        }

    private val database: FakeRoles =
        FakeRoles(StoredServers::class, StoredUsers::class) { _, method, _ ->
            when (method.kotlinName) {
                "server" -> server
                "currentUser" -> user
                "observeCurrentUser" -> flowOf(user)
                else ->
                    throw NotImplementedError(
                        "${method.declaringClass.simpleName}.${method.kotlinName}",
                    )
            }
        }

    private fun sharedPreferences(): SharedPreferences =
        fakeProxy(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.kotlinName) {
                "getString" -> if (args!![0] == "pref_current_server") SERVER_ID else args[1]
                "getBoolean",
                "getInt",
                "getLong" -> args!![1]
                "registerOnSharedPreferenceChangeListener",
                "unregisterOnSharedPreferenceChangeListener" -> Unit
                else ->
                    throw UnsupportedOperationException("SharedPreferences.${method.kotlinName}")
            }
        }
            as SharedPreferences

    private fun item(name: String): Item =
        fakeProxy(Item::class.java.classLoader, arrayOf(Item::class.java)) { proxy, method, args ->
            when (method.kotlinName) {
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> name
                else -> throw NotImplementedError("Item.${method.kotlinName}")
            }
        }
            as Item

    private companion object {
        const val SERVER_ID = "0123456789abcdef0123456789abcdef"
        const val USER_ID = "0f8fad5b-d9cb-469f-a165-70867728950e"
    }
}
