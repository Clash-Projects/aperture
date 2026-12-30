package com.aperture.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.data.addon.AniListMetadataClient
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.JsCatalogItem
import com.aperture.app.data.addon.NuvioJsRunner
import com.aperture.app.data.addon.RestEmbedAddonClient
import com.aperture.app.data.addon.StremioHttpClient
import com.aperture.app.data.addon.isStreamCategoryCompatible
import com.aperture.app.data.addon.matchesCategories
import com.aperture.app.data.addon.primaryCategory
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.extension.NativeCatalogItem
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.data.tracker.MdblistClient
import com.aperture.app.data.tracker.SimklClient
import com.aperture.app.data.tracker.TraktClient
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.MediaRepository
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchSortOption(val label: String) {
    RELEVANCE("Relevance"),
    RATING("Top Rated"),
    NEWEST("Newest"),
}

enum class SearchTargetKind {
    NONE,
    DIRECT_REST,
    STREMIO,
    ANILIST_ANIME,
    ANILIST_MANGA,
    MDBLIST,
    TRAKT,
    SIMKL,
    JS_REPO,
    REST_EMBED,
}

data class ActiveSearchTarget(
    val kind: SearchTargetKind = SearchTargetKind.NONE,
    val addonId: String = "",
    val addonName: String = "",
    val addon: InstalledAddon? = null,
    val isManga: Boolean = false,
) {
    val isDirectRest: Boolean
        get() = kind == SearchTargetKind.DIRECT_REST

    val key: String
        get() = "${kind.name}:$addonId"
}

internal fun resolveActiveSearchTarget(
    addons: List<InstalledAddon>,
    activeCatalogAddonId: String,
    activeHomeAddonId: String,
    homeCatalogMode: String,
): ActiveSearchTarget {
    val catalogMode = AddonHubConfig.effectiveCatalogMode(homeCatalogMode, addons)
    if (catalogMode == AddonHubConfig.ANILIST_ANIME_CATALOG_ID) {
        return ActiveSearchTarget(
            kind = SearchTargetKind.ANILIST_ANIME,
            addonId = AddonHubConfig.ANILIST_ANIME_CATALOG_ID,
            addonName = "AniList • Anime",
            isManga = false,
        )
    }
    if (catalogMode == AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID) {
        return ActiveSearchTarget(
            kind = SearchTargetKind.MDBLIST,
            addonId = AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID,
            addonName = "MDBList • Movies & TV",
            isManga = false,
        )
    }
    if (catalogMode == AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID) {
        return ActiveSearchTarget(
            kind = SearchTargetKind.TRAKT,
            addonId = AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID,
            addonName = "Trakt • Movies & TV",
            isManga = false,
        )
    }
    if (catalogMode == AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID) {
        return ActiveSearchTarget(
            kind = SearchTargetKind.SIMKL,
            addonId = AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID,
            addonName = "SIMKL • Movies, TV & Anime",
            isManga = false,
        )
    }
    if (catalogMode == AddonHubConfig.ANILIST_MANGA_CATALOG_ID) {
        return ActiveSearchTarget(
            kind = SearchTargetKind.ANILIST_MANGA,
            addonId = AddonHubConfig.ANILIST_MANGA_CATALOG_ID,
            addonName = "AniList • Manga",
            isManga = true,
        )
    }

    val enabled = addons.filter { it.isEnabled }
    val active = AddonHubConfig.selectPreferredAddon(
        enabled = enabled,
        activeHomeAddonId = activeHomeAddonId,
        activeCatalogAddonId = activeCatalogAddonId,
    ) ?: return ActiveSearchTarget(kind = SearchTargetKind.NONE)

    val manifest = active.manifest
    val displayName = AddonHubConfig.displayNameFor(manifest)
    val categories = manifest.supportedCategories()
    val isMangaOnly = AddonContentCategory.MANGA in categories &&
        AddonContentCategory.ANIME !in categories &&
        AddonContentCategory.MOVIES_TV !in categories

    val kind = when {
        manifest.isDirectRestCatalog -> SearchTargetKind.DIRECT_REST
        manifest.isStremioHttp -> SearchTargetKind.STREMIO
        manifest.isProviderRepo -> SearchTargetKind.JS_REPO
        isMangaOnly -> SearchTargetKind.ANILIST_MANGA
        AniListMetadataClient.isAnimeAddon(manifest) -> SearchTargetKind.ANILIST_ANIME
        else -> SearchTargetKind.REST_EMBED
    }
    return ActiveSearchTarget(
        kind = kind,
        addonId = manifest.id,
        addonName = displayName,
        addon = active,
        isManga = isMangaOnly,
    )
}

internal fun matchesSearchCategory(item: MediaItem, category: MediaApiConfig.SubjectType): Boolean =
    when (category) {
        MediaApiConfig.SubjectType.ALL -> true
        MediaApiConfig.SubjectType.MOVIES -> item.category == MediaCategory.MOVIE || item.category == MediaCategory.ALL
        MediaApiConfig.SubjectType.TV_SERIES -> item.category == MediaCategory.TV_SERIES || item.category == MediaCategory.ALL
        MediaApiConfig.SubjectType.ANIME,
        MediaApiConfig.SubjectType.EDUCATION,
        -> isAnimeOrAnimatedItem(item)
        else -> true
    }

private fun isAnimeOrAnimatedItem(item: MediaItem): Boolean {
    if (item.category == MediaCategory.ANIME) return true
    val combined = "${item.title} ${item.genres.joinToString(" ")}".lowercase()
    return combined.contains("anime") || combined.contains("animation") || combined.contains("animated")
}

data class SearchUiState(
    val query: String = "",
    val selectedCategory: MediaApiConfig.SubjectType = MediaApiConfig.SubjectType.ALL,
    val selectedGenre: String? = null,
    val sortOption: SearchSortOption = SearchSortOption.RELEVANCE,
    val rawResults: List<MediaItem> = emptyList(),
    val displayedResults: List<MediaItem> = emptyList(),
    val typeaheadSuggestions: List<String> = emptyList(),
    val trendingTitles: List<MediaItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val currentPage: Int = 1,
    val stremioSearchSkip: Int = 0,
    val error: String? = null,
    val hasSearched: Boolean = false,
    val hasLoadedAddons: Boolean = false,
    val activeAddonId: String = "",
    val activeAddonName: String = "",
    val activeTargetKind: SearchTargetKind = SearchTargetKind.NONE,
    val isDirectRestTarget: Boolean = false,
    val isMangaTarget: Boolean = false,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val libraryRepository: LibraryRepository,
    private val addonRepository: AddonRepository,
    private val stremioHttpClient: StremioHttpClient,
    private val aniListMetadataClient: AniListMetadataClient,
    private val mdblistClient: MdblistClient,
    private val traktClient: TraktClient,
    private val simklClient: SimklClient,
    private val restEmbedAddonClient: RestEmbedAddonClient,
    private val nuvioJsRunner: NuvioJsRunner,
    private val nativeExtensionManager: NativeExtensionManager,
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val allowNsfwFlow = preferencesRepository.preferences
        .map { it.allowNsfwContent }
        .distinctUntilChanged()

    private val homeCatalogModeFlow = preferencesRepository.preferences
        .map { it.homeCatalogMode }
        .distinctUntilChanged()

    @Volatile
    private var currentAllowNsfw: Boolean = false

    @Volatile
    private var activeTarget: ActiveSearchTarget = ActiveSearchTarget()

    private val aniListMetaCache = HashMap<String, AniListMediaMeta>()

    private var jsFallbackUsesAniList: Boolean = false
    private var jsUsesCs3Pagination: Boolean = false
    private var searchGeneration: Int = 0
    private var trendingGeneration: Int = 0

    val recentSearches: StateFlow<List<String>> =
        combine(libraryRepository.observeRecentSearches(), allowNsfwFlow) { list, allowNsfw ->
            list.map { it.query }.filter { allowNsfw || !ContentSafetyFilter.isNsfwText(it) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableGenres = listOf(
        "Action", "Sci-Fi", "Drama", "Comedy", "Thriller", "Fantasy", "Animation", "Horror", "Romance",
    )

    fun popularSuggestionsFor(targetKind: SearchTargetKind): List<String> =
        when (targetKind) {
            SearchTargetKind.ANILIST_MANGA -> listOf(
                "One Piece", "Berserk", "Vagabond", "Chainsaw Man",
                "Solo Leveling", "Jujutsu Kaisen", "Monster", "Kingdom",
            )
            SearchTargetKind.ANILIST_ANIME -> listOf(
                "Attack on Titan", "Solo Leveling", "Frieren", "Jujutsu Kaisen",
                "One Piece", "Vinland Saga", "Steins;Gate", "Arcane",
            )
            else -> listOf(
                "Dune", "Inception", "Interstellar", "Attack on Titan",
                "Breaking Bad", "Solo Leveling", "Oppenheimer", "Arcane",
            )
        }

    fun getCachedAniListMeta(itemId: String): AniListMediaMeta? = aniListMetaCache[itemId]

    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var trendingJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                addonRepository.addons,
                addonRepository.activeCatalogAddonId,
                addonRepository.activeHomeAddonId,
                homeCatalogModeFlow,
                allowNsfwFlow,
            ) { addons, catalogId, homeId, catalogMode, allowNsfw ->
                resolveActiveSearchTarget(
                    addons = addons,
                    activeCatalogAddonId = catalogId,
                    activeHomeAddonId = homeId,
                    homeCatalogMode = catalogMode,
                ) to allowNsfw
            }.collect { (target, allowNsfw) ->
                val prevTargetKey = activeTarget.key
                val prevNsfw = currentAllowNsfw
                val hadLoaded = _uiState.value.hasLoadedAddons
                val targetChanged = !hadLoaded || prevTargetKey != target.key
                val nsfwChanged = hadLoaded && prevNsfw != allowNsfw

                activeTarget = target
                currentAllowNsfw = allowNsfw

                if (targetChanged || nsfwChanged) {
                    searchJob?.cancel()
                    suggestJob?.cancel()
                    jsFallbackUsesAniList = false
                    jsUsesCs3Pagination = false
                    aniListMetaCache.clear()
                    searchGeneration++

                    val existingQuery = _uiState.value.query.trim()
                    val preserveSearch = existingQuery.isNotBlank() && target.kind != SearchTargetKind.NONE
                    _uiState.value = _uiState.value.copy(
                        hasLoadedAddons = true,
                        activeAddonId = target.addonId,
                        activeAddonName = target.addonName,
                        activeTargetKind = target.kind,
                        isDirectRestTarget = target.isDirectRest,
                        isMangaTarget = target.isManga,
                        selectedCategory = if (targetChanged) MediaApiConfig.SubjectType.ALL else _uiState.value.selectedCategory,
                        selectedGenre = if (targetChanged) null else _uiState.value.selectedGenre,
                        rawResults = emptyList(),
                        displayedResults = emptyList(),
                        typeaheadSuggestions = emptyList(),
                        trendingTitles = emptyList(),
                        hasMore = false,
                        currentPage = 1,
                        stremioSearchSkip = 0,
                        error = null,
                        hasSearched = if (preserveSearch) _uiState.value.hasSearched else false,
                        isLoading = false,
                        isLoadingMore = false,
                    )

                    loadTrendingForTarget(target, allowNsfw)

                    if (existingQuery.isNotBlank() && target.kind != SearchTargetKind.NONE && target.kind != SearchTargetKind.JS_REPO) {
                        searchJob = viewModelScope.launch {
                            executeSearch(page = 1, append = false)
                        }
                    }
                }
            }
        }
    }

    private fun loadTrendingForTarget(target: ActiveSearchTarget, allowNsfw: Boolean) {
        trendingJob?.cancel()
        val myGen = ++trendingGeneration
        if (target.kind == SearchTargetKind.NONE || target.kind == SearchTargetKind.JS_REPO) {
            return
        }
        trendingJob = viewModelScope.launch {
            val items = runCatching {
                when (target.kind) {
                    SearchTargetKind.DIRECT_REST -> mediaRepository.getTrendingDiscoveryTitles()
                    SearchTargetKind.STREMIO -> {
                        val manifest = target.addon?.manifest ?: return@runCatching emptyList()
                        stremioHttpClient.fetchHomeFeed(manifest, allowNsfw)
                            .second
                            .flatMap { it.items }
                            .distinctBy { "${it.detailPath}:${it.id}" }
                            .take(20)
                    }
                    SearchTargetKind.MDBLIST -> {
                        val feed = mdblistClient.fetchHomeFeed().getOrNull()
                        feed?.first?.take(20)
                            ?: feed?.second?.flatMap { it.items }?.distinctBy { it.id }?.take(20)
                            ?: emptyList()
                    }
                    SearchTargetKind.TRAKT -> {
                        val feed = traktClient.fetchHomeFeed().getOrNull()
                        feed?.first?.take(20)
                            ?: feed?.second?.flatMap { it.items }?.distinctBy { it.id }?.take(20)
                            ?: emptyList()
                    }
                    SearchTargetKind.SIMKL -> {
                        val feed = simklClient.fetchHomeFeed().getOrNull()
                        feed?.first?.take(20)
                            ?: feed?.second?.flatMap { it.items }?.distinctBy { it.id }?.take(20)
                            ?: emptyList()
                    }
                    SearchTargetKind.ANILIST_ANIME,
                    SearchTargetKind.ANILIST_MANGA,
                    -> {
                        val mediaType = if (target.isManga) AniListMediaType.MANGA else AniListMediaType.ANIME
                        val res = aniListMetadataClient.fetchAllPage(
                            mediaType = mediaType,
                            page = 1,
                            perPage = 18,
                            sort = AniListMetadataClient.SORT_TRENDING,
                            allowNsfwContent = allowNsfw,
                        )
                        if (myGen == trendingGeneration && activeTarget.key == target.key) {
                            aniListMetaCache.putAll(res.metaById)
                        }
                        res.items
                    }
                    SearchTargetKind.REST_EMBED -> {
                        val manifest = target.addon?.manifest ?: return@runCatching emptyList()
                        val path = manifest.endpoints.trendingPath
                            .ifBlank { manifest.endpoints.popularPath }
                            .ifBlank { manifest.endpoints.homePath }
                        if (path.isBlank()) {
                            emptyList()
                        } else {
                            restEmbedAddonClient.fetchFeedList(
                                manifest = manifest,
                                pathTemplate = path,
                                params = mapOf("limit" to "20"),
                                allowNsfwContent = allowNsfw,
                            )
                        }
                    }
                    else -> emptyList()
                }
            }.getOrDefault(emptyList())

            val sanitized = if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
            if (myGen == trendingGeneration && activeTarget.key == target.key) {
                _uiState.value = _uiState.value.copy(trendingTitles = sanitized)
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.value = _uiState.value.copy(query = newQuery)
        searchJob?.cancel()
        suggestJob?.cancel()
        if (newQuery.isBlank()) {
            searchGeneration++
            jsFallbackUsesAniList = false
            jsUsesCs3Pagination = false
            _uiState.value = _uiState.value.copy(
                rawResults = emptyList(),
                displayedResults = emptyList(),
                typeaheadSuggestions = emptyList(),
                hasSearched = false,
                isLoading = false,
                isLoadingMore = false,
                hasMore = false,
                currentPage = 1,
                stremioSearchSkip = 0,
                error = null,
            )
            return
        }

        when (activeTarget.kind) {
            SearchTargetKind.DIRECT_REST -> {
                val localMatches = buildLocalSuggestions(newQuery)
                if (localMatches.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(typeaheadSuggestions = localMatches)
                }
                suggestJob = viewModelScope.launch {
                    delay(120)
                    val suggestions = mediaRepository.getSearchSuggestions(newQuery)
                    if (activeTarget.kind == SearchTargetKind.DIRECT_REST && _uiState.value.query == newQuery) {
                        val merged = (suggestions + localMatches)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                            .take(10)
                        _uiState.value = _uiState.value.copy(typeaheadSuggestions = merged)
                    }
                }
                searchJob = viewModelScope.launch {
                    delay(280)
                    executeSearch(page = 1, append = false)
                }
            }
            SearchTargetKind.STREMIO,
            SearchTargetKind.MDBLIST,
            SearchTargetKind.TRAKT,
            SearchTargetKind.SIMKL,
            SearchTargetKind.ANILIST_ANIME,
            SearchTargetKind.ANILIST_MANGA,
            SearchTargetKind.REST_EMBED,
            -> {
                val localMatches = buildLocalSuggestions(newQuery)
                _uiState.value = _uiState.value.copy(typeaheadSuggestions = localMatches)
                searchJob = viewModelScope.launch {
                    delay(260)
                    executeSearch(page = 1, append = false)
                }
            }
            SearchTargetKind.JS_REPO -> {
                val localMatches = buildLocalSuggestions(newQuery)
                _uiState.value = _uiState.value.copy(typeaheadSuggestions = localMatches)
                if (newQuery.trim().length >= 2) {
                    searchJob = viewModelScope.launch {
                        delay(500)
                        executeSearch(page = 1, append = false)
                    }
                }
            }
            SearchTargetKind.NONE -> {
                _uiState.value = _uiState.value.copy(typeaheadSuggestions = buildLocalSuggestions(newQuery))
            }
        }
    }

    private fun buildLocalSuggestions(rawQuery: String): List<String> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()
        val pool = recentSearches.value +
            popularSuggestionsFor(activeTarget.kind) +
            _uiState.value.trendingTitles.map { it.title }
        return pool
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains(q, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(8)
    }

    fun submitSearch() {
        searchJob?.cancel()
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return
        searchJob = viewModelScope.launch {
            if (currentAllowNsfw || !ContentSafetyFilter.isNsfwText(q)) {
                libraryRepository.recordSearch(q)
            }
            executeSearch(page = 1, append = false)
        }
    }

    fun searchWithQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        suggestJob?.cancel()
        _uiState.value = _uiState.value.copy(
            query = q,
            selectedCategory = MediaApiConfig.SubjectType.ALL,
            selectedGenre = null,
            rawResults = emptyList(),
            displayedResults = emptyList(),
            typeaheadSuggestions = emptyList(),
            isLoading = true,
            isLoadingMore = false,
            hasMore = false,
            currentPage = 1,
            stremioSearchSkip = 0,
            error = null,
            hasSearched = true,
        )
        searchJob = viewModelScope.launch {
            executeSearch(page = 1, append = false)
        }
    }

    fun selectCategory(category: MediaApiConfig.SubjectType) {
        val updated = _uiState.value.copy(selectedCategory = category)
        if (activeTarget.kind == SearchTargetKind.DIRECT_REST) {
            _uiState.value = updated
            if (updated.query.isNotBlank()) {
                searchJob?.cancel()
                searchJob = viewModelScope.launch { executeSearch(page = 1, append = false) }
            }
        } else {
            _uiState.value = updated.copy(displayedResults = applyFiltersAndSort(updated))
        }
    }

    fun selectGenre(genre: String?) {
        val toggled = if (_uiState.value.selectedGenre == genre) null else genre
        val updated = _uiState.value.copy(selectedGenre = toggled)
        _uiState.value = updated.copy(displayedResults = applyFiltersAndSort(updated))
    }

    fun selectSort(sort: SearchSortOption) {
        val updated = _uiState.value.copy(sortOption = sort)
        _uiState.value = updated.copy(displayedResults = applyFiltersAndSort(updated))
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val canPaginate = activeTarget.kind == SearchTargetKind.DIRECT_REST ||
            activeTarget.kind == SearchTargetKind.STREMIO ||
            activeTarget.kind == SearchTargetKind.ANILIST_ANIME ||
            activeTarget.kind == SearchTargetKind.ANILIST_MANGA ||
            (activeTarget.kind == SearchTargetKind.JS_REPO && (jsFallbackUsesAniList || jsUsesCs3Pagination))
        if (!canPaginate) return
        searchJob = viewModelScope.launch {
            executeSearch(page = state.currentPage + 1, append = true)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            libraryRepository.clearSearchHistory()
        }
    }

    private suspend fun executeSearch(page: Int, append: Boolean) {
        val state = _uiState.value
        val q = state.query.trim()
        if (q.isEmpty()) return

        val target = activeTarget
        val targetKey = target.key
        val allowNsfw = currentAllowNsfw
        val myGen = ++searchGeneration

        if (!allowNsfw && ContentSafetyFilter.isNsfwText(q)) {
            _uiState.value = state.copy(
                rawResults = emptyList(),
                displayedResults = emptyList(),
                isLoading = false,
                isLoadingMore = false,
                hasMore = false,
                error = null,
                hasSearched = true,
            )
            return
        }

        _uiState.value = if (append) {
            state.copy(isLoadingMore = true, error = null)
        } else {
            state.copy(isLoading = true, error = null, hasSearched = true, stremioSearchSkip = 0)
        }

        try {
            when (target.kind) {
                SearchTargetKind.NONE -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = false,
                        error = "No addon selected. Install or enable an addon in Settings or on Home to search.",
                    )
                }

                SearchTargetKind.DIRECT_REST -> {
                    mediaRepository.search(
                        query = q,
                        subjectType = state.selectedCategory,
                        page = page,
                    ).onSuccess { resultPage ->
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        val combined = if (append) {
                            (_uiState.value.rawResults + resultPage.items).distinctBy { it.id }
                        } else {
                            resultPage.items
                        }
                        val nextState = _uiState.value.copy(
                            rawResults = combined,
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = resultPage.hasMore,
                            currentPage = resultPage.page,
                            error = null,
                        )
                        _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = err.message ?: "Search failed",
                        )
                    }
                }

                SearchTargetKind.STREMIO -> {
                    val manifest = target.addon?.manifest ?: run {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = "Active Stremio addon is unavailable.",
                        )
                        return
                    }
                    if (manifest.stremioConfigurationRequired) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            error = "${target.addonName} requires configuration before searching.",
                        )
                        return
                    }
                    if (manifest.stremioCatalogs.isEmpty()) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = false,
                            error = "${target.addonName} provides streams only and has no searchable catalog. Switch Home to a catalog addon to search.",
                        )
                        return
                    }
                    val requestSkip = if (append) state.stremioSearchSkip else 0
                    val results = stremioHttpClient.searchCatalogs(
                        manifest = manifest,
                        query = q,
                        allowNsfwContent = allowNsfw,
                        skip = requestSkip.takeIf { it > 0 },
                    )
                    if (myGen != searchGeneration || activeTarget.key != targetKey) return
                    val sanitized = sanitize(results, allowNsfw)
                    val combined = if (append) {
                        (_uiState.value.rawResults + sanitized).distinctBy { "${it.detailPath}:${it.id}" }
                    } else {
                        sanitized
                    }
                    val anySkipCapable = manifest.stremioCatalogs.any { it.supportsSearch && it.supportsSkip }
                    val nextState = _uiState.value.copy(
                        rawResults = combined,
                        isLoading = false,
                        isLoadingMore = false,
                        currentPage = page,
                        stremioSearchSkip = requestSkip + sanitized.size,
                        hasMore = anySkipCapable && sanitized.isNotEmpty() &&
                            (!append || combined.size > _uiState.value.rawResults.size),
                        error = null,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }

                SearchTargetKind.MDBLIST -> {
                    val res = mdblistClient.search(q)
                    val items = res.getOrDefault(emptyList())
                    val nextState = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        rawResults = items,
                        hasMore = false,
                        currentPage = 1,
                        error = res.exceptionOrNull()?.message,
                        hasSearched = true,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }

                SearchTargetKind.TRAKT -> {
                    val res = traktClient.search(q)
                    val items = res.getOrDefault(emptyList())
                    val nextState = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        rawResults = items,
                        hasMore = false,
                        currentPage = 1,
                        error = res.exceptionOrNull()?.message,
                        hasSearched = true,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }

                SearchTargetKind.SIMKL -> {
                    val res = simklClient.search(q)
                    val items = res.getOrDefault(emptyList())
                    val nextState = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        rawResults = items,
                        hasMore = false,
                        currentPage = 1,
                        error = res.exceptionOrNull()?.message,
                        hasSearched = true,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }

                SearchTargetKind.ANILIST_ANIME,
                SearchTargetKind.ANILIST_MANGA,
                -> {
                    val mediaType = if (target.isManga) AniListMediaType.MANGA else AniListMediaType.ANIME
                    val res = aniListMetadataClient.searchMedia(
                        query = q,
                        mediaType = mediaType,
                        page = page,
                        perPage = 30,
                        allowNsfwContent = allowNsfw,
                    )
                    if (myGen != searchGeneration || activeTarget.key != targetKey) return
                    aniListMetaCache.putAll(res.metaById)
                    val sanitized = sanitize(res.items, allowNsfw)
                    val combined = if (append) {
                        (_uiState.value.rawResults + sanitized).distinctBy { it.id }
                    } else {
                        sanitized
                    }
                    val nextState = _uiState.value.copy(
                        rawResults = combined,
                        isLoading = false,
                        isLoadingMore = false,
                        currentPage = res.currentPage,
                        hasMore = res.hasNextPage,
                        error = if (combined.isEmpty()) res.error else null,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }

                SearchTargetKind.JS_REPO -> {
                    val manifest = target.addon?.manifest ?: return
                    if (!append) {
                        jsFallbackUsesAniList = false
                        jsUsesCs3Pagination = false
                    }
                    val activeCs3Prov = pickActiveCs3Provider(manifest)
                    val activeJsProv = pickActiveJsProvider(manifest)
                    if (activeJsProv == null && activeCs3Prov != null) {
                        jsUsesCs3Pagination = true
                        val cs3SearchRes = nativeExtensionManager.search(manifest.id, activeCs3Prov.id, q, page)
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        val cs3Error = cs3SearchRes.exceptionOrNull()?.message
                        val cs3Items = sanitize(
                            cs3SearchRes.getOrDefault(emptyList()).map { it.toMediaItem(manifest, activeCs3Prov) },
                            allowNsfw,
                        )
                        val prevResults = _uiState.value.rawResults
                        val merged = if (append) {
                            (prevResults + cs3Items).distinctBy { it.id }
                        } else {
                            cs3Items
                        }
                        val addedNew = !append || merged.size > prevResults.size
                        val nextState = _uiState.value.copy(
                            rawResults = merged,
                            isLoading = false,
                            isLoadingMore = false,
                            currentPage = page,
                            hasMore = cs3Items.isNotEmpty() && cs3Items.size >= 15 && addedNew,
                            error = if (merged.isEmpty()) {
                                cs3Error?.let { "${activeCs3Prov.name}: $it" }
                                    ?: "No results found on ${activeCs3Prov.name} for \"$q\"."
                            } else null,
                        )
                        _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                        return
                    }
                    if (!append && activeJsProv != null && activeJsProv.scriptFormat != "nuvio") {
                        val jsSearchRes = nuvioJsRunner.fetchJsSearch(manifest, activeJsProv, q, page)
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        val jsError = jsSearchRes.exceptionOrNull()?.message
                        val jsItems = jsSearchRes.getOrDefault(emptyList())
                            .map { it.toMediaItem(manifest, activeJsProv) }
                        val sanitizedJs = sanitize(jsItems, allowNsfw)
                        if (sanitizedJs.isNotEmpty()) {
                            val nextState = _uiState.value.copy(
                                rawResults = sanitizedJs,
                                isLoading = false,
                                isLoadingMore = false,
                                currentPage = page,
                                hasMore = false,
                                error = null,
                            )
                            _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                            return
                        }
                        if (jsError != null && !jsError.contains("No search method", ignoreCase = true)) {
                            _uiState.value = _uiState.value.copy(
                                rawResults = emptyList(),
                                displayedResults = emptyList(),
                                isLoading = false,
                                isLoadingMore = false,
                                hasMore = false,
                                error = "${activeJsProv.name}: $jsError",
                            )
                            return
                        }
                    }

                    val targetPrimary = activeJsProv?.primaryCategory(manifest)
                        ?: manifest.primaryCategory()
                    val targetCategories = targetPrimary?.let(::setOf).orEmpty()
                    val allowAniListFallback = targetPrimary == AddonContentCategory.ANIME ||
                        targetPrimary == AddonContentCategory.MANGA
                    val catalogAddons = if (!append && targetCategories.isNotEmpty()) {
                        addonRepository.getEnabledAddons()
                            .filter {
                                it.manifest.isStremioHttp &&
                                    isStreamCategoryCompatible(targetCategories, it.manifest.supportedCategories()) &&
                                    it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(targetCategories) }
                            }
                    } else {
                        emptyList()
                    }
                    if (!append && catalogAddons.isNotEmpty()) {
                        val combined = coroutineScope {
                            catalogAddons.map { catAddon ->
                                async {
                                    runCatching {
                                        stremioHttpClient.searchCatalogs(
                                            manifest = catAddon.manifest,
                                            query = q,
                                            allowNsfwContent = allowNsfw,
                                            allowedCategories = targetCategories,
                                        )
                                    }.getOrDefault(emptyList())
                                }
                            }.awaitAll().flatten()
                        }
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        val sanitized = sanitize(combined, allowNsfw).distinctBy { "${it.detailPath}:${it.id}" }
                        val nextState = _uiState.value.copy(
                            rawResults = sanitized,
                            isLoading = false,
                            isLoadingMore = false,
                            currentPage = 1,
                            hasMore = false,
                            error = if (sanitized.isEmpty()) "No matching results found for \"$q\"." else null,
                        )
                        _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                    } else if (allowAniListFallback) {
                        jsFallbackUsesAniList = true
                        val mediaType = if (AddonContentCategory.MANGA in targetCategories && AddonContentCategory.ANIME !in targetCategories) {
                            AniListMediaType.MANGA
                        } else {
                            AniListMediaType.ANIME
                        }
                        val res = aniListMetadataClient.searchMedia(
                            query = q,
                            mediaType = mediaType,
                            page = page,
                            perPage = 30,
                            allowNsfwContent = allowNsfw,
                        )
                        if (myGen != searchGeneration || activeTarget.key != targetKey) return
                        aniListMetaCache.putAll(res.metaById)
                        val sanitized = sanitize(res.items, allowNsfw)
                        val combined = if (append) {
                            (_uiState.value.rawResults + sanitized).distinctBy { it.id }
                        } else {
                            sanitized
                        }
                        val nextState = _uiState.value.copy(
                            rawResults = combined,
                            isLoading = false,
                            isLoadingMore = false,
                            currentPage = res.currentPage,
                            hasMore = res.hasNextPage,
                            error = if (combined.isEmpty()) res.error else null,
                        )
                        _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                    } else {
                        val categoryLabel = targetCategories.firstOrNull()?.shortLabel?.lowercase() ?: "matching"
                        _uiState.value = _uiState.value.copy(
                            rawResults = emptyList(),
                            displayedResults = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = false,
                            error = "No $categoryLabel results found for \"$q\".",
                        )
                    }
                }

                SearchTargetKind.REST_EMBED -> {
                    val manifest = target.addon?.manifest ?: return
                    if (manifest.endpoints.searchPath.isBlank()) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = false,
                            error = "${target.addonName} does not declare a search endpoint.",
                        )
                        return
                    }
                    val results = restEmbedAddonClient.searchTitles(
                        manifest = manifest,
                        query = q,
                        limit = 30,
                        allowNsfwContent = allowNsfw,
                    )
                    if (myGen != searchGeneration || activeTarget.key != targetKey) return
                    val sanitized = sanitize(results, allowNsfw)
                    val nextState = _uiState.value.copy(
                        rawResults = sanitized,
                        isLoading = false,
                        isLoadingMore = false,
                        currentPage = 1,
                        hasMore = false,
                        error = null,
                    )
                    _uiState.value = nextState.copy(displayedResults = applyFiltersAndSort(nextState))
                }
            }
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            if (myGen != searchGeneration || activeTarget.key != targetKey) return
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isLoadingMore = false,
                error = err.message ?: "Search failed",
            )
        }
    }

    private fun pickActiveCs3Provider(manifest: AddonManifest): AddonProviderEntry? =
        manifest.resolvedProviders.firstOrNull { entry ->
            entry.isEnabled &&
                entry.format.equals("cs3", ignoreCase = true) &&
                nativeExtensionManager.hasExecutableExtension(manifest.id, entry.id)
        }

    private fun NativeCatalogItem.toMediaItem(manifest: AddonManifest, provider: AddonProviderEntry): MediaItem {
        val lowerType = type.lowercase()
        val category = when {
            lowerType.contains("anime") -> MediaCategory.ANIME
            lowerType.contains("live") || lowerType.contains("sport") -> MediaCategory.SPORTS
            lowerType.contains("movie") -> MediaCategory.MOVIE
            else -> MediaCategory.TV_SERIES
        }
        return MediaItem(
            id = url,
            detailPath = "cs3::${manifest.id}::${provider.id}::$url",
            title = title,
            posterUrl = posterUrl,
            backdropUrl = posterUrl,
            rating = rating,
            releaseYear = year?.toString().orEmpty(),
            category = category,
        )
    }

    private fun pickActiveJsProvider(manifest: AddonManifest): AddonProviderEntry? {
        val eligible = manifest.resolvedProviders.filter { entry ->
            entry.isEnabled && (
                entry.format.equals("js", ignoreCase = true) ||
                    entry.scriptFormat in setOf("zangetsu", "sora", "seanime", "lnreader")
                )
        }
        if (eligible.isEmpty()) return null
        return eligible.firstOrNull { it.scriptFormat in setOf("zangetsu", "sora", "seanime", "lnreader") }
            ?: eligible.first()
    }

    private fun JsCatalogItem.toMediaItem(manifest: AddonManifest, provider: AddonProviderEntry): MediaItem {
        val lowerType = type.lowercase()
        val category = when {
            lowerType.contains("manga") || "manga" in provider.types -> MediaCategory.MANGA
            lowerType.contains("novel") || "novel" in provider.types || provider.scriptFormat == "lnreader" -> MediaCategory.NOVEL
            lowerType.contains("sport") || lowerType.contains("live") || lowerType.contains("highlight") || lowerType.contains("replay") || lowerType.contains("iptv") ||
                provider.types.any { it.equals("sports", true) || it.equals("sport", true) || it.equals("live", true) || it.equals("iptv", true) } -> MediaCategory.SPORTS
            lowerType.contains("anime") || "anime" in provider.types -> MediaCategory.ANIME
            lowerType.contains("movie") -> MediaCategory.MOVIE
            else -> MediaCategory.TV_SERIES
        }
        return MediaItem(
            id = id.ifBlank { url },
            detailPath = "js::${manifest.id}::${provider.id}::$url",
            title = title,
            posterUrl = cover,
            backdropUrl = cover,
            description = description,
            category = category,
        )
    }

    private fun sanitize(items: List<MediaItem>, allowNsfw: Boolean): List<MediaItem> =
        if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }

    private fun applyFiltersAndSort(state: SearchUiState): List<MediaItem> {
        var list = if (currentAllowNsfw) state.rawResults else state.rawResults.filter { ContentSafetyFilter.isSafe(it) }
        if (activeTarget.kind != SearchTargetKind.DIRECT_REST && state.selectedCategory != MediaApiConfig.SubjectType.ALL) {
            list = list.filter { matchesSearchCategory(it, state.selectedCategory) }
        }
        val genre = state.selectedGenre
        if (!genre.isNullOrBlank()) {
            list = list.filter { item ->
                item.genres.any { it.contains(genre, ignoreCase = true) }
            }
        }
        return when (state.sortOption) {
            SearchSortOption.RELEVANCE -> list
            SearchSortOption.RATING -> list.sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
            SearchSortOption.NEWEST -> list.sortedByDescending { it.releaseDate }
        }
    }
}
