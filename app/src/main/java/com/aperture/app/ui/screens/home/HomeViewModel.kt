package com.aperture.app.ui.screens.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.TvAddonTransferServer
import com.aperture.app.data.addon.TvTransferState
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.AddonWatchAttribution
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.preferences.HiddenCategoriesRepository
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.MediaRepository
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeFeed
import com.aperture.app.domain.model.LocalGenreCatalog
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.navigation.AppLifecycleCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isManualRefreshing: Boolean = false,
    val feed: HomeFeed? = null,
    val error: String? = null,
    val selectedFilter: String = "All",
    val isLoadingFilter: Boolean = false,
    val filteredItems: List<MediaItem> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val hiddenCategoriesRepository: HiddenCategoriesRepository,
    private val addonWatchHistoryRepository: AddonWatchHistoryRepository,
    private val appLifecycleCoordinator: AppLifecycleCoordinator,
    private val addonRepository: AddonRepository,
    private val tvAddonTransferServer: TvAddonTransferServer,
) : ViewModel() {

    val tvTransferState: StateFlow<TvTransferState> = tvAddonTransferServer.state

    fun startQrTransferServer() {
        tvAddonTransferServer.start()
    }

    fun stopQrTransferServer() {
        tvAddonTransferServer.stop()
    }

    fun approvePendingNativeTransfers() {
        tvAddonTransferServer.approvePendingNativeTransfers()
    }

    fun skipPendingNativeTransfers() {
        tvAddonTransferServer.skipPendingNativeTransfers()
    }

    val hiddenCategories: StateFlow<List<String>> = hiddenCategoriesRepository.hiddenCategories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenCategoryKeys: StateFlow<Set<String>> = hiddenCategoriesRepository.hiddenCategoryKeys
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val installedAddons: StateFlow<List<InstalledAddon>> = addonRepository.addons
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val addonAttributions: StateFlow<Map<String, AddonWatchAttribution>> =
        addonWatchHistoryRepository.attributions
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _hasLoadedAddons = MutableStateFlow(false)
    val hasLoadedAddons: StateFlow<Boolean> = _hasLoadedAddons.asStateFlow()

    val activeCatalogAddon: StateFlow<InstalledAddon?> = combine(
        addonRepository.addons,
        addonRepository.activeCatalogAddonId,
    ) { list, activeId ->
        val enabledDirect = list.filter { it.isEnabled && it.manifest.isDirectRestCatalog }
        AddonHubConfig.selectPreferredDirectCatalogAddon(enabledDirect, activeId)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeHomeAddon: StateFlow<InstalledAddon?> = combine(
        addonRepository.addons,
        addonRepository.activeCatalogAddonId,
        addonRepository.activeHomeAddonId,
    ) { list, catalogId, homeId ->
        val enabled = list.filter { it.isEnabled }
        AddonHubConfig.selectPreferredAddon(
            enabled = enabled,
            activeHomeAddonId = homeId,
            activeCatalogAddonId = catalogId,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val homeCatalogMode: StateFlow<String> = combine(
        preferencesRepository.preferences.map { it.homeCatalogMode },
        addonRepository.addons,
    ) { mode, addons -> AddonHubConfig.effectiveCatalogMode(mode, addons) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    fun selectHomeCatalogMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.updateHomeCatalogMode(mode.trim())
        }
    }

    fun selectActiveCatalogAddon(addonId: String) {
        viewModelScope.launch {
            val target = installedAddons.value.firstOrNull { it.manifest.id == addonId } ?: return@launch
            if (!target.isEnabled) {
                addonRepository.setAddonEnabled(addonId, true)
            }
            if (target.manifest.isDirectRestCatalog) {
                addonRepository.setActiveCatalogAddonId(addonId)
            }
            addonRepository.setActiveHomeAddonId(addonId)
            preferencesRepository.updateHomeCatalogMode("")
        }
    }

    fun selectActiveHomeAddon(addonId: String) {
        viewModelScope.launch {
            val target = installedAddons.value.firstOrNull { it.manifest.id == addonId } ?: return@launch
            if (!target.isEnabled) {
                addonRepository.setAddonEnabled(addonId, true)
            }
            addonRepository.setActiveHomeAddonId(addonId)
            if (target.manifest.isDirectRestCatalog) {
                addonRepository.setActiveCatalogAddonId(addonId)
            }
            preferencesRepository.updateHomeCatalogMode("")
        }
    }

    fun enableAddon(addonId: String) {
        viewModelScope.launch {
            addonRepository.setAddonEnabled(addonId, true)
        }
    }

    fun setAddonEnabled(addonId: String, enabled: Boolean) {
        viewModelScope.launch {
            addonRepository.setAddonEnabled(addonId, enabled)
        }
    }

    fun setProviderEnabled(addonId: String, providerId: String, enabled: Boolean) {
        viewModelScope.launch {
            addonRepository.setProviderEnabled(addonId, providerId, enabled)
        }
    }

    fun setAllProvidersEnabled(addonId: String, enabled: Boolean) {
        viewModelScope.launch {
            addonRepository.setAllProvidersEnabled(addonId, enabled)
        }
    }

    fun installAddonFromUrl(
        url: String,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = addonRepository.installFromUrl(url, ecosystemHint = ecosystemHint)
            result.onSuccess { installed ->
                addonRepository.setActiveHomeAddonId(installed.manifest.id)
                if (installed.manifest.isDirectRestCatalog) {
                    addonRepository.setActiveCatalogAddonId(installed.manifest.id)
                }
                preferencesRepository.updateHomeCatalogMode("")
            }
            onResult(result)
        }
    }

    fun installAddonFromJson(
        rawJson: String,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = addonRepository.installFromJson(rawJson, ecosystemHint = ecosystemHint)
            result.onSuccess { installed ->
                addonRepository.setActiveHomeAddonId(installed.manifest.id)
                if (installed.manifest.isDirectRestCatalog) {
                    addonRepository.setActiveCatalogAddonId(installed.manifest.id)
                }
                preferencesRepository.updateHomeCatalogMode("")
            }
            onResult(result)
        }
    }

    fun installAddonFromUri(
        uri: Uri,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = addonRepository.installFromUri(uri, ecosystemHint = ecosystemHint)
            result.onSuccess { installed ->
                addonRepository.setActiveHomeAddonId(installed.manifest.id)
                if (installed.manifest.isDirectRestCatalog) {
                    addonRepository.setActiveCatalogAddonId(installed.manifest.id)
                }
                preferencesRepository.updateHomeCatalogMode("")
            }
            onResult(result)
        }
    }

    private val feedStates = mutableMapOf<MediaApiConfig.TabId, MutableStateFlow<HomeUiState>>()
    private val filterCache = mutableMapOf<Pair<MediaApiConfig.TabId, String>, List<MediaItem>>()
    private val tabLoadJobs = mutableMapOf<MediaApiConfig.TabId, Job>()
    private val lastRefreshTriggerAtMs = mutableMapOf<MediaApiConfig.TabId, Long>()

    private val allowNsfwFlow = preferencesRepository.preferences
        .map { it.allowNsfwContent }
        .distinctUntilChanged()

    @Volatile
    private var currentAllowNsfw: Boolean = false

    init {
        viewModelScope.launch {
            allowNsfwFlow.collect { allowed ->
                currentAllowNsfw = allowed
            }
        }
        viewModelScope.launch {
            hiddenCategoriesRepository.hiddenCategoryKeys.drop(1).collect { hiddenKeys ->
                feedStates.values.forEach { stateFlow ->
                    val cur = stateFlow.value
                    val curFeed = cur.feed ?: return@forEach
                    val filtered = curFeed.sections.filterNot {
                        HiddenCategoriesRepository.normalize(it.title) in hiddenKeys
                    }
                    if (filtered.size != curFeed.sections.size) {
                        stateFlow.value = cur.copy(feed = curFeed.copy(sections = filtered))
                    }
                }
            }
        }
        viewModelScope.launch {
            allowNsfwFlow.drop(1).collect { allowed ->
                filterCache.clear()
                if (!allowed) {
                    feedStates.values.forEach { stateFlow ->
                        val cur = stateFlow.value
                        val sanitizedFeed = cur.feed?.let { feed ->
                            feed.copy(
                                featuredBanners = feed.featuredBanners.filter { ContentSafetyFilter.isSafe(it) },
                                sections = feed.sections.mapNotNull { sec ->
                                    if (ContentSafetyFilter.isNsfwText(sec.title)) return@mapNotNull null
                                    val safeItems = sec.items.filter { ContentSafetyFilter.isSafe(it) }
                                    if (safeItems.isEmpty()) null else sec.copy(items = safeItems)
                                },
                            )
                        }
                        stateFlow.value = cur.copy(
                            feed = sanitizedFeed,
                            filteredItems = cur.filteredItems.filter { ContentSafetyFilter.isSafe(it) },
                        )
                    }
                }
                feedStates.keys.toList().forEach { tabId ->
                    loadTab(tabId, forceRefresh = true)
                }
            }
        }
        viewModelScope.launch {
            addonRepository.addons.collect {
                _hasLoadedAddons.value = true
            }
        }
        viewModelScope.launch {
            combine(addonRepository.addons, addonRepository.activeCatalogAddonId) { list, activeId ->
                val enabledDirect = list.filter { it.isEnabled && it.manifest.isDirectRestCatalog }
                val activeAddon = enabledDirect.firstOrNull { it.manifest.id == activeId } ?: enabledDirect.firstOrNull()
                val direct = activeAddon?.manifest
                if (direct == null) {
                    ""
                } else {
                    buildString {
                        append(direct.id).append('|')
                        append(direct.version).append('|')
                        append(activeAddon.lastRefreshedAtMs).append('|')
                        append(direct.baseUrl).append('|')
                        append(direct.endpoints.searchPath).append('|')
                        append(direct.endpoints.detailPath).append('|')
                        append(direct.endpoints.homePath).append('|')
                        append(direct.endpoints.trendingPath).append('|')
                        append(direct.endpoints.popularPath).append('|')
                        append(direct.endpoints.latestPath).append('|')
                        append(direct.endpoints.streamPath).append('|')
                        append(direct.endpoints.embedPageTemplate).append('|')
                        append(direct.allowedEmbedHosts.joinToString(","))
                    }
                }
            }
                .distinctUntilChanged()
                .drop(1)
                .collect { activeSignature ->
                    mediaRepository.clearApiCache()
                    filterCache.clear()
                    if (activeSignature.isEmpty()) {
                        feedStates.values.forEach { stateFlow ->
                            stateFlow.value = stateFlow.value.copy(
                                feed = null,
                                filteredItems = emptyList(),
                                isLoading = false,
                                isRefreshing = false,
                                isManualRefreshing = false,
                                isLoadingFilter = false,
                                error = null,
                            )
                        }
                    } else {
                        feedStates.values.forEach { stateFlow ->
                            stateFlow.value = stateFlow.value.copy(
                                feed = null,
                                filteredItems = emptyList(),
                                isLoading = true,
                                error = null,
                            )
                        }
                        feedStates.keys.toList().forEach { tabId ->
                            loadTab(tabId, forceRefresh = true)
                        }
                    }
                }
        }
        viewModelScope.launch {
            appLifecycleCoordinator.reopenEvents.collect {
                val now = System.currentTimeMillis()
                val last = lastRefreshTriggerAtMs[MediaApiConfig.TabId.ALL] ?: 0L
                val activeJob = tabLoadJobs[MediaApiConfig.TabId.ALL]
                if (now - last >= 1500L || activeJob?.isActive != true) {
                    loadTab(MediaApiConfig.TabId.ALL, forceRefresh = true)
                }
            }
        }
        stateForTab(MediaApiConfig.TabId.ALL)
    }

    val continueWatching: StateFlow<List<WatchProgressEntity>> =
        combine(
            libraryRepository.observeContinueWatching(),
            addonWatchHistoryRepository.attributions,
            activeCatalogAddon,
            allowNsfwFlow,
        ) { list, attributions, activeAddon, allowNsfw ->
            val targetId = activeAddon?.manifest?.id.orEmpty()
            val addonScoped = list.filter { entry ->
                AddonWatchHistoryRepository.belongsToAddon(
                    entry = entry,
                    targetAddonId = targetId,
                    isDirectRestCatalog = true,
                    attributions = attributions,
                )
            }
            if (allowNsfw) addonScoped else addonScoped.filter { ContentSafetyFilter.isSafeMetadata(it.title, it.detailPath) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentlyWatched: StateFlow<List<MediaItem>> =
        combine(
            libraryRepository.observeHistory(),
            addonWatchHistoryRepository.attributions,
            activeCatalogAddon,
            allowNsfwFlow,
        ) { list, attributions, activeAddon, allowNsfw ->
            val targetId = activeAddon?.manifest?.id.orEmpty()
            list.filter { entry ->
                AddonWatchHistoryRepository.belongsToAddon(
                    entry = entry,
                    targetAddonId = targetId,
                    isDirectRestCatalog = true,
                    attributions = attributions,
                )
            }.distinctBy { it.subjectId }.take(15).map { entry ->
                MediaItem(
                    id = entry.subjectId,
                    detailPath = entry.detailPath,
                    title = entry.title,
                    posterUrl = entry.posterUrl,
                    backdropUrl = entry.backdropUrl,
                    category = MediaCategory.fromSubjectType(entry.categoryValue),
                )
            }.let { items ->
                if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val watchlistItems: StateFlow<List<MediaItem>> =
        combine(libraryRepository.observeWatchlist(), allowNsfwFlow) { list, allowNsfw ->
            list.map { it.toMediaItem() }.let { items ->
                if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun filterChipsForTab(tabId: MediaApiConfig.TabId): List<String> =
        LocalGenreCatalog.filterChipsForTab(tabId)

    fun stateForTab(tabId: MediaApiConfig.TabId): StateFlow<HomeUiState> {
        val flow = feedStates.getOrPut(tabId) {
            MutableStateFlow(HomeUiState(isLoading = true)).also {
                loadTab(tabId, forceRefresh = true)
            }
        }
        return flow.asStateFlow()
    }

    fun manualRefreshTab(tabId: MediaApiConfig.TabId) {
        val flow = feedStates.getOrPut(tabId) { MutableStateFlow(HomeUiState()) }
        if (flow.value.isManualRefreshing) return
        loadTab(tabId, forceRefresh = true, isManual = true)
    }

    fun loadTab(
        tabId: MediaApiConfig.TabId,
        forceRefresh: Boolean = false,
        isManual: Boolean = false,
    ) {
        val flow = feedStates.getOrPut(tabId) { MutableStateFlow(HomeUiState()) }
        if (forceRefresh) {
            lastRefreshTriggerAtMs[tabId] = System.currentTimeMillis()
        }
        val manualFlag = isManual && forceRefresh
        tabLoadJobs[tabId]?.cancel()
        tabLoadJobs[tabId] = viewModelScope.launch {
            if (forceRefresh) {
                filterCache.keys.removeAll { it.first == tabId }
                if (flow.value.feed != null) {
                    flow.value = flow.value.copy(
                        isRefreshing = true,
                        isManualRefreshing = manualFlag,
                        error = null,
                    )
                } else {
                    flow.value = flow.value.copy(
                        isLoading = true,
                        isRefreshing = true,
                        isManualRefreshing = manualFlag,
                        error = null,
                    )
                }
            } else if (flow.value.feed == null) {
                flow.value = flow.value.copy(
                    isLoading = true,
                    isManualRefreshing = false,
                    error = null,
                )
            }

            try {
                mediaRepository.observeHomeFeed(tabId, forceRefresh = forceRefresh).collect { result ->
                    result
                        .onSuccess { feed ->
                            val hiddenKeys = hiddenCategoryKeys.value
                            val visibleFeed = if (hiddenKeys.isEmpty()) {
                                feed
                            } else {
                                feed.copy(
                                    sections = feed.sections.filterNot {
                                        HiddenCategoriesRepository.normalize(it.title) in hiddenKeys
                                    },
                                )
                            }
                            val currentFilter = flow.value.selectedFilter
                            flow.value = flow.value.copy(
                                isLoading = false,
                                feed = visibleFeed,
                                error = null,
                            )
                            if (currentFilter != "All") {
                                selectFilter(tabId, currentFilter, forceReload = forceRefresh)
                            }
                        }
                        .onFailure { err ->
                            flow.value = flow.value.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isManualRefreshing = false,
                                error = err.message ?: "Network error",
                            )
                        }
                }
                flow.value = flow.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isManualRefreshing = false,
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                flow.value = flow.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isManualRefreshing = false,
                    error = t.message ?: "Network error",
                )
            }
        }
    }

    fun removeContinueWatchingItem(
        entry: WatchProgressEntity,
        onRemoved: (WatchProgressEntity) -> Unit = {},
    ) {
        viewModelScope.launch {
            libraryRepository.removeProgressEntry(entry.key)
            onRemoved(entry)
        }
    }

    fun removeRecentlyWatchedItem(
        item: MediaItem,
        onRemoved: (List<WatchProgressEntity>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val removed = libraryRepository.removeRecentlyWatched(item.id)
            onRemoved(removed)
        }
    }

    fun restoreProgressEntries(entries: List<WatchProgressEntity>) {
        viewModelScope.launch {
            libraryRepository.restoreProgressEntries(entries)
        }
    }

    fun hideCategory(title: String) {
        viewModelScope.launch {
            hiddenCategoriesRepository.hideCategory(title)
            val norm = HiddenCategoriesRepository.normalize(title)
            feedStates.values.forEach { stateFlow ->
                val cur = stateFlow.value
                val resetFilter = HiddenCategoriesRepository.normalize(cur.selectedFilter) == norm
                val curFeed = cur.feed
                val nextFeed = curFeed?.let { f ->
                    val nextSections = f.sections.filterNot { HiddenCategoriesRepository.normalize(it.title) == norm }
                    if (nextSections.size != f.sections.size) f.copy(sections = nextSections) else f
                }
                if (resetFilter || nextFeed !== curFeed) {
                    stateFlow.value = cur.copy(
                        feed = nextFeed,
                        selectedFilter = if (resetFilter) "All" else cur.selectedFilter,
                        filteredItems = if (resetFilter) emptyList() else cur.filteredItems,
                        isLoadingFilter = if (resetFilter) false else cur.isLoadingFilter,
                    )
                }
            }
        }
    }

    fun restoreCategory(title: String) {
        viewModelScope.launch {
            hiddenCategoriesRepository.restoreCategory(title)
            mediaRepository.clearFeedCacheOnly()
            feedStates.keys.toList().forEach { tabId ->
                loadTab(tabId, forceRefresh = true)
            }
        }
    }

    fun restoreAllHiddenCategories() {
        viewModelScope.launch {
            hiddenCategoriesRepository.restoreAll()
            mediaRepository.clearFeedCacheOnly()
            feedStates.keys.toList().forEach { tabId ->
                loadTab(tabId, forceRefresh = true)
            }
        }
    }

    fun selectFilter(tabId: MediaApiConfig.TabId, filterLabel: String, forceReload: Boolean = false) {
        val flow = feedStates.getOrPut(tabId) { MutableStateFlow(HomeUiState()) }
        if (filterLabel == "All") {
            flow.value = flow.value.copy(
                selectedFilter = "All",
                isLoadingFilter = false,
                filteredItems = emptyList(),
            )
            return
        }

        val cacheKey = tabId to filterLabel
        if (!forceReload) {
            filterCache[cacheKey]?.let { cached ->
                flow.value = flow.value.copy(
                    selectedFilter = filterLabel,
                    isLoadingFilter = false,
                    filteredItems = cached,
                )
                return
            }
        }

        val allLoadedSections = buildList {
            flow.value.feed?.sections?.let { addAll(it) }
            feedStates.values.forEach { stateFlow ->
                stateFlow.value.feed?.sections?.let { addAll(it) }
            }
        }
        val localMatches = allLoadedSections
            .flatMap { sec ->
                if (sec.title.contains(filterLabel, ignoreCase = true)) {
                    sec.items
                } else {
                    sec.items.filter { item ->
                        LocalGenreCatalog.matches(item, filterLabel, sec.title)
                    }
                }
            }
            .let { items -> if (currentAllowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) } }
            .distinctBy { it.id }

        flow.value = flow.value.copy(
            selectedFilter = filterLabel,
            isLoadingFilter = localMatches.isEmpty(),
            filteredItems = localMatches,
        )

        viewModelScope.launch {
            mediaRepository.browseSpecificCategory(tabId, filterLabel)
                .onSuccess { fetched ->
                    val merged = (localMatches + fetched)
                        .let { items -> if (currentAllowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) } }
                        .distinctBy { it.id }
                    if (merged.isNotEmpty()) {
                        filterCache[cacheKey] = merged
                    }
                    if (flow.value.selectedFilter == filterLabel) {
                        flow.value = flow.value.copy(
                            isLoadingFilter = false,
                            filteredItems = merged,
                        )
                    }
                }
                .onFailure {
                    if (flow.value.selectedFilter == filterLabel) {
                        flow.value = flow.value.copy(isLoadingFilter = false)
                    }
                }
        }
    }

    fun resolveAddonMediaTarget(item: MediaItem): Pair<String, MediaItem>? {
        val attrs = addonAttributions.value
        val addons = installedAddons.value
        val (addonId, sourceId) = AddonWatchHistoryRepository.resolveAddonTarget(
            subjectId = item.id,
            detailPath = item.detailPath,
            attributions = attrs,
            installedAddons = addons,
        ) ?: return null
        val resolvedDetailPath = attrs[item.id]?.sourceDetailPath?.takeIf { it.isNotBlank() }
            ?: item.detailPath
        return addonId to item.copy(id = sourceId, detailPath = resolvedDetailPath)
    }

    fun resolveAddonProgressTarget(entry: WatchProgressEntity): Pair<String, MediaItem>? {
        val attrs = addonAttributions.value
        val addons = installedAddons.value
        val (addonId, sourceId) = AddonWatchHistoryRepository.resolveAddonTarget(
            subjectId = entry.subjectId,
            detailPath = entry.detailPath,
            attributions = attrs,
            installedAddons = addons,
        ) ?: return null
        val resolvedDetailPath = attrs[entry.subjectId]?.sourceDetailPath?.takeIf { it.isNotBlank() }
            ?: entry.detailPath
        return addonId to MediaItem(
            id = sourceId,
            detailPath = resolvedDetailPath,
            title = entry.title,
            posterUrl = entry.posterUrl,
            backdropUrl = entry.backdropUrl,
            category = MediaCategory.fromSubjectType(entry.categoryValue),
        )
    }

    private fun LibraryItemEntity.toMediaItem(): MediaItem = MediaItem(
        id = subjectId,
        detailPath = detailPath,
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        releaseYear = releaseYear,
        rating = rating,
        genres = genresCsv.split(",").filter { it.isNotBlank() },
        category = MediaCategory.fromSubjectType(categoryValue),
    )
}
