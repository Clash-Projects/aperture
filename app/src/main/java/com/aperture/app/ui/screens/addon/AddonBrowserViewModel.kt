package com.aperture.app.ui.screens.addon

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.addon.AddonContentCategory
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonManifest
import com.aperture.app.data.addon.AddonProviderEntry
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonSeriesDetail
import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.data.addon.AniListMetadataClient
import com.aperture.app.data.addon.ExtensionBridgeClient
import com.aperture.app.data.addon.ExtensionBridgeContract
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.JsCatalogItem
import com.aperture.app.data.addon.JsMediaDetail
import com.aperture.app.data.addon.LegadoRuleEngine
import com.aperture.app.data.addon.M3uChannelEntry
import com.aperture.app.data.addon.M3uPlaylistParser
import com.aperture.app.data.addon.NuvioJsRunner
import com.aperture.app.data.addon.ProviderFailureReason
import com.aperture.app.data.addon.ReadingCatalogMerger
import com.aperture.app.data.addon.ReadingProviderHomeResult
import com.aperture.app.data.addon.RestEmbedAddonClient
import com.aperture.app.data.addon.StremioEpisodeItem
import com.aperture.app.data.addon.StremioHttpClient
import com.aperture.app.data.addon.StremioMetaDetail
import com.aperture.app.data.addon.addonContentCategoriesFor
import com.aperture.app.data.addon.isStreamCategoryCompatible
import com.aperture.app.data.addon.matchesCategories
import com.aperture.app.data.addon.primaryCategory
import com.aperture.app.data.addon.resolvedContentType
import com.aperture.app.data.addon.resolvedHomeRows
import com.aperture.app.data.addon.sharesCategoryWith
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.download.MediaDownloadManager
import com.aperture.app.data.extension.NativeCatalogItem
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.local.DownloadEntity
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.AddonWatchAttribution
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.preferences.DefaultPlaybackAddonStore
import com.aperture.app.data.preferences.PlaybackDefaultCategory
import com.aperture.app.data.preferences.RememberedReadingChoice
import com.aperture.app.data.preferences.RememberedReadingMatcher
import com.aperture.app.data.preferences.RememberedReadingScope
import com.aperture.app.data.preferences.RememberedReadingStore
import com.aperture.app.data.preferences.RememberedStreamMatcher
import com.aperture.app.data.preferences.RememberedStreamScope
import com.aperture.app.data.preferences.RememberedStreamStore
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.provider.JsReadingBridge
import com.aperture.app.data.provider.PlaybackProviderManager
import com.aperture.app.data.tracker.MdblistClient
import com.aperture.app.data.tracker.SimklClient
import com.aperture.app.data.tracker.TraktClient
import com.aperture.app.ui.navigation.MangaReaderPayload
import com.aperture.app.ui.navigation.NovelReaderPayload
import com.aperture.app.data.remote.MediaApiConfig
import com.aperture.app.data.repository.EpisodeMetadataMatcher
import com.aperture.app.data.repository.EpisodeMetadataRepository
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.MediaRepository
import com.aperture.app.domain.model.CastMember
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.DubTrack
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaDetail
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.PlaybackPreferenceResolver
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentParser
import com.aperture.app.domain.model.StreamSource
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.domain.model.deduplicatedByName
import com.aperture.app.ui.screens.details.DownloadOptionsSheetState
import com.aperture.app.ui.screens.details.EpisodePlaybackHint
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.player.DEFAULT_EMBED_QUALITIES
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.abs

enum class AddonMatchStatus {
    IDLE,
    RESOLVING,
    MATCHED,
    FALLBACK,
}

data class MangaSourceOption(
    val key: String,
    val manifest: AddonManifest,
    val provider: AddonProviderEntry,
    val detail: JsMediaDetail,
) {
    val displayName: String get() = provider.name.ifBlank { manifest.name }
    val chapterCount: Int get() = detail.episodes.size
}

data class AddonBrowserUiState(
    val addonId: String = "",
    val hasLoadedAddons: Boolean = false,
    val addon: InstalledAddon? = null,
    val activeJsProviderId: String = "",
    val isJsCatalog: Boolean = false,
    val useAniListCatalog: Boolean = false,
    val isStremioAddon: Boolean = false,
    val isVirtualAniListCatalog: Boolean = false,
    val isVirtualMdblistCatalog: Boolean = false,
    val isVirtualTraktCatalog: Boolean = false,
    val isVirtualSimklCatalog: Boolean = false,
    val isMangaCatalog: Boolean = false,
    val isInstalling: Boolean = false,
    val installError: String? = null,

    // Native Home/Browse feed
    val isLoadingFeed: Boolean = false,
    val isRefreshing: Boolean = false,
    val isManualRefreshing: Boolean = false,
    val featuredBanners: List<MediaItem> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
    val feedError: String? = null,
    val selectedFilter: String = "All",
    val selectedSort: String = AniListMetadataClient.SORT_POPULAR,
    val isLoadingFilter: Boolean = false,
    val isLoadingMoreFilter: Boolean = false,
    val filteredItems: List<MediaItem> = emptyList(),
    val filterPage: Int = 1,
    val filterHasNextPage: Boolean = false,
    val filterError: String? = null,
    val stremioSelectedGenre: String = "",
    val stremioCatalogGenres: List<String> = emptyList(),
    val stremioFilterSkip: Int = 0,
    val stremioSearchSkip: Int = 0,

    // Search
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val isLoadingMoreSearch: Boolean = false,
    val searchResults: List<MediaItem> = emptyList(),
    val searchPage: Int = 1,
    val searchHasNextPage: Boolean = false,
    val searchError: String? = null,
    val hasSearched: Boolean = false,

    // Native Details view (AniList / Stremio / JS / REST metadata + Addon playback match)
    val selectedItem: MediaItem? = null,
    val selectedAniListMeta: AniListMediaMeta? = null,
    val selectedDetail: AddonSeriesDetail? = null,
    val jsDetail: JsMediaDetail? = null,
    val stremioMeta: StremioMetaDetail? = null,
    val seasons: List<SeasonInfo> = emptyList(),
    val selectedSeason: Int = 1,
    val selectedEpisode: Int = 1,
    val stremioSelectedSeason: Int = 1,
    val episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap(),
    val episodeMetadataByEp: Map<Int, EpisodeMetadata> = emptyMap(),
    val cast: List<CastMember> = emptyList(),
    val dubs: List<DubTrack> = emptyList(),
    val isLoadingEpisodeMeta: Boolean = false,
    val isLoadingDetail: Boolean = false,
    val matchStatus: AddonMatchStatus = AddonMatchStatus.IDLE,
    val preferredLanguage: String = "sub",
    val preferredQuality: String = "auto",
    val availableMangaSources: List<MangaSourceOption> = emptyList(),
    val selectedMangaSourceKey: String = "",
    val availableChapterLanguages: List<String> = emptyList(),
    val selectedChapterLanguage: String = "all",

    // Multi-ecosystem playback sources inspection sheet
    val isResolvingSources: Boolean = false,
    val showSourcesSheet: Boolean = false,
    val sourcesSheetEpisode: Int = 0,
    val availableSourceResults: List<ProviderResolutionResult> = emptyList(),
    val sourcesError: String? = null,

    // Playable streams picker sheet with per-title & global language/quality saving
    val showStreamPickerSheet: Boolean = false,
    val isStreamPickerLoading: Boolean = false,
    val streamPickerItem: MediaItem? = null,
    val streamPickerDetail: AddonSeriesDetail? = null,
    val streamPickerSeason: Int = 0,
    val streamPickerEpisode: Int = 0,
    val streamPickerIsSeries: Boolean = false,
    val streamPickerResults: List<ProviderResolutionResult> = emptyList(),
    val streamPickerError: String? = null,
    val streamPickerHasRemembered: Boolean = false,
    val streamPickerSavedLabel: String = "",
    val streamPickerSavedScope: RememberedStreamScope? = null,

    // Manga & novel sources + language picker sheet with per-title & global saving
    val showReadingPickerSheet: Boolean = false,
    val isReadingPickerLoading: Boolean = false,
    val readingPickerItem: MediaItem? = null,
    val readingPickerChapter: Int = 1,
    val readingPickerIsNovel: Boolean = false,
    val readingPickerSources: List<MangaSourceOption> = emptyList(),
    val readingPickerError: String? = null,
    val readingPickerInitialLanguage: String = "all",
    val readingPickerHasRemembered: Boolean = false,
    val readingPickerSavedLabel: String = "",
    val readingPickerSavedScope: RememberedReadingScope? = null,
    val readingPickerSavedSourceKey: String = "",
    val readingPickerSavedLanguage: String = "",

    // Unified native ExoPlayer (PlayerScreen) launch state
    val isResolvingPlayback: Boolean = false,
    val resolvingEpisode: Int = 0,
    val playbackError: String? = null,
    val fallbackEmbedPayload: EmbedPlaybackPayload? = null,

    // Universal DownloadOptionsSheet & Native Downloads state
    val showDownloadSheet: Boolean = false,
    val isPreparingDownload: Boolean = false,
    val isQueueingDownloads: Boolean = false,
    val downloadSeason: Int = 1,
    val downloadEpisode: Int = 1,
    val downloadSelectedDubId: String = "",
    val downloadAudioLabel: String = "",
    val downloadStreams: List<StreamSource> = emptyList(),
    val downloadSubtitles: List<SubtitleTrack> = emptyList(),
    val downloadError: String? = null,
    val subjectDownloads: List<DownloadEntity> = emptyList(),
    val downloadingEpisode: Int = 0,
    val downloadStatusMessage: String? = null,
    val downloadedEpisodes: Set<Int> = emptySet(),
)

fun AddonBrowserUiState.toDownloadSheetState(): DownloadOptionsSheetState =
    DownloadOptionsSheetState(
        isPreparingDownload = isPreparingDownload,
        isQueueingDownloads = isQueueingDownloads,
        downloadSeason = downloadSeason,
        downloadEpisode = downloadEpisode,
        downloadSelectedDubId = downloadSelectedDubId,
        downloadAudioLabel = downloadAudioLabel,
        downloadStreams = downloadStreams,
        downloadSubtitles = downloadSubtitles,
        downloadError = downloadError,
        episodeMetadataBySeason = episodeMetadataBySeason,
    )

private data class ResolvedNativeEpisode(
    val bestMatch: MediaItem,
    val nativeDetail: MediaDetail?,
    val effectiveSubjectId: String,
    val effectiveSlug: String,
    val resolvedTitle: String,
    val effectiveSeason: Int,
    val effectiveEpisode: Int,
    val totalEpisodes: Int,
    val audioLabel: String,
    val streams: List<StreamSource>,
    val subtitles: List<SubtitleTrack>,
    val skipSegments: List<SkipSegment>,
)

@HiltViewModel
class AddonBrowserViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val addonRepository: AddonRepository,
    private val restEmbedAddonClient: RestEmbedAddonClient,
    private val stremioHttpClient: StremioHttpClient,
    private val aniListMetadataClient: AniListMetadataClient,
    private val mdblistClient: MdblistClient,
    private val traktClient: TraktClient,
    private val simklClient: SimklClient,
    private val mediaRepository: MediaRepository,
    private val episodeMetadataRepository: EpisodeMetadataRepository,
    private val libraryRepository: LibraryRepository,
    private val addonWatchHistoryRepository: AddonWatchHistoryRepository,
    private val defaultPlaybackAddonStore: DefaultPlaybackAddonStore,
    private val rememberedStreamStore: RememberedStreamStore,
    private val rememberedReadingStore: RememberedReadingStore,
    private val providerManager: PlaybackProviderManager,
    private val mediaDownloadManager: MediaDownloadManager,
    private val nuvioJsRunner: NuvioJsRunner,
    private val nativeExtensionManager: NativeExtensionManager,
    private val jsReadingBridge: JsReadingBridge,
    private val extensionBridgeClient: ExtensionBridgeClient,
    private val legadoRuleEngine: LegadoRuleEngine,
    private val okHttpClient: OkHttpClient,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val initialAddonId: String = savedStateHandle.get<String>("addonId").orEmpty()
        .ifBlank { AddonHubConfig.ANIPM_ADDON_ID }

    private val targetAddonId = MutableStateFlow(initialAddonId)

    val addonId: String
        get() = targetAddonId.value

    val playableAddons: StateFlow<List<InstalledAddon>> = addonRepository.addons
        .map { list ->
            list.filter { it.isEnabled && !it.manifest.isDirectRestCatalog }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun getDefaultAddonId(category: PlaybackDefaultCategory): String =
        defaultPlaybackAddonStore.getDefaultAddonId(category)

    suspend fun resolveDefaultAddon(category: PlaybackDefaultCategory): InstalledAddon? =
        defaultPlaybackAddonStore.resolveDefault(category, playableAddons.value)

    fun saveDefaultAddon(category: PlaybackDefaultCategory, addonId: String) {
        viewModelScope.launch {
            defaultPlaybackAddonStore.setDefaultAddon(category, addonId)
        }
    }

    fun clearDefaultAddon(category: PlaybackDefaultCategory) {
        viewModelScope.launch {
            defaultPlaybackAddonStore.clearDefault(category)
        }
    }

    fun switchActiveCatalog(newAddonId: String) {
        loadedFeedForAddonId = ""
        targetAddonId.value = newAddonId
    }

    val sortOptions: List<Pair<String, String>> = AniListMetadataClient.ANIME_SORT_OPTIONS

    fun sortOptionsFor(isManga: Boolean): List<Pair<String, String>> =
        if (isManga) AniListMetadataClient.MANGA_SORT_OPTIONS else AniListMetadataClient.ANIME_SORT_OPTIONS

    private val _uiState = MutableStateFlow(AddonBrowserUiState(addonId = initialAddonId))
    val uiState: StateFlow<AddonBrowserUiState> = _uiState.asStateFlow()

    val installedAddons: StateFlow<List<InstalledAddon>> = addonRepository.addons
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @Volatile
    private var allowNsfwContent: Boolean = false
    @Volatile
    private var preferredSubtitleLang: String = "English"
    @Volatile
    private var preferredMangaLang: String = "en"
    @Volatile
    private var latestAttributions: Map<String, AddonWatchAttribution> = emptyMap()
    private var loadedFeedForAddonId: String? = null
    private var feedLoadJob: Job? = null
    @Volatile
    private var feedLoadGeneration: Long = 0L
    private var downloadedEpisodesJob: Job? = null
    private var detailLoadJob: Job? = null
    private var streamPickerJob: Job? = null
    private var sourcesSheetJob: Job? = null
    private var downloadPrepJob: Job? = null
    private var readingPickerJob: Job? = null
    private var chapterResolveJob: Job? = null
    private var nextChapterPrefetchJob: Job? = null
    private val prefetchedChapterPages = LinkedHashMap<String, List<com.aperture.app.data.provider.ReadingPage>>()
    private var matchedReadingManifest: AddonManifest? = null
    private var matchedReadingProvider: AddonProviderEntry? = null
    private val aniListMetaCache = HashMap<String, AniListMediaMeta>()
    private val m3uEntriesById = ConcurrentHashMap<String, M3uChannelEntry>()

    private val allowNsfwFlow = preferencesRepository.preferences
        .map { it.allowNsfwContent }
        .distinctUntilChanged()

    private val activeResolvedAddonIdFlow = _uiState
        .map { it.addon?.manifest?.id ?: it.addonId }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedLibraryEntry: StateFlow<LibraryItemEntity?> = _uiState
        .map { it.selectedItem?.id.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { sid ->
            if (sid.isBlank()) flowOf(null) else libraryRepository.observeItem(sid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedLatestProgress: StateFlow<WatchProgressEntity?> = _uiState
        .map { state ->
            val sid = state.selectedItem?.id.orEmpty()
            val aid = state.addon?.manifest?.id ?: state.addonId
            sid to aid
        }
        .distinctUntilChanged()
        .flatMapLatest { (sid, aid) ->
            if (sid.isBlank()) {
                flowOf(null)
            } else {
                val embedId = AddonWatchHistoryRepository.embedSubjectId(aid, sid)
                if (embedId == sid) {
                    libraryRepository.observeLatestProgress(sid)
                } else {
                    combine(
                        libraryRepository.observeLatestProgress(sid),
                        libraryRepository.observeLatestProgress(embedId),
                    ) { a, b ->
                        when {
                            a == null -> b
                            b == null -> a
                            a.lastWatchedAtMs >= b.lastWatchedAtMs -> a
                            else -> b
                        }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedEpisodeProgress: StateFlow<List<WatchProgressEntity>> = _uiState
        .map { state ->
            val sid = state.selectedItem?.id.orEmpty()
            val aid = state.addon?.manifest?.id ?: state.addonId
            sid to aid
        }
        .distinctUntilChanged()
        .flatMapLatest { (sid, aid) ->
            if (sid.isBlank()) {
                flowOf(emptyList())
            } else {
                val embedId = AddonWatchHistoryRepository.embedSubjectId(aid, sid)
                if (embedId == sid) {
                    libraryRepository.observeEpisodeProgress(sid)
                } else {
                    combine(
                        libraryRepository.observeEpisodeProgress(sid),
                        libraryRepository.observeEpisodeProgress(embedId),
                    ) { a, b ->
                        (a + b).sortedByDescending { it.lastWatchedAtMs }
                            .distinctBy { "${it.season}:${it.episode}" }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val continueWatching: StateFlow<List<WatchProgressEntity>> = combine(
        libraryRepository.observeContinueWatching(),
        addonWatchHistoryRepository.attributions,
        activeResolvedAddonIdFlow,
        allowNsfwFlow,
    ) { list, attributions, resolvedAddonId, allowNsfw ->
        latestAttributions = attributions
        val addonScoped = list.filter { entry ->
            AddonWatchHistoryRepository.belongsToAddon(
                entry = entry,
                targetAddonId = resolvedAddonId,
                isDirectRestCatalog = false,
                attributions = attributions,
            )
        }
        if (allowNsfw) addonScoped else addonScoped.filter { ContentSafetyFilter.isSafeMetadata(it.title, it.detailPath) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentlyWatched: StateFlow<List<MediaItem>> = combine(
        libraryRepository.observeHistory(),
        addonWatchHistoryRepository.attributions,
        activeResolvedAddonIdFlow,
        allowNsfwFlow,
    ) { list, attributions, resolvedAddonId, allowNsfw ->
        latestAttributions = attributions
        list.filter { entry ->
            AddonWatchHistoryRepository.belongsToAddon(
                entry = entry,
                targetAddonId = resolvedAddonId,
                isDirectRestCatalog = false,
                attributions = attributions,
            )
        }.distinctBy { it.subjectId }.take(15).map { entry ->
            val sourceId = AddonWatchHistoryRepository.resolveSourceItemId(entry.subjectId, attributions)
            MediaItem(
                id = sourceId,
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

    fun openProgressEntry(entry: WatchProgressEntity) {
        val sourceId = AddonWatchHistoryRepository.resolveSourceItemId(entry.subjectId, latestAttributions)
        openItemDetail(
            MediaItem(
                id = sourceId,
                detailPath = entry.detailPath,
                title = entry.title,
                posterUrl = entry.posterUrl,
                backdropUrl = entry.backdropUrl,
                category = MediaCategory.fromSubjectType(entry.categoryValue),
            ),
        )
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
            val matchingSubjectIds = buildSet {
                add(item.id)
                val currentAddonId = _uiState.value.addon?.manifest?.id ?: _uiState.value.addonId
                if (currentAddonId.isNotBlank()) {
                    add(AddonWatchHistoryRepository.embedSubjectId(currentAddonId, item.id))
                }
                latestAttributions.forEach { (subjectId, attr) ->
                    if (attr.sourceItemId == item.id && (currentAddonId.isBlank() || attr.addonId == currentAddonId)) {
                        add(subjectId)
                    }
                }
            }
            val removedAll = mutableListOf<WatchProgressEntity>()
            matchingSubjectIds.forEach { sid ->
                removedAll.addAll(libraryRepository.removeRecentlyWatched(sid))
            }
            onRemoved(removedAll)
        }
    }

    fun restoreProgressEntries(entries: List<WatchProgressEntity>) {
        viewModelScope.launch {
            libraryRepository.restoreProgressEntries(entries)
        }
    }

    val isAniPmTarget: Boolean
        get() {
            val id = targetAddonId.value
            return id == AddonHubConfig.ANIPM_ADDON_ID || id.contains("anipm", ignoreCase = true)
        }

    fun setTargetAddonId(newAddonId: String) {
        val clean = newAddonId.trim()
        if (clean.isEmpty() || clean == targetAddonId.value) return
        loadedFeedForAddonId = null
        downloadedEpisodesJob?.cancel()
        downloadedEpisodesJob = null
        _uiState.update {
            AddonBrowserUiState(
                addonId = clean,
                hasLoadedAddons = it.hasLoadedAddons,
            )
        }
        targetAddonId.value = clean
    }

    fun filterChipsFor(state: AddonBrowserUiState): List<String> {
        val manifest = state.addon?.manifest
        if (manifest != null && manifest.isStremioHttp) {
            val catalogNames = manifest.stremioCatalogs
                .map { it.name.ifBlank { "${it.type.replaceFirstChar { c -> c.uppercase() }} (${it.id})" } }
                .distinct()
            return if (catalogNames.isEmpty()) listOf("All") else listOf("All") + catalogNames
        }
        return filterChipsFor(state.useAniListCatalog, state.isMangaCatalog)
    }

    fun filterChipsFor(useAniList: Boolean, isManga: Boolean = false): List<String> =
        when {
            useAniList && isManga -> AniListMetadataClient.MANGA_GENRE_CHIPS
            useAniList -> AniListMetadataClient.ANIME_GENRE_CHIPS
            else -> listOf("All", "Action", "Fantasy", "Adventure", "Sci-Fi", "Comedy", "Drama", "Romance")
        }

    init {
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.mangaPreferredLanguage }
                .distinctUntilChanged()
                .collect { lang -> preferredMangaLang = lang.trim().lowercase().ifBlank { "en" } }
        }
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { Triple(it.allowNsfwContent, it.preferredQuality, it.subtitleLanguage) }
                .distinctUntilChanged()
                .collect { (allowed, qualityPref, subLang) ->
                    val nsfwChanged = allowNsfwContent != allowed
                    allowNsfwContent = allowed
                    preferredSubtitleLang = subLang.ifBlank { "en" }
                    val normalizedQ = normalizeQualityPref(qualityPref)
                    _uiState.update { state ->
                        if (state.preferredQuality == "auto" && normalizedQ != "auto") {
                            state.copy(preferredQuality = normalizedQ)
                        } else {
                            state
                        }
                    }
                    val currentState = _uiState.value
                    val currentAddon = currentState.addon
                    if (nsfwChanged && currentState.isVirtualAniListCatalog) {
                        aniListMetaCache.clear()
                        val mediaType = if (currentState.isMangaCatalog) AniListMediaType.MANGA else AniListMediaType.ANIME
                        loadVirtualAniListFeed(mediaType = mediaType, forceRefresh = true)
                    } else if (nsfwChanged && currentState.isVirtualMdblistCatalog) {
                        loadVirtualMdblistFeed(forceRefresh = true)
                    } else if (nsfwChanged && currentState.isVirtualTraktCatalog) {
                        loadVirtualTraktFeed(forceRefresh = true)
                    } else if (nsfwChanged && currentState.isVirtualSimklCatalog) {
                        loadVirtualSimklFeed(forceRefresh = true)
                    } else if (nsfwChanged && currentAddon != null && currentAddon.isEnabled) {
                        aniListMetaCache.clear()
                        loadFeed(currentAddon.manifest, forceRefresh = true)
                    }
                }
        }
        viewModelScope.launch {
            combine(targetAddonId, addonRepository.addons) { currentId, list ->
                currentId to list
            }.collect { (currentId, list) ->
                val isVirtualSimkl = AddonHubConfig.isBuiltInSimklCatalog(currentId)
                if (isVirtualSimkl) {
                    _uiState.update {
                        it.copy(
                            addonId = currentId,
                            hasLoadedAddons = true,
                            addon = null,
                            useAniListCatalog = false,
                            isStremioAddon = false,
                            isVirtualAniListCatalog = false,
                            isVirtualMdblistCatalog = false,
                            isVirtualTraktCatalog = false,
                            isVirtualSimklCatalog = true,
                            isMangaCatalog = false,
                        )
                    }
                    if (loadedFeedForAddonId != currentId) {
                        loadedFeedForAddonId = currentId
                        loadVirtualSimklFeed(forceRefresh = false)
                    }
                    return@collect
                }

                val isVirtualTrakt = AddonHubConfig.isBuiltInTraktCatalog(currentId)
                if (isVirtualTrakt) {
                    _uiState.update {
                        it.copy(
                            addonId = currentId,
                            hasLoadedAddons = true,
                            addon = null,
                            useAniListCatalog = false,
                            isStremioAddon = false,
                            isVirtualAniListCatalog = false,
                            isVirtualMdblistCatalog = false,
                            isVirtualTraktCatalog = true,
                            isMangaCatalog = false,
                        )
                    }
                    if (loadedFeedForAddonId != currentId) {
                        loadedFeedForAddonId = currentId
                        loadVirtualTraktFeed(forceRefresh = false)
                    }
                    return@collect
                }

                val isVirtualMdblist = AddonHubConfig.isBuiltInMdblistCatalog(currentId)
                if (isVirtualMdblist) {
                    _uiState.update {
                        it.copy(
                            addonId = currentId,
                            hasLoadedAddons = true,
                            addon = null,
                            useAniListCatalog = false,
                            isStremioAddon = false,
                            isVirtualAniListCatalog = false,
                            isVirtualMdblistCatalog = true,
                            isMangaCatalog = false,
                        )
                    }
                    if (loadedFeedForAddonId != currentId) {
                        loadedFeedForAddonId = currentId
                        loadVirtualMdblistFeed(forceRefresh = false)
                    }
                    return@collect
                }

                val isVirtualAniList = AddonHubConfig.isBuiltInAniListCatalog(currentId)
                if (isVirtualAniList) {
                    val isVirtualManga = currentId == AddonHubConfig.ANILIST_MANGA_CATALOG_ID
                    _uiState.update {
                        it.copy(
                            addonId = currentId,
                            hasLoadedAddons = true,
                            addon = null,
                            useAniListCatalog = true,
                            isStremioAddon = false,
                            isVirtualAniListCatalog = true,
                            isMangaCatalog = isVirtualManga,
                        )
                    }
                    if (loadedFeedForAddonId != currentId) {
                        loadedFeedForAddonId = currentId
                        loadVirtualAniListFeed(
                            mediaType = if (isVirtualManga) AniListMediaType.MANGA else AniListMediaType.ANIME,
                            forceRefresh = false,
                        )
                    }
                    return@collect
                }

                val isAniPm = currentId == AddonHubConfig.ANIPM_ADDON_ID || currentId.contains("anipm", ignoreCase = true)
                val matched = list.firstOrNull { it.manifest.id == currentId }
                    ?: if (isAniPm) {
                        list.firstOrNull {
                            it.manifest.id.contains("anipm", ignoreCase = true) ||
                                it.manifest.name.contains("ani.pm", ignoreCase = true)
                        }
                    } else {
                        null
                    }
                val isStremio = matched?.manifest?.isStremioHttp == true
                val categories = matched?.manifest?.supportedCategories().orEmpty()
                val isManga = AddonContentCategory.MANGA in categories &&
                    AddonContentCategory.ANIME !in categories &&
                    AddonContentCategory.MOVIES_TV !in categories
                val useAniList = matched != null && !isStremio && (AniListMetadataClient.isAnimeAddon(matched.manifest) || isManga)
                _uiState.update {
                    it.copy(
                        addonId = currentId,
                        hasLoadedAddons = true,
                        addon = matched,
                        useAniListCatalog = useAniList,
                        isStremioAddon = isStremio,
                        isVirtualAniListCatalog = false,
                        isMangaCatalog = isManga,
                    )
                }
                if (matched != null && matched.isEnabled && loadedFeedForAddonId != matched.manifest.id) {
                    loadedFeedForAddonId = matched.manifest.id
                    loadFeed(matched.manifest, forceRefresh = false)
                } else if (matched == null || !matched.isEnabled) {
                    loadedFeedForAddonId = null
                }
            }
        }
    }

    fun enableAddon() {
        val currentId = _uiState.value.addon?.manifest?.id ?: return
        viewModelScope.launch {
            addonRepository.setAddonEnabled(currentId, true)
        }
    }

    fun setProviderEnabled(addonId: String, providerId: String, enabled: Boolean) {
        viewModelScope.launch {
            addonRepository.setProviderEnabled(addonId, providerId, enabled)
        }
    }

    fun selectJsProvider(providerId: String) {
        val state = _uiState.value
        val manifest = state.addon?.manifest ?: return
        if (!manifest.isProviderRepo) return
        val clean = providerId.trim()
        if (clean.isEmpty() || clean == state.activeJsProviderId) return
        _uiState.update {
            it.copy(
                activeJsProviderId = clean,
                featuredBanners = emptyList(),
                sections = emptyList(),
                feedError = null,
                searchResults = emptyList(),
                hasSearched = false,
            )
        }
        loadFeed(manifest, forceRefresh = true)
    }

    private fun pickActiveJsProvider(manifest: AddonManifest, preferredId: String = _uiState.value.activeJsProviderId): AddonProviderEntry? {
        val eligible = manifest.resolvedProviders.filter { entry ->
            entry.isEnabled && (
                entry.format.equals("js", ignoreCase = true) ||
                    entry.scriptFormat in setOf("zangetsu", "sora", "seanime", "lnreader")
                )
        }
        if (eligible.isEmpty()) return null
        return eligible.firstOrNull { it.id == preferredId }
            ?: eligible.firstOrNull { it.scriptFormat in setOf("zangetsu", "sora", "seanime", "lnreader") }
            ?: eligible.first()
    }

    private fun encodeJsDetailPath(addonId: String, providerId: String, rawUrl: String): String =
        "js::$addonId::$providerId::$rawUrl"

    private fun decodeJsDetailPath(detailPath: String): Triple<String, String, String>? {
        val prefix = when {
            detailPath.startsWith("js::") -> "js::"
            detailPath.startsWith("cs3::") -> "cs3::"
            else -> return null
        }
        val rest = detailPath.removePrefix(prefix)
        val firstSep = rest.indexOf("::")
        if (firstSep <= 0) return null
        val addonId = rest.substring(0, firstSep)
        val afterAddon = rest.substring(firstSep + 2)
        val secondSep = afterAddon.indexOf("::")
        if (secondSep <= 0) return null
        val providerId = afterAddon.substring(0, secondSep)
        val rawUrl = afterAddon.substring(secondSep + 2)
        if (rawUrl.isBlank()) return null
        return Triple(addonId, providerId, rawUrl)
    }

    private fun pickActiveCs3Provider(
        manifest: AddonManifest,
        preferredId: String = _uiState.value.activeJsProviderId,
    ): AddonProviderEntry? {
        val eligible = manifest.resolvedProviders.filter { entry ->
            entry.isEnabled &&
                entry.format.equals("cs3", ignoreCase = true) &&
                nativeExtensionManager.hasExecutableExtension(manifest.id, entry.id)
        }
        if (eligible.isEmpty()) return null
        return eligible.firstOrNull { it.id == preferredId } ?: eligible.first()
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
            releaseYear = year?.toString().orEmpty(),
            rating = rating,
            category = category,
        )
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
            detailPath = encodeJsDetailPath(manifest.id, provider.id, url),
            title = title,
            posterUrl = cover,
            backdropUrl = cover,
            description = description,
            category = category,
        )
    }

    /** Triggered exclusively by a user pull-to-refresh gesture. */
    fun manualRefreshFeed() {
        if (_uiState.value.isManualRefreshing) return
        _uiState.update { it.copy(isManualRefreshing = true) }
        val job = startRefreshJob()
        if (job == null) {
            _uiState.update { it.copy(isManualRefreshing = false) }
            return
        }
        job.invokeOnCompletion {
            _uiState.update { it.copy(isManualRefreshing = false) }
        }
    }

    fun refreshFeed() {
        startRefreshJob()
    }

    private fun startRefreshJob(): kotlinx.coroutines.Job? {
        val state = _uiState.value
        if (state.isVirtualMdblistCatalog) {
            return loadVirtualMdblistFeed(forceRefresh = true)
        }
        if (state.isVirtualTraktCatalog) {
            return loadVirtualTraktFeed(forceRefresh = true)
        }
        if (state.isVirtualSimklCatalog) {
            return loadVirtualSimklFeed(forceRefresh = true)
        }
        if (state.isVirtualAniListCatalog) {
            val mediaType = if (state.isMangaCatalog) AniListMediaType.MANGA else AniListMediaType.ANIME
            return loadVirtualAniListFeed(mediaType = mediaType, forceRefresh = true)
        }
        val manifest = state.addon?.manifest ?: return null
        return loadFeed(manifest, forceRefresh = true)
    }

    private inline fun updateFeedState(
        requestGen: Long,
        transform: (AddonBrowserUiState) -> AddonBrowserUiState,
    ) {
        if (requestGen != feedLoadGeneration) return
        _uiState.update(transform)
    }

    private fun loadVirtualSimklFeed(forceRefresh: Boolean): kotlinx.coroutines.Job {
        feedLoadJob?.cancel()
        val requestGen = ++feedLoadGeneration
        val job = viewModelScope.launch {
            updateFeedState(requestGen) {
                it.copy(
                    useAniListCatalog = false,
                    isStremioAddon = false,
                    isVirtualAniListCatalog = false,
                    isVirtualMdblistCatalog = false,
                    isVirtualTraktCatalog = false,
                    isVirtualSimklCatalog = true,
                    isMangaCatalog = false,
                    isLoadingFeed = !forceRefresh && it.sections.isEmpty(),
                    isRefreshing = forceRefresh,
                    feedError = null,
                )
            }
            simklClient.fetchHomeFeed()
                .onSuccess { (banners, sections) ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = banners,
                            sections = sections,
                            feedError = null,
                        )
                    }
                }
                .onFailure { err ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            feedError = err.message ?: "Unable to load SIMKL feed.",
                        )
                    }
                }
        }
        feedLoadJob = job
        return job
    }

    private fun loadVirtualTraktFeed(forceRefresh: Boolean): kotlinx.coroutines.Job {
        feedLoadJob?.cancel()
        val requestGen = ++feedLoadGeneration
        val job = viewModelScope.launch {
            updateFeedState(requestGen) {
                it.copy(
                    useAniListCatalog = false,
                    isStremioAddon = false,
                    isVirtualAniListCatalog = false,
                    isVirtualMdblistCatalog = false,
                    isVirtualTraktCatalog = true,
                    isMangaCatalog = false,
                    isLoadingFeed = !forceRefresh && it.sections.isEmpty(),
                    isRefreshing = forceRefresh,
                    feedError = null,
                )
            }
            traktClient.fetchHomeFeed()
                .onSuccess { (banners, sections) ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = banners,
                            sections = sections,
                            feedError = null,
                        )
                    }
                }
                .onFailure { err ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            feedError = err.message ?: "Unable to load Trakt feed.",
                        )
                    }
                }
        }
        feedLoadJob = job
        return job
    }

    private fun loadVirtualMdblistFeed(forceRefresh: Boolean): kotlinx.coroutines.Job {
        feedLoadJob?.cancel()
        val requestGen = ++feedLoadGeneration
        val job = viewModelScope.launch {
            updateFeedState(requestGen) {
                it.copy(
                    useAniListCatalog = false,
                    isStremioAddon = false,
                    isVirtualAniListCatalog = false,
                    isVirtualMdblistCatalog = true,
                    isMangaCatalog = false,
                    isLoadingFeed = !forceRefresh && it.sections.isEmpty(),
                    isRefreshing = forceRefresh,
                    feedError = null,
                )
            }
            mdblistClient.fetchHomeFeed()
                .onSuccess { (banners, sections) ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = banners,
                            sections = sections,
                            feedError = null,
                        )
                    }
                }
                .onFailure { err ->
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            feedError = err.message ?: "Unable to load MDBList feed.",
                        )
                    }
                }
        }
        feedLoadJob = job
        return job
    }

    private fun loadVirtualAniListFeed(mediaType: AniListMediaType, forceRefresh: Boolean): kotlinx.coroutines.Job {
        feedLoadJob?.cancel()
        val requestGen = ++feedLoadGeneration
        val job = viewModelScope.launch {
            updateFeedState(requestGen) {
                it.copy(
                    useAniListCatalog = true,
                    isStremioAddon = false,
                    isVirtualAniListCatalog = true,
                    isMangaCatalog = mediaType == AniListMediaType.MANGA,
                    isLoadingFeed = !forceRefresh && it.sections.isEmpty(),
                    isRefreshing = forceRefresh,
                    feedError = null,
                )
            }
            val feed = aniListMetadataClient.fetchHomeFeed(
                mediaType = mediaType,
                allowNsfwContent = allowNsfwContent,
            )
            if (requestGen != feedLoadGeneration) return@launch
            if (feed.metaById.isNotEmpty()) {
                aniListMetaCache.putAll(feed.metaById)
            }
            updateFeedState(requestGen) {
                it.copy(
                    isLoadingFeed = false,
                    isRefreshing = false,
                    featuredBanners = feed.banners,
                    sections = feed.sections,
                    feedError = feed.error,
                )
            }
        }
        feedLoadJob = job
        return job
    }

    private fun loadFeed(manifest: AddonManifest, forceRefresh: Boolean): kotlinx.coroutines.Job {
        feedLoadJob?.cancel()
        val requestGen = ++feedLoadGeneration
        val isStremio = manifest.isStremioHttp
        val categories = manifest.supportedCategories()
        val isManga = AddonContentCategory.MANGA in categories &&
            AddonContentCategory.ANIME !in categories &&
            AddonContentCategory.MOVIES_TV !in categories
        val useAniList = !isStremio && (AniListMetadataClient.isAnimeAddon(manifest) || isManga)
        val aniListType = if (isManga) AniListMediaType.MANGA else AniListMediaType.ANIME
        val job = viewModelScope.launch {
            updateFeedState(requestGen) {
                it.copy(
                    useAniListCatalog = useAniList,
                    isStremioAddon = isStremio,
                    isMangaCatalog = isManga,
                    isLoadingFeed = !forceRefresh && it.sections.isEmpty(),
                    isRefreshing = forceRefresh,
                    feedError = null,
                )
            }

            val safe = allowNsfwContent
            if (manifest.isIptvM3u) {
                val (banners, sections, errMsg) = loadM3uFeed(manifest, forceRefresh = forceRefresh)
                updateFeedState(requestGen) {
                    it.copy(
                        useAniListCatalog = false,
                        isStremioAddon = false,
                        isJsCatalog = false,
                        isLoadingFeed = false,
                        isRefreshing = false,
                        featuredBanners = banners,
                        sections = sections,
                        feedError = errMsg,
                    )
                }
                return@launch
            }
            if (isStremio) {
                if (manifest.stremioCatalogs.isEmpty()) {
                    // Stream-only Stremio addon: fall back strictly within the same content category.
                    val fallbackCatalog = addonRepository.getEnabledAddons()
                        .firstOrNull {
                            it.manifest.id != manifest.id &&
                                it.manifest.isStremioHttp &&
                                isStreamCategoryCompatible(categories, it.manifest.supportedCategories()) &&
                                it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(categories) }
                        }
                    if (fallbackCatalog != null) {
                        val (banners, sections) = runCatching {
                            stremioHttpClient.fetchHomeFeed(
                                manifest = fallbackCatalog.manifest,
                                allowNsfwContent = safe,
                                allowedCategories = categories,
                            )
                        }.getOrDefault(emptyList<MediaItem>() to emptyList())
                        if (sections.isNotEmpty()) {
                            updateFeedState(requestGen) {
                                it.copy(
                                    isLoadingFeed = false,
                                    isRefreshing = false,
                                    featuredBanners = banners,
                                    sections = sections,
                                    feedError = null,
                                )
                            }
                            return@launch
                        }
                    }
                    val allowAniListFallback = AddonContentCategory.ANIME in categories ||
                        AddonContentCategory.MANGA in categories
                    if (allowAniListFallback) {
                        val aniFeed = aniListMetadataClient.fetchHomeFeed(
                            mediaType = aniListType,
                            allowNsfwContent = safe,
                        )
                        if (aniFeed.sections.isNotEmpty()) {
                            aniListMetaCache.putAll(aniFeed.metaById)
                            updateFeedState(requestGen) {
                                it.copy(
                                    useAniListCatalog = true,
                                    isLoadingFeed = false,
                                    isRefreshing = false,
                                    featuredBanners = aniFeed.banners,
                                    sections = aniFeed.sections,
                                    feedError = null,
                                )
                            }
                            return@launch
                        }
                    }
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = emptyList(),
                            sections = emptyList(),
                            feedError = "${manifest.name} (${manifest.resolvedEcosystem.displayName}) is a stream provider addon. Switch to a catalog addon on Home—${manifest.name} supplies streams automatically when you play titles.",
                        )
                    }
                    return@launch
                }
                if (manifest.stremioConfigurationRequired) {
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = emptyList(),
                            sections = emptyList(),
                            feedError = "${manifest.name} requires configuration. Reinstall it using your configured manifest URL from the addon's setup page.",
                        )
                    }
                    return@launch
                }
                val (banners, sections) = runCatching {
                    stremioHttpClient.fetchHomeFeed(manifest, allowNsfwContent = safe)
                }.getOrDefault(emptyList<MediaItem>() to emptyList())
                updateFeedState(requestGen) {
                    it.copy(
                        isLoadingFeed = false,
                        isRefreshing = false,
                        featuredBanners = banners,
                        sections = sections,
                        feedError = if (sections.isEmpty()) {
                            "No titles returned by ${manifest.name}. Check your connection or pull to retry."
                        } else null,
                    )
                }
                return@launch
            }

            if (manifest.isProviderRepo) {
                val activeCs3Prov = pickActiveCs3Provider(manifest)
                val activeJsProv = pickActiveJsProvider(manifest)
                if (activeJsProv == null && activeCs3Prov != null) {
                    val homeRes = nativeExtensionManager.getHomePage(manifest.id, activeCs3Prov.id)
                    val cs3Sections = homeRes.getOrDefault(emptyList()).mapNotNull { sec ->
                        val mapped = sanitize(sec.items.map { it.toMediaItem(manifest, activeCs3Prov) }, safe)
                        if (mapped.isEmpty()) null else HomeSection(sec.name, mapped)
                    }
                    if (cs3Sections.isNotEmpty()) {
                        val banners = cs3Sections.flatMap { it.items }
                            .distinctBy { it.id }
                            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
                            .take(5)
                        updateFeedState(requestGen) {
                            it.copy(
                                isLoadingFeed = false,
                                isRefreshing = false,
                                isJsCatalog = true,
                                useAniListCatalog = false,
                                activeJsProviderId = activeCs3Prov.id,
                                featuredBanners = banners,
                                sections = cs3Sections,
                                feedError = null,
                            )
                        }
                        return@launch
                    } else {
                        updateFeedState(requestGen) {
                            it.copy(
                                isLoadingFeed = false,
                                isRefreshing = false,
                                isJsCatalog = true,
                                useAniListCatalog = false,
                                activeJsProviderId = activeCs3Prov.id,
                                feedError = if (homeRes.isFailure) {
                                    "${activeCs3Prov.name}: ${homeRes.exceptionOrNull()?.message ?: "Could not load catalog."}"
                                } else {
                                    "${activeCs3Prov.name} does not provide a homepage catalog. Use Search to browse titles."
                                },
                            )
                        }
                        return@launch
                    }
                }
                val targetReadingType = (activeJsProv?.resolvedContentType(manifest) ?: manifest.resolvedContentType())
                    .takeIf { it == "manga" || it == "novel" }
                if (targetReadingType != null) {
                    val readingProviders = addonRepository.getEnabledAddons().flatMap { installed ->
                        installed.manifest.resolvedProviders
                            .filter {
                                it.isEnabled &&
                                    it.resolvedContentType(installed.manifest) == targetReadingType &&
                                    (it.format.equals("js", ignoreCase = true) ||
                                        it.scriptFormat in setOf("lnreader", "nuvio", "sora", "seanime", "zangetsu"))
                            }
                            .map { installed.manifest to it }
                    }
                    if (readingProviders.isEmpty()) {
                        updateFeedState(requestGen) {
                            it.copy(
                                isLoadingFeed = false,
                                isRefreshing = false,
                                isJsCatalog = true,
                                useAniListCatalog = false,
                                featuredBanners = emptyList(),
                                sections = emptyList(),
                                feedError = ReadingCatalogMerger.emptyStateMessage(
                                    categoryLabel = targetReadingType,
                                    hasInstalledProvider = false,
                                ),
                            )
                        }
                        return@launch
                    }
                    val settled = coroutineScope {
                        readingProviders.map { (pManifest, prov) ->
                            async {
                                val startMs = System.currentTimeMillis()
                                val res = runCatching {
                                    if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                                        extensionBridgeClient.fetchBridgeHomeSections(prov)
                                    } else {
                                        nuvioJsRunner.fetchJsHomeSections(pManifest, prov)
                                    }
                                }.getOrElse { Result.failure(it) }
                                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                                val secList = res.getOrNull().orEmpty()
                                if (res.isSuccess && secList.any { it.items.isNotEmpty() }) {
                                    addonRepository.recordProviderSuccess(pManifest.id, prov.id, latencyMs)
                                } else {
                                    val status = res.exceptionOrNull()?.message ?: "EMPTY_CATALOG"
                                    addonRepository.recordProviderFailureAndAutoDisable(
                                        addonId = pManifest.id,
                                        providerId = prov.id,
                                        url = prov.sourceUrl.ifBlank { pManifest.baseUrl },
                                        status = status,
                                        reason = ProviderFailureReason.NETWORK_ERROR,
                                    )
                                }
                                ReadingProviderHomeResult(
                                    providerKey = "${pManifest.id}:${prov.id}",
                                    providerName = prov.name,
                                    homeRows = pManifest.resolvedHomeRows(prov),
                                    sectionsResult = res,
                                    itemsBySection = { sec -> sanitize(sec.items.map { it.toMediaItem(pManifest, prov) }, safe) },
                                    itemUrlKey = { item -> decodeJsDetailPath(item.detailPath)?.third ?: item.id },
                                )
                            }
                        }.awaitAll()
                    }
                    val mergedHome = ReadingCatalogMerger.mergeHomeRows(settled)
                    val banners = mergedHome.sections.flatMap { it.items }
                        .distinctBy { decodeJsDetailPath(it.detailPath)?.third ?: it.id }
                        .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
                        .take(5)
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            isJsCatalog = true,
                            useAniListCatalog = false,
                            isMangaCatalog = targetReadingType == "manga",
                            activeJsProviderId = activeJsProv?.id.orEmpty(),
                            featuredBanners = banners,
                            sections = mergedHome.sections,
                            feedError = if (mergedHome.sections.isEmpty()) {
                                ReadingCatalogMerger.emptyStateMessage(
                                    categoryLabel = targetReadingType,
                                    hasInstalledProvider = true,
                                    errors = mergedHome.errors,
                                )
                            } else null,
                        )
                    }
                    return@launch
                }

                val shouldTryJsHome = activeJsProv != null && activeJsProv.scriptFormat != "nuvio"
                var jsHomeError: String? = null
                if (shouldTryJsHome && activeJsProv != null) {
                    updateFeedState(requestGen) { it.copy(activeJsProviderId = activeJsProv.id, isJsCatalog = true) }
                    val startMs = System.currentTimeMillis()
                    val jsResult = if (ExtensionBridgeContract.isBridgeProvider(activeJsProv)) {
                        extensionBridgeClient.fetchBridgeHomeSections(activeJsProv)
                    } else {
                        nuvioJsRunner.fetchJsHomeSections(manifest, activeJsProv)
                    }
                    val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    jsHomeError = jsResult.exceptionOrNull()?.message
                    val jsSections = jsResult.getOrDefault(emptyList())
                        .mapNotNull { sec ->
                            val mapped = sanitize(sec.items.map { it.toMediaItem(manifest, activeJsProv) }, safe)
                            if (mapped.isEmpty()) null else HomeSection(sec.title, mapped)
                        }
                    if (jsSections.isNotEmpty()) {
                        addonRepository.recordProviderSuccess(manifest.id, activeJsProv.id, latencyMs)
                        val banners = jsSections.flatMap { it.items }
                            .distinctBy { it.id }
                            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
                            .take(5)
                        updateFeedState(requestGen) {
                            it.copy(
                                isLoadingFeed = false,
                                isRefreshing = false,
                                isJsCatalog = true,
                                useAniListCatalog = false,
                                featuredBanners = banners,
                                sections = jsSections,
                                feedError = null,
                            )
                        }
                        return@launch
                    }
                    addonRepository.recordProviderFailureAndAutoDisable(
                        addonId = manifest.id,
                        providerId = activeJsProv.id,
                        url = activeJsProv.sourceUrl.ifBlank { manifest.baseUrl },
                        status = jsHomeError ?: "EMPTY_CATALOG",
                        reason = ProviderFailureReason.NETWORK_ERROR,
                    )
                    if (jsHomeError == null) {
                        jsHomeError = "${activeJsProv.name} returned an empty catalog."
                    }
                }
                val targetPrimary = activeJsProv?.primaryCategory(manifest)
                    ?: manifest.primaryCategory()
                    ?: categories.primaryCategory()
                val targetCategories = targetPrimary?.let(::setOf) ?: categories
                val isMangaTarget = targetPrimary == AddonContentCategory.MANGA
                val isSportsOnly = targetPrimary == AddonContentCategory.SPORTS || targetPrimary == AddonContentCategory.LIVE

                // Strict isolation: when the active JS provider has its own catalog, never fall back
                // to a different provider or another addon if it fails or returns empty.
                if (shouldTryJsHome && activeJsProv != null) {
                    val categoryWord = targetPrimary?.shortLabel?.lowercase() ?: "catalog"
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = emptyList(),
                            sections = emptyList(),
                            feedError = "${activeJsProv.name} failed to load $categoryWord catalog: ${jsHomeError ?: "empty catalog."}",
                        )
                    }
                    return@launch
                }

                if (isMangaTarget) {
                    val feed = aniListMetadataClient.fetchHomeFeed(
                        mediaType = AniListMediaType.MANGA,
                        allowNsfwContent = safe,
                    )
                    if (feed.sections.isNotEmpty()) {
                        aniListMetaCache.putAll(feed.metaById)
                        updateFeedState(requestGen) {
                            it.copy(
                                useAniListCatalog = true,
                                isLoadingFeed = false,
                                isRefreshing = false,
                                featuredBanners = feed.banners,
                                sections = feed.sections,
                                feedError = null,
                            )
                        }
                        return@launch
                    }
                }
                val otherCatalogAddon = addonRepository.getEnabledAddons()
                    .firstOrNull {
                        it.manifest.id != manifest.id &&
                            it.manifest.isStremioHttp &&
                            isStreamCategoryCompatible(targetCategories, it.manifest.supportedCategories()) &&
                            it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(targetCategories) }
                    }
                if (otherCatalogAddon != null) {
                    val (banners, sections) = runCatching {
                        stremioHttpClient.fetchHomeFeed(
                            manifest = otherCatalogAddon.manifest,
                            allowNsfwContent = safe,
                            allowedCategories = targetCategories,
                        )
                    }.getOrDefault(emptyList<MediaItem>() to emptyList())
                    if (sections.isNotEmpty()) {
                        updateFeedState(requestGen) {
                            it.copy(
                                isLoadingFeed = false,
                                isRefreshing = false,
                                featuredBanners = banners,
                                sections = sections,
                                feedError = null,
                            )
                        }
                        return@launch
                    }
                }
                val hasAnyNonJsDescriptors = manifest.resolvedProviders.any { p ->
                    val fmt = p.format.lowercase()
                    fmt in setOf("cs3", "apk", "mangayomi", "legado")
                }
                val isAnimeFocused = targetPrimary == AddonContentCategory.ANIME
                if (isAnimeFocused || (targetPrimary != AddonContentCategory.SPORTS && targetPrimary != AddonContentCategory.LIVE && targetPrimary != AddonContentCategory.MOVIES_TV && hasAnyNonJsDescriptors && jsHomeError == null)) {
                    val fallbackType = if (isMangaTarget) AniListMediaType.MANGA else AniListMediaType.ANIME
                    val feed = aniListMetadataClient.fetchHomeFeed(
                        mediaType = fallbackType,
                        allowNsfwContent = safe,
                    )
                    if (feed.sections.isNotEmpty()) {
                        aniListMetaCache.putAll(feed.metaById)
                        updateFeedState(requestGen) {
                            it.copy(
                                useAniListCatalog = true,
                                isLoadingFeed = false,
                                isRefreshing = false,
                                featuredBanners = feed.banners,
                                sections = feed.sections,
                                feedError = null,
                            )
                        }
                        return@launch
                    }
                }
                val enabledProviderCount = manifest.resolvedProviders.count { it.isEnabled }
                val totalProviderCount = manifest.resolvedProviders.size
                val categoryWord = targetCategories.firstOrNull()?.shortLabel?.lowercase() ?: "catalog"
                updateFeedState(requestGen) {
                    it.copy(
                        isLoadingFeed = false,
                        isRefreshing = false,
                        featuredBanners = emptyList(),
                        sections = emptyList(),
                        feedError = when {
                            !jsHomeError.isNullOrBlank() -> "${manifest.name} failed to load $categoryWord catalog: $jsHomeError"
                            hasAnyNonJsDescriptors -> "${manifest.name}: $enabledProviderCount/$totalProviderCount extension descriptors loaded. Install a compatible $categoryWord addon to browse and stream directly."
                            else -> "${manifest.name} (${manifest.resolvedEcosystem.displayName}) has $enabledProviderCount/$totalProviderCount providers active in the addon bar. No other enabled $categoryWord catalog addon is available."
                        },
                    )
                }
                return@launch
            }

            if (useAniList) {
                val feed = aniListMetadataClient.fetchHomeFeed(
                    mediaType = aniListType,
                    allowNsfwContent = safe,
                )
                if (feed.sections.isNotEmpty()) {
                    aniListMetaCache.putAll(feed.metaById)
                    updateFeedState(requestGen) {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshing = false,
                            featuredBanners = feed.banners,
                            sections = feed.sections,
                            feedError = null,
                        )
                    }
                    return@launch
                }
                // Fall back to addon REST endpoints only if AniList is completely unreachable
            }

            loadLegacyAddonFeed(manifest, safe, requestGen)
        }
        feedLoadJob = job
        return job
    }

    private suspend fun loadLegacyAddonFeed(manifest: AddonManifest, safe: Boolean, requestGen: Long) {
        val sections = mutableListOf<HomeSection>()
        val ep = manifest.endpoints
        val hasDedicatedFeeds = listOf(ep.trendingPath, ep.popularPath, ep.latestPath, ep.homePath)
            .any { it.isNotBlank() }

        runCatching {
            coroutineScope {
                if (hasDedicatedFeeds) {
                    val trendingJob = async {
                        if (ep.trendingPath.isNotBlank()) {
                            restEmbedAddonClient.fetchFeedList(manifest, ep.trendingPath, allowNsfwContent = safe)
                        } else emptyList()
                    }
                    val popularJob = async {
                        if (ep.popularPath.isNotBlank()) {
                            restEmbedAddonClient.fetchFeedList(manifest, ep.popularPath, allowNsfwContent = safe)
                        } else emptyList()
                    }
                    val latestJob = async {
                        if (ep.latestPath.isNotBlank()) {
                            restEmbedAddonClient.fetchFeedList(manifest, ep.latestPath, allowNsfwContent = safe)
                        } else emptyList()
                    }
                    val homeJob = async {
                        if (ep.homePath.isNotBlank()) {
                            restEmbedAddonClient.fetchFeedList(manifest, ep.homePath, allowNsfwContent = safe)
                        } else emptyList()
                    }

                    val trending = sanitize(trendingJob.await(), safe)
                    val popular = sanitize(popularJob.await(), safe)
                    val latest = sanitize(latestJob.await(), safe)
                    val home = sanitize(homeJob.await(), safe)

                    if (trending.isNotEmpty()) sections.add(HomeSection("Trending Now", trending))
                    if (popular.isNotEmpty()) sections.add(HomeSection("Popular Anime", popular))
                    if (latest.isNotEmpty()) sections.add(HomeSection("New Releases", latest))
                    if (home.isNotEmpty()) sections.add(HomeSection("Featured", home))
                }

                if (sections.isEmpty() && ep.searchPath.isNotBlank()) {
                    val curatedRows = listOf(
                        "Trending Now" to "frieren",
                        "Popular Series" to "one",
                        "Action Favorites" to "demon",
                        "Top Classics" to "naruto",
                    )
                    val results = curatedRows.map { (title, query) ->
                        title to async {
                            restEmbedAddonClient.searchTitles(
                                manifest = manifest,
                                query = query,
                                limit = 16,
                                allowNsfwContent = safe,
                            )
                        }
                    }
                    results.forEach { (title, deferred) ->
                        val items = sanitize(deferred.await(), safe)
                        if (items.isNotEmpty()) sections.add(HomeSection(title, items))
                    }
                }
            }
        }

        val allItems = sections.flatMap { it.items }.distinctBy { it.id }
        val banners = allItems
            .filter { it.backdropUrl.isNotBlank() || it.posterUrl.isNotBlank() }
            .take(5)

        updateFeedState(requestGen) {
            it.copy(
                isLoadingFeed = false,
                isRefreshing = false,
                featuredBanners = banners,
                sections = sections,
                feedError = if (sections.isEmpty()) {
                    "No titles loaded right now. Check your connection or pull to retry."
                } else null,
            )
        }
    }

    fun selectFilter(chip: String) {
        if (chip == "All") {
            _uiState.update {
                it.copy(
                    selectedFilter = "All",
                    isLoadingFilter = false,
                    isLoadingMoreFilter = false,
                    filteredItems = emptyList(),
                    filterPage = 1,
                    filterHasNextPage = false,
                    filterError = null,
                    stremioSelectedGenre = "",
                    stremioCatalogGenres = emptyList(),
                    stremioFilterSkip = 0,
                )
            }
            return
        }
        loadFilterPage(chip = chip, sort = _uiState.value.selectedSort, page = 1, append = false, stremioGenre = "")
    }

    fun selectStremioGenre(genre: String) {
        val currentChip = _uiState.value.selectedFilter
        if (currentChip == "All") return
        loadFilterPage(
            chip = currentChip,
            sort = _uiState.value.selectedSort,
            page = 1,
            append = false,
            stremioGenre = genre,
        )
    }

    fun selectSort(sort: String) {
        val currentChip = _uiState.value.selectedFilter
        if (currentChip == "All") {
            val allChip = if (_uiState.value.isMangaCatalog) "All Manga" else "All Anime"
            loadFilterPage(chip = allChip, sort = sort, page = 1, append = false)
        } else {
            loadFilterPage(chip = currentChip, sort = sort, page = 1, append = false)
        }
    }

    fun loadMoreFilterItems() {
        val state = _uiState.value
        if ((!state.useAniListCatalog && !state.isStremioAddon) || !state.filterHasNextPage || state.isLoadingFilter || state.isLoadingMoreFilter) return
        loadFilterPage(
            chip = state.selectedFilter,
            sort = state.selectedSort,
            page = state.filterPage + 1,
            append = true,
            stremioGenre = state.stremioSelectedGenre,
        )
    }

    private fun loadFilterPage(
        chip: String,
        sort: String,
        page: Int,
        append: Boolean,
        stremioGenre: String = _uiState.value.stremioSelectedGenre,
    ) {
        val stateSnap = _uiState.value
        val manifest = stateSnap.addon?.manifest
        if (manifest == null && !stateSnap.isVirtualAniListCatalog) return
        val useAniList = stateSnap.useAniListCatalog
        val mediaType = if (stateSnap.isMangaCatalog) AniListMediaType.MANGA else AniListMediaType.ANIME
        val safe = allowNsfwContent

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedFilter = chip,
                    selectedSort = sort,
                    isLoadingFilter = !append,
                    isLoadingMoreFilter = append,
                    filteredItems = if (append) it.filteredItems else emptyList(),
                    filterError = null,
                )
            }

            if (manifest != null && manifest.isStremioHttp) {
                val matchingCatalog = manifest.stremioCatalogs.firstOrNull { cat ->
                    val label = cat.name.ifBlank { "${cat.type.replaceFirstChar { c -> c.uppercase() }} (${cat.id})" }
                    label.equals(chip, ignoreCase = true) || cat.id.equals(chip, ignoreCase = true)
                } ?: manifest.stremioCatalogs.firstOrNull()
                val catalogGenres = if (matchingCatalog != null && matchingCatalog.supportsGenre) {
                    matchingCatalog.genres
                } else {
                    emptyList()
                }
                val resolvedGenre = when {
                    matchingCatalog == null -> ""
                    stremioGenre.isNotBlank() && stremioGenre in catalogGenres -> stremioGenre
                    matchingCatalog.requiresGenre -> catalogGenres.firstOrNull().orEmpty()
                    else -> ""
                }
                val requestSkip = if (append) stateSnap.stremioFilterSkip else 0
                val fetched = if (matchingCatalog != null) {
                    runCatching {
                        stremioHttpClient.fetchCatalog(
                            manifest = manifest,
                            catalog = matchingCatalog,
                            searchQuery = null,
                            genre = resolvedGenre.takeIf { it.isNotBlank() },
                            skip = requestSkip.takeIf { it > 0 },
                            allowNsfwContent = safe,
                        )
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val sanitized = sanitize(fetched, safe)
                val current = _uiState.value
                if (current.selectedFilter == chip) {
                    val merged = if (append) {
                        (current.filteredItems + sanitized).distinctBy { "${it.detailPath}:${it.id}" }
                    } else {
                        sanitized
                    }
                    val nextSkip = requestSkip + sanitized.size
                    _uiState.update {
                        it.copy(
                            isLoadingFilter = false,
                            isLoadingMoreFilter = false,
                            filteredItems = merged,
                            filterPage = page,
                            stremioSelectedGenre = resolvedGenre,
                            stremioCatalogGenres = catalogGenres,
                            stremioFilterSkip = nextSkip,
                            filterHasNextPage = (matchingCatalog?.supportsSkip == true) && sanitized.isNotEmpty() &&
                                (!append || merged.size > current.filteredItems.size),
                            filterError = if (merged.isEmpty()) "No titles returned for $chip." else null,
                        )
                    }
                }
            } else if (useAniList) {
                val res = if (chip == "All Anime" || chip == "All Manga") {
                    aniListMetadataClient.fetchAllPage(
                        mediaType = mediaType,
                        page = page,
                        perPage = 30,
                        sort = sort,
                        allowNsfwContent = safe,
                    )
                } else {
                    aniListMetadataClient.browseByGenre(
                        genre = chip,
                        page = page,
                        perPage = 30,
                        sort = sort,
                        allowNsfwContent = safe,
                        mediaType = mediaType,
                    )
                }
                aniListMetaCache.putAll(res.metaById)
                val current = _uiState.value
                if (current.selectedFilter == chip && current.selectedSort == sort) {
                    val merged = if (append) {
                        (current.filteredItems + res.items).distinctBy { it.id }
                    } else {
                        res.items
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingFilter = false,
                            isLoadingMoreFilter = false,
                            filteredItems = merged,
                            filterPage = res.currentPage,
                            filterHasNextPage = res.hasNextPage,
                            filterError = if (merged.isEmpty()) res.error else null,
                        )
                    }
                }
            } else if (manifest != null) {
                val fetched = runCatching {
                    restEmbedAddonClient.searchTitles(
                        manifest = manifest,
                        query = chip,
                        limit = 24,
                        allowNsfwContent = safe,
                    )
                }.getOrDefault(emptyList())
                val sanitized = sanitize(fetched, safe)
                if (_uiState.value.selectedFilter == chip) {
                    _uiState.update {
                        it.copy(
                            isLoadingFilter = false,
                            isLoadingMoreFilter = false,
                            filteredItems = sanitized,
                            filterHasNextPage = false,
                        )
                    }
                }
            }
        }
    }

    fun toggleSearch(active: Boolean) {
        _uiState.update {
            if (!active) {
                it.copy(
                    isSearchActive = false,
                    searchQuery = "",
                    searchResults = emptyList(),
                    searchPage = 1,
                    searchHasNextPage = false,
                    searchError = null,
                    hasSearched = false,
                    isLoadingMoreSearch = false,
                    stremioSearchSkip = 0,
                )
            } else {
                it.copy(isSearchActive = true)
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) return
        runSearchPage(query = q, page = 1, append = false)
    }

    fun loadMoreSearchResults() {
        val state = _uiState.value
        val q = state.searchQuery.trim()
        if ((!state.useAniListCatalog && !state.isStremioAddon && !state.isJsCatalog) || !state.searchHasNextPage || state.isSearching || state.isLoadingMoreSearch || q.isEmpty()) return
        runSearchPage(query = q, page = state.searchPage + 1, append = true)
    }

    private fun runSearchPage(query: String, page: Int, append: Boolean) {
        val stateSnap = _uiState.value
        if (stateSnap.isVirtualSimklCatalog) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isSearching = true,
                        hasSearched = true,
                        searchError = null,
                    )
                }
                simklClient.search(query)
                    .onSuccess { items ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = items,
                                searchHasNextPage = false,
                                searchError = if (items.isEmpty()) "No titles found on SIMKL." else null,
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                searchError = err.message ?: "SIMKL search failed.",
                            )
                        }
                    }
            }
            return
        }
        if (stateSnap.isVirtualTraktCatalog) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isSearching = true,
                        hasSearched = true,
                        searchError = null,
                    )
                }
                traktClient.search(query)
                    .onSuccess { items ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = items,
                                searchHasNextPage = false,
                                searchError = if (items.isEmpty()) "No titles found on Trakt." else null,
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                searchError = err.message ?: "Trakt search failed.",
                            )
                        }
                    }
            }
            return
        }
        if (stateSnap.isVirtualMdblistCatalog) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isSearching = true,
                        hasSearched = true,
                        searchError = null,
                    )
                }
                mdblistClient.search(query)
                    .onSuccess { items ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = items,
                                searchHasNextPage = false,
                                searchError = if (items.isEmpty()) "No titles found on MDBList." else null,
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                searchError = err.message ?: "MDBList search failed.",
                            )
                        }
                    }
            }
            return
        }
        val manifest = stateSnap.addon?.manifest
        if (manifest == null && !stateSnap.isVirtualAniListCatalog) return
        val useAniList = stateSnap.useAniListCatalog
        val mediaType = if (stateSnap.isMangaCatalog) AniListMediaType.MANGA else AniListMediaType.ANIME
        val safe = allowNsfwContent

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchActive = true,
                    isSearching = !append,
                    isLoadingMoreSearch = append,
                    searchError = null,
                    hasSearched = true,
                )
            }

            if (manifest != null && manifest.isStremioHttp) {
                val requestSkip = if (append) stateSnap.stremioSearchSkip else 0
                val results = runCatching {
                    stremioHttpClient.searchCatalogs(
                        manifest = manifest,
                        query = query,
                        allowNsfwContent = safe,
                        skip = requestSkip.takeIf { it > 0 },
                    )
                }.getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            searchError = err.message ?: "Search failed.",
                        )
                    }
                    return@launch
                }
                val sanitized = sanitize(results, safe)
                val current = _uiState.value
                val merged = if (append) {
                    (current.searchResults + sanitized).distinctBy { "${it.detailPath}:${it.id}" }
                } else {
                    sanitized
                }
                val anySkipCapable = manifest.stremioCatalogs.any { it.supportsSearch && it.supportsSkip }
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isLoadingMoreSearch = false,
                        searchResults = merged,
                        searchPage = page,
                        stremioSearchSkip = requestSkip + sanitized.size,
                        searchHasNextPage = anySkipCapable && sanitized.isNotEmpty() &&
                            (!append || merged.size > current.searchResults.size),
                        searchError = if (merged.isEmpty()) "No titles found for \"$query\"." else null,
                    )
                }
            } else if (useAniList) {
                val res = aniListMetadataClient.searchMedia(
                    query = query,
                    mediaType = mediaType,
                    page = page,
                    perPage = 30,
                    allowNsfwContent = safe,
                )
                aniListMetaCache.putAll(res.metaById)
                val current = _uiState.value
                val merged = if (append) {
                    (current.searchResults + res.items).distinctBy { it.id }
                } else {
                    res.items
                }
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isLoadingMoreSearch = false,
                        searchResults = merged,
                        searchPage = res.currentPage,
                        searchHasNextPage = res.hasNextPage,
                        searchError = if (merged.isEmpty()) {
                            res.error ?: if (mediaType == AniListMediaType.MANGA) {
                                "No manga found for \"$query\"."
                            } else {
                                "No anime found for \"$query\"."
                            }
                        } else null,
                    )
                }
            } else if (manifest != null && manifest.isProviderRepo) {
                val activeCs3Prov = pickActiveCs3Provider(manifest)
                val activeJsProv = pickActiveJsProvider(manifest)
                if (activeJsProv == null && activeCs3Prov != null) {
                    val cs3SearchRes = nativeExtensionManager.search(manifest.id, activeCs3Prov.id, query, page)
                    val cs3Items = sanitize(
                        cs3SearchRes.getOrDefault(emptyList()).map { it.toMediaItem(manifest, activeCs3Prov) },
                        safe,
                    )
                    val prevResults = _uiState.value.searchResults
                    val merged = if (page > 1) {
                        (prevResults + cs3Items).distinctBy { it.id }
                    } else {
                        cs3Items
                    }
                    val addedNew = page == 1 || merged.size > prevResults.size
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            isJsCatalog = true,
                            activeJsProviderId = activeCs3Prov.id,
                            searchResults = merged,
                            searchPage = page,
                            searchHasNextPage = cs3Items.isNotEmpty() && cs3Items.size >= 15 && addedNew,
                            searchError = if (merged.isEmpty()) {
                                cs3SearchRes.exceptionOrNull()?.message
                                    ?: "No results found on ${activeCs3Prov.name} for \"$query\"."
                            } else null,
                        )
                    }
                    return@launch
                }
                val targetReadingType = (activeJsProv?.resolvedContentType(manifest) ?: manifest.resolvedContentType())
                    .takeIf { it == "manga" || it == "novel" }
                if (targetReadingType != null) {
                    val readingProviders = addonRepository.getEnabledAddons().flatMap { installed ->
                        installed.manifest.resolvedProviders
                            .filter { it.isEnabled && it.resolvedContentType(installed.manifest) == targetReadingType && it.format.equals("js", ignoreCase = true) }
                            .map { installed.manifest to it }
                    }
                    if (readingProviders.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isLoadingMoreSearch = false,
                                searchResults = emptyList(),
                                searchHasNextPage = false,
                                searchError = ReadingCatalogMerger.emptyStateMessage(
                                    categoryLabel = targetReadingType,
                                    hasInstalledProvider = false,
                                ),
                            )
                        }
                        return@launch
                    }
                    val settled = coroutineScope {
                        readingProviders.map { (pManifest, prov) ->
                            async {
                                val startMs = System.currentTimeMillis()
                                val res = runCatching {
                                    if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                                        extensionBridgeClient.fetchBridgeSearchItems(prov, query, page)
                                    } else {
                                        nuvioJsRunner.fetchJsSearch(pManifest, prov, query, page)
                                    }
                                }.getOrElse { Result.failure(it) }
                                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                                if (res.isSuccess) {
                                    addonRepository.recordProviderSuccess(pManifest.id, prov.id, latencyMs)
                                    val mapped = sanitize(res.getOrThrow().map { it.toMediaItem(pManifest, prov) }, safe)
                                    prov.name to Result.success(mapped)
                                } else {
                                    val err = res.exceptionOrNull() ?: IllegalStateException("Search failed")
                                    addonRepository.recordProviderFailureAndAutoDisable(
                                        addonId = pManifest.id,
                                        providerId = prov.id,
                                        url = prov.sourceUrl.ifBlank { pManifest.baseUrl },
                                        status = err.message ?: "SEARCH_ERROR",
                                        reason = ProviderFailureReason.NETWORK_ERROR,
                                    )
                                    prov.name to Result.failure<List<MediaItem>>(err)
                                }
                            }
                        }.awaitAll()
                    }
                    val (mergedItems, errors) = ReadingCatalogMerger.mergeSearchResults(
                        results = settled,
                        itemUrlKey = { item -> decodeJsDetailPath(item.detailPath)?.third ?: item.id },
                    )
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            isJsCatalog = true,
                            activeJsProviderId = activeJsProv?.id.orEmpty(),
                            searchResults = mergedItems,
                            searchHasNextPage = false,
                            searchError = if (mergedItems.isEmpty()) {
                                ReadingCatalogMerger.emptyStateMessage(
                                    categoryLabel = targetReadingType,
                                    hasInstalledProvider = true,
                                    errors = errors,
                                )
                            } else null,
                        )
                    }
                    return@launch
                }

                var jsSearchError: String? = null
                if (activeJsProv != null && activeJsProv.scriptFormat != "nuvio") {
                    val jsSearchRes = if (ExtensionBridgeContract.isBridgeProvider(activeJsProv)) {
                        extensionBridgeClient.fetchBridgeSearchItems(activeJsProv, query, page)
                    } else {
                        nuvioJsRunner.fetchJsSearch(manifest, activeJsProv, query, page)
                    }
                    jsSearchError = jsSearchRes.exceptionOrNull()?.message
                    val jsItems = jsSearchRes.getOrDefault(emptyList())
                        .map { it.toMediaItem(manifest, activeJsProv) }
                    val sanitizedJs = sanitize(jsItems, safe)
                    if (sanitizedJs.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isLoadingMoreSearch = false,
                                isJsCatalog = true,
                                activeJsProviderId = activeJsProv.id,
                                searchResults = sanitizedJs,
                                searchHasNextPage = false,
                                searchError = null,
                            )
                        }
                        return@launch
                    }
                    if (jsSearchError != null && !jsSearchError.contains("No search method", ignoreCase = true)) {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isLoadingMoreSearch = false,
                                searchResults = emptyList(),
                                searchHasNextPage = false,
                                searchError = "${activeJsProv.name}: $jsSearchError",
                            )
                        }
                        return@launch
                    }
                }
                val targetPrimary = activeJsProv?.primaryCategory(manifest)
                    ?: manifest.primaryCategory()
                val targetCategories = targetPrimary?.let(::setOf).orEmpty()
                val allowAniListFallback = targetPrimary == AddonContentCategory.ANIME ||
                    targetPrimary == AddonContentCategory.MANGA
                val catalogAddons = if (targetCategories.isNotEmpty()) {
                    addonRepository.getEnabledAddons()
                        .filter {
                            it.manifest.isStremioHttp &&
                                isStreamCategoryCompatible(targetCategories, it.manifest.supportedCategories()) &&
                                it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(targetCategories) }
                        }
                } else {
                    emptyList()
                }
                if (catalogAddons.isNotEmpty()) {
                    val combined = coroutineScope {
                        catalogAddons.map { catAddon ->
                            async {
                                runCatching {
                                    stremioHttpClient.searchCatalogs(
                                        manifest = catAddon.manifest,
                                        query = query,
                                        allowNsfwContent = safe,
                                        allowedCategories = targetCategories,
                                    )
                                }.getOrDefault(emptyList())
                            }
                        }.awaitAll().flatten()
                    }
                    val sanitized = sanitize(combined, safe)
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            searchResults = sanitized,
                            searchHasNextPage = false,
                            searchError = if (sanitized.isEmpty()) "No matching results found for \"$query\"." else null,
                        )
                    }
                } else if (allowAniListFallback) {
                    val fallbackType = if (AddonContentCategory.MANGA in targetCategories && AddonContentCategory.ANIME !in targetCategories) {
                        AniListMediaType.MANGA
                    } else {
                        AniListMediaType.ANIME
                    }
                    val res = aniListMetadataClient.searchMedia(
                        query = query,
                        mediaType = fallbackType,
                        page = page,
                        perPage = 30,
                        allowNsfwContent = safe,
                    )
                    aniListMetaCache.putAll(res.metaById)
                    val merged = if (append) {
                        (_uiState.value.searchResults + res.items).distinctBy { it.id }
                    } else {
                        res.items
                    }
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            searchResults = merged,
                            searchPage = res.currentPage,
                            searchHasNextPage = res.hasNextPage,
                            searchError = if (merged.isEmpty()) {
                                res.error ?: "No titles found for \"$query\"."
                            } else null,
                        )
                    }
                } else {
                    val categoryLabel = targetCategories.firstOrNull()?.shortLabel?.lowercase() ?: "matching"
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            searchResults = emptyList(),
                            searchHasNextPage = false,
                            searchError = "No $categoryLabel results found for \"$query\".",
                        )
                    }
                }
            } else if (manifest != null) {
                val results = runCatching {
                    restEmbedAddonClient.searchTitles(
                        manifest = manifest,
                        query = query,
                        limit = 30,
                        allowNsfwContent = safe,
                    )
                }.getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            isLoadingMoreSearch = false,
                            searchError = err.message ?: "Search failed.",
                        )
                    }
                    return@launch
                }
                val sanitized = sanitize(results, safe)
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isLoadingMoreSearch = false,
                        searchResults = sanitized,
                        searchHasNextPage = false,
                        searchError = if (sanitized.isEmpty()) "No titles found for \"$query\"." else null,
                    )
                }
            }
        }
    }

    fun toggleWatchlist() {
        val state = _uiState.value
        val enriched = buildEnrichedSelectedMediaItem(state) ?: return
        val currentAddonId = state.addon?.manifest?.id ?: state.addonId
        viewModelScope.launch {
            if (currentAddonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = enriched.id,
                    addonId = currentAddonId,
                    sourceItemId = enriched.id,
                    sourceDetailPath = enriched.detailPath,
                )
            }
            libraryRepository.toggleWatchlist(enriched)
        }
    }

    fun toggleFavorite() {
        val state = _uiState.value
        val enriched = buildEnrichedSelectedMediaItem(state) ?: return
        val currentAddonId = state.addon?.manifest?.id ?: state.addonId
        viewModelScope.launch {
            if (currentAddonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = enriched.id,
                    addonId = currentAddonId,
                    sourceItemId = enriched.id,
                    sourceDetailPath = enriched.detailPath,
                )
            }
            libraryRepository.toggleFavorite(enriched)
        }
    }

    fun setEpisodesWatched(episodes: List<Int>, watched: Boolean) {
        val state = _uiState.value
        val enriched = buildEnrichedSelectedMediaItem(state) ?: return
        val currentAddonId = state.addon?.manifest?.id ?: state.addonId
        viewModelScope.launch {
            if (currentAddonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = enriched.id,
                    addonId = currentAddonId,
                    sourceItemId = enriched.id,
                    sourceDetailPath = enriched.detailPath,
                )
            }
            libraryRepository.setEpisodesWatched(
                item = enriched,
                subjectIds = listOf(enriched.id, AddonWatchHistoryRepository.embedSubjectId(currentAddonId, enriched.id)),
                season = state.selectedSeason,
                episodes = episodes,
                watched = watched,
            )
        }
    }

    private fun buildEnrichedSelectedMediaItem(state: AddonBrowserUiState = _uiState.value): MediaItem? {
        val base = state.selectedItem ?: return null
        val stremio = state.stremioMeta
        val js = state.jsDetail
        val ani = state.selectedAniListMeta
        val rest = state.selectedDetail
        val title = stremio?.title?.ifBlank { base.title }
            ?: js?.title?.ifBlank { base.title }
            ?: ani?.title?.ifBlank { base.title }
            ?: rest?.title?.ifBlank { base.title }
            ?: base.title
        val poster = stremio?.posterUrl?.ifBlank { base.posterUrl }
            ?: js?.cover?.ifBlank { base.posterUrl }
            ?: ani?.posterUrl?.ifBlank { rest?.posterUrl.orEmpty() }?.ifBlank { base.posterUrl }
            ?: rest?.posterUrl?.ifBlank { base.posterUrl }
            ?: base.posterUrl
        val backdrop = stremio?.backdropUrl?.ifBlank { base.backdropUrl }?.ifBlank { poster }
            ?: js?.backdrop?.ifBlank { base.backdropUrl }?.ifBlank { poster }
            ?: ani?.backdropUrl?.ifBlank { rest?.backdropUrl.orEmpty() }?.ifBlank { base.backdropUrl }?.ifBlank { poster }
            ?: rest?.backdropUrl?.ifBlank { base.backdropUrl }?.ifBlank { poster }
            ?: base.backdropUrl.ifBlank { poster }
        val genres = stremio?.genres?.takeIf { it.isNotEmpty() }
            ?: js?.genres?.takeIf { it.isNotEmpty() }
            ?: ani?.genres?.takeIf { it.isNotEmpty() }
            ?: rest?.genres?.takeIf { it.isNotEmpty() }
            ?: base.genres
        val year = stremio?.releaseYear?.takeIf { it.isNotBlank() }
            ?: js?.releaseYear?.takeIf { it.isNotBlank() }
            ?: ani?.seasonYear?.toString()
            ?: rest?.releaseYear?.takeIf { it.isNotBlank() }
            ?: base.releaseYear
        val rating = stremio?.rating?.takeIf { it.isNotBlank() }
            ?: js?.rating?.takeIf { it.isNotBlank() }
            ?: ani?.averageScore?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f", it / 10.0) }
            ?: rest?.rating?.takeIf { it.isNotBlank() }
            ?: base.rating
        val description = stremio?.description?.ifBlank { base.description }
            ?: js?.description?.ifBlank { base.description }
            ?: ani?.description?.ifBlank { base.description }
            ?: rest?.description?.ifBlank { base.description }
            ?: base.description
        val durationSec = when {
            (stremio?.runtimeMinutes ?: 0) > 0 -> stremio!!.runtimeMinutes * 60
            (js?.runtimeMinutes ?: 0) > 0 -> js!!.runtimeMinutes * 60
            (ani?.durationMinutes ?: 0) > 0 -> ani!!.durationMinutes * 60
            else -> base.durationSeconds
        }
        return base.copy(
            title = title,
            posterUrl = poster,
            backdropUrl = backdrop,
            genres = genres,
            releaseYear = year,
            rating = rating,
            description = description,
            durationSeconds = durationSec,
        )
    }

    fun selectEpisode(episode: Int) {
        _uiState.update { it.copy(selectedEpisode = episode.coerceAtLeast(1)) }
    }

    fun selectStremioSeason(season: Int) = selectSeason(season)

    fun selectSeason(season: Int) {
        val state = _uiState.value
        val stremioMeta = state.stremioMeta
        val existingForSeason = state.episodeMetadataBySeason[season].orEmpty()
        val stremioSeed = buildStremioEpisodeMetaSeed(stremioMeta, season)
        val mergedSeed = mergeEpisodeMaps(existingForSeason, stremioSeed)
        val firstEpInSeason = mergedSeed.keys.minOrNull()
            ?: stremioMeta?.seasons?.get(season)?.minOfOrNull { it.episode }
            ?: 1
        val seasonEpsDownloaded = state.subjectDownloads
            .filter { state.seasons.isEmpty() || it.season == season || it.season <= 0 }
            .map { if (it.episode > 0) it.episode else 1 }
            .toSet()

        _uiState.update {
            it.copy(
                selectedSeason = season,
                stremioSelectedSeason = season,
                selectedEpisode = firstEpInSeason,
                episodeMetadataByEp = mergedSeed,
                downloadedEpisodes = seasonEpsDownloaded,
            )
        }
        val item = state.selectedItem ?: return
        val seasonTotal = state.seasons.firstOrNull { it.seasonNumber == season }?.totalEpisodes
            ?: stremioMeta?.seasons?.get(season)?.size
            ?: 1
        if (mergedSeed.values.any { it.thumbnailUrl.isBlank() || it.overview.isBlank() || it.durationMinutes <= 0 || it.airDate.isBlank() } || mergedSeed.isEmpty()) {
            loadRichEpisodeMetadataForItem(
                item = item,
                seasonNumber = season,
                totalSeasons = maxOf(state.seasons.size, stremioMeta?.seasons?.size ?: 1, 1),
                totalEpisodes = seasonTotal,
                originalTitle = stremioMeta?.title ?: state.selectedAniListMeta?.romajiTitle.orEmpty(),
                defaultDurationMinutes = state.selectedAniListMeta?.durationMinutes ?: stremioMeta?.runtimeMinutes ?: 0,
                seed = mergedSeed,
            )
        }
    }

    fun openItemDetail(item: MediaItem, seedMeta: AniListMediaMeta? = null) {
        val stateSnap = _uiState.value
        val manifest = stateSnap.addon?.manifest
        val isVirtualMdblist = stateSnap.isVirtualMdblistCatalog
        val isVirtualTrakt = stateSnap.isVirtualTraktCatalog
        val isVirtualSimkl = stateSnap.isVirtualSimklCatalog
        val isVirtual = stateSnap.isVirtualAniListCatalog || isVirtualMdblist || isVirtualTrakt || isVirtualSimkl
        if (manifest == null && !isVirtual) return
        if (seedMeta != null) {
            aniListMetaCache[item.id] = seedMeta
        }
        val cachedMeta = aniListMetaCache[item.id] ?: seedMeta
        val isManga = stateSnap.isMangaCatalog ||
            item.category == MediaCategory.MANGA ||
            cachedMeta?.mediaType == AniListMediaType.MANGA
        val isNovel = item.category == MediaCategory.NOVEL
        val isM3uItem = M3uPlaylistParser.extractEntryId(item.detailPath) != null
        val mediaType = if (isManga) AniListMediaType.MANGA else AniListMediaType.ANIME
        val isJsItem = !isM3uItem && (item.detailPath.startsWith("js::") || item.detailPath.startsWith("cs3::"))
        val isCustomStremioType = !isM3uItem && item.detailPath.isNotBlank() &&
            !item.detailPath.startsWith("/") &&
            !item.detailPath.startsWith("http")
        val isStremio = !isM3uItem && !isJsItem && manifest != null && (manifest.isStremioHttp ||
            (manifest.isProviderRepo && (item.id.startsWith("tt", ignoreCase = true) || item.id.contains(':') || isCustomStremioType)))
        val useAniList = !isM3uItem && !isJsItem && (isVirtual || (!isStremio && manifest != null && (AniListMetadataClient.isAnimeAddon(manifest) || isManga)))
        val safe = allowNsfwContent
        val currentAddonId = manifest?.id ?: stateSnap.addonId
        matchedReadingManifest = null
        matchedReadingProvider = null

        _uiState.update {
            it.copy(
                selectedItem = item,
                selectedAniListMeta = cachedMeta,
                selectedDetail = null,
                jsDetail = null,
                stremioMeta = null,
                seasons = emptyList(),
                selectedSeason = 1,
                selectedEpisode = 1,
                stremioSelectedSeason = 1,
                episodeMetadataBySeason = emptyMap(),
                episodeMetadataByEp = emptyMap(),
                cast = cachedMeta?.cast.orEmpty(),
                dubs = emptyList(),
                isLoadingEpisodeMeta = false,
                isLoadingDetail = true,
                playbackError = null,
                availableMangaSources = emptyList(),
                selectedMangaSourceKey = "",
                availableChapterLanguages = emptyList(),
                selectedChapterLanguage = "all",
                matchStatus = if (useAniList && (!isVirtual || isManga)) AddonMatchStatus.RESOLVING else AddonMatchStatus.IDLE,
                showSourcesSheet = false,
                availableSourceResults = emptyList(),
                sourcesError = null,
                showDownloadSheet = false,
                downloadStreams = emptyList(),
                downloadSubtitles = emptyList(),
                downloadError = null,
                subjectDownloads = emptyList(),
                downloadedEpisodes = emptySet(),
            )
        }

        observeDownloadsForSubject(item.id)

        detailLoadJob?.cancel()
        detailLoadJob = viewModelScope.launch {
            val existingProgress = runCatching {
                val p1 = libraryRepository.observeLatestProgress(item.id).first()
                val embedId = AddonWatchHistoryRepository.embedSubjectId(currentAddonId, item.id)
                val p2 = if (embedId != item.id) libraryRepository.observeLatestProgress(embedId).first() else null
                listOfNotNull(p1, p2).maxByOrNull { it.lastWatchedAtMs }
            }.getOrNull()
            val resumeSeasonHint = existingProgress?.takeIf { !it.completed && it.season > 0 }?.season
            val resumeEpHint = existingProgress?.takeIf { !it.completed && it.episode > 0 }?.episode

            if (isVirtualSimkl || isVirtualTrakt || isVirtualMdblist) {
                val enriched = when {
                    isVirtualSimkl -> simklClient.fetchMediaDetail(item).getOrDefault(item)
                    isVirtualTrakt -> traktClient.fetchMediaDetail(item).getOrDefault(item)
                    else -> mdblistClient.fetchMediaDetail(item).getOrDefault(item)
                }
                if (_uiState.value.selectedItem?.id == item.id) {
                    val isEpisodic = enriched.category != MediaCategory.MOVIE &&
                        enriched.category != MediaCategory.SPORTS &&
                        enriched.category != MediaCategory.MANGA &&
                        enriched.category != MediaCategory.NOVEL
                    _uiState.update {
                        it.copy(
                            selectedItem = enriched,
                            isLoadingDetail = false,
                            isLoadingEpisodeMeta = isEpisodic,
                            matchStatus = AddonMatchStatus.MATCHED,
                        )
                    }
                    if (isEpisodic) {
                        loadTrackerSeriesEpisodeMetadata(
                            selectedId = item.id,
                            enrichedItem = enriched,
                            resumeSeasonHint = resumeSeasonHint,
                            resumeEpHint = resumeEpHint,
                        )
                    }
                }
                return@launch
            }
            if (isM3uItem) {
                _uiState.update {
                    it.copy(
                        selectedSeason = 0,
                        selectedEpisode = 0,
                        isLoadingDetail = false,
                        matchStatus = AddonMatchStatus.MATCHED,
                    )
                }
                return@launch
            }

            if (isJsItem && manifest != null) {
                val decoded = decodeJsDetailPath(item.detailPath)
                val targetProv = decoded?.let { (_, pid, _) ->
                    manifest.resolvedProviders.firstOrNull { it.id == pid }
                } ?: pickActiveJsProvider(manifest)
                val rawUrl = decoded?.third ?: item.id
                if (targetProv != null) {
                    val startMs = System.currentTimeMillis()
                    val isCs3Detail = item.detailPath.startsWith("cs3::")
                    val detailRes = if (isCs3Detail) {
                        nativeExtensionManager.loadDetails(manifest.id, targetProv.id, rawUrl).map { native ->
                            native?.let { d ->
                                val mappedEps = if (d.episodes.isNotEmpty()) {
                                    d.episodes.mapIndexed { idx, ep ->
                                        com.aperture.app.data.addon.JsEpisodeItem(
                                            id = "${idx}_${ep.data}",
                                            title = ep.name,
                                            number = ep.episode ?: (idx + 1),
                                            url = ep.data,
                                            season = ep.season ?: 1,
                                            thumbnailUrl = ep.posterUrl,
                                            date = ep.airDate,
                                        )
                                    }
                                } else if (d.dataUrl.isNotBlank()) {
                                    listOf(
                                        com.aperture.app.data.addon.JsEpisodeItem(
                                            id = "movie_1",
                                            title = d.title.ifBlank { item.title },
                                            number = 1,
                                            url = d.dataUrl,
                                            season = 1,
                                        ),
                                    )
                                } else {
                                    emptyList()
                                }
                                JsMediaDetail(
                                    id = d.url.ifBlank { item.id },
                                    title = d.title.ifBlank { item.title },
                                    url = d.url.ifBlank { rawUrl },
                                    cover = d.posterUrl.ifBlank { item.posterUrl },
                                    backdrop = d.backgroundPosterUrl.ifBlank { d.posterUrl.ifBlank { item.backdropUrl } },
                                    description = d.plot.ifBlank { item.description },
                                    status = d.status,
                                    genres = d.tags,
                                    type = d.type,
                                    episodes = mappedEps,
                                    cast = d.actorDetails.mapIndexed { idx, actor ->
                                        CastMember(
                                            id = "cs3_actor_${idx}_${actor.name.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                                            name = actor.name,
                                            character = actor.role,
                                            avatarUrl = actor.imageUrl.ifBlank { null },
                                        )
                                    },
                                    releaseYear = d.year?.toString().orEmpty(),
                                    rating = d.rating,
                                    runtimeMinutes = d.durationMinutes ?: 0,
                                )
                            } ?: throw IllegalStateException("No details returned by ${targetProv.name}")
                        }
                    } else if (ExtensionBridgeContract.isBridgeProvider(targetProv)) {
                        extensionBridgeClient.fetchBridgeDetail(
                            provider = targetProv,
                            itemUrl = rawUrl,
                            fallbackTitle = item.title,
                        )
                    } else {
                        nuvioJsRunner.fetchJsDetail(
                            manifest = manifest,
                            provider = targetProv,
                            itemUrl = rawUrl,
                            fallbackTitle = item.title,
                            category = _uiState.value.preferredLanguage,
                        )
                    }
                    var fetchedJs = detailRes.getOrNull()
                    var readingChapterError: String? = null
                    if (isManga || isNovel) {
                        if (fetchedJs == null || fetchedJs.episodes.isEmpty()) {
                            val chRes = if (ExtensionBridgeContract.isBridgeProvider(targetProv)) {
                                extensionBridgeClient.fetchBridgeChapters(targetProv, rawUrl)
                            } else {
                                jsReadingBridge.fetchChapters(manifest, targetProv, rawUrl)
                            }
                            val chItems = chRes.getOrNull().orEmpty()
                            if (chItems.isNotEmpty()) {
                                val mappedEps = chItems.mapIndexed { idx, ch ->
                                    com.aperture.app.data.addon.JsEpisodeItem(
                                        id = ch.id,
                                        title = ch.name,
                                        number = ch.number.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: (idx + 1),
                                        url = ch.url,
                                        season = 1,
                                        volume = ch.volume,
                                        date = ch.date,
                                    )
                                }
                                fetchedJs = (fetchedJs ?: JsMediaDetail(
                                    id = item.id,
                                    title = item.title,
                                    url = rawUrl,
                                    cover = item.posterUrl,
                                    backdrop = item.backdropUrl,
                                    description = item.description,
                                )).copy(episodes = mappedEps)
                            } else {
                                readingChapterError = chRes.exceptionOrNull()?.message
                                    ?: detailRes.exceptionOrNull()?.message
                                    ?: "${targetProv.name} returned zero chapters."
                                addonRepository.recordProviderFailureAndAutoDisable(
                                    addonId = manifest.id,
                                    providerId = targetProv.id,
                                    url = rawUrl,
                                    status = readingChapterError,
                                    reason = ProviderFailureReason.NETWORK_ERROR,
                                )
                            }
                        }
                        if (fetchedJs != null && fetchedJs.episodes.isNotEmpty()) {
                            addonRepository.recordProviderSuccess(
                                manifest.id,
                                targetProv.id,
                                (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                            )
                        }
                    }
                    if (_uiState.value.selectedItem?.id == item.id) {
                        if (readingChapterError != null && fetchedJs?.episodes.isNullOrEmpty()) {
                            _uiState.update { it.copy(playbackError = readingChapterError) }
                        }
                        val jsBySeason = fetchedJs?.episodes.orEmpty().groupBy { ep -> ep.season.coerceAtLeast(1) }
                        var jsSeasons = sortSeasonKeys(jsBySeason.keys).map { s ->
                            SeasonInfo(
                                seasonNumber = s,
                                totalEpisodes = jsBySeason[s]?.size?.coerceAtLeast(1) ?: 1,
                                resolutions = emptyList(),
                            )
                        }
                        var metaBySeason: MutableMap<Int, Map<Int, EpisodeMetadata>> = jsBySeason.mapValues { (s, eps) ->
                            eps.associate { ep ->
                                ep.number to EpisodeMetadata(
                                    seasonNumber = s,
                                    episodeNumber = ep.number,
                                    title = ep.title,
                                    thumbnailUrl = ep.thumbnailUrl,
                                )
                            }
                        }.toMutableMap()

                        val isJsMovie = item.category == MediaCategory.MOVIE ||
                            (jsSeasons.isEmpty() && fetchedJs?.episodes.isNullOrEmpty() && item.category != MediaCategory.MANGA && item.category != MediaCategory.NOVEL)
                        val enrichedItem = item.copy(
                            title = fetchedJs?.title?.ifBlank { item.title } ?: item.title,
                            releaseYear = fetchedJs?.releaseYear?.ifBlank { item.releaseYear } ?: item.releaseYear,
                        )
                        if (!isJsMovie && !isManga && !isNovel && jsSeasons.size <= 1) {
                            val discovered = episodeMetadataRepository.getAllSeasonsAndEpisodes(
                                MediaDetail(item = enrichedItem),
                            )
                            if (discovered.size > 1) {
                                jsSeasons = sortSeasonKeys((jsBySeason.keys + discovered.keys)).map { s ->
                                    val count = maxOf(jsBySeason[s]?.size ?: 0, discovered[s]?.size ?: 0).coerceAtLeast(1)
                                    SeasonInfo(seasonNumber = s, totalEpisodes = count, resolutions = emptyList())
                                }
                                discovered.forEach { (s, discMap) ->
                                    metaBySeason[s] = mergeEpisodeMaps(metaBySeason[s].orEmpty(), discMap)
                                }
                            } else if (jsSeasons.isEmpty() && discovered.isNotEmpty()) {
                                jsSeasons = sortSeasonKeys(discovered.keys).map { s ->
                                    SeasonInfo(seasonNumber = s, totalEpisodes = discovered[s]?.size?.coerceAtLeast(1) ?: 1, resolutions = emptyList())
                                }
                                metaBySeason.putAll(discovered)
                            }
                        }

                        val activeSeason = if (resumeSeasonHint != null && jsSeasons.any { it.seasonNumber == resumeSeasonHint }) {
                            resumeSeasonHint
                        } else {
                            jsSeasons.firstOrNull()?.seasonNumber ?: 1
                        }
                        val activeEp = resumeEpHint?.takeIf { activeSeason == resumeSeasonHint }
                            ?: metaBySeason[activeSeason]?.keys?.minOrNull()
                            ?: 1
                        val initialCast = fetchedJs?.cast.orEmpty().deduplicatedByName()
                        val directLangs = if (isManga || isNovel) {
                            extractChapterLanguages(fetchedJs?.episodes.orEmpty())
                        } else {
                            emptyList()
                        }
                        val directInitialLang = if (isManga || isNovel) {
                            pickInitialChapterLanguage(directLangs, preferredMangaLang)
                        } else {
                            "all"
                        }
                        val directSources = if ((isManga || isNovel) && fetchedJs != null && fetchedJs.episodes.isNotEmpty()) {
                            listOf(
                                MangaSourceOption(
                                    key = "${manifest.id}:${targetProv.id}",
                                    manifest = manifest,
                                    provider = targetProv,
                                    detail = fetchedJs,
                                ),
                            )
                        } else {
                            emptyList()
                        }
                        if ((isManga || isNovel) && directInitialLang != "all" && fetchedJs != null) {
                            val filteredDirect = filterChapterEpisodes(fetchedJs.episodes, directInitialLang)
                            val filteredMap = filteredDirect.associate { ep ->
                                ep.number to EpisodeMetadata(
                                    seasonNumber = 1,
                                    episodeNumber = ep.number,
                                    title = ep.title,
                                    thumbnailUrl = ep.thumbnailUrl,
                                )
                            }
                            metaBySeason[1] = filteredMap
                            jsSeasons = listOf(SeasonInfo(1, filteredDirect.size.coerceAtLeast(1), emptyList()))
                        }

                        _uiState.update { state ->
                            state.copy(
                                jsDetail = fetchedJs,
                                availableMangaSources = directSources,
                                selectedMangaSourceKey = directSources.firstOrNull()?.key.orEmpty(),
                                availableChapterLanguages = directLangs,
                                selectedChapterLanguage = directInitialLang,
                                seasons = jsSeasons,
                                selectedSeason = activeSeason,
                                stremioSelectedSeason = activeSeason,
                                selectedEpisode = activeEp,
                                episodeMetadataBySeason = metaBySeason.toMap(),
                                episodeMetadataByEp = metaBySeason[activeSeason].orEmpty(),
                                cast = initialCast,
                                isLoadingDetail = false,
                                matchStatus = if (fetchedJs != null) AddonMatchStatus.MATCHED else AddonMatchStatus.FALLBACK,
                            )
                        }

                        if (!isJsMovie && !isManga && !isNovel) {
                            loadRichEpisodeMetadataForItem(
                                item = enrichedItem,
                                seasonNumber = activeSeason,
                                totalSeasons = jsSeasons.size.coerceAtLeast(1),
                                totalEpisodes = jsSeasons.firstOrNull { it.seasonNumber == activeSeason }?.totalEpisodes ?: 1,
                                originalTitle = "",
                                defaultDurationMinutes = fetchedJs?.runtimeMinutes ?: 0,
                                seed = metaBySeason[activeSeason].orEmpty(),
                            )
                            if (initialCast.isEmpty()) {
                                launch {
                                    val fetchedCast = episodeMetadataRepository.getCastForShow(
                                        title = enrichedItem.title,
                                        releaseYear = enrichedItem.releaseYear.toIntOrNull(),
                                    )
                                    if (fetchedCast.isNotEmpty() && _uiState.value.selectedItem?.id == item.id) {
                                        _uiState.update { it.copy(cast = fetchedCast.deduplicatedByName()) }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    _uiState.update { it.copy(isLoadingDetail = false, matchStatus = AddonMatchStatus.FALLBACK) }
                }
                return@launch
            }

            if (isStremio && manifest != null) {
                val itemType = item.detailPath.ifBlank {
                    StremioHttpClient.stremioTypeForCategory(item.category)
                }
                var fetchedMeta = if (manifest.isStremioHttp && (manifest.supportsStremioMeta || manifest.stremioResources.isEmpty())) {
                    stremioHttpClient.fetchMeta(manifest, itemType, item.id, safe)
                } else null

                if (fetchedMeta == null || (itemType != "movie" && fetchedMeta.seasons.isEmpty())) {
                    val itemCategories = strictTargetCategoriesFor(manifest, item.category)
                    val otherMetaAddons = addonRepository.getEnabledAddons()
                        .filter {
                            it.manifest.id != manifest.id &&
                                it.manifest.supportsStremioMeta &&
                                isStreamCategoryCompatible(itemCategories, it.manifest.supportedCategories())
                        }
                    for (other in otherMetaAddons) {
                        val candidate = stremioHttpClient.fetchMeta(other.manifest, itemType, item.id, safe)
                        if (candidate != null) {
                            fetchedMeta = candidate
                            if (candidate.seasons.isNotEmpty() || itemType == "movie") break
                        }
                    }
                }

                if (_uiState.value.selectedItem?.id == item.id) {
                    val stremioSeasonsMap = fetchedMeta?.seasons.orEmpty()
                    var seasonList = sortSeasonKeys(stremioSeasonsMap.keys).map { s ->
                        SeasonInfo(
                            seasonNumber = s,
                            totalEpisodes = stremioSeasonsMap[s]?.size?.coerceAtLeast(1) ?: 1,
                            resolutions = emptyList(),
                        )
                    }
                    val metaBySeason: MutableMap<Int, Map<Int, EpisodeMetadata>> = stremioSeasonsMap.keys
                        .associateWith { s -> buildStremioEpisodeMetaSeed(fetchedMeta, s) }
                        .toMutableMap()
                    val isMovieType = itemType == "movie" && seasonList.isEmpty()
                    val resolvedTitle = fetchedMeta?.title?.ifBlank { item.title } ?: item.title
                    val resolvedYear = fetchedMeta?.releaseYear?.ifBlank { item.releaseYear } ?: item.releaseYear
                    val enrichedItem = item.copy(title = resolvedTitle, releaseYear = resolvedYear)

                    if (!isMovieType && seasonList.isEmpty()) {
                        val discovered = episodeMetadataRepository.getAllSeasonsAndEpisodes(
                            MediaDetail(item = enrichedItem),
                        )
                        if (discovered.isNotEmpty()) {
                            seasonList = sortSeasonKeys(discovered.keys).map { s ->
                                SeasonInfo(
                                    seasonNumber = s,
                                    totalEpisodes = discovered[s]?.size?.coerceAtLeast(1) ?: 1,
                                    resolutions = emptyList(),
                                )
                            }
                            metaBySeason.putAll(discovered)
                        }
                    }

                    val firstSeason = if (resumeSeasonHint != null && seasonList.any { it.seasonNumber == resumeSeasonHint }) {
                        resumeSeasonHint
                    } else {
                        seasonList.firstOrNull()?.seasonNumber ?: 1
                    }
                    val seedMap = metaBySeason[firstSeason].orEmpty()
                    val firstEp = resumeEpHint?.takeIf { firstSeason == resumeSeasonHint }
                        ?: seedMap.keys.minOrNull()
                        ?: 1
                    val initialCast = fetchedMeta?.castMembers.orEmpty().deduplicatedByName()

                    _uiState.update {
                        it.copy(
                            stremioMeta = fetchedMeta,
                            seasons = seasonList,
                            selectedSeason = firstSeason,
                            stremioSelectedSeason = firstSeason,
                            selectedEpisode = firstEp,
                            episodeMetadataBySeason = metaBySeason.toMap(),
                            episodeMetadataByEp = seedMap,
                            cast = initialCast,
                            isLoadingDetail = false,
                            matchStatus = if (fetchedMeta != null) AddonMatchStatus.MATCHED else AddonMatchStatus.IDLE,
                        )
                    }

                    val epCount = seasonList.firstOrNull { it.seasonNumber == firstSeason }?.totalEpisodes ?: 1
                    if (!isMovieType && (seasonList.size > 1 || epCount > 1 || item.category != MediaCategory.MOVIE)) {
                        loadRichEpisodeMetadataForItem(
                            item = enrichedItem,
                            seasonNumber = firstSeason,
                            totalSeasons = seasonList.size.coerceAtLeast(1),
                            totalEpisodes = epCount,
                            originalTitle = fetchedMeta?.title.orEmpty(),
                            defaultDurationMinutes = fetchedMeta?.runtimeMinutes ?: 0,
                            seed = seedMap,
                        )
                    }
                    if (initialCast.isEmpty() && !isMovieType) {
                        launch {
                            val fetchedCast = episodeMetadataRepository.getCastForShow(
                                title = resolvedTitle,
                                releaseYear = resolvedYear.toIntOrNull(),
                            )
                            if (fetchedCast.isNotEmpty() && _uiState.value.selectedItem?.id == item.id) {
                                _uiState.update { it.copy(cast = fetchedCast.deduplicatedByName()) }
                            }
                        }
                    }
                }
                return@launch
            }

            val anilistId = cachedMeta?.anilistId ?: item.id.toIntOrNull()
            val metaJob = async {
                if (useAniList && (cachedMeta == null || (!isManga && cachedMeta.streamingEpisodes.isEmpty()) || cachedMeta.cast.isEmpty() || cachedMeta.related.isEmpty()) && anilistId != null && anilistId > 0) {
                    aniListMetadataClient.fetchMediaDetail(anilistId, allowNsfwContent = safe, mediaType = mediaType)
                        ?.also { aniListMetaCache[item.id] = it }
                        ?: cachedMeta
                } else {
                    cachedMeta
                }
            }

            val resolvedMeta = metaJob.await()
            if (_uiState.value.selectedItem?.id == item.id && resolvedMeta != null) {
                val seedFromAniList = if (isManga) emptyMap() else buildAniListEpisodeMetaSeed(resolvedMeta)
                _uiState.update {
                    it.copy(
                        selectedAniListMeta = resolvedMeta,
                        episodeMetadataBySeason = if (seedFromAniList.isNotEmpty()) mapOf(1 to seedFromAniList) else it.episodeMetadataBySeason,
                        episodeMetadataByEp = seedFromAniList,
                        cast = resolvedMeta.cast.ifEmpty { it.cast }.deduplicatedByName(),
                    )
                }
            }

            val addonDetail = if (manifest != null && !isManga && !isNovel) {
                runCatching {
                    if (useAniList) {
                        restEmbedAddonClient.resolvePlayableSeries(
                            manifest = manifest,
                            anilistId = resolvedMeta?.anilistId ?: anilistId,
                            malId = resolvedMeta?.malId,
                            title = resolvedMeta?.title ?: item.title,
                            allowNsfwContent = safe,
                            romajiTitle = resolvedMeta?.romajiTitle,
                            seasonYear = resolvedMeta?.seasonYear,
                        )
                    } else {
                        restEmbedAddonClient.getSeriesDetail(
                            manifest = manifest,
                            animeId = item.id,
                            allowNsfwContent = safe,
                        )
                    }
                }.getOrNull()
            } else {
                null
            }

            if (_uiState.value.selectedItem?.id == item.id) {
                val availableLangs = addonDetail?.availableLanguages.orEmpty()
                val availableQuals = addonDetail?.availableQualities.orEmpty()
                val seedMap = if (isManga) emptyMap() else buildAniListEpisodeMetaSeed(resolvedMeta)
                val epTotal = maxOf(addonDetail?.totalEpisodes ?: 1, resolvedMeta?.episodes ?: 1)
                val isMovieEntry = resolvedMeta?.format.equals("MOVIE", ignoreCase = true) ||
                    (item.category == MediaCategory.MOVIE && addonDetail?.seasons.isNullOrEmpty() && epTotal <= 1)

                val enrichedItem = item.copy(
                    title = resolvedMeta?.title?.ifBlank { item.title }
                        ?: addonDetail?.title?.ifBlank { item.title }
                        ?: item.title,
                    releaseYear = resolvedMeta?.seasonYear?.toString()
                        ?: addonDetail?.releaseYear?.takeIf { it.isNotBlank() }
                        ?: item.releaseYear,
                    genres = resolvedMeta?.genres?.ifEmpty { addonDetail?.genres.orEmpty() }
                        ?.ifEmpty { item.genres } ?: item.genres,
                )

                var discoveredSeasons: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap()
                if (!isManga && !isNovel && !isMovieEntry && addonDetail?.seasons.isNullOrEmpty()) {
                    discoveredSeasons = episodeMetadataRepository.getAllSeasonsAndEpisodes(
                        MediaDetail(
                            item = enrichedItem,
                            originalTitle = resolvedMeta?.romajiTitle.orEmpty(),
                        ),
                    )
                }

                var seasonList: List<SeasonInfo> = when {
                    addonDetail?.seasons?.isNotEmpty() == true -> addonDetail.seasons.sortedBy { it.seasonNumber }
                    discoveredSeasons.size > 1 -> {
                        val hasExplicitTitleSeason = resolvedMeta != null &&
                            EpisodeMetadataMatcher.extractSeasonNumber(EpisodeMetadataMatcher.cleanShowTitle(resolvedMeta.title)) != null
                        val s1DiscoveredCount = discoveredSeasons[1]?.size ?: 0
                        val allowMultiFromTvMaze = !useAniList ||
                            addonDetail != null ||
                            epTotal <= 1 ||
                            (!hasExplicitTitleSeason && abs(s1DiscoveredCount - epTotal) <= 2)
                        if (allowMultiFromTvMaze) {
                            sortSeasonKeys(discoveredSeasons.keys).map { s ->
                                SeasonInfo(
                                    seasonNumber = s,
                                    totalEpisodes = discoveredSeasons[s]?.size?.coerceAtLeast(1) ?: 1,
                                    resolutions = emptyList(),
                                )
                            }
                        } else {
                            listOf(SeasonInfo(1, epTotal.coerceAtLeast(1), emptyList()))
                        }
                    }
                    discoveredSeasons.size == 1 &&
                        (discoveredSeasons.values.firstOrNull()?.size ?: 0) > epTotal -> {
                        val (sNum, epMap) = discoveredSeasons.entries.first()
                        val count = maxOf(epMap.keys.filter { it > 0 }.maxOrNull() ?: 0, epMap.size, epTotal)
                        listOf(SeasonInfo(sNum, count, emptyList()))
                    }
                    !isMovieEntry -> listOf(SeasonInfo(1, epTotal.coerceAtLeast(1), emptyList()))
                    else -> emptyList()
                }

                val metaBySeason = linkedMapOf<Int, Map<Int, EpisodeMetadata>>()
                discoveredSeasons.forEach { (s, map) ->
                    if (seasonList.any { it.seasonNumber == s }) {
                        metaBySeason[s] = map
                    }
                }
                if (seedMap.isNotEmpty()) {
                    metaBySeason[1] = mergeEpisodeMaps(seedMap, metaBySeason[1].orEmpty())
                }

                val activeSeason = if (resumeSeasonHint != null && seasonList.any { it.seasonNumber == resumeSeasonHint }) {
                    resumeSeasonHint
                } else {
                    seasonList.firstOrNull()?.seasonNumber ?: 1
                }
                val activeEp = resumeEpHint?.takeIf { activeSeason == resumeSeasonHint } ?: 1
                val activeSeasonSeed = mergeEpisodeMaps(metaBySeason[activeSeason].orEmpty(), _uiState.value.episodeMetadataByEp)
                val initialCast = (resolvedMeta?.cast.orEmpty() + addonDetail?.cast.orEmpty()).deduplicatedByName()
                val dubTracks = if (availableLangs.size > 1) {
                    availableLangs.map { code ->
                        DubTrack(
                            subjectId = code,
                            languageName = when (code.lowercase()) {
                                "sub" -> "Subtitled"
                                "dub" -> "Dubbed (EN)"
                                "raw" -> "Raw"
                                else -> code.uppercase()
                            },
                            languageCode = code,
                            isOriginal = code.equals("sub", ignoreCase = true),
                        )
                    }
                } else {
                    emptyList()
                }

                _uiState.update { state ->
                    state.copy(
                        selectedDetail = addonDetail,
                        seasons = seasonList,
                        selectedSeason = activeSeason,
                        stremioSelectedSeason = activeSeason,
                        selectedEpisode = activeEp,
                        episodeMetadataBySeason = metaBySeason.toMap(),
                        episodeMetadataByEp = activeSeasonSeed,
                        cast = initialCast,
                        dubs = dubTracks,
                        isLoadingDetail = if (isManga && manifest == null) true else false,
                        matchStatus = when {
                            addonDetail != null -> AddonMatchStatus.MATCHED
                            isManga && manifest == null -> AddonMatchStatus.RESOLVING
                            useAniList && !isVirtual && !isManga -> AddonMatchStatus.FALLBACK
                            else -> AddonMatchStatus.IDLE
                        },
                        preferredLanguage = if (availableLangs.isNotEmpty() && state.preferredLanguage !in availableLangs) {
                            availableLangs.first()
                        } else {
                            state.preferredLanguage
                        },
                        preferredQuality = if (availableQuals.isNotEmpty() && state.preferredQuality !in availableQuals) {
                            availableQuals.first()
                        } else {
                            state.preferredQuality
                        },
                    )
                }

                if ((isManga || isNovel) && manifest == null) {
                    val targetContentType = if (isNovel) "novel" else "manga"
                    val titlesToTry = listOfNotNull(
                        resolvedMeta?.title,
                        item.title,
                        resolvedMeta?.romajiTitle,
                    ).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { normalizeTitle(it) }
                    val bridgeRes = resolveReadingDetailFromInstalledAddons(
                        targetContentType = targetContentType,
                        titlesToTry = titlesToTry,
                        fallbackTitle = enrichedItem.title,
                    )
                    if (_uiState.value.selectedItem?.id == item.id) {
                        val bridgedDetail = bridgeRes.detail
                        if (bridgeRes.allSources.isNotEmpty() && bridgedDetail != null && bridgedDetail.episodes.isNotEmpty()) {
                            val saved = rememberedReadingStore.getEffective(item.id, isNovel = isNovel)
                            val matchedSaved = saved?.let { res ->
                                RememberedReadingMatcher.findBestMatch(
                                    choice = res.choice,
                                    sources = bridgeRes.allSources.map {
                                        RememberedReadingMatcher.SourceCandidate(
                                            key = it.key,
                                            providerId = it.provider.id,
                                            providerName = it.provider.name,
                                            availableLanguages = extractChapterLanguages(it.detail.episodes),
                                        )
                                    },
                                    strictLanguage = res.scope != RememberedReadingScope.TITLE,
                                )
                            }
                            val activeOption = bridgeRes.allSources.firstOrNull { it.key == matchedSaved?.sourceKey }
                                ?: bridgeRes.allSources.first()
                            matchedReadingManifest = activeOption.manifest
                            matchedReadingProvider = activeOption.provider
                            val activeDetail = activeOption.detail
                            val availableLangs = extractChapterLanguages(activeDetail.episodes)
                            val initialLang = matchedSaved?.language?.takeIf { it == "all" || it in availableLangs }
                                ?: pickInitialChapterLanguage(availableLangs, preferredMangaLang)
                            val filteredEps = filterChapterEpisodes(activeDetail.episodes, initialLang)
                            val chMap = filteredEps.associate { ep ->
                                ep.number to EpisodeMetadata(
                                    seasonNumber = 1,
                                    episodeNumber = ep.number,
                                    title = ep.title,
                                    thumbnailUrl = ep.thumbnailUrl,
                                )
                            }
                            _uiState.update { state ->
                                state.copy(
                                    jsDetail = activeDetail,
                                    availableMangaSources = bridgeRes.allSources,
                                    selectedMangaSourceKey = activeOption.key,
                                    availableChapterLanguages = availableLangs,
                                    selectedChapterLanguage = initialLang,
                                    seasons = listOf(SeasonInfo(1, filteredEps.size.coerceAtLeast(1), emptyList())),
                                    selectedSeason = 1,
                                    episodeMetadataBySeason = mapOf(1 to chMap),
                                    episodeMetadataByEp = chMap,
                                    isLoadingDetail = false,
                                    matchStatus = AddonMatchStatus.MATCHED,
                                    playbackError = null,
                                )
                            }
                        } else {
                            _uiState.update { state ->
                                state.copy(
                                    isLoadingDetail = false,
                                    matchStatus = AddonMatchStatus.FALLBACK,
                                    playbackError = bridgeRes.error,
                                )
                            }
                        }
                    }
                }

                if (!isManga && !isNovel && (epTotal > 1 || seasonList.size > 1 || !isMovieEntry)) {
                    loadRichEpisodeMetadataForItem(
                        item = enrichedItem,
                        seasonNumber = activeSeason,
                        totalSeasons = seasonList.size.coerceAtLeast(1),
                        totalEpisodes = seasonList.firstOrNull { it.seasonNumber == activeSeason }?.totalEpisodes ?: epTotal,
                        originalTitle = resolvedMeta?.romajiTitle.orEmpty(),
                        defaultDurationMinutes = resolvedMeta?.durationMinutes ?: 0,
                        seed = activeSeasonSeed,
                    )
                    if (initialCast.isEmpty()) {
                        launch {
                            val fetchedCast = episodeMetadataRepository.getCastForShow(
                                title = enrichedItem.title,
                                originalTitle = resolvedMeta?.romajiTitle.orEmpty(),
                                releaseYear = enrichedItem.releaseYear.toIntOrNull(),
                            )
                            if (fetchedCast.isNotEmpty() && _uiState.value.selectedItem?.id == item.id) {
                                _uiState.update { it.copy(cast = fetchedCast.deduplicatedByName()) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun sortSeasonKeys(keys: Iterable<Int>): List<Int> {
        val distinct = keys.distinct()
        return distinct.filter { it > 0 }.sorted() + distinct.filter { it <= 0 }.sorted()
    }

    private fun buildStremioEpisodeMetaSeed(
        stremioMeta: StremioMetaDetail?,
        season: Int,
    ): Map<Int, EpisodeMetadata> {
        val list = stremioMeta?.seasons?.get(season).orEmpty()
        return list.associate { ep ->
            ep.episode to EpisodeMetadata(
                seasonNumber = season,
                episodeNumber = ep.episode,
                title = ep.title,
                overview = ep.overview,
                airDate = ep.released,
                durationMinutes = ep.durationMinutes,
                thumbnailUrl = ep.thumbnail,
                rating = ep.rating.ifBlank { stremioMeta?.rating.orEmpty() },
            )
        }
    }

    private fun buildAniListEpisodeMetaSeed(meta: AniListMediaMeta?): Map<Int, EpisodeMetadata> {
        if (meta == null) return emptyMap()
        val result = linkedMapOf<Int, EpisodeMetadata>()
        val fallbackRating = meta.averageScore?.takeIf { it > 0 }?.let {
            String.format(java.util.Locale.US, "%.1f", it / 10.0)
        }.orEmpty()
        meta.streamingEpisodes.forEachIndexed { idx, sEp ->
            val match = Regex("""(?i)episode\s+(\d+)\s*[-–:]?\s*(.*)""").find(sEp.title)
            val epNum = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (idx + 1)
            val cleanTitle = match?.groupValues?.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() } ?: sEp.title
            result[epNum] = EpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = epNum,
                title = cleanTitle,
                airDate = if (epNum == 1) meta.startDate else "",
                durationMinutes = meta.durationMinutes,
                thumbnailUrl = sEp.thumbnail,
                rating = fallbackRating,
            )
        }
        return result
    }

    private fun mergeEpisodeMaps(
        primary: Map<Int, EpisodeMetadata>,
        secondary: Map<Int, EpisodeMetadata>,
    ): Map<Int, EpisodeMetadata> {
        val allKeys = (primary.keys + secondary.keys).toSet()
        return allKeys.associateWith { ep ->
            val a = primary[ep]
            val b = secondary[ep]
            when {
                a == null -> b!!
                b == null -> a
                else -> EpisodeMetadata(
                    seasonNumber = a.seasonNumber,
                    episodeNumber = ep,
                    title = a.title.ifBlank { b.title },
                    overview = a.overview.ifBlank { b.overview },
                    airDate = a.airDate.ifBlank { b.airDate },
                    durationMinutes = if (a.durationMinutes > 0) a.durationMinutes else b.durationMinutes,
                    thumbnailUrl = a.thumbnailUrl.ifBlank { b.thumbnailUrl },
                    rating = a.rating.ifBlank { b.rating },
                    isFiller = a.isFiller || b.isFiller,
                    isRecap = a.isRecap || b.isRecap,
                )
            }
        }
    }

    private suspend fun loadTrackerSeriesEpisodeMetadata(
        selectedId: String,
        enrichedItem: MediaItem,
        resumeSeasonHint: Int?,
        resumeEpHint: Int?,
    ) {
        val discovered = episodeMetadataRepository.getAllSeasonsAndEpisodes(
            MediaDetail(item = enrichedItem),
        )
        if (_uiState.value.selectedItem?.id != selectedId) return
        if (discovered.isNotEmpty()) {
            val seasonList = sortSeasonKeys(discovered.keys).map { s ->
                val epMap = discovered[s].orEmpty()
                val count = maxOf(
                    epMap.keys.filter { it > 0 }.maxOrNull() ?: 0,
                    epMap.size,
                    1,
                )
                SeasonInfo(
                    seasonNumber = s,
                    totalEpisodes = count,
                    resolutions = emptyList(),
                )
            }
            val activeSeason = if (resumeSeasonHint != null && seasonList.any { it.seasonNumber == resumeSeasonHint }) {
                resumeSeasonHint
            } else {
                seasonList.firstOrNull()?.seasonNumber ?: 1
            }
            val activeEp = resumeEpHint?.takeIf { activeSeason == resumeSeasonHint } ?: 1
            _uiState.update { state ->
                state.copy(
                    seasons = seasonList,
                    selectedSeason = activeSeason,
                    stremioSelectedSeason = activeSeason,
                    selectedEpisode = activeEp,
                    episodeMetadataBySeason = discovered,
                    episodeMetadataByEp = discovered[activeSeason].orEmpty(),
                    isLoadingEpisodeMeta = false,
                )
            }
            return
        }
        // Fallback for anime/series absent from TVMaze (queries Jikan/public metadata only, never streams).
        loadRichEpisodeMetadataForItem(
            item = enrichedItem,
            seasonNumber = resumeSeasonHint ?: 1,
            totalSeasons = maxOf(resumeSeasonHint ?: 1, 1),
            totalEpisodes = maxOf(resumeEpHint ?: 1, 1),
            originalTitle = "",
            defaultDurationMinutes = 0,
            seed = emptyMap(),
        )
    }

    private fun loadRichEpisodeMetadataForItem(
        item: MediaItem,
        seasonNumber: Int,
        totalSeasons: Int,
        totalEpisodes: Int,
        originalTitle: String,
        defaultDurationMinutes: Int,
        seed: Map<Int, EpisodeMetadata>,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEpisodeMeta = true) }
            val syntheticDetail = MediaDetail(
                item = item,
                originalTitle = originalTitle,
                seasons = listOf(
                    SeasonInfo(
                        seasonNumber = seasonNumber,
                        totalEpisodes = totalEpisodes,
                        resolutions = emptyList(),
                    ),
                ),
                totalSeasons = totalSeasons,
            )
            val fetched = episodeMetadataRepository.getEpisodeTitlesForSeason(
                detail = syntheticDetail,
                seasonNumber = seasonNumber,
                targetEpisodeHint = 1,
            ).mapValues { (_, ep) ->
                if (ep.durationMinutes <= 0 && defaultDurationMinutes > 0) {
                    ep.copy(durationMinutes = defaultDurationMinutes)
                } else {
                    ep
                }
            }
            if (_uiState.value.selectedItem?.id == item.id) {
                _uiState.update { state ->
                    val existingSeasonMap = state.episodeMetadataBySeason[seasonNumber].orEmpty()
                    val mergedSeasonMap = mergeEpisodeMaps(
                        primary = fetched,
                        secondary = mergeEpisodeMaps(existingSeasonMap, seed),
                    )
                    val updatedBySeason = state.episodeMetadataBySeason.toMutableMap().apply {
                        put(seasonNumber, mergedSeasonMap)
                    }
                    val updatedSeasons = if (mergedSeasonMap.isNotEmpty()) {
                        val maxDiscovered = maxOf(
                            mergedSeasonMap.keys.filter { it > 0 }.maxOrNull() ?: 0,
                            mergedSeasonMap.size,
                        )
                        val existingIdx = state.seasons.indexOfFirst { it.seasonNumber == seasonNumber }
                        if (existingIdx >= 0) {
                            state.seasons.toMutableList().apply {
                                val prev = this[existingIdx]
                                if (maxDiscovered > prev.totalEpisodes) {
                                    this[existingIdx] = prev.copy(totalEpisodes = maxDiscovered)
                                }
                            }
                        } else {
                            (state.seasons + SeasonInfo(seasonNumber, maxDiscovered.coerceAtLeast(1), emptyList()))
                                .sortedBy { it.seasonNumber }
                        }
                    } else {
                        state.seasons
                    }
                    state.copy(
                        seasons = updatedSeasons,
                        episodeMetadataBySeason = updatedBySeason,
                        episodeMetadataByEp = if (state.selectedSeason == seasonNumber) mergedSeasonMap else state.episodeMetadataByEp,
                        isLoadingEpisodeMeta = false,
                    )
                }
            }
        }
    }

    fun cancelActiveStreamLoads() {
        streamPickerJob?.cancel()
        streamPickerJob = null
        sourcesSheetJob?.cancel()
        sourcesSheetJob = null
        readingPickerJob?.cancel()
        readingPickerJob = null
        chapterResolveJob?.cancel()
        chapterResolveJob = null
        nextChapterPrefetchJob?.cancel()
        nextChapterPrefetchJob = null
        downloadPrepJob?.cancel()
        downloadPrepJob = null
        _uiState.update {
            it.copy(
                isStreamPickerLoading = false,
                isResolvingSources = false,
                isReadingPickerLoading = false,
                isResolvingPlayback = false,
                resolvingEpisode = 0,
                isPreparingDownload = false,
            )
        }
    }

    private fun cancelAllDetailAndStreamLoads() {
        downloadedEpisodesJob?.cancel()
        downloadedEpisodesJob = null
        detailLoadJob?.cancel()
        detailLoadJob = null
        cancelActiveStreamLoads()
    }

    fun closeItemDetail() {
        cancelAllDetailAndStreamLoads()
        _uiState.update {
            it.copy(
                selectedItem = null,
                selectedAniListMeta = null,
                selectedDetail = null,
                jsDetail = null,
                stremioMeta = null,
                seasons = emptyList(),
                selectedSeason = 1,
                selectedEpisode = 1,
                stremioSelectedSeason = 1,
                episodeMetadataBySeason = emptyMap(),
                episodeMetadataByEp = emptyMap(),
                cast = emptyList(),
                dubs = emptyList(),
                isLoadingEpisodeMeta = false,
                isLoadingDetail = false,
                matchStatus = AddonMatchStatus.IDLE,
                isResolvingSources = false,
                showSourcesSheet = false,
                sourcesSheetEpisode = 0,
                availableSourceResults = emptyList(),
                sourcesError = null,
                showStreamPickerSheet = false,
                isStreamPickerLoading = false,
                streamPickerItem = null,
                streamPickerDetail = null,
                streamPickerResults = emptyList(),
                streamPickerError = null,
                streamPickerHasRemembered = false,
                streamPickerSavedLabel = "",
                streamPickerSavedScope = null,
                showReadingPickerSheet = false,
                isReadingPickerLoading = false,
                readingPickerItem = null,
                readingPickerSources = emptyList(),
                readingPickerError = null,
                readingPickerHasRemembered = false,
                readingPickerSavedLabel = "",
                readingPickerSavedScope = null,
                readingPickerSavedSourceKey = "",
                readingPickerSavedLanguage = "",
                isResolvingPlayback = false,
                resolvingEpisode = 0,
                playbackError = null,
                fallbackEmbedPayload = null,
                showDownloadSheet = false,
                isPreparingDownload = false,
                isQueueingDownloads = false,
                downloadStreams = emptyList(),
                downloadSubtitles = emptyList(),
                downloadError = null,
                subjectDownloads = emptyList(),
                downloadingEpisode = 0,
                downloadStatusMessage = null,
                downloadedEpisodes = emptySet(),
            )
        }
    }

    fun dismissSourcesSheet() {
        sourcesSheetJob?.cancel()
        sourcesSheetJob = null
        _uiState.update {
            it.copy(
                showSourcesSheet = false,
                isResolvingSources = false,
            )
        }
    }

    fun dismissStreamPicker() {
        streamPickerJob?.cancel()
        streamPickerJob = null
        _uiState.update {
            it.copy(
                showStreamPickerSheet = false,
                isStreamPickerLoading = false,
                streamPickerItem = null,
                streamPickerDetail = null,
                streamPickerResults = emptyList(),
                streamPickerError = null,
                streamPickerHasRemembered = false,
                streamPickerSavedLabel = "",
                streamPickerSavedScope = null,
            )
        }
    }

    private fun rememberedStreamKey(item: MediaItem): String =
        item.detailPath.ifBlank { item.id }

    fun forgetRememberedStream(item: MediaItem) {
        val isSeries = _uiState.value.streamPickerIsSeries
        viewModelScope.launch {
            val key = rememberedStreamKey(item)
            rememberedStreamStore.clearEffective(key, isSeries)
            val remaining = rememberedStreamStore.getEffective(key, isSeries)
            _uiState.update {
                it.copy(
                    streamPickerHasRemembered = remaining != null,
                    streamPickerSavedLabel = remaining?.choice?.summaryLabel().orEmpty(),
                    streamPickerSavedScope = remaining?.scope,
                )
            }
        }
    }

    /**
     * Resolves playable streams for both single addons and virtual tracker catalogs.
     * - M3U live IPTV single-URL entries launch directly when [forcePicker] is false.
     * - Single addons with their own stream/JS/CS3/REST endpoint remain strictly isolated.
     * - When [forcePicker] is false and a saved preference exists (for this title, or as a
     *   global language & quality default for series/movies), auto-launches the matching stream.
     * - Otherwise opens [StreamSourcesPickerSheet] so the user can choose a stream and save
     *   their preferred language & quality for this title, all series, all movies, or both.
     */
    fun openStreamPickerForPlay(
        item: MediaItem,
        season: Int = 1,
        episode: Int = 1,
        forcePicker: Boolean = false,
        detail: AddonSeriesDetail? = null,
        onLaunchNativePlayer: (PlaybackLaunchPayload) -> Unit,
    ) {
        val safe = allowNsfwContent
        if (!safe && !ContentSafetyFilter.isSafe(item)) {
            _uiState.update {
                it.copy(
                    playbackError = "Playback blocked: NSFW / 18+ content is turned off in Settings.",
                    fallbackEmbedPayload = null,
                )
            }
            return
        }

        val stateSnap = _uiState.value
        val activeManifest = stateSnap.addon?.manifest
        val stremioMeta = stateSnap.stremioMeta
        val effDetail = detail ?: stateSnap.selectedDetail
        val isSeries = stateSnap.seasons.isNotEmpty() ||
            (stremioMeta?.seasons?.isNotEmpty() == true) ||
            (effDetail?.totalEpisodes ?: 0) > 1 ||
            (stateSnap.selectedAniListMeta?.episodes ?: 0) > 1 ||
            (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val effSeason = if (isSeries) season.coerceAtLeast(1) else 0
        val effEp = if (isSeries) episode.coerceAtLeast(1) else 0
        val mediaKey = rememberedStreamKey(item)

        streamPickerJob?.cancel()
        streamPickerJob = viewModelScope.launch {
            // 0. Live IPTV single-URL M3U entry: play directly unless user explicitly opened Sources.
            val m3uEntry = resolveM3uEntry(item, activeManifest)
            if (m3uEntry != null) {
                val m3uStream = M3uPlaylistParser.toStreamSource(
                    entry = m3uEntry,
                    addonId = activeManifest?.id ?: stateSnap.addonId,
                    addonName = activeManifest?.name ?: "Sports Playlist",
                )
                val m3uResult = ProviderResolutionResult(
                    providerId = m3uStream.providerId,
                    providerName = m3uStream.providerName,
                    streams = listOf(m3uStream),
                    subtitles = emptyList(),
                )
                if (!forcePicker) {
                    launchPickedStream(
                        item = item,
                        detail = effDetail,
                        season = 0,
                        episode = 0,
                        providerId = m3uStream.providerId,
                        stream = m3uStream,
                        allResults = listOf(m3uResult),
                        onLaunchNativePlayer = onLaunchNativePlayer,
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            showStreamPickerSheet = true,
                            isStreamPickerLoading = false,
                            streamPickerItem = item,
                            streamPickerDetail = effDetail,
                            streamPickerSeason = 0,
                            streamPickerEpisode = 0,
                            streamPickerIsSeries = false,
                            streamPickerResults = listOf(m3uResult),
                            streamPickerError = null,
                            streamPickerHasRemembered = false,
                            streamPickerSavedLabel = "",
                            streamPickerSavedScope = null,
                        )
                    }
                }
                return@launch
            }

            val savedEffective = rememberedStreamStore.getEffective(mediaKey, isSeries)
            val savedChoice = savedEffective?.choice
            val savedScope = savedEffective?.scope
            val willAutoTry = !forcePicker && savedChoice != null
            if (willAutoTry) {
                _uiState.update {
                    it.copy(
                        selectedEpisode = effEp.coerceAtLeast(1),
                        isResolvingPlayback = true,
                        resolvingEpisode = effEp,
                        playbackError = null,
                        fallbackEmbedPayload = null,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        selectedEpisode = effEp.coerceAtLeast(1),
                        showStreamPickerSheet = true,
                        isStreamPickerLoading = true,
                        streamPickerItem = item,
                        streamPickerDetail = effDetail,
                        streamPickerSeason = effSeason,
                        streamPickerEpisode = effEp,
                        streamPickerIsSeries = isSeries,
                        streamPickerResults = emptyList(),
                        streamPickerError = null,
                        streamPickerHasRemembered = savedChoice != null,
                        streamPickerSavedLabel = savedChoice?.summaryLabel().orEmpty(),
                        streamPickerSavedScope = savedScope,
                        playbackError = null,
                        fallbackEmbedPayload = null,
                    )
                }
            }

            val enabledAddons = addonRepository.getEnabledAddons()
            val jsDecodedSrc = decodeJsDetailPath(item.detailPath)
            val jsDetailSrc = stateSnap.jsDetail
            val isJsItem = activeManifest != null && (jsDecodedSrc != null || jsDetailSrc != null)
            val activeJsProv = if (isJsItem && activeManifest != null) {
                jsDecodedSrc?.let { (_, pid, _) ->
                    activeManifest.resolvedProviders.firstOrNull { it.id == pid }
                } ?: pickActiveJsProvider(activeManifest)
            } else {
                null
            }
            val targetCategories = strictTargetCategoriesFor(activeManifest, item.category, activeJsProv)
            val isSportsItem = AddonContentCategory.SPORTS in targetCategories || AddonContentCategory.LIVE in targetCategories
            val cleanDetailType = item.detailPath.trim().lowercase()
                .takeIf { it.isNotBlank() && !it.startsWith("js::") && !it.startsWith("cs3::") && !it.startsWith("m3u::") && !it.startsWith("/") && !it.startsWith("http") }
            val rawType = stremioMeta?.type?.ifBlank { null }
                ?: cleanDetailType
                ?: if (isSeries) "series" else "movie"
            val resolvedYear = item.releaseYear.takeIf { it.length == 4 }
                ?: stremioMeta?.releaseYear?.takeIf { it.length == 4 }
                ?: jsDetailSrc?.releaseYear?.takeIf { it.length == 4 }
                ?: stateSnap.selectedAniListMeta?.seasonYear?.toString()
            val resolvedTitle = stateSnap.selectedAniListMeta?.title?.ifBlank { null }
                ?: stremioMeta?.title?.ifBlank { null }
                ?: jsDetailSrc?.title?.ifBlank { null }
                ?: item.title

            val results = mutableListOf<ProviderResolutionResult>()
            var resolvedError: String? = null
            val useStrictGlobal = savedScope != null && savedScope != RememberedStreamScope.TITLE

            if (isJsItem && activeManifest != null) {
                // Strict single-addon isolation for JS / native CS3 extensions.
                val epJs = jsDetailSrc?.episodes?.firstOrNull { it.season == effSeason && it.number == effEp }
                    ?: jsDetailSrc?.episodes?.firstOrNull { it.number == effEp }
                    ?: jsDetailSrc?.episodes?.getOrNull((effEp - 1).coerceAtLeast(0))
                if (activeJsProv != null && epJs != null) {
                    val isCs3Source = item.detailPath.startsWith("cs3::") ||
                        (activeJsProv.format.equals("cs3", true) &&
                            nativeExtensionManager.hasExecutableExtension(activeManifest.id, activeJsProv.id))
                    val jsRes = if (isCs3Source) {
                        nativeExtensionManager.resolveStreams(
                            manifest = activeManifest,
                            provider = activeJsProv,
                            subjectId = item.id,
                            season = effSeason,
                            episode = epJs.number,
                            title = resolvedTitle,
                            year = resolvedYear.orEmpty(),
                            directDataUrl = epJs.url,
                        )
                    } else {
                        nuvioJsRunner.resolveJsEpisodeStreams(
                            manifest = activeManifest,
                            provider = activeJsProv,
                            episodeUrl = epJs.url,
                            episodeNumber = epJs.number,
                            title = resolvedTitle,
                            season = effSeason,
                        )
                    }
                    results.add(jsRes)
                    if (jsRes.streams.isEmpty()) {
                        resolvedError = jsRes.error?.takeIf { it.isNotBlank() }
                            ?: "No playable streams found on ${activeJsProv.name}."
                    }
                } else {
                    resolvedError = "No playable streams found on ${activeJsProv?.name ?: activeManifest.name}."
                }
            } else {
                // Lock to the active addon whenever it provides its own stream/bridge endpoint.
                val lockToActiveAddon = activeManifest != null &&
                    (activeManifest.supportsStremioStream || activeManifest.supportsRestStreamBridge)
                val scopedAddons = if (lockToActiveAddon && activeManifest != null) {
                    enabledAddons.filter { it.manifest.id == activeManifest.id }
                } else {
                    enabledAddons
                }

                val stremioCatalogAddons = scopedAddons.filter {
                    it.manifest.isStremioHttp &&
                        (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.manifest.supportedCategories())) &&
                        it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(targetCategories) }
                }
                val stremioStreamAddons = scopedAddons.map { it.manifest }.filter {
                    it.supportsStremioStream &&
                        (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.supportedCategories()))
                }
                val epItem = if (isSeries) {
                    stremioMeta?.seasons?.get(effSeason)?.firstOrNull { it.episode == effEp }
                } else {
                    null
                }
                val baseVideoId = epItem?.videoId?.ifBlank { null }
                    ?: stremioMeta?.defaultVideoId?.takeIf { it.isNotBlank() }
                    ?: if (item.id.startsWith("tt", ignoreCase = true) || item.id.contains(':')) {
                        StremioHttpClient.formatVideoId(item.id, effSeason.coerceAtLeast(1), effEp.coerceAtLeast(1), isSeries)
                    } else if (item.detailPath.startsWith("tt", ignoreCase = true)) {
                        StremioHttpClient.formatVideoId(item.detailPath, effSeason.coerceAtLeast(1), effEp.coerceAtLeast(1), isSeries)
                    } else if (isSportsItem && stremioCatalogAddons.isEmpty()) {
                        null
                    } else if (stremioCatalogAddons.isNotEmpty()) {
                        stremioHttpClient.resolveImdbIdByTitle(
                            catalogAddons = stremioCatalogAddons,
                            title = resolvedTitle,
                            isSeries = isSeries,
                            year = resolvedYear,
                            allowNsfwContent = safe,
                        )?.let { StremioHttpClient.formatVideoId(it.second, effSeason.coerceAtLeast(1), effEp.coerceAtLeast(1), isSeries) }
                    } else {
                        null
                    }
                val metaSkips = extractStremioMetaSkips(stremioMeta, effSeason, effEp, isSeries)
                val embeddedStreams = epItem?.streams.orEmpty()
                val resultsMutex = Mutex()

                suspend fun publishResult(res: ProviderResolutionResult) {
                    val snapshot = resultsMutex.withLock {
                        val existingIdx = results.indexOfFirst {
                            res.providerId.isNotBlank() && it.providerId == res.providerId
                        }
                        if (existingIdx >= 0) {
                            if (res.streams.isNotEmpty() || results[existingIdx].streams.isEmpty()) {
                                results[existingIdx] = res
                            }
                        } else {
                            results.add(res)
                        }
                        if (res.streams.isNotEmpty()) {
                            results.filter { it.streams.isNotEmpty() }
                        } else {
                            null
                        }
                    }
                    if (snapshot != null && !willAutoTry) {
                        _uiState.update { state ->
                            if (!state.showStreamPickerSheet || state.streamPickerItem?.id != item.id) {
                                state
                            } else {
                                state.copy(
                                    streamPickerResults = snapshot,
                                    streamPickerError = null,
                                )
                            }
                        }
                    }
                }

                if (embeddedStreams.isNotEmpty()) {
                    publishResult(
                        ProviderResolutionResult(
                            providerId = activeManifest?.id ?: "stremio_meta",
                            providerName = activeManifest?.let { "${it.resolvedEcosystem.displayName} • ${it.name}" } ?: "Addon Meta",
                            streams = embeddedStreams,
                            subtitles = emptyList(),
                            skipSegments = metaSkips,
                        ),
                    )
                }

                val bridgeAddons = scopedAddons.map { it.manifest }.filter {
                    it.supportsRestStreamBridge &&
                        (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.supportedCategories()))
                }

                // Launch every addon pool concurrently and push each playable result the instant it arrives!
                coroutineScope {
                    stremioStreamAddons.forEach { streamManifest ->
                        launch {
                            val candidateBase = epItem?.videoId?.ifBlank { null }
                                ?: stremioMeta?.defaultVideoId?.takeIf { it.isNotBlank() }
                                ?: item.detailPath.takeIf { it.startsWith("tt", true) }
                                ?: item.id
                            val prefixMatches = streamManifest.stremioIdPrefixes.isEmpty() ||
                                streamManifest.stremioIdPrefixes.any { candidateBase.startsWith(it, ignoreCase = true) }
                            val targetPair: Pair<String, String>? = when {
                                prefixMatches && (candidateBase.startsWith("tt", ignoreCase = true) || candidateBase.contains(':') || streamManifest.stremioIdPrefixes.isEmpty()) ->
                                    rawType to StremioHttpClient.formatVideoId(candidateBase, effSeason.coerceAtLeast(1), effEp.coerceAtLeast(1), isSeries)
                                baseVideoId != null && (streamManifest.stremioIdPrefixes.isEmpty() ||
                                    streamManifest.stremioIdPrefixes.any { baseVideoId.startsWith(it, ignoreCase = true) }) ->
                                    rawType to baseVideoId
                                stremioCatalogAddons.isNotEmpty() && streamManifest.stremioIdPrefixes.isNotEmpty() -> {
                                    stremioHttpClient.resolveIdByTitle(
                                        catalogAddons = stremioCatalogAddons,
                                        title = resolvedTitle,
                                        isSeries = isSeries,
                                        year = resolvedYear,
                                        allowNsfwContent = safe,
                                        preferredPrefixes = streamManifest.stremioIdPrefixes,
                                    )?.let { (t, id) -> t to StremioHttpClient.formatVideoId(id, effSeason.coerceAtLeast(1), effEp.coerceAtLeast(1), isSeries) }
                                }
                                else -> null
                            }
                            if (targetPair == null || !streamManifest.supportsStremioResource("stream", targetPair.first, targetPair.second)) {
                                return@launch
                            }
                            val res = stremioHttpClient.fetchStreams(streamManifest, targetPair.first, targetPair.second)
                            publishResult(
                                ProviderResolutionResult(
                                    providerId = streamManifest.id,
                                    providerName = streamManifest.name,
                                    streams = res.streams,
                                    subtitles = res.subtitles,
                                    skipSegments = SkipSegmentParser.merge(res.skipSegments, metaSkips),
                                    error = when {
                                        res.streams.isNotEmpty() -> null
                                        res.hadTorrentOnlyStreams -> "Returned P2P torrent-only results (HTTPS required)"
                                        !res.httpError.isNullOrBlank() -> res.httpError
                                        else -> "No streams found on ${streamManifest.name}"
                                    },
                                ),
                            )
                        }
                    }

                    if (baseVideoId != null && stremioStreamAddons.isNotEmpty()) {
                        launch {
                            val subAddons = enabledAddons.map { it.manifest }.filter {
                                it.supportsStremioSubtitlesFor(rawType, baseVideoId) &&
                                    isStreamCategoryCompatible(targetCategories, it.supportedCategories())
                            }
                            if (subAddons.isNotEmpty()) {
                                val extSubs = coroutineScope {
                                    subAddons.map { subManifest ->
                                        async {
                                            runCatching {
                                                stremioHttpClient.fetchSubtitles(
                                                    manifest = subManifest,
                                                    type = rawType,
                                                    videoId = baseVideoId,
                                                    filename = "",
                                                    videoSize = 0L,
                                                )
                                            }.getOrDefault(emptyList())
                                        }
                                    }.awaitAll().flatten().distinctBy { it.url }
                                }
                                if (extSubs.isNotEmpty()) {
                                    publishResult(
                                        ProviderResolutionResult(
                                            providerId = "stremio_subtitles",
                                            providerName = "External Subtitles",
                                            streams = emptyList(),
                                            subtitles = extSubs,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    bridgeAddons.forEach { bridgeManifest ->
                        launch {
                            val res = restEmbedAddonClient.fetchBridgeStreams(
                                manifest = bridgeManifest,
                                subjectId = effDetail?.animeId?.ifBlank { item.id } ?: item.detailPath.ifBlank { item.id },
                                season = effSeason,
                                episode = effEp,
                                title = resolvedTitle,
                            )
                            if (res != null && res.streams.isNotEmpty()) {
                                publishResult(res)
                            }
                        }
                    }

                    if (!lockToActiveAddon) {
                        launch {
                            providerManager.resolveProviderRepoAddons(
                                enabledAddons = enabledAddons.map { it.manifest },
                                subjectId = baseVideoId?.substringBefore(':') ?: item.detailPath.ifBlank { item.id },
                                season = effSeason,
                                episode = effEp,
                                title = resolvedTitle,
                                releaseYear = resolvedYear.orEmpty(),
                                allowedCategories = targetCategories,
                                onResult = { res -> publishResult(res) },
                            )
                        }
                    }

                    if (!isSportsItem && !lockToActiveAddon && activeManifest == null) {
                        launch {
                            val nativeRes = resolveNativeEpisode(
                                item = item,
                                detail = effDetail,
                                epNumber = effEp.coerceAtLeast(1),
                                seasonNumber = effSeason.coerceAtLeast(1),
                                meta = stateSnap.selectedAniListMeta ?: aniListMetaCache[item.id],
                                preferredLang = stateSnap.preferredLanguage,
                                allowNsfw = safe,
                                allowedCategories = targetCategories,
                            ).getOrNull()
                            if (nativeRes != null && nativeRes.streams.isNotEmpty()) {
                                nativeRes.streams.groupBy { it.providerName.ifBlank { "Aperture Catalog" } }.forEach { (pName, pStreams) ->
                                    publishResult(
                                        ProviderResolutionResult(
                                            providerId = pStreams.firstOrNull()?.providerId ?: "native",
                                            providerName = pName,
                                            streams = pStreams,
                                            subtitles = nativeRes.subtitles,
                                            skipSegments = nativeRes.skipSegments,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                val hasPlayable = results.any { it.streams.isNotEmpty() }
                if (!hasPlayable) {
                    resolvedError = results.firstNotNullOfOrNull { it.error?.takeIf { msg -> msg.isNotBlank() } }
                        ?: when {
                            isSportsItem ->
                                "No playable live sports streams returned for \"${item.title}\"."
                            activeManifest != null && activeManifest.isStremioHttp && !activeManifest.supportsStremioStream && stremioStreamAddons.isEmpty() ->
                                "${activeManifest.name} only provides catalog & info (no streams). Install a stream addon in Settings → Addons."
                            stremioStreamAddons.isEmpty() && bridgeAddons.isEmpty() ->
                                "No stream addon enabled. Install a stream addon in Settings → Addons to play \"${item.title}\"."
                            else ->
                                "No playable streams found. Check your enabled addons in Settings → Addons."
                        }
                }
            }

            // Auto-play remembered stream if found!
            if (willAutoTry && savedChoice != null) {
                val matched = rememberedStreamStore.findMatchingStream(
                    choice = savedChoice,
                    results = results,
                    strictLanguageAndQuality = useStrictGlobal,
                )
                if (matched != null) {
                    _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0) }
                    val matchedProv = results.firstOrNull { r -> r.streams.any { it.url == matched.url && it.id == matched.id } }
                    launchPickedStream(
                        item = item,
                        detail = effDetail,
                        season = effSeason,
                        episode = effEp,
                        providerId = matchedProv?.providerId ?: savedChoice.providerId,
                        stream = matched,
                        allResults = results,
                        onLaunchNativePlayer = onLaunchNativePlayer,
                    )
                    return@launch
                }
            }

            val hasAnyPlayable = results.any { it.streams.isNotEmpty() }
            val fallbackEmbed = if (!hasAnyPlayable && !isJsItem && activeManifest != null && !activeManifest.isStremioHttp && !activeManifest.isProviderRepo) {
                buildEmbedPayload(item, effDetail, effEp.coerceAtLeast(1), stateSnap.selectedAniListMeta ?: aniListMetaCache[item.id])
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    isResolvingPlayback = false,
                    resolvingEpisode = 0,
                    showStreamPickerSheet = true,
                    isStreamPickerLoading = false,
                    streamPickerItem = item,
                    streamPickerDetail = effDetail,
                    streamPickerSeason = effSeason,
                    streamPickerEpisode = effEp,
                    streamPickerIsSeries = isSeries,
                    streamPickerResults = results,
                    streamPickerError = if (hasAnyPlayable) null else resolvedError,
                    streamPickerHasRemembered = savedChoice != null,
                    streamPickerSavedLabel = savedChoice?.summaryLabel().orEmpty(),
                    streamPickerSavedScope = savedScope,
                    fallbackEmbedPayload = fallbackEmbed,
                )
            }
        }
    }

    fun selectStreamFromPicker(
        providerId: String,
        providerName: String,
        stream: StreamSource,
        saveScope: RememberedStreamScope?,
        onLaunchNativePlayer: (PlaybackLaunchPayload) -> Unit,
    ) {
        // Stop any remaining background stream fetches immediately once the user picks one.
        streamPickerJob?.cancel()
        streamPickerJob = null
        val snap = _uiState.value
        val item = snap.streamPickerItem ?: snap.selectedItem ?: return
        val detail = snap.streamPickerDetail ?: snap.selectedDetail
        val results = snap.streamPickerResults
        val season = snap.streamPickerSeason
        val episode = snap.streamPickerEpisode
        if (saveScope != null) {
            viewModelScope.launch {
                rememberedStreamStore.save(
                    mediaId = rememberedStreamKey(item),
                    providerId = providerId,
                    providerName = providerName,
                    stream = stream,
                    scope = saveScope,
                )
                if (saveScope != RememberedStreamScope.TITLE) {
                    val res = RememberedStreamMatcher.extractResolution(stream)
                    if (res > 0) {
                        preferencesRepository.updatePreferredQuality(if (res >= 2160) "2160p" else "${res}p")
                    }
                    val lang = RememberedStreamMatcher.extractLanguage(stream)
                    if (lang.isNotBlank() && lang != "dual" && lang != "sub" && lang != "dub") {
                        preferencesRepository.updatePreferredAudioLanguage(lang)
                    }
                }
            }
        }
        dismissStreamPicker()
        launchPickedStream(
            item = item,
            detail = detail,
            season = season,
            episode = episode,
            providerId = providerId,
            stream = stream,
            allResults = results,
            onLaunchNativePlayer = onLaunchNativePlayer,
        )
    }

    private fun launchPickedStream(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        season: Int,
        episode: Int,
        providerId: String,
        stream: StreamSource,
        allResults: List<ProviderResolutionResult>,
        onLaunchNativePlayer: (PlaybackLaunchPayload) -> Unit,
    ) {
        val snap = _uiState.value
        val sameSelectedItem = snap.selectedItem?.id == item.id
        val allStreams = allResults.flatMap { it.streams }.distinctBy { it.url }
        val allSubs = allResults.flatMap { it.subtitles }.distinctBy { it.url }
        val chosenIdx = allStreams.indexOfFirst { it.id == stream.id || it.url == stream.url }.coerceAtLeast(0)
        val stremioMeta = if (sameSelectedItem) snap.stremioMeta else null
        val jsDetail = if (sameSelectedItem) snap.jsDetail else null
        val snapSeasons = if (sameSelectedItem) snap.seasons else emptyList()
        val snapMetaBySeason = if (sameSelectedItem) snap.episodeMetadataBySeason else emptyMap()
        val snapMetaByEp = if (sameSelectedItem) snap.episodeMetadataByEp else emptyMap()
        val meta = (if (sameSelectedItem) snap.selectedAniListMeta else null) ?: aniListMetaCache[item.id]
        val isSeries = season > 0
        val metaSkips = extractStremioMetaSkips(stremioMeta, season, episode, isSeries)
        val allSkips = SkipSegmentParser.merge(
            allResults.flatMap { it.skipSegments },
            allStreams.flatMap { it.skipSegments },
            metaSkips,
        )
        val totalEps = maxOf(
            snapSeasons.firstOrNull { it.seasonNumber == season }?.totalEpisodes ?: 0,
            stremioMeta?.seasons?.get(season)?.size ?: 0,
            detail?.totalEpisodes ?: 0,
            meta?.episodes ?: 0,
            if (isSeries) jsDetail?.episodes?.count { it.season == season } ?: 0 else 0,
        )
        val episodeTitles = if (isSeries) {
            buildMap {
                stremioMeta?.seasons?.get(season).orEmpty()
                    .forEach { if (it.title.isNotBlank()) put(it.episode, it.title) }
                snapMetaBySeason[season].orEmpty()
                    .forEach { (ep, epMeta) -> if (epMeta.title.isNotBlank()) put(ep, epMeta.title) }
                snapMetaByEp
                    .forEach { (ep, epMeta) -> if (epMeta.title.isNotBlank()) put(ep, epMeta.title) }
            }
        } else {
            emptyMap()
        }
        val resolvedSeasons = if (isSeries) {
            snapSeasons.ifEmpty {
                stremioMeta?.seasons?.keys?.let(::sortSeasonKeys)?.map { s ->
                    SeasonInfo(
                        seasonNumber = s,
                        totalEpisodes = stremioMeta.seasons[s]?.size?.coerceAtLeast(1) ?: 1,
                        resolutions = emptyList(),
                    )
                }.orEmpty()
            }.ifEmpty {
                listOf(
                    SeasonInfo(
                        seasonNumber = season.coerceAtLeast(1),
                        totalEpisodes = totalEps.coerceAtLeast(episode.coerceAtLeast(1)),
                        resolutions = emptyList(),
                    ),
                )
            }
        } else {
            emptyList()
        }
        val allSeasonMeta = if (isSeries && sameSelectedItem) {
            buildAllSeasonMetadata(
                snap = snap,
                activeSeason = season,
                activeSeasonMap = snapMetaBySeason[season].orEmpty() + snapMetaByEp,
            )
        } else {
            emptyMap()
        }
        val playbackHints = if (isSeries && sameSelectedItem) buildEpisodePlaybackHints(snap) else emptyMap()
        observeDownloadsForSubject(item.id)
        onLaunchNativePlayer(
            PlaybackLaunchPayload(
                subjectId = item.id,
                detailPath = item.detailPath.ifBlank { item.id },
                title = stremioMeta?.title?.ifBlank { item.title }
                    ?: jsDetail?.title?.ifBlank { item.title }
                    ?: meta?.title?.ifBlank { item.title }
                    ?: item.title,
                posterUrl = stremioMeta?.posterUrl?.ifBlank { item.posterUrl }
                    ?: jsDetail?.cover?.ifBlank { item.posterUrl }
                    ?: meta?.posterUrl?.ifBlank { item.posterUrl }
                    ?: item.posterUrl,
                backdropUrl = stremioMeta?.backdropUrl?.ifBlank { item.backdropUrl }
                    ?: jsDetail?.backdrop?.ifBlank { item.backdropUrl }
                    ?: meta?.backdropUrl?.ifBlank { item.backdropUrl }
                    ?: item.backdropUrl,
                categoryValue = item.category.subjectTypeValue,
                season = season,
                episode = episode,
                totalEpisodesInSeason = totalEps,
                streams = allStreams.ifEmpty { listOf(stream) },
                subtitles = allSubs,
                initialStreamIndex = chosenIdx,
                dubs = if (sameSelectedItem) snap.dubs else emptyList(),
                skipSegments = allSkips,
                episodeTitles = episodeTitles,
                addonId = providerId.ifBlank { stream.providerId }.ifBlank { snap.addon?.manifest?.id ?: snap.addonId },
                sourceItemId = item.id,
                releaseYear = stremioMeta?.releaseYear?.ifBlank { item.releaseYear }
                    ?: item.releaseYear.ifBlank { meta?.seasonYear?.toString().orEmpty() },
                originalTitle = meta?.romajiTitle.orEmpty(),
                seasons = resolvedSeasons,
                episodeMetadataBySeason = allSeasonMeta,
                episodePlaybackHints = playbackHints,
            ),
        )
    }

    fun openSourcesForEpisode(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        episode: Int,
    ) {
        if (_uiState.value.isResolvingSources) return
        val epNumber = episode.coerceAtLeast(1)
        val safe = allowNsfwContent
        val stateSnap = _uiState.value
        val activeManifest = stateSnap.addon?.manifest

        _uiState.update {
            it.copy(
                isResolvingSources = true,
                showSourcesSheet = true,
                sourcesSheetEpisode = epNumber,
                availableSourceResults = emptyList(),
                sourcesError = null,
            )
        }

        sourcesSheetJob?.cancel()
        sourcesSheetJob = viewModelScope.launch {
            val stremioMeta = stateSnap.stremioMeta
            val season = if (stateSnap.seasons.isNotEmpty() || stremioMeta?.seasons?.isNotEmpty() == true) {
                stateSnap.selectedSeason
            } else 1
            val isSeries = stateSnap.seasons.isNotEmpty() ||
                (stremioMeta?.seasons?.isNotEmpty() == true) ||
                (detail?.totalEpisodes ?: 0) > 1 ||
                (stateSnap.selectedAniListMeta?.episodes ?: 0) > 1 ||
                (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
            val cleanDetailType = item.detailPath.trim().lowercase()
                .takeIf { it.isNotBlank() && !it.startsWith("js::") && !it.startsWith("cs3::") && !it.startsWith("m3u::") && !it.startsWith("/") && !it.startsWith("http") }
            val rawType = stremioMeta?.type?.ifBlank { null }
                ?: cleanDetailType
                ?: if (isSeries) "series" else "movie"

            val m3uEntry = resolveM3uEntry(item, activeManifest)
            if (m3uEntry != null) {
                val m3uStream = M3uPlaylistParser.toStreamSource(
                    entry = m3uEntry,
                    addonId = activeManifest?.id ?: stateSnap.addonId,
                    addonName = activeManifest?.name ?: "Sports Playlist",
                )
                val m3uResult = ProviderResolutionResult(
                    providerId = m3uStream.providerId,
                    providerName = m3uStream.providerName,
                    streams = listOf(m3uStream),
                    subtitles = emptyList(),
                )
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        availableSourceResults = listOf(m3uResult),
                        sourcesError = null,
                    )
                }
                return@launch
            }

            val enabledAddons = addonRepository.getEnabledAddons()
            val jsDecodedSrc = decodeJsDetailPath(item.detailPath)
            val jsDetailSrc = stateSnap.jsDetail
            val isJsItem = activeManifest != null && (jsDecodedSrc != null || jsDetailSrc != null)
            val activeJsProvForSources = if (isJsItem && activeManifest != null) {
                jsDecodedSrc?.let { (_, pid, _) ->
                    activeManifest.resolvedProviders.firstOrNull { it.id == pid }
                } ?: pickActiveJsProvider(activeManifest)
            } else {
                null
            }
            val targetCategories = strictTargetCategoriesFor(activeManifest, item.category, activeJsProvForSources)
            val isSportsItem = AddonContentCategory.SPORTS in targetCategories || AddonContentCategory.LIVE in targetCategories
            val results = mutableListOf<ProviderResolutionResult>()

            // 0. Active JS or native CS3 provider episode stream: strictly isolated, never falls back to other addons/providers.
            if (isJsItem && activeManifest != null) {
                val epJs = jsDetailSrc?.episodes?.firstOrNull { it.season == season && it.number == epNumber }
                    ?: jsDetailSrc?.episodes?.firstOrNull { it.number == epNumber }
                    ?: jsDetailSrc?.episodes?.getOrNull(epNumber - 1)
                if (activeJsProvForSources != null && epJs != null) {
                    val isCs3Source = item.detailPath.startsWith("cs3::") ||
                        (activeJsProvForSources.format.equals("cs3", true) &&
                            nativeExtensionManager.hasExecutableExtension(activeManifest.id, activeJsProvForSources.id))
                    results.add(
                        if (isCs3Source) {
                            nativeExtensionManager.resolveStreams(
                                manifest = activeManifest,
                                provider = activeJsProvForSources,
                                subjectId = item.id,
                                season = season,
                                episode = epJs.number,
                                title = jsDetailSrc?.title?.ifBlank { item.title } ?: item.title,
                                year = jsDetailSrc?.releaseYear.orEmpty(),
                                directDataUrl = epJs.url,
                            )
                        } else {
                            nuvioJsRunner.resolveJsEpisodeStreams(
                                manifest = activeManifest,
                                provider = activeJsProvForSources,
                                episodeUrl = epJs.url,
                                episodeNumber = epJs.number,
                                title = jsDetailSrc?.title?.ifBlank { item.title } ?: item.title,
                                season = season,
                            )
                        },
                    )
                }
                if (_uiState.value.selectedItem?.id == item.id) {
                    val hasAny = results.any { it.streams.isNotEmpty() }
                    _uiState.update {
                        it.copy(
                            isResolvingSources = false,
                            availableSourceResults = results,
                            sourcesError = if (hasAny) null else {
                                results.firstNotNullOfOrNull { r -> r.error?.takeIf { msg -> msg.isNotBlank() } }
                                    ?: "No playable streams found on ${activeJsProvForSources?.name ?: activeManifest.name}."
                            },
                        )
                    }
                }
                return@launch
            }

            // Lock to the active addon whenever it provides its own stream/bridge endpoint.
            val lockToActiveAddon = activeManifest != null &&
                (activeManifest.supportsStremioStream || activeManifest.supportsRestStreamBridge)
            val scopedAddons = if (lockToActiveAddon && activeManifest != null) {
                enabledAddons.filter { it.manifest.id == activeManifest.id }
            } else {
                enabledAddons
            }

            // 1. Stremio-protocol addons (strictly primary-category matched, or locked to active addon)
            val stremioStreamAddons = scopedAddons
                .map { it.manifest }
                .filter {
                    it.supportsStremioStream &&
                        (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.supportedCategories()))
                }
            val stremioCatalogAddons = scopedAddons.filter {
                it.manifest.isStremioHttp &&
                    (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.manifest.supportedCategories())) &&
                    it.manifest.stremioCatalogs.any { cat -> cat.matchesCategories(targetCategories) }
            }
            val epItem = stremioMeta?.seasons?.get(season)?.firstOrNull { it.episode == epNumber }
            val baseVideoId = epItem?.videoId?.ifBlank { null }
                ?: stremioMeta?.defaultVideoId?.takeIf { it.isNotBlank() }
                ?: if (item.id.startsWith("tt", ignoreCase = true) || item.id.contains(':')) {
                    StremioHttpClient.formatVideoId(item.id, season, epNumber, isSeries)
                } else if (isSportsItem && stremioCatalogAddons.isEmpty()) {
                    null
                } else {
                    val imdbPair = stremioHttpClient.resolveImdbIdByTitle(
                        catalogAddons = stremioCatalogAddons,
                        title = stateSnap.selectedAniListMeta?.title ?: item.title,
                        isSeries = isSeries,
                        year = stateSnap.selectedAniListMeta?.seasonYear?.toString() ?: item.releaseYear.takeIf { it.length == 4 },
                        allowNsfwContent = safe,
                    )
                    imdbPair?.let { StremioHttpClient.formatVideoId(it.second, season, epNumber, isSeries) }
                }
            val metaSkips = extractStremioMetaSkips(stremioMeta, season, epNumber, isSeries)
            val embeddedStreams = epItem?.streams.orEmpty()
            if (embeddedStreams.isNotEmpty()) {
                results.add(
                    ProviderResolutionResult(
                        providerId = activeManifest?.id ?: "stremio_meta",
                        providerName = activeManifest?.let { "${it.resolvedEcosystem.displayName} • ${it.name}" } ?: "Addon Meta",
                        streams = embeddedStreams,
                        subtitles = emptyList(),
                        skipSegments = metaSkips,
                    ),
                )
            }

            val stremioVideoId = baseVideoId
            val resolvedTitleForMatch = stateSnap.selectedAniListMeta?.title ?: stremioMeta?.title?.ifBlank { item.title } ?: item.title
            val resolvedYearForMatch = stateSnap.selectedAniListMeta?.seasonYear?.toString() ?: item.releaseYear.takeIf { it.length == 4 }
            if (stremioStreamAddons.isNotEmpty()) {
                val stremioRes = coroutineScope {
                    stremioStreamAddons.map { streamManifest ->
                        async {
                            val candidateBase = epItem?.videoId?.ifBlank { null }
                                ?: stremioMeta?.defaultVideoId?.takeIf { it.isNotBlank() }
                                ?: item.id
                            val prefixMatches = streamManifest.stremioIdPrefixes.isEmpty() ||
                                streamManifest.stremioIdPrefixes.any { candidateBase.startsWith(it, ignoreCase = true) }
                            val targetPair: Pair<String, String>? = when {
                                prefixMatches && (candidateBase.startsWith("tt", ignoreCase = true) || candidateBase.contains(':') || streamManifest.stremioIdPrefixes.isEmpty()) ->
                                    rawType to StremioHttpClient.formatVideoId(candidateBase, season, epNumber, isSeries)
                                stremioVideoId != null && (streamManifest.stremioIdPrefixes.isEmpty() ||
                                    streamManifest.stremioIdPrefixes.any { stremioVideoId.startsWith(it, ignoreCase = true) }) ->
                                    rawType to stremioVideoId
                                stremioCatalogAddons.isNotEmpty() && streamManifest.stremioIdPrefixes.isNotEmpty() -> {
                                    stremioHttpClient.resolveIdByTitle(
                                        catalogAddons = stremioCatalogAddons,
                                        title = resolvedTitleForMatch,
                                        isSeries = isSeries,
                                        year = resolvedYearForMatch,
                                        allowNsfwContent = safe,
                                        preferredPrefixes = streamManifest.stremioIdPrefixes,
                                    )?.let { (t, id) -> t to StremioHttpClient.formatVideoId(id, season, epNumber, isSeries) }
                                }
                                else -> null
                            }
                            if (targetPair == null || !streamManifest.supportsStremioResource("stream", targetPair.first, targetPair.second)) {
                                return@async null
                            }
                            val res = stremioHttpClient.fetchStreams(streamManifest, targetPair.first, targetPair.second)
                            ProviderResolutionResult(
                                providerId = streamManifest.id,
                                providerName = "${streamManifest.resolvedEcosystem.displayName} • ${streamManifest.name}",
                                streams = res.streams,
                                subtitles = res.subtitles,
                                skipSegments = SkipSegmentParser.merge(res.skipSegments, metaSkips),
                                error = when {
                                    res.streams.isNotEmpty() -> null
                                    res.hadTorrentOnlyStreams -> "Returned P2P torrent-only results (HTTPS required)"
                                    !res.httpError.isNullOrBlank() -> res.httpError
                                    else -> "No streams found on ${streamManifest.name}"
                                },
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
                results.addAll(stremioRes)

                // Fetch external subtitles using the first direct stream's filename/size hints when available
                val subVideoId = stremioVideoId
                if (subVideoId != null) {
                    val firstDirect = results.flatMap { it.streams }.firstOrNull {
                        !it.format.equals("MAGNET", ignoreCase = true) &&
                            !it.format.equals("EXTERNAL", ignoreCase = true)
                    }
                    val fileHint = firstDirect?.codec?.substringBefore(" • ")
                        ?.takeIf { it.isNotBlank() && it != "notWebReady" }
                        .orEmpty()
                    val sizeHint = firstDirect?.sizeBytes ?: 0L
                    val subAddons = enabledAddons.map { it.manifest }
                        .filter {
                            it.supportsStremioSubtitlesFor(rawType, subVideoId) &&
                                isStreamCategoryCompatible(targetCategories, it.supportedCategories())
                        }
                    if (subAddons.isNotEmpty()) {
                        val extSubs = coroutineScope {
                            subAddons.map { subManifest ->
                                async {
                                    runCatching {
                                        stremioHttpClient.fetchSubtitles(
                                            manifest = subManifest,
                                            type = rawType,
                                            videoId = subVideoId,
                                            filename = fileHint,
                                            videoSize = sizeHint,
                                        )
                                    }.getOrDefault(emptyList())
                                }
                            }.awaitAll().flatten().distinctBy { it.url }
                        }
                        if (extSubs.isNotEmpty()) {
                            results.add(
                                ProviderResolutionResult(
                                    providerId = "stremio_subtitles",
                                    providerName = "External Subtitles",
                                    streams = emptyList(),
                                    subtitles = extSubs,
                                ),
                            )
                        }
                    }
                }
            }

            // 2. REST bridge addons (locked to active addon or strictly same primary category)
            val bridgeAddons = scopedAddons.map { it.manifest }.filter {
                it.supportsRestStreamBridge &&
                    (lockToActiveAddon || isStreamCategoryCompatible(targetCategories, it.supportedCategories()))
            }
            if (bridgeAddons.isNotEmpty()) {
                val bridgeRes = coroutineScope {
                    bridgeAddons.map { bridgeManifest ->
                        async {
                            restEmbedAddonClient.fetchBridgeStreams(
                                manifest = bridgeManifest,
                                subjectId = detail?.animeId?.ifBlank { item.id } ?: item.id,
                                season = if (isSeries) season else 0,
                                episode = if (isSeries) epNumber else 0,
                                title = stateSnap.selectedAniListMeta?.title ?: item.title,
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
                results.addAll(bridgeRes)
            }

            // 3. Multi-provider repositories (strictly locked when active addon provides its own streams)
            val repoResults = if (lockToActiveAddon) {
                emptyList()
            } else {
                providerManager.resolveProviderRepoAddons(
                    enabledAddons = enabledAddons.map { it.manifest },
                    subjectId = stremioVideoId?.substringBefore(':') ?: item.id,
                    season = if (isSeries) season else 0,
                    episode = if (isSeries) epNumber else 0,
                    title = stateSnap.selectedAniListMeta?.title ?: item.title,
                    releaseYear = stateSnap.selectedAniListMeta?.seasonYear?.toString()
                        ?: item.releaseYear.takeIf { it.length == 4 }.orEmpty(),
                    allowedCategories = targetCategories,
                )
            }
            results.addAll(repoResults)

            // 4. Direct Aperture catalog addon (only when not locked to a different addon and not Sports)
            if (!isSportsItem && !lockToActiveAddon && activeManifest == null) {
                val nativeRes = resolveNativeEpisode(
                    item = item,
                    detail = detail,
                    epNumber = epNumber,
                    seasonNumber = season,
                    meta = stateSnap.selectedAniListMeta ?: aniListMetaCache[item.id],
                    preferredLang = stateSnap.preferredLanguage,
                    allowNsfw = safe,
                    allowedCategories = targetCategories,
                ).getOrNull()
                if (nativeRes != null && nativeRes.streams.isNotEmpty()) {
                    val grouped = nativeRes.streams.groupBy { it.providerName.ifBlank { "Aperture Catalog" } }
                    grouped.forEach { (pName, pStreams) ->
                        results.add(
                            ProviderResolutionResult(
                                providerId = pStreams.firstOrNull()?.providerId ?: "native",
                                providerName = pName,
                                streams = pStreams,
                                subtitles = nativeRes.subtitles,
                                skipSegments = nativeRes.skipSegments,
                            ),
                        )
                    }
                }
            }

            if (_uiState.value.selectedItem?.id == item.id) {
                val hasAny = results.any { it.streams.isNotEmpty() }
                _uiState.update {
                    it.copy(
                        isResolvingSources = false,
                        availableSourceResults = results,
                        sourcesError = if (!hasAny) {
                            when {
                                isSportsItem ->
                                    "No playable live sports streams returned by your enabled sports addons for \"${item.title}\"."
                                activeManifest != null && activeManifest.isStremioHttp && !activeManifest.supportsStremioStream && stremioStreamAddons.isEmpty() ->
                                    "${activeManifest.name} only provides catalog & info (no streams). Install a Stremio stream addon in Settings → Addons to play \"${item.title}\"."
                                stremioStreamAddons.isEmpty() && bridgeAddons.isEmpty() && repoResults.isEmpty() ->
                                    "No stream addon enabled. Install a Stremio stream addon (or Nuvio/REST stream addon) in Settings → Addons to play \"${item.title}\"."
                                else ->
                                    "No playable HTTPS sources returned across your installed Stremio, Nuvio, CloudStream, Zangetsu, or Aperture addons."
                            }
                        } else null,
                    )
                }
            }
        }
    }

    fun playStreamFromSources(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        episode: Int,
        stream: StreamSource,
        onLaunchNativePlayer: (PlaybackLaunchPayload) -> Unit,
    ) {
        val snap = _uiState.value
        val results = snap.availableSourceResults
        val allStreams = results.flatMap { it.streams }.distinctBy { it.url }
        val allSubs = results.flatMap { it.subtitles }.distinctBy { it.url }
        val chosenIdx = allStreams.indexOfFirst { it.id == stream.id || it.url == stream.url }.coerceAtLeast(0)
        val stremioMeta = snap.stremioMeta
        val meta = snap.selectedAniListMeta ?: aniListMetaCache[item.id]
        val isSeries = snap.seasons.isNotEmpty() ||
            (stremioMeta?.seasons?.isNotEmpty() == true) ||
            (detail?.totalEpisodes ?: 0) > 1 ||
            (meta?.episodes ?: 0) > 1 ||
            (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val season = if (isSeries) snap.selectedSeason else 0
        val epNumber = if (isSeries) episode.coerceAtLeast(1) else 0
        val metaSkips = extractStremioMetaSkips(stremioMeta, season, epNumber, isSeries)
        val allSkips = SkipSegmentParser.merge(
            results.flatMap { it.skipSegments },
            allStreams.flatMap { it.skipSegments },
            metaSkips,
        )
        val totalEps = maxOf(
            snap.seasons.firstOrNull { it.seasonNumber == season }?.totalEpisodes ?: 0,
            stremioMeta?.seasons?.get(season)?.size ?: 0,
            detail?.totalEpisodes ?: 0,
            meta?.episodes ?: 0,
        )
        val mergedTitles = (snap.episodeMetadataBySeason[season].orEmpty() + snap.episodeMetadataByEp)
            .mapValues { it.value.title }
        val resolvedSeasons = if (isSeries) {
            snap.seasons.ifEmpty {
                stremioMeta?.seasons?.keys?.let(::sortSeasonKeys)?.map { s ->
                    SeasonInfo(
                        seasonNumber = s,
                        totalEpisodes = stremioMeta.seasons[s]?.size?.coerceAtLeast(1) ?: 1,
                        resolutions = emptyList(),
                    )
                }.orEmpty()
            }.ifEmpty {
                listOf(SeasonInfo(seasonNumber = season.coerceAtLeast(1), totalEpisodes = totalEps.coerceAtLeast(epNumber), resolutions = emptyList()))
            }
        } else {
            emptyList()
        }
        val allSeasonMeta = if (isSeries) buildAllSeasonMetadata(snap, season, snap.episodeMetadataByEp) else emptyMap()
        val playbackHints = if (isSeries) buildEpisodePlaybackHints(snap) else emptyMap()

        dismissSourcesSheet()
        onLaunchNativePlayer(
            PlaybackLaunchPayload(
                subjectId = item.id,
                detailPath = item.detailPath.ifBlank { "anime" },
                title = stremioMeta?.title?.ifBlank { item.title }
                    ?: snap.jsDetail?.title?.ifBlank { item.title }
                    ?: meta?.title?.ifBlank { item.title }
                    ?: item.title,
                posterUrl = stremioMeta?.posterUrl?.ifBlank { item.posterUrl }
                    ?: snap.jsDetail?.cover?.ifBlank { item.posterUrl }
                    ?: meta?.posterUrl?.ifBlank { item.posterUrl }
                    ?: item.posterUrl,
                backdropUrl = stremioMeta?.backdropUrl?.ifBlank { item.backdropUrl }
                    ?: snap.jsDetail?.backdrop?.ifBlank { item.backdropUrl }
                    ?: meta?.backdropUrl?.ifBlank { item.backdropUrl }
                    ?: item.backdropUrl,
                categoryValue = item.category.subjectTypeValue,
                season = season,
                episode = epNumber,
                totalEpisodesInSeason = totalEps,
                streams = allStreams.ifEmpty { listOf(stream) },
                subtitles = allSubs,
                initialStreamIndex = chosenIdx,
                dubs = snap.dubs,
                skipSegments = allSkips,
                episodeTitles = mergedTitles,
                addonId = stream.providerId.ifBlank { snap.addon?.manifest?.id ?: snap.addonId },
                sourceItemId = item.id,
                releaseYear = stremioMeta?.releaseYear?.ifBlank { item.releaseYear }
                    ?: meta?.seasonYear?.toString()
                    ?: item.releaseYear,
                originalTitle = meta?.romajiTitle.orEmpty(),
                seasons = resolvedSeasons,
                episodeMetadataBySeason = allSeasonMeta,
                episodePlaybackHints = playbackHints,
            ),
        )
    }

    private fun buildAllSeasonMetadata(
        snap: AddonBrowserUiState,
        activeSeason: Int,
        activeSeasonMap: Map<Int, EpisodeMetadata>,
    ): Map<Int, Map<Int, EpisodeMetadata>> {
        val out = LinkedHashMap<Int, Map<Int, EpisodeMetadata>>()
        snap.stremioMeta?.seasons?.forEach { (s, _) ->
            val seed = buildStremioEpisodeMetaSeed(snap.stremioMeta, s)
            if (seed.isNotEmpty()) out[s] = seed
        }
        snap.episodeMetadataBySeason.forEach { (s, map) ->
            out[s] = mergeEpisodeMaps(out[s].orEmpty(), map)
        }
        if (activeSeasonMap.isNotEmpty()) {
            out[activeSeason] = mergeEpisodeMaps(out[activeSeason].orEmpty(), activeSeasonMap)
        }
        return out
    }

    private fun buildEpisodePlaybackHints(
        snap: AddonBrowserUiState,
    ): Map<Pair<Int, Int>, EpisodePlaybackHint> {
        val hints = LinkedHashMap<Pair<Int, Int>, EpisodePlaybackHint>()
        snap.stremioMeta?.seasons?.forEach { (s, eps) ->
            eps.forEach { ep ->
                if (ep.videoId.isNotBlank()) {
                    hints[s to ep.episode] = EpisodePlaybackHint(videoId = ep.videoId)
                }
            }
        }
        snap.jsDetail?.episodes?.forEach { ep ->
            val s = ep.season.coerceAtLeast(1)
            val prev = hints[s to ep.number]
            if (ep.url.isNotBlank()) {
                hints[s to ep.number] = (prev ?: EpisodePlaybackHint()).copy(episodeUrl = ep.url)
            }
        }
        return hints
    }

    fun clearPlaybackError() {
        _uiState.update { it.copy(playbackError = null, fallbackEmbedPayload = null) }
    }

    fun clearDownloadStatus() {
        _uiState.update { it.copy(downloadStatusMessage = null) }
    }

    private fun observeDownloadsForSubject(subjectId: String) {
        if (subjectId.isBlank()) return
        downloadedEpisodesJob?.cancel()
        downloadedEpisodesJob = viewModelScope.launch {
            mediaDownloadManager.observeSubjectDownloads(subjectId).collect { list ->
                _uiState.update { state ->
                    val isSeries = state.seasons.isNotEmpty()
                    val activeSeason = state.selectedSeason
                    val episodes = list
                        .filter { !isSeries || it.season == activeSeason || it.season <= 0 }
                        .map { if (it.episode > 0) it.episode else 1 }
                        .toSet()
                    state.copy(
                        subjectDownloads = list,
                        downloadedEpisodes = episodes,
                    )
                }
            }
        }
    }

    /**
     * Resolves the selected anime episode into a direct stream [PlaybackLaunchPayload]
     * so playback launches Aperture's exact same native ExoPlayer ([PlayerScreen])
     * instead of switching to a separate WebView player.
     */
    fun playEpisodeInNativePlayer(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        episode: Int,
        meta: AniListMediaMeta? = _uiState.value.selectedAniListMeta ?: aniListMetaCache[item.id],
        onLaunchNativePlayer: (PlaybackLaunchPayload) -> Unit,
    ) {
        if (_uiState.value.isResolvingPlayback) return
        val epNumber = episode.coerceAtLeast(1)
        val safe = allowNsfwContent

        if (!safe && !ContentSafetyFilter.isSafe(item)) {
            _uiState.update {
                it.copy(
                    playbackError = "Playback blocked: NSFW / 18+ content is turned off in Settings.",
                    fallbackEmbedPayload = null,
                )
            }
            return
        }

        val stateSnapshot = _uiState.value
        val activeSeason = stateSnapshot.selectedSeason.coerceAtLeast(1)
        val preferredLang = stateSnapshot.preferredLanguage
        val preferredQuality = stateSnapshot.preferredQuality

        val isManga = stateSnapshot.isMangaCatalog ||
            item.category == MediaCategory.MANGA ||
            meta?.mediaType == AniListMediaType.MANGA
        if (isManga && stateSnapshot.addon == null) {
            _uiState.update {
                it.copy(
                    playbackError = "Install and enable a Manga addon in Settings → Addons to open reader chapters.",
                    fallbackEmbedPayload = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                selectedEpisode = epNumber,
                isResolvingPlayback = true,
                resolvingEpisode = epNumber,
                playbackError = null,
                fallbackEmbedPayload = null,
            )
        }

        viewModelScope.launch {
            val activeManifest = stateSnapshot.addon?.manifest
            val m3uEntry = resolveM3uEntry(item, activeManifest)
            val jsDecoded = decodeJsDetailPath(item.detailPath)
            val jsDetailSnap = stateSnapshot.jsDetail
            val isJsItem = m3uEntry == null && activeManifest != null && (jsDecoded != null || jsDetailSnap != null)
            val useMultiStream = m3uEntry == null && (activeManifest == null || activeManifest.isStremioHttp || activeManifest.isProviderRepo)
            val resolvedResult = when {
                m3uEntry != null -> {
                    val m3uStream = M3uPlaylistParser.toStreamSource(
                        entry = m3uEntry,
                        addonId = activeManifest?.id ?: stateSnapshot.addonId,
                        addonName = activeManifest?.name ?: "Sports Playlist",
                    )
                    Result.success(
                        ResolvedNativeEpisode(
                            bestMatch = item,
                            nativeDetail = null,
                            effectiveSubjectId = item.id,
                            effectiveSlug = item.detailPath,
                            resolvedTitle = m3uEntry.title,
                            effectiveSeason = 0,
                            effectiveEpisode = 0,
                            totalEpisodes = 1,
                            audioLabel = m3uEntry.badgeLabel,
                            streams = listOf(m3uStream),
                            subtitles = emptyList(),
                            skipSegments = emptyList(),
                        ),
                    )
                }
                isJsItem && activeManifest != null -> {
                    val prov = jsDecoded?.let { (_, pid, _) ->
                        activeManifest.resolvedProviders.firstOrNull { it.id == pid }
                    } ?: pickActiveJsProvider(activeManifest)
                    val epItem = jsDetailSnap?.episodes?.firstOrNull { it.season == activeSeason && it.number == epNumber }
                        ?: jsDetailSnap?.episodes?.firstOrNull { it.number == epNumber }
                        ?: jsDetailSnap?.episodes?.getOrNull(epNumber - 1)
                    val jsRes = if (prov != null && epItem != null) {
                        val isCs3Source = item.detailPath.startsWith("cs3::") ||
                            (prov.format.equals("cs3", true) &&
                                nativeExtensionManager.hasExecutableExtension(activeManifest.id, prov.id))
                        if (isCs3Source) {
                            nativeExtensionManager.resolveStreams(
                                manifest = activeManifest,
                                provider = prov,
                                subjectId = item.id,
                                season = activeSeason,
                                episode = epItem.number,
                                title = jsDetailSnap?.title?.ifBlank { item.title } ?: item.title,
                                year = jsDetailSnap?.releaseYear.orEmpty(),
                                directDataUrl = epItem.url,
                            )
                        } else {
                            nuvioJsRunner.resolveJsEpisodeStreams(
                                manifest = activeManifest,
                                provider = prov,
                                episodeUrl = epItem.url,
                                episodeNumber = epItem.number,
                                title = jsDetailSnap?.title?.ifBlank { item.title } ?: item.title,
                                season = activeSeason,
                            )
                        }
                    } else null
                    if (jsRes != null && jsRes.streams.isNotEmpty()) {
                        Result.success(
                            ResolvedNativeEpisode(
                                bestMatch = item,
                                nativeDetail = null,
                                effectiveSubjectId = item.id,
                                effectiveSlug = item.detailPath,
                                resolvedTitle = jsDetailSnap?.title?.ifBlank { item.title } ?: item.title,
                                effectiveSeason = epItem?.season ?: activeSeason,
                                effectiveEpisode = epItem?.number ?: epNumber,
                                totalEpisodes = jsDetailSnap?.episodes?.count { it.season == (epItem?.season ?: activeSeason) }
                                    ?.takeIf { it > 0 } ?: (jsDetailSnap?.episodes?.size ?: epNumber),
                                audioLabel = prov?.name ?: activeManifest.name,
                                streams = jsRes.streams,
                                subtitles = jsRes.subtitles,
                                skipSegments = SkipSegmentParser.merge(
                                    jsRes.skipSegments,
                                    jsRes.streams.flatMap { it.skipSegments },
                                    extractStremioMetaSkips(
                                        stremioMeta = stateSnapshot.stremioMeta,
                                        season = epItem?.season ?: activeSeason,
                                        epNumber = epItem?.number ?: epNumber,
                                        isSeries = (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS),
                                    ),
                                ),
                            ),
                        )
                    } else {
                        // Strict isolation: never fall back from an active JS provider to other addons/categories.
                        Result.failure(
                            IllegalStateException(
                                jsRes?.error?.takeIf { it.isNotBlank() }
                                    ?: "No playable stream found on ${prov?.name ?: activeManifest.name}.",
                            ),
                        )
                    }
                }
                useMultiStream -> resolveStremioEpisode(
                    manifest = activeManifest,
                    item = item,
                    stremioMeta = stateSnapshot.stremioMeta,
                    season = activeSeason,
                    epNumber = epNumber,
                    allowNsfw = safe,
                )
                else -> {
                    val strictCategories = strictTargetCategoriesFor(activeManifest, item.category)
                    val primaryNative = resolveNativeEpisode(
                        item = item,
                        detail = detail,
                        epNumber = epNumber,
                        seasonNumber = activeSeason,
                        meta = meta,
                        preferredLang = preferredLang,
                        allowNsfw = safe,
                        allowedCategories = strictCategories,
                        restrictedAddonId = activeManifest?.id?.takeIf {
                            activeManifest.supportsStremioStream || activeManifest.supportsRestStreamBridge
                        },
                    )
                    if (primaryNative.isSuccess) {
                        primaryNative
                    } else if (activeManifest == null || (!activeManifest.supportsStremioStream && !activeManifest.supportsRestStreamBridge)) {
                        // Only check other enabled addons strictly within the exact same primary category
                        // when the active addon does not supply its own direct stream endpoint.
                        val crossFallback = resolveStremioEpisode(
                            manifest = activeManifest,
                            item = item,
                            stremioMeta = stateSnapshot.stremioMeta,
                            season = activeSeason,
                            epNumber = epNumber,
                            allowNsfw = safe,
                        )
                        if (crossFallback.isSuccess) crossFallback else primaryNative
                    } else {
                        primaryNative
                    }
                }
            }

            val resolved = resolvedResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isResolvingPlayback = false,
                        resolvingEpisode = 0,
                        playbackError = err.message ?: "No direct stream available for Episode $epNumber in Aperture Player.",
                        fallbackEmbedPayload = if (useMultiStream) null else buildEmbedPayload(item, detail, epNumber, meta),
                    )
                }
                return@launch
            }

            observeDownloadsForSubject(item.id)

            val initialStreamIdx = PlaybackPreferenceResolver.selectPreferredStreamIndex(
                streams = resolved.streams,
                preferredQuality = if (preferredQuality.equals("auto", ignoreCase = true)) {
                    "Auto"
                } else {
                    preferredQuality
                },
            )

            _uiState.update {
                it.copy(
                    isResolvingPlayback = false,
                    resolvingEpisode = 0,
                    playbackError = null,
                    fallbackEmbedPayload = null,
                )
            }

            val stremioMetaSnap = stateSnapshot.stremioMeta
            val stremioSeasonEps = stremioMetaSnap?.seasons?.get(resolved.effectiveSeason).orEmpty()
            val episodeTitles = buildMap {
                stremioSeasonEps.forEach { if (it.title.isNotBlank()) put(it.episode, it.title) }
                stateSnapshot.episodeMetadataBySeason[resolved.effectiveSeason].orEmpty()
                    .forEach { (ep, epMeta) -> if (epMeta.title.isNotBlank()) put(ep, epMeta.title) }
                stateSnapshot.episodeMetadataByEp
                    .forEach { (ep, epMeta) -> if (epMeta.title.isNotBlank()) put(ep, epMeta.title) }
            }
            val isSeriesPayload = resolved.effectiveSeason > 0
            val payloadSeasons = if (isSeriesPayload) {
                resolved.nativeDetail?.seasons?.takeIf { it.isNotEmpty() }
                    ?: stateSnapshot.seasons.ifEmpty {
                        listOf(
                            SeasonInfo(
                                seasonNumber = resolved.effectiveSeason,
                                totalEpisodes = maxOf(
                                    resolved.totalEpisodes,
                                    resolved.effectiveEpisode,
                                ),
                                resolutions = emptyList(),
                            ),
                        )
                    }
            } else {
                emptyList()
            }
            val allSeasonMeta = if (isSeriesPayload) {
                buildAllSeasonMetadata(
                    snap = stateSnapshot,
                    activeSeason = resolved.effectiveSeason,
                    activeSeasonMap = stateSnapshot.episodeMetadataBySeason[resolved.effectiveSeason].orEmpty() +
                        stateSnapshot.episodeMetadataByEp,
                )
            } else {
                emptyMap()
            }
            val playbackHints = if (isSeriesPayload) buildEpisodePlaybackHints(stateSnapshot) else emptyMap()

            onLaunchNativePlayer(
                PlaybackLaunchPayload(
                    subjectId = resolved.effectiveSubjectId,
                    detailPath = resolved.effectiveSlug,
                    title = stremioMetaSnap?.title?.ifBlank { item.title }
                        ?: jsDetailSnap?.title?.ifBlank { item.title }
                        ?: meta?.title?.ifBlank { item.title }
                        ?: resolved.resolvedTitle,
                    posterUrl = stremioMetaSnap?.posterUrl?.ifBlank { item.posterUrl }
                        ?: jsDetailSnap?.cover?.ifBlank { item.posterUrl }
                        ?: meta?.posterUrl?.ifBlank { item.posterUrl }
                        ?: resolved.bestMatch.posterUrl,
                    backdropUrl = stremioMetaSnap?.backdropUrl?.ifBlank { item.backdropUrl }
                        ?: jsDetailSnap?.backdrop?.ifBlank { item.backdropUrl }
                        ?: meta?.backdropUrl?.ifBlank { item.backdropUrl }
                        ?: resolved.bestMatch.backdropUrl,
                    categoryValue = (resolved.nativeDetail?.item?.category ?: item.category).subjectTypeValue,
                    season = resolved.effectiveSeason,
                    episode = resolved.effectiveEpisode,
                    totalEpisodesInSeason = maxOf(
                        resolved.totalEpisodes,
                        stateSnapshot.seasons.firstOrNull { it.seasonNumber == resolved.effectiveSeason }?.totalEpisodes ?: 0,
                    ),
                    streams = resolved.streams,
                    subtitles = resolved.subtitles,
                    initialStreamIndex = initialStreamIdx,
                    dubs = resolved.nativeDetail?.dubs?.takeIf { it.isNotEmpty() } ?: stateSnapshot.dubs,
                    skipSegments = resolved.skipSegments,
                    episodeTitles = episodeTitles,
                    addonId = _uiState.value.addon?.manifest?.id ?: _uiState.value.addonId,
                    sourceItemId = item.id,
                    releaseYear = stremioMetaSnap?.releaseYear?.ifBlank { item.releaseYear }
                        ?: meta?.seasonYear?.toString()
                        ?: item.releaseYear,
                    originalTitle = meta?.romajiTitle.orEmpty(),
                    seasons = payloadSeasons,
                    episodeMetadataBySeason = allSeasonMeta,
                    episodePlaybackHints = playbackHints,
                ),
            )
        }
    }

    fun buildMediaDetailForDownload(state: AddonBrowserUiState = _uiState.value): MediaDetail? {
        val enriched = buildEnrichedSelectedMediaItem(state) ?: return null
        return MediaDetail(
            item = enriched,
            originalTitle = state.selectedAniListMeta?.romajiTitle.orEmpty(),
            contentRating = state.stremioMeta?.contentRating.orEmpty(),
            totalSeasons = state.seasons.size,
            seasons = state.seasons,
            cast = state.cast,
            dubs = state.dubs,
        )
    }

    fun dismissDownloadSheet() {
        downloadPrepJob?.cancel()
        downloadPrepJob = null
        _uiState.update { it.copy(showDownloadSheet = false, isPreparingDownload = false, downloadError = null) }
    }

    fun openDownloadSheet(season: Int, episode: Int) {
        val stateSnap = _uiState.value
        val item = stateSnap.selectedItem ?: return
        val safe = allowNsfwContent
        if (!safe && !ContentSafetyFilter.isSafe(item)) {
            _uiState.update {
                it.copy(
                    showDownloadSheet = false,
                    downloadStatusMessage = "Download blocked: NSFW / 18+ content is turned off in Settings.",
                )
            }
            return
        }
        val isSeries = stateSnap.seasons.isNotEmpty() || (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val effectiveSeason = if (isSeries) season.coerceAtLeast(1) else 0
        val effectiveEpisode = if (isSeries) episode.coerceAtLeast(1) else 0
        val initialDubId = stateSnap.dubs.firstOrNull {
            it.languageCode.equals(stateSnap.preferredLanguage, ignoreCase = true)
        }?.subjectId ?: stateSnap.dubs.firstOrNull()?.subjectId ?: ""
        val initialAudioLabel = stateSnap.dubs.firstOrNull { it.subjectId == initialDubId }?.languageName
            ?: "Original"

        _uiState.update {
            it.copy(
                showDownloadSheet = true,
                isPreparingDownload = true,
                downloadSeason = effectiveSeason,
                downloadEpisode = effectiveEpisode,
                downloadSelectedDubId = initialDubId,
                downloadAudioLabel = initialAudioLabel,
                downloadStreams = emptyList(),
                downloadSubtitles = emptyList(),
                downloadError = null,
            )
        }
        loadDownloadSources(
            season = effectiveSeason,
            episode = effectiveEpisode,
            dubSubjectId = initialDubId,
            audioLabel = initialAudioLabel,
        )
    }

    fun loadDownloadSources(
        season: Int,
        episode: Int,
        dubSubjectId: String? = null,
        audioLabel: String? = null,
    ) {
        val stateSnap = _uiState.value
        val item = stateSnap.selectedItem ?: return
        val isSeries = stateSnap.seasons.isNotEmpty() || (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val effectiveSeason = if (isSeries) season.coerceAtLeast(1) else 0
        val effectiveEpisode = if (isSeries) episode.coerceAtLeast(1) else 0
        val targetDubId = dubSubjectId ?: stateSnap.downloadSelectedDubId
        val resolvedLabel = audioLabel
            ?: stateSnap.dubs.firstOrNull { it.subjectId == targetDubId }?.languageName
            ?: stateSnap.downloadAudioLabel.ifBlank { "Original" }

        _uiState.update {
            it.copy(
                isPreparingDownload = true,
                downloadSeason = effectiveSeason,
                downloadEpisode = effectiveEpisode,
                downloadSelectedDubId = targetDubId,
                downloadAudioLabel = resolvedLabel,
                downloadError = null,
            )
        }

        downloadPrepJob?.cancel()
        downloadPrepJob = viewModelScope.launch {
            val (streams, subtitles) = resolveStreamsAndSubtitlesForDownload(
                stateSnap = _uiState.value,
                item = item,
                season = effectiveSeason,
                episode = effectiveEpisode,
                preferredLangOverride = targetDubId.takeIf { it.isNotBlank() } ?: stateSnap.preferredLanguage,
            )
            val sorted = streams
                .distinctBy { it.url }
                .sortedWith(
                    compareByDescending<StreamSource> { MediaDownloadManager.isDirectDownloadable(it) }
                        .thenByDescending { it.resolution },
                )
            val hasDirect = sorted.any { MediaDownloadManager.isDirectDownloadable(it) }
            val errorMsg = when {
                sorted.isEmpty() -> "No downloadable streams found for this selection."
                !hasDirect -> "Only streaming-only playlists (HLS/DASH) are available for this source."
                else -> null
            }
            _uiState.update {
                it.copy(
                    isPreparingDownload = false,
                    downloadStreams = sorted,
                    downloadSubtitles = subtitles.distinctBy { s -> s.url },
                    downloadError = errorMsg,
                )
            }
        }
    }

    fun startDownloads(
        episodes: List<Int>,
        season: Int,
        selectedStream: StreamSource,
        audioLabel: String,
        selectedSubtitle: SubtitleTrack?,
    ) {
        val stateSnap = _uiState.value
        val item = stateSnap.selectedItem ?: return
        val detail = buildMediaDetailForDownload(stateSnap) ?: return
        val safe = allowNsfwContent
        val isSeries = stateSnap.seasons.isNotEmpty() || (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val effectiveSeason = if (isSeries) season.coerceAtLeast(1) else 0
        val targetEpisodes = if (isSeries) {
            episodes.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(stateSnap.downloadEpisode.coerceAtLeast(1)) }
        } else {
            listOf(0)
        }
        val loadedSeason = stateSnap.downloadSeason
        val loadedEpisode = stateSnap.downloadEpisode
        val activeDub = stateSnap.downloadSelectedDubId.ifBlank { stateSnap.preferredLanguage }
        val currentAddonId = stateSnap.addon?.manifest?.id ?: stateSnap.addonId

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isQueueingDownloads = true,
                    downloadError = null,
                )
            }
            if (!safe && !ContentSafetyFilter.isSafe(detail)) {
                _uiState.update {
                    it.copy(
                        isQueueingDownloads = false,
                        showDownloadSheet = false,
                        downloadStatusMessage = "Download blocked: NSFW / 18+ content is turned off in Settings.",
                    )
                }
                return@launch
            }

            if (currentAddonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = item.id,
                    addonId = currentAddonId,
                    sourceItemId = item.id,
                    sourceDetailPath = item.detailPath,
                )
            }
            observeDownloadsForSubject(item.id)

            var queuedCount = 0
            var lastError: String? = null
            for (ep in targetEpisodes) {
                val (epStream, epSub) = if (!isSeries || (effectiveSeason == loadedSeason && ep == loadedEpisode)) {
                    selectedStream to selectedSubtitle
                } else {
                    val (streams, subs) = resolveStreamsAndSubtitlesForDownload(
                        stateSnap = stateSnap,
                        item = item,
                        season = effectiveSeason,
                        episode = ep,
                        preferredLangOverride = activeDub,
                    )
                    val directStreams = streams.distinctBy { it.url }
                        .filter { MediaDownloadManager.isDirectDownloadable(it) }
                    val matchedStream = directStreams.firstOrNull { it.resolution == selectedStream.resolution }
                        ?: directStreams.maxByOrNull { it.resolution }
                    val distinctSubs = subs.distinctBy { it.url }
                    val matchedSub = selectedSubtitle?.let { targetSub ->
                        distinctSubs.firstOrNull {
                            targetSub.languageCode.isNotBlank() &&
                                it.languageCode.equals(targetSub.languageCode, ignoreCase = true)
                        } ?: distinctSubs.firstOrNull {
                            it.languageName.equals(targetSub.languageName, ignoreCase = true)
                        }
                    }
                    matchedStream to matchedSub
                }

                if (epStream == null) {
                    lastError = "No direct MP4/MKV source found for episode $ep."
                    continue
                }

                val res = mediaDownloadManager.enqueueDownload(
                    detail = detail,
                    season = effectiveSeason,
                    episode = ep,
                    stream = epStream,
                    audioLabel = audioLabel,
                    subtitle = epSub,
                    allowNsfwContent = safe,
                    subjectIdOverride = item.id,
                )
                res.onSuccess {
                    queuedCount++
                }.onFailure { err ->
                    lastError = err.message ?: "Failed to queue download."
                }
            }

            val folderHint = "Downloads/Aperture/${MediaDownloadManager.sanitizeSegment(detail.item.title, "Video")}"
            val summary = when {
                queuedCount == 0 -> lastError ?: "Could not start download."
                isSeries && queuedCount > 1 -> "Downloading $queuedCount episodes to $folderHint"
                isSeries -> "Downloading S${effectiveSeason}E${targetEpisodes.first()} (${selectedStream.qualityLabel.ifBlank { "HD" }}) to $folderHint"
                else -> "Downloading ${detail.item.title} (${selectedStream.qualityLabel.ifBlank { "HD" }}) to $folderHint"
            }

            _uiState.update { state ->
                state.copy(
                    isQueueingDownloads = false,
                    showDownloadSheet = queuedCount == 0,
                    downloadError = if (queuedCount == 0) summary else null,
                    downloadStatusMessage = if (queuedCount > 0) summary else null,
                )
            }
        }
    }

    private suspend fun resolveStreamsAndSubtitlesForDownload(
        stateSnap: AddonBrowserUiState,
        item: MediaItem,
        season: Int,
        episode: Int,
        preferredLangOverride: String,
    ): Pair<List<StreamSource>, List<SubtitleTrack>> {
        val epNumber = episode.coerceAtLeast(1)
        val effectiveSeason = if (season > 0) season else 1
        val activeManifest = stateSnap.addon?.manifest
        val jsDecoded = decodeJsDetailPath(item.detailPath)
        val jsDetailSnap = stateSnap.jsDetail
        val collectedStreams = mutableListOf<StreamSource>()
        val collectedSubs = mutableListOf<SubtitleTrack>()

        if (activeManifest != null && (jsDecoded != null || jsDetailSnap != null)) {
            val prov = jsDecoded?.let { (_, pid, _) ->
                activeManifest.resolvedProviders.firstOrNull { it.id == pid }
            } ?: pickActiveJsProvider(activeManifest)
            val epItem = jsDetailSnap?.episodes?.firstOrNull { it.season == effectiveSeason && it.number == epNumber }
                ?: jsDetailSnap?.episodes?.firstOrNull { it.number == epNumber }
                ?: jsDetailSnap?.episodes?.getOrNull(epNumber - 1)
            if (prov != null && epItem != null) {
                val isCs3Source = item.detailPath.startsWith("cs3::") ||
                    (prov.format.equals("cs3", true) &&
                        nativeExtensionManager.hasExecutableExtension(activeManifest.id, prov.id))
                val jsRes = if (isCs3Source) {
                    nativeExtensionManager.resolveStreams(
                        manifest = activeManifest,
                        provider = prov,
                        subjectId = item.id,
                        season = effectiveSeason,
                        episode = epItem.number,
                        title = jsDetailSnap?.title?.ifBlank { item.title } ?: item.title,
                        year = jsDetailSnap?.releaseYear.orEmpty(),
                        directDataUrl = epItem.url,
                    )
                } else {
                    nuvioJsRunner.resolveJsEpisodeStreams(
                        manifest = activeManifest,
                        provider = prov,
                        episodeUrl = epItem.url,
                        episodeNumber = epItem.number,
                        title = jsDetailSnap?.title?.ifBlank { item.title } ?: item.title,
                        season = effectiveSeason,
                    )
                }
                collectedStreams.addAll(jsRes.streams)
                collectedSubs.addAll(jsRes.subtitles)
            }
            return collectedStreams to collectedSubs
        }

        val stremioResolved = resolveStremioEpisode(
            manifest = activeManifest,
            item = item,
            stremioMeta = stateSnap.stremioMeta,
            season = effectiveSeason,
            epNumber = epNumber,
            allowNsfw = allowNsfwContent,
        ).getOrNull()
        if (stremioResolved != null) {
            collectedStreams.addAll(stremioResolved.streams)
            collectedSubs.addAll(stremioResolved.subtitles)
        }

        val strictCategories = strictTargetCategoriesFor(activeManifest, item.category)
        val lockToActiveAddon = activeManifest != null &&
            (activeManifest.supportsStremioStream || activeManifest.supportsRestStreamBridge)
        if (!lockToActiveAddon && activeManifest == null && collectedStreams.none { MediaDownloadManager.isDirectDownloadable(it) }) {
            val nativeRes = resolveNativeEpisode(
                item = item,
                detail = stateSnap.selectedDetail,
                epNumber = epNumber,
                seasonNumber = effectiveSeason,
                meta = stateSnap.selectedAniListMeta ?: aniListMetaCache[item.id],
                preferredLang = preferredLangOverride,
                allowNsfw = allowNsfwContent,
                allowedCategories = strictCategories,
            ).getOrNull()
            if (nativeRes != null) {
                collectedStreams.addAll(nativeRes.streams)
                collectedSubs.addAll(nativeRes.subtitles)
            }
        }

        return collectedStreams to collectedSubs
    }

    /**
     * Quick single-episode direct download fallback helper; prefers opening [openDownloadSheet]
     * from UI while keeping programmatic callers working seamlessly.
     */
    fun downloadEpisode(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        episode: Int,
        meta: AniListMediaMeta? = _uiState.value.selectedAniListMeta ?: aniListMetaCache[item.id],
    ) {
        val stateSnap = _uiState.value
        val activeSeason = if (stateSnap.seasons.isNotEmpty() || (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)) {
            stateSnap.selectedSeason.coerceAtLeast(1)
        } else 0
        openDownloadSheet(season = activeSeason, episode = episode)
    }

    private suspend fun loadM3uFeed(
        manifest: AddonManifest,
        forceRefresh: Boolean,
    ): Triple<List<MediaItem>, List<HomeSection>, String?> {
        val sourceUrl = manifest.websiteUrl.ifBlank {
            manifest.resolvedProviders.firstOrNull()?.sourceUrl.orEmpty()
        }
        val provId = manifest.resolvedProviders.firstOrNull()?.id.orEmpty()
        var playlistText = ""
        if (forceRefresh || sourceUrl.isNotBlank()) {
            playlistText = withContext(Dispatchers.IO) {
                if (sourceUrl.isNotBlank()) {
                    runCatching {
                        val req = Request.Builder().url(sourceUrl).get().build()
                        okHttpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                        }
                    }.getOrDefault("")
                } else ""
            }
        }
        if (playlistText.isBlank() && provId.isNotBlank()) {
            playlistText = addonRepository.readSavedProviderContent(manifest.id, provId).orEmpty()
        }
        val entries = M3uPlaylistParser.parseEntries(playlistText, sourceUrl)
        if (entries.isEmpty()) {
            return Triple(
                emptyList(),
                emptyList(),
                "No live sports streams or highlights found in ${manifest.name}. Check the playlist URL or pull to retry.",
            )
        }
        entries.forEach { m3uEntriesById[it.id] = it }
        val (banners, sections) = M3uPlaylistParser.toHomeFeed(entries, manifest.name)
        return Triple(banners, sections, null)
    }

    private suspend fun resolveM3uEntry(item: MediaItem, manifest: AddonManifest?): M3uChannelEntry? {
        val entryId = M3uPlaylistParser.extractEntryId(item.detailPath) ?: return null
        m3uEntriesById[entryId]?.let { return it }
        if (manifest?.isIptvM3u == true) {
            loadM3uFeed(manifest, forceRefresh = false)
            m3uEntriesById[entryId]?.let { return it }
        }
        return null
    }

    private suspend fun resolveStremioEpisode(
        manifest: AddonManifest?,
        item: MediaItem,
        stremioMeta: StremioMetaDetail?,
        season: Int,
        epNumber: Int,
        allowNsfw: Boolean,
    ): Result<ResolvedNativeEpisode> = coroutineScope {
        val seasonEpisodes = stremioMeta?.seasons?.get(season).orEmpty()
        val hasSeasons = !stremioMeta?.seasons.isNullOrEmpty() || (item.category != MediaCategory.MOVIE && item.category != MediaCategory.SPORTS)
        val targetEpisodeItem: StremioEpisodeItem? = seasonEpisodes.firstOrNull { it.episode == epNumber }
        val cleanDetailType = item.detailPath.trim().lowercase()
            .takeIf { it.isNotBlank() && !it.startsWith("js::") && !it.startsWith("cs3::") && !it.startsWith("m3u::") && !it.startsWith("/") && !it.startsWith("http") }
        val rawType = stremioMeta?.type?.ifBlank { null }
            ?: cleanDetailType
            ?: if (hasSeasons) "series" else "movie"

        val videoId = targetEpisodeItem?.videoId?.ifBlank { null }
            ?: stremioMeta?.defaultVideoId?.takeIf { it.isNotBlank() }
            ?: StremioHttpClient.formatVideoId(item.id, season, epNumber, hasSeasons)

        val enabledAddons = addonRepository.getEnabledAddons()
        val targetCategories = strictTargetCategoriesFor(manifest, item.category)
        val lockToActiveAddon = manifest != null &&
            (manifest.supportsStremioStream || manifest.supportsRestStreamBridge)
        val streamAddons = buildList {
            if (manifest != null && manifest.supportsStremioStream) {
                add(manifest)
            }
            if (!lockToActiveAddon) {
                enabledAddons.forEach { installed ->
                    if (installed.manifest.id != manifest?.id &&
                        installed.manifest.supportsStremioStream &&
                        isStreamCategoryCompatible(targetCategories, installed.manifest.supportedCategories())
                    ) {
                        add(installed.manifest)
                    }
                }
            }
        }

        val stremioResults = streamAddons.map { streamManifest ->
            async {
                stremioHttpClient.fetchStreams(streamManifest, rawType, videoId)
            }
        }.awaitAll()

        val bridgeAddons = enabledAddons
            .map { it.manifest }
            .filter {
                it.supportsRestStreamBridge && if (lockToActiveAddon && manifest != null) {
                    it.id == manifest.id
                } else {
                    isStreamCategoryCompatible(targetCategories, it.supportedCategories())
                }
            }

        val bridgeResults = bridgeAddons.map { bridgeManifest ->
            async {
                restEmbedAddonClient.fetchBridgeStreams(
                    manifest = bridgeManifest,
                    subjectId = item.id,
                    season = if (hasSeasons) season else 0,
                    episode = if (hasSeasons) epNumber else 0,
                    title = stremioMeta?.title?.ifBlank { item.title } ?: item.title,
                )
            }
        }.awaitAll().filterNotNull()

        val repoResults = if (lockToActiveAddon) {
            emptyList()
        } else {
            providerManager.resolveProviderRepoAddons(
                enabledAddons = enabledAddons.map { it.manifest },
                subjectId = videoId.substringBefore(':').ifBlank { item.id },
                season = if (hasSeasons) season else 0,
                episode = if (hasSeasons) epNumber else 0,
                title = stremioMeta?.title?.ifBlank { item.title } ?: item.title,
                releaseYear = stremioMeta?.releaseYear?.takeIf { it.length >= 4 }?.take(4)
                    ?: item.releaseYear.takeIf { it.length == 4 }.orEmpty(),
                allowedCategories = targetCategories,
            )
        }

        val embeddedMetaStreams = targetEpisodeItem?.streams.orEmpty()
        val streams = (embeddedMetaStreams +
            stremioResults.flatMap { it.streams } +
            bridgeResults.flatMap { it.streams } +
            repoResults.flatMap { it.streams })
            .distinctBy { it.url }

        val firstDirect = streams.firstOrNull {
            !it.format.equals("MAGNET", ignoreCase = true) &&
                !it.format.equals("EXTERNAL", ignoreCase = true)
        }
        val fileHint = firstDirect?.codec?.substringBefore(" • ")
            ?.takeIf { it.isNotBlank() && it != "notWebReady" }
            .orEmpty()
        val sizeHint = firstDirect?.sizeBytes ?: 0L

        val subtitleAddons = enabledAddons
            .map { it.manifest }
            .filter {
                it.supportsStremioSubtitlesFor(rawType, videoId) && if (lockToActiveAddon && manifest != null) {
                    it.id == manifest.id
                } else {
                    isStreamCategoryCompatible(targetCategories, it.supportedCategories())
                }
            }
        val externalSubs = subtitleAddons.map { subManifest ->
            async {
                stremioHttpClient.fetchSubtitles(
                    manifest = subManifest,
                    type = rawType,
                    videoId = videoId,
                    filename = fileHint,
                    videoSize = sizeHint,
                )
            }
        }.awaitAll().flatten()

        val subtitles = (stremioResults.flatMap { it.subtitles } +
            bridgeResults.flatMap { it.subtitles } +
            repoResults.flatMap { it.subtitles } +
            externalSubs)
            .distinctBy { it.url }
        val hadTorrentOnly = stremioResults.any { it.hadTorrentOnlyStreams }
        val firstHttpError = stremioResults.firstNotNullOfOrNull { it.httpError }
        val metaSkips = extractStremioMetaSkips(stremioMeta, season, epNumber, hasSeasons)
        val skipSegments = SkipSegmentParser.merge(
            stremioResults.flatMap { it.skipSegments },
            bridgeResults.flatMap { it.skipSegments },
            repoResults.flatMap { it.skipSegments },
            streams.flatMap { it.skipSegments },
            metaSkips,
        )

        if (streams.isNotEmpty()) {
            val effectiveSeason = if (hasSeasons) season else 0
            val effectiveEp = if (hasSeasons) epNumber else 0
            return@coroutineScope Result.success(
                ResolvedNativeEpisode(
                    bestMatch = item,
                    nativeDetail = null,
                    effectiveSubjectId = item.id,
                    effectiveSlug = rawType,
                    resolvedTitle = stremioMeta?.title?.ifBlank { item.title } ?: item.title,
                    effectiveSeason = effectiveSeason,
                    effectiveEpisode = effectiveEp,
                    totalEpisodes = seasonEpisodes.size.coerceAtLeast(if (hasSeasons) epNumber else 0),
                    audioLabel = manifest?.name ?: "Aperture",
                    streams = streams,
                    subtitles = subtitles,
                    skipSegments = skipSegments,
                ),
            )
        }

        val errorMsg = when {
            hadTorrentOnly -> "Only P2P torrent streams were returned. Enable a direct stream provider (or configure Debrid) in Settings."
            !firstHttpError.isNullOrBlank() -> firstHttpError
            manifest != null && manifest.isStremioHttp && !manifest.supportsStremioStream && streamAddons.isEmpty() && bridgeAddons.isEmpty() && repoResults.isEmpty() ->
                "${manifest.name} only provides catalog & info (no streams). Install and enable a compatible stream addon in Settings → Addons to play \"${item.title}\"."
            streamAddons.isEmpty() && bridgeAddons.isEmpty() && repoResults.isEmpty() ->
                "No compatible stream addon enabled for this category. Install one in Settings → Addons to play \"${item.title}\"."
            else -> "No playable stream found for \"${item.title}\"."
        }
        Result.failure(IllegalStateException(errorMsg))
    }

    private fun strictTargetCategoriesFor(
        manifest: AddonManifest?,
        itemCategory: MediaCategory,
        jsProvider: AddonProviderEntry? = null,
    ): Set<AddonContentCategory> {
        val fromProvider = jsProvider?.primaryCategory(manifest)
        if (fromProvider != null) return setOf(fromProvider)
        val fromManifest = manifest?.primaryCategory()
        if (fromManifest != null) return setOf(fromManifest)
        return addonContentCategoriesFor(itemCategory).primaryCategory()?.let(::setOf).orEmpty()
    }

    private suspend fun resolveNativeEpisode(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        epNumber: Int,
        seasonNumber: Int = 1,
        meta: AniListMediaMeta?,
        preferredLang: String,
        allowNsfw: Boolean,
        allowedCategories: Set<AddonContentCategory>? = null,
        restrictedAddonId: String? = null,
    ): Result<ResolvedNativeEpisode> {
        val candidateQueries = listOfNotNull(
            meta?.title?.trim()?.takeIf { it.isNotBlank() },
            meta?.romajiTitle?.trim()?.takeIf { it.isNotBlank() },
            detail?.title?.trim()?.takeIf { it.isNotBlank() },
            item.title.trim().takeIf { it.isNotBlank() },
        ).distinctBy { it.lowercase() }

        val targetYear = meta?.seasonYear?.toString()
            ?: item.releaseYear.takeIf { it.length == 4 }

        var bestMatch: MediaItem? = null
        var bestScore = -1
        for (query in candidateQueries) {
            val results = mediaRepository.search(
                query = query,
                subjectType = MediaApiConfig.SubjectType.ALL,
                page = 1,
                perPage = 12,
            ).getOrNull()?.items.orEmpty()
                .filter { allowNsfw || ContentSafetyFilter.isSafe(it) }

            for (candidate in results) {
                val score = scoreNativeMatch(candidate, candidateQueries, targetYear)
                if (score > bestScore) {
                    bestScore = score
                    bestMatch = candidate
                }
            }
            if (bestScore >= 100) break
        }

        if (bestMatch == null || bestScore < 35) {
            return Result.failure(
                IllegalStateException("No direct stream found for \"${item.title}\" in Aperture Player."),
            )
        }

        val nativeDetail = mediaRepository.getDetails(
            subjectId = bestMatch.id,
            detailPath = bestMatch.detailPath,
            fallbackTitle = bestMatch.title,
        ).getOrNull()

        val isSeries = (nativeDetail?.seasons?.isNotEmpty() == true) ||
            (nativeDetail?.totalSeasons ?: 0) > 0 ||
            (meta?.episodes ?: 0) > 1 ||
            (detail?.totalEpisodes ?: 0) > 1 ||
            bestMatch.category == MediaCategory.TV_SERIES ||
            bestMatch.category == MediaCategory.ANIME

        val isMovieFormat = meta?.format.equals("MOVIE", ignoreCase = true)
        val effectiveSeason = if (isSeries && !isMovieFormat) seasonNumber.coerceAtLeast(1) else 0
        val effectiveEpisode = if (isSeries && !isMovieFormat) epNumber else 0

        val primarySubjectId = nativeDetail?.item?.id?.ifBlank { bestMatch.id } ?: bestMatch.id
        val primarySlug = nativeDetail?.item?.detailPath?.ifBlank { bestMatch.detailPath } ?: bestMatch.detailPath
        val resolvedTitle = nativeDetail?.item?.title?.ifBlank { bestMatch.title } ?: bestMatch.title

        val preferredDub: DubTrack? = nativeDetail?.dubs?.let { dubs ->
            when (preferredLang.lowercase()) {
                "dub" -> dubs.firstOrNull {
                    it.languageCode.startsWith("en", ignoreCase = true) ||
                        it.languageName.contains("english", ignoreCase = true) ||
                        it.languageName.contains("dub", ignoreCase = true)
                }
                "sub" -> dubs.firstOrNull { it.isOriginal }
                    ?: dubs.firstOrNull {
                        it.languageCode.startsWith("ja", ignoreCase = true) ||
                            it.languageName.contains("japanese", ignoreCase = true)
                    }
                else -> null
            }
        }

        var resolvedResults = emptyList<ProviderResolutionResult>()
        var effectiveSubjectId = primarySubjectId
        var effectiveSlug = primarySlug
        var audioLabel = preferredDub?.languageName ?: "Original"

        val strictCategories = allowedCategories
            ?: addonContentCategoriesFor(item.category).primaryCategory()?.let(::setOf)
        if (preferredDub != null && preferredDub.subjectId.isNotBlank() && preferredDub.subjectId != primarySubjectId) {
            val dubSlug = preferredDub.detailPath.ifBlank { primarySlug }
            val dubRes = providerManager.resolveAll(
                subjectId = preferredDub.subjectId,
                detailPath = dubSlug,
                season = effectiveSeason,
                episode = effectiveEpisode,
                title = resolvedTitle,
                releaseYear = nativeDetail?.item?.releaseYear?.ifBlank { targetYear.orEmpty() } ?: targetYear.orEmpty(),
                allowedCategories = strictCategories,
                restrictedAddonId = restrictedAddonId,
            )
            if (dubRes.any { it.streams.isNotEmpty() }) {
                resolvedResults = dubRes
                effectiveSubjectId = preferredDub.subjectId
                effectiveSlug = dubSlug
                audioLabel = preferredDub.languageName.ifBlank { "Original" }
            }
        }

        if (resolvedResults.none { it.streams.isNotEmpty() }) {
            resolvedResults = providerManager.resolveAll(
                subjectId = primarySubjectId,
                detailPath = primarySlug,
                season = effectiveSeason,
                episode = effectiveEpisode,
                title = resolvedTitle,
                releaseYear = nativeDetail?.item?.releaseYear?.ifBlank { targetYear.orEmpty() } ?: targetYear.orEmpty(),
                allowedCategories = strictCategories,
                restrictedAddonId = restrictedAddonId,
            )
            audioLabel = nativeDetail?.dubs?.firstOrNull { it.isOriginal }?.languageName ?: "Original"
        }

        val allStreams = resolvedResults.flatMap { it.streams }
        val allSubtitles = resolvedResults.flatMap { it.subtitles }.distinctBy { it.url }
        val allSkipSegments = SkipSegmentParser.merge(
            resolvedResults.flatMap { it.skipSegments },
            allStreams.flatMap { it.skipSegments },
        )

        if (allStreams.isEmpty()) {
            return Result.failure(
                IllegalStateException("No direct stream available for Episode $epNumber in Aperture Player."),
            )
        }

        val totalEps = maxOf(
            nativeDetail?.seasons?.firstOrNull { it.seasonNumber == effectiveSeason }?.totalEpisodes ?: 0,
            detail?.totalEpisodes ?: 0,
            meta?.episodes ?: 0,
        )

        return Result.success(
            ResolvedNativeEpisode(
                bestMatch = bestMatch,
                nativeDetail = nativeDetail,
                effectiveSubjectId = effectiveSubjectId,
                effectiveSlug = effectiveSlug,
                resolvedTitle = resolvedTitle,
                effectiveSeason = effectiveSeason,
                effectiveEpisode = effectiveEpisode,
                totalEpisodes = totalEps,
                audioLabel = audioLabel,
                streams = allStreams,
                subtitles = allSubtitles,
                skipSegments = allSkipSegments,
            ),
        )
    }

    private fun scoreNativeMatch(
        candidate: MediaItem,
        queries: List<String>,
        targetYear: String?,
    ): Int {
        val candNorm = normalizeTitle(candidate.title)
        if (candNorm.isEmpty()) return 0

        var bestTitleScore = 0
        for (q in queries) {
            val qNorm = normalizeTitle(q)
            if (qNorm.isEmpty()) continue
            val s = when {
                candNorm == qNorm -> 100
                candNorm.startsWith(qNorm) || qNorm.startsWith(candNorm) -> 78
                candNorm.contains(qNorm) || qNorm.contains(candNorm) -> 62
                else -> {
                    val qWords = qNorm.split(' ').filter { it.length > 2 }.toSet()
                    val cWords = candNorm.split(' ').filter { it.length > 2 }.toSet()
                    if (qWords.isEmpty() || cWords.isEmpty()) 0
                    else {
                        val overlap = qWords.intersect(cWords).size
                        ((overlap.toDouble() / qWords.size.toDouble()) * 55.0).toInt()
                    }
                }
            }
            if (s > bestTitleScore) bestTitleScore = s
        }

        if (bestTitleScore == 0) return 0
        var bonus = 0
        if (candidate.category == MediaCategory.ANIME) bonus += 15
        if (!targetYear.isNullOrBlank() && candidate.releaseYear == targetYear) bonus += 10
        if (candidate.hasResource) bonus += 5
        return bestTitleScore + bonus
    }

    private fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private data class ReadingAddonResolution(
        val manifest: AddonManifest? = null,
        val provider: AddonProviderEntry? = null,
        val detail: JsMediaDetail? = null,
        val allSources: List<MangaSourceOption> = emptyList(),
        val error: String? = null,
    )

    private fun extractChapterLanguages(episodes: List<com.aperture.app.data.addon.JsEpisodeItem>): List<String> =
        episodes.mapNotNull { it.language.trim().lowercase().takeIf(String::isNotBlank) }
            .distinct()
            .sorted()

    private fun pickInitialChapterLanguage(available: List<String>, preferred: String): String {
        val cleanPref = preferred.trim().lowercase()
        if (available.isEmpty() || cleanPref.isBlank() || cleanPref == "all") return "all"
        return if (cleanPref in available) cleanPref else "all"
    }

    private fun filterChapterEpisodes(
        episodes: List<com.aperture.app.data.addon.JsEpisodeItem>,
        langCode: String,
    ): List<com.aperture.app.data.addon.JsEpisodeItem> {
        val clean = langCode.trim().lowercase()
        if (clean.isBlank() || clean == "all") return episodes
        val filtered = episodes.filter { it.language.trim().equals(clean, ignoreCase = true) }
        return if (filtered.isNotEmpty()) filtered else episodes
    }

    fun selectMangaSource(sourceKey: String) {
        val snap = _uiState.value
        val option = snap.availableMangaSources.firstOrNull { it.key == sourceKey } ?: return
        matchedReadingManifest = option.manifest
        matchedReadingProvider = option.provider
        val availableLangs = extractChapterLanguages(option.detail.episodes)
        val initialLang = pickInitialChapterLanguage(availableLangs, preferredMangaLang)
        val filteredEps = filterChapterEpisodes(option.detail.episodes, initialLang)
        val chMap = filteredEps.associate { ep ->
            ep.number to EpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = ep.number,
                title = ep.title,
                thumbnailUrl = ep.thumbnailUrl,
            )
        }
        _uiState.update { state ->
            state.copy(
                jsDetail = option.detail,
                selectedMangaSourceKey = option.key,
                availableChapterLanguages = availableLangs,
                selectedChapterLanguage = initialLang,
                seasons = listOf(SeasonInfo(1, filteredEps.size.coerceAtLeast(1), emptyList())),
                selectedSeason = 1,
                episodeMetadataBySeason = mapOf(1 to chMap),
                episodeMetadataByEp = chMap,
                playbackError = null,
            )
        }
    }

    fun selectChapterLanguage(langCode: String) {
        val clean = RememberedReadingMatcher.normalizeLanguage(langCode)
        val snap = _uiState.value
        val detail = snap.jsDetail ?: return
        val filteredEps = filterChapterEpisodes(detail.episodes, clean)
        val chMap = filteredEps.associate { ep ->
            ep.number to EpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = ep.number,
                title = ep.title,
                thumbnailUrl = ep.thumbnailUrl,
            )
        }
        _uiState.update { state ->
            state.copy(
                selectedChapterLanguage = clean,
                seasons = listOf(SeasonInfo(1, filteredEps.size.coerceAtLeast(1), emptyList())),
                selectedSeason = 1,
                episodeMetadataBySeason = mapOf(1 to chMap),
                episodeMetadataByEp = chMap,
            )
        }
    }

    fun dismissReadingPicker() {
        readingPickerJob?.cancel()
        readingPickerJob = null
        _uiState.update {
            it.copy(
                showReadingPickerSheet = false,
                isReadingPickerLoading = false,
                readingPickerError = null,
            )
        }
    }

    fun forgetRememberedReading(item: MediaItem) {
        val isNovel = item.category == MediaCategory.NOVEL
        viewModelScope.launch {
            rememberedReadingStore.clearEffective(item.id, isNovel = isNovel)
            val remaining = rememberedReadingStore.getEffective(item.id, isNovel = isNovel)
            _uiState.update {
                it.copy(
                    readingPickerHasRemembered = remaining != null,
                    readingPickerSavedLabel = remaining?.choice?.summaryLabel().orEmpty(),
                    readingPickerSavedScope = remaining?.scope,
                    readingPickerSavedSourceKey = remaining?.choice?.sourceKey.orEmpty(),
                    readingPickerSavedLanguage = remaining?.choice?.language.orEmpty(),
                )
            }
        }
    }

    private fun applyReadingSourceAndLanguage(
        option: MangaSourceOption,
        languageCode: String,
    ) {
        matchedReadingManifest = option.manifest
        matchedReadingProvider = option.provider
        val availableLangs = extractChapterLanguages(option.detail.episodes)
        val cleanLang = RememberedReadingMatcher.normalizeLanguage(languageCode)
        val effectiveLang = if (cleanLang == "all" || cleanLang in availableLangs) cleanLang else "all"
        val filteredEps = filterChapterEpisodes(option.detail.episodes, effectiveLang)
        val chMap = filteredEps.associate { ep ->
            ep.number to EpisodeMetadata(
                seasonNumber = 1,
                episodeNumber = ep.number,
                title = ep.title,
                thumbnailUrl = ep.thumbnailUrl,
            )
        }
        _uiState.update { state ->
            state.copy(
                jsDetail = option.detail,
                selectedMangaSourceKey = option.key,
                availableChapterLanguages = availableLangs,
                selectedChapterLanguage = effectiveLang,
                seasons = listOf(SeasonInfo(1, filteredEps.size.coerceAtLeast(1), emptyList())),
                selectedSeason = 1,
                episodeMetadataBySeason = mapOf(1 to chMap),
                episodeMetadataByEp = chMap,
                matchStatus = AddonMatchStatus.MATCHED,
                playbackError = null,
            )
        }
    }

    /**
     * Opens the Manga/Novel addon & language picker sheet (same UX as Movies/Series).
     * - When [forcePicker] is false and the user has a saved preference for this title (or global),
     *   auto-selects that matching source & language and jumps straight into the chapter.
     * - Otherwise (including first Read from AniList, or tapping Sources), shows every matching
     *   addon source and language so the user can choose and optionally save for the whole title.
     */
    fun openReadingPickerForRead(
        item: MediaItem,
        chapterNumber: Int,
        forcePicker: Boolean,
        onLaunchMangaReader: (MangaReaderPayload) -> Unit,
        onLaunchNovelReader: (NovelReaderPayload) -> Unit,
    ) {
        val snap = _uiState.value
        val isNovel = item.category == MediaCategory.NOVEL
        val targetType = if (isNovel) "novel" else "manga"
        val initialSources = snap.availableMangaSources

        readingPickerJob?.cancel()
        readingPickerJob = viewModelScope.launch {
            val saved = rememberedReadingStore.getEffective(item.id, isNovel = isNovel)
            val savedLabel = saved?.choice?.summaryLabel().orEmpty()
            val savedScope = saved?.scope
            val savedKey = saved?.choice?.sourceKey.orEmpty()
            val savedLang = saved?.choice?.language.orEmpty()

            // Try fast auto-launch when not forcing the picker and a saved preference exists.
            if (!forcePicker && saved != null && initialSources.isNotEmpty()) {
                val match = RememberedReadingMatcher.findBestMatch(
                    choice = saved.choice,
                    sources = initialSources.map {
                        RememberedReadingMatcher.SourceCandidate(
                            key = it.key,
                            providerId = it.provider.id,
                            providerName = it.provider.name,
                            availableLanguages = extractChapterLanguages(it.detail.episodes),
                        )
                    },
                    strictLanguage = saved.scope != RememberedReadingScope.TITLE,
                )
                val option = initialSources.firstOrNull { it.key == match?.sourceKey }
                if (option != null && match != null) {
                    applyReadingSourceAndLanguage(option, match.language)
                    openChapterInReader(item, chapterNumber, onLaunchMangaReader, onLaunchNovelReader)
                    return@launch
                }
            }

            // Open the picker sheet immediately with any already-resolved sources while scanning all addons.
            _uiState.update {
                it.copy(
                    showReadingPickerSheet = true,
                    isReadingPickerLoading = true,
                    readingPickerItem = item,
                    readingPickerChapter = chapterNumber,
                    readingPickerIsNovel = isNovel,
                    readingPickerSources = initialSources,
                    readingPickerError = null,
                    readingPickerInitialLanguage = saved?.choice?.language?.takeIf { l -> l.isNotBlank() }
                        ?: snap.selectedChapterLanguage.takeIf { l -> l != "all" }
                        ?: preferredMangaLang,
                    readingPickerHasRemembered = saved != null,
                    readingPickerSavedLabel = savedLabel,
                    readingPickerSavedScope = savedScope,
                    readingPickerSavedSourceKey = savedKey,
                    readingPickerSavedLanguage = savedLang,
                )
            }

            val titlesToTry = listOfNotNull(
                snap.selectedAniListMeta?.title,
                snap.jsDetail?.title,
                item.title,
                snap.selectedAniListMeta?.romajiTitle,
            ).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { normalizeTitle(it) }

            val streamListMutex = Mutex()
            val streamedSources = initialSources.toMutableList()
            val bridged = resolveReadingDetailFromInstalledAddons(
                targetContentType = targetType,
                titlesToTry = titlesToTry,
                fallbackTitle = snap.selectedAniListMeta?.title?.ifBlank { item.title } ?: item.title,
                onSourceFound = { found ->
                    val snapshot = streamListMutex.withLock {
                        val idx = streamedSources.indexOfFirst { it.key == found.key }
                        if (idx >= 0) streamedSources[idx] = found else streamedSources.add(found)
                        streamedSources.sortedByDescending { it.detail.episodes.size }
                    }
                    _uiState.update { state ->
                        if (!state.showReadingPickerSheet || state.readingPickerItem?.id != item.id) {
                            state
                        } else {
                            state.copy(
                                readingPickerSources = snapshot,
                                readingPickerError = null,
                            )
                        }
                    }
                },
            )

            // Merge any direct single-addon source so it is never lost when scanning all enabled addons.
            val mergedSources = (initialSources + bridged.allSources)
                .distinctBy { it.key }
                .sortedByDescending { it.detail.episodes.size }

            // If a saved preference exists and wasn't matched earlier, try auto-launch now that all addons responded.
            if (!forcePicker && saved != null && mergedSources.isNotEmpty()) {
                val match = RememberedReadingMatcher.findBestMatch(
                    choice = saved.choice,
                    sources = mergedSources.map {
                        RememberedReadingMatcher.SourceCandidate(
                            key = it.key,
                            providerId = it.provider.id,
                            providerName = it.provider.name,
                            availableLanguages = extractChapterLanguages(it.detail.episodes),
                        )
                    },
                    strictLanguage = saved.scope != RememberedReadingScope.TITLE,
                )
                val option = mergedSources.firstOrNull { it.key == match?.sourceKey }
                if (option != null && match != null) {
                    applyReadingSourceAndLanguage(option, match.language)
                    _uiState.update {
                        it.copy(
                            showReadingPickerSheet = false,
                            isReadingPickerLoading = false,
                            availableMangaSources = mergedSources,
                        )
                    }
                    openChapterInReader(item, chapterNumber, onLaunchMangaReader, onLaunchNovelReader)
                    return@launch
                }
            }

            _uiState.update { state ->
                if (!state.showReadingPickerSheet || state.readingPickerItem?.id != item.id) {
                    state
                } else {
                    state.copy(
                        isReadingPickerLoading = false,
                        readingPickerSources = mergedSources,
                        availableMangaSources = if (mergedSources.isNotEmpty()) mergedSources else state.availableMangaSources,
                        readingPickerError = if (mergedSources.isEmpty()) bridged.error else null,
                    )
                }
            }
        }
    }

    fun selectReadingSourceFromPicker(
        sourceKey: String,
        languageCode: String,
        saveScope: RememberedReadingScope?,
        onLaunchMangaReader: (MangaReaderPayload) -> Unit,
        onLaunchNovelReader: (NovelReaderPayload) -> Unit,
    ) {
        // Stop remaining background addon scans as soon as the user picks a source.
        readingPickerJob?.cancel()
        readingPickerJob = null
        val snap = _uiState.value
        val item = snap.readingPickerItem ?: snap.selectedItem ?: return
        val chapterNumber = snap.readingPickerChapter.coerceAtLeast(1)
        val option = snap.readingPickerSources.firstOrNull { it.key == sourceKey }
            ?: snap.availableMangaSources.firstOrNull { it.key == sourceKey }
            ?: return
        val isNovel = snap.readingPickerIsNovel || item.category == MediaCategory.NOVEL
        val cleanLang = RememberedReadingMatcher.normalizeLanguage(languageCode)

        applyReadingSourceAndLanguage(option, cleanLang)
        _uiState.update {
            it.copy(
                showReadingPickerSheet = false,
                isReadingPickerLoading = false,
            )
        }

        viewModelScope.launch {
            if (saveScope != null) {
                rememberedReadingStore.save(
                    mediaId = item.id,
                    choice = RememberedReadingChoice(
                        sourceKey = option.key,
                        addonId = option.manifest.id,
                        addonName = option.manifest.name,
                        providerId = option.provider.id,
                        providerName = option.provider.name,
                        language = cleanLang,
                        titleLabel = snap.selectedAniListMeta?.title?.ifBlank { item.title } ?: item.title,
                        isNovel = isNovel,
                        scope = saveScope.name,
                    ),
                    scope = saveScope,
                )
                if (saveScope != RememberedReadingScope.TITLE && cleanLang != "all") {
                    preferencesRepository.updateMangaPreferredLanguage(cleanLang)
                }
            }
            openChapterInReader(item, chapterNumber, onLaunchMangaReader, onLaunchNovelReader)
        }
    }

    private suspend fun findEnabledReadingProviders(
        targetContentType: String,
    ): List<Pair<AddonManifest, AddonProviderEntry>> {
        val local = addonRepository.getEnabledAddons().flatMap { installed ->
            installed.manifest.resolvedProviders
                .filter {
                    it.isEnabled &&
                        it.resolvedContentType(installed.manifest) == targetContentType &&
                        (it.format.equals("js", ignoreCase = true) ||
                            it.inlineScript.isNotBlank() ||
                            it.scriptFormat in setOf("lnreader", "nuvio", "sora", "seanime", "zangetsu"))
                }
                .map { installed.manifest to it }
        }
        val bridge = if (extensionBridgeClient.isBridgeInstalled()) {
            val records = extensionBridgeClient.listExtensions().getOrDefault(emptyList())
            val manifest = ExtensionBridgeContract.buildBridgeAddonManifest(records)
            manifest?.providers
                ?.filter { it.contentType.equals(targetContentType, ignoreCase = true) }
                ?.map { manifest to it }
                .orEmpty()
        } else {
            emptyList()
        }
        return local + bridge
    }

    private fun scoreReadingTitleMatch(candidateTitle: String, queryTitles: List<String>): Int {
        val normCand = normalizeTitle(candidateTitle)
        if (normCand.isEmpty()) return 0
        val candTokens = normCand.split(' ').filter { it.isNotEmpty() }.toSet()
        var best = 0
        for (raw in queryTitles) {
            val normQ = normalizeTitle(raw)
            if (normQ.isEmpty()) continue
            val score = when {
                normCand == normQ -> 100
                normQ.length >= 3 && (normCand.contains(normQ) || normQ.contains(normCand)) -> 70
                else -> {
                    val qTokens = normQ.split(' ').filter { it.isNotEmpty() }.toSet()
                    val inter = candTokens.intersect(qTokens).size
                    val union = candTokens.union(qTokens).size.coerceAtLeast(1)
                    ((inter.toDouble() / union.toDouble()) * 60.0).toInt()
                }
            }
            if (score > best) best = score
        }
        return best
    }

    private suspend fun resolveReadingDetailFromInstalledAddons(
        targetContentType: String,
        titlesToTry: List<String>,
        fallbackTitle: String,
        onSourceFound: (suspend (MangaSourceOption) -> Unit)? = null,
    ): ReadingAddonResolution {
        val providers = findEnabledReadingProviders(targetContentType)
        if (providers.isEmpty()) {
            val label = if (targetContentType == "novel") "Novel" else "Manga"
            return ReadingAddonResolution(
                error = "Install and enable a $label addon in Settings → Addons to read chapters.",
            )
        }
        if (titlesToTry.isEmpty()) {
            return ReadingAddonResolution(error = "Missing title to search installed addons.")
        }

        val scoredCandidates = mutableListOf<Triple<Int, Pair<AddonManifest, AddonProviderEntry>, JsCatalogItem>>()
        var lastError: String? = null
        for (query in titlesToTry.take(2)) {
            val searchBatch = coroutineScope {
                providers.map { pair ->
                    val (pManifest, prov) = pair
                    async {
                        val res = runCatching {
                            if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                                extensionBridgeClient.fetchBridgeSearchItems(prov, query, page = 1)
                            } else {
                                nuvioJsRunner.fetchJsSearch(pManifest, prov, query, page = 1)
                            }
                        }.getOrElse { Result.failure(it) }
                        pair to res
                    }
                }.awaitAll()
            }
            for ((pair, res) in searchBatch) {
                val items = res.getOrNull().orEmpty()
                if (res.isFailure) {
                    lastError = res.exceptionOrNull()?.message
                }
                val bestItem = items
                    .map { cand -> scoreReadingTitleMatch(cand.title, titlesToTry) to cand }
                    .filter { (score, _) -> score >= 40 }
                    .maxByOrNull { (score, _) -> score }
                if (bestItem != null) {
                    scoredCandidates.add(Triple(bestItem.first, pair, bestItem.second))
                }
            }
            if (scoredCandidates.any { it.first >= 70 }) break
        }

        if (scoredCandidates.isEmpty()) {
            return ReadingAddonResolution(
                error = lastError
                    ?: "No matching $targetContentType found in your enabled addons for \"$fallbackTitle\".",
            )
        }

        val ordered = scoredCandidates
            .distinctBy { (_, pair, cand) -> "${pair.first.id}:${pair.second.id}:${cand.url}" }
            .sortedByDescending { it.first }

        val resolvedSources = coroutineScope {
            ordered.map { (_, pair, cand) ->
                async {
                    val (pManifest, prov) = pair
                    val startMs = System.currentTimeMillis()
                    val detailRes = runCatching {
                        if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                            extensionBridgeClient.fetchBridgeDetail(prov, cand.url, fallbackTitle = fallbackTitle)
                        } else {
                            nuvioJsRunner.fetchJsDetail(pManifest, prov, cand.url, fallbackTitle = fallbackTitle)
                        }
                    }.getOrElse { Result.failure(it) }
                    var fetched = detailRes.getOrNull()
                    var localError: String? = null
                    if (fetched == null || fetched.episodes.isEmpty()) {
                        val chRes = if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                            extensionBridgeClient.fetchBridgeChapters(prov, cand.url)
                        } else {
                            jsReadingBridge.fetchChapters(pManifest, prov, cand.url)
                        }
                        val chItems = chRes.getOrNull().orEmpty()
                        if (chItems.isNotEmpty()) {
                            val mappedEps = chItems.mapIndexed { idx, ch ->
                                com.aperture.app.data.addon.JsEpisodeItem(
                                    id = ch.id,
                                    title = ch.name,
                                    number = ch.number.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: (idx + 1),
                                    url = ch.url,
                                    season = 1,
                                    volume = ch.volume,
                                    date = ch.date,
                                    language = ch.language,
                                    scanlator = ch.scanlator,
                                )
                            }
                            fetched = (fetched ?: JsMediaDetail(
                                id = cand.id,
                                title = cand.title.ifBlank { fallbackTitle },
                                url = cand.url,
                                cover = cand.cover,
                                backdrop = cand.cover,
                                description = "",
                            )).copy(episodes = mappedEps)
                        } else {
                            localError = chRes.exceptionOrNull()?.message
                                ?: detailRes.exceptionOrNull()?.message
                                ?: "${prov.name} returned zero chapters."
                            addonRepository.recordProviderFailureAndAutoDisable(
                                addonId = pManifest.id,
                                providerId = prov.id,
                                url = cand.url,
                                status = localError,
                                reason = ProviderFailureReason.NETWORK_ERROR,
                            )
                        }
                    }
                    if (fetched != null && fetched.episodes.isNotEmpty()) {
                        addonRepository.recordProviderSuccess(
                            pManifest.id,
                            prov.id,
                            (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                        )
                        val option = MangaSourceOption(
                            key = "${pManifest.id}:${prov.id}",
                            manifest = pManifest,
                            provider = prov,
                            detail = fetched,
                        )
                        onSourceFound?.invoke(option)
                        option to null
                    } else {
                        null to localError
                    }
                }
            }.awaitAll()
        }

        val validSources = resolvedSources.mapNotNull { it.first }
        if (validSources.isNotEmpty()) {
            val primary = validSources.first()
            return ReadingAddonResolution(
                manifest = primary.manifest,
                provider = primary.provider,
                detail = primary.detail,
                allSources = validSources,
            )
        }
        val firstErr = resolvedSources.mapNotNull { it.second }.firstOrNull()
        return ReadingAddonResolution(
            error = firstErr ?: lastError ?: "Matched title returned zero chapters.",
        )
    }

    fun openChapterInReader(
        item: MediaItem,
        chapterNumber: Int,
        onLaunchMangaReader: (MangaReaderPayload) -> Unit,
        onLaunchNovelReader: (NovelReaderPayload) -> Unit,
    ) {
        val snap = _uiState.value
        val isNovelGuess = item.category == MediaCategory.NOVEL
        val retryAction: () -> Unit = {
            openChapterInReader(item, chapterNumber, onLaunchMangaReader, onLaunchNovelReader)
        }
        val initialTitle = snap.jsDetail?.title?.ifBlank { item.title }
            ?: snap.selectedAniListMeta?.title?.ifBlank { item.title }
            ?: item.title

        chapterResolveJob?.cancel()
        chapterResolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isResolvingPlayback = true, resolvingEpisode = chapterNumber, playbackError = null) }

            if (!isNovelGuess) {
                onLaunchMangaReader(
                    MangaReaderPayload(
                        title = initialTitle,
                        chapterTitle = "Chapter $chapterNumber",
                        pages = emptyList(),
                        isLoading = true,
                        onRetry = retryAction,
                    ),
                )
            }

            var manifest = snap.addon?.manifest ?: matchedReadingManifest
            var prov = if (snap.addon?.manifest != null) {
                val jsDecoded = decodeJsDetailPath(item.detailPath)
                jsDecoded?.let { (_, pid, _) -> snap.addon.manifest.resolvedProviders.firstOrNull { it.id == pid } }
                    ?: pickActiveJsProvider(snap.addon.manifest)
            } else {
                matchedReadingProvider
            }
            var jsDetail = snap.jsDetail

            if (manifest == null || prov == null || jsDetail == null || jsDetail.episodes.isEmpty()) {
                val targetType = if (isNovelGuess) "novel" else "manga"
                val titlesToTry = listOfNotNull(
                    snap.selectedAniListMeta?.title,
                    item.title,
                    snap.selectedAniListMeta?.romajiTitle,
                ).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { normalizeTitle(it) }
                val bridged = resolveReadingDetailFromInstalledAddons(
                    targetContentType = targetType,
                    titlesToTry = titlesToTry,
                    fallbackTitle = initialTitle,
                )
                if (bridged.manifest == null || bridged.provider == null || bridged.detail == null || bridged.detail.episodes.isEmpty()) {
                    val errMsg = bridged.error ?: "Could not find chapters in your enabled addons."
                    _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0, playbackError = errMsg) }
                    if (isNovelGuess) {
                        onLaunchNovelReader(
                            NovelReaderPayload(
                                title = initialTitle,
                                chapterTitle = "Chapter $chapterNumber",
                                error = errMsg,
                                onRetry = retryAction,
                            ),
                        )
                    } else {
                        onLaunchMangaReader(
                            MangaReaderPayload(
                                title = initialTitle,
                                chapterTitle = "Chapter $chapterNumber",
                                pages = emptyList(),
                                isLoading = false,
                                error = errMsg,
                                onRetry = retryAction,
                            ),
                        )
                    }
                    return@launch
                }
                manifest = bridged.manifest
                prov = bridged.provider
                jsDetail = bridged.detail
                matchedReadingManifest = manifest
                matchedReadingProvider = prov
                val availableLangs = extractChapterLanguages(jsDetail.episodes)
                val initialLang = pickInitialChapterLanguage(availableLangs, preferredMangaLang)
                val filteredEps = filterChapterEpisodes(jsDetail.episodes, initialLang)
                val chMap = filteredEps.associate { ep ->
                    ep.number to EpisodeMetadata(
                        seasonNumber = 1,
                        episodeNumber = ep.number,
                        title = ep.title,
                        thumbnailUrl = ep.thumbnailUrl,
                    )
                }
                _uiState.update { state ->
                    if (state.selectedItem?.id == item.id) {
                        state.copy(
                            jsDetail = jsDetail,
                            availableMangaSources = bridged.allSources,
                            selectedMangaSourceKey = "${manifest.id}:${prov.id}",
                            availableChapterLanguages = availableLangs,
                            selectedChapterLanguage = initialLang,
                            seasons = listOf(SeasonInfo(1, filteredEps.size.coerceAtLeast(1), emptyList())),
                            episodeMetadataBySeason = mapOf(1 to chMap),
                            episodeMetadataByEp = chMap,
                            matchStatus = AddonMatchStatus.MATCHED,
                        )
                    } else {
                        state
                    }
                }
            }

            val chapterList = filterChapterEpisodes(jsDetail.episodes, _uiState.value.selectedChapterLanguage)
            val chapterIndex = chapterList.indexOfFirst { it.number == chapterNumber }
                .takeIf { it >= 0 }
                ?: (chapterNumber - 1).takeIf { it in chapterList.indices }
            if (chapterIndex == null) {
                val errMsg = "Chapter $chapterNumber was not found on ${prov.name}."
                _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0, playbackError = errMsg) }
                if (!isNovelGuess) {
                    onLaunchMangaReader(
                        MangaReaderPayload(
                            title = jsDetail.title.ifBlank { item.title },
                            chapterTitle = "Chapter $chapterNumber",
                            pages = emptyList(),
                            isLoading = false,
                            error = errMsg,
                            onRetry = retryAction,
                        ),
                    )
                }
                return@launch
            }
            val chapter = chapterList[chapterIndex]
            val prevChapter = chapterList.getOrNull(chapterIndex - 1)
            val nextChapter = chapterList.getOrNull(chapterIndex + 1)
            val subjectIds = listOf(item.id, AddonWatchHistoryRepository.embedSubjectId(manifest.id, item.id))

            val launchPrev: (() -> Unit)? = prevChapter?.let { prev ->
                {
                    openChapterInReader(item, prev.number, onLaunchMangaReader, onLaunchNovelReader)
                }
            }
            val launchNext: (() -> Unit)? = nextChapter?.let { next ->
                {
                    openChapterInReader(item, next.number, onLaunchMangaReader, onLaunchNovelReader)
                }
            }

            val startMs = System.currentTimeMillis()
            val isNovel = isNovelGuess ||
                prov.resolvedContentType(manifest) == "novel" ||
                prov.scriptFormat == "lnreader" ||
                prov.scriptFormat == "legado"
            if (isNovel) {
                val res = jsReadingBridge.fetchNovelChapter(manifest, prov, chapter.title, chapter.url)
                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0) }
                if (res.isSuccess) {
                    addonRepository.recordProviderSuccess(manifest.id, prov.id, latencyMs)
                } else {
                    addonRepository.recordProviderFailureAndAutoDisable(
                        addonId = manifest.id,
                        providerId = prov.id,
                        url = chapter.url,
                        status = res.exceptionOrNull()?.message ?: "CHAPTER_CONTENT_ERROR",
                        reason = ProviderFailureReason.NETWORK_ERROR,
                    )
                }
                onLaunchNovelReader(
                    NovelReaderPayload(
                        title = jsDetail.title.ifBlank { item.title },
                        chapterTitle = chapter.title,
                        content = res.getOrNull(),
                        error = res.exceptionOrNull()?.message,
                        onSaveProgress = { scrollIndex ->
                            if (scrollIndex > 0) {
                                viewModelScope.launch {
                                    libraryRepository.setEpisodesWatched(
                                        item = item,
                                        subjectIds = subjectIds,
                                        season = 1,
                                        episodes = listOf(chapter.number),
                                        watched = true,
                                    )
                                }
                            }
                        },
                        onPreviousChapter = launchPrev,
                        onNextChapter = launchNext,
                        onRetry = { openChapterInReader(item, chapter.number, onLaunchMangaReader, onLaunchNovelReader) },
                    ),
                )
            } else {
                val chapterRetryAction: () -> Unit = {
                    openChapterInReader(item, chapter.number, onLaunchMangaReader, onLaunchNovelReader)
                }
                val resolvedTitle = jsDetail.title.ifBlank { item.title }
                val chapterCacheKey = "${manifest.id}:${prov.id}:${chapter.url}"
                val cachedPages = prefetchedChapterPages[chapterCacheKey].orEmpty()

                val buildLoadedPayload: (List<com.aperture.app.data.provider.ReadingPage>, List<com.aperture.app.data.provider.ReadingPage>) -> MangaReaderPayload =
                    { loadedPages, nextPreview ->
                        lateinit var currentPayloadRef: MangaReaderPayload
                        val prefetchNext: (() -> Unit)? = nextChapter?.let { next ->
                            {
                                val nextKey = "${manifest.id}:${prov.id}:${next.url}"
                                val existingNext = prefetchedChapterPages[nextKey]
                                if (existingNext != null && existingNext.isNotEmpty()) {
                                    onLaunchMangaReader(
                                        currentPayloadRef.copy(
                                            nextChapterPrefetchPages = existingNext.take(6),
                                            onPrefetchNextChapter = null,
                                        ),
                                    )
                                } else {
                                    nextChapterPrefetchJob?.cancel()
                                    nextChapterPrefetchJob = viewModelScope.launch {
                                        val nextRes = if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                                            extensionBridgeClient.fetchBridgeReadingPages(prov, next.url)
                                        } else {
                                            jsReadingBridge.fetchMangaPages(manifest, prov, next.url)
                                        }
                                        val nextPages = nextRes.getOrNull().orEmpty().sortedBy { it.index }
                                        if (nextPages.isNotEmpty()) {
                                            prefetchedChapterPages[nextKey] = nextPages
                                            while (prefetchedChapterPages.size > 4) {
                                                val eldest = prefetchedChapterPages.keys.firstOrNull() ?: break
                                                prefetchedChapterPages.remove(eldest)
                                            }
                                            onLaunchMangaReader(
                                                currentPayloadRef.copy(
                                                    nextChapterPrefetchPages = nextPages.take(6),
                                                    onPrefetchNextChapter = null,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        currentPayloadRef = MangaReaderPayload(
                            title = resolvedTitle,
                            chapterTitle = chapter.title,
                            pages = loadedPages,
                            isLoading = false,
                            onSaveProgress = { pageIndex, totalPages ->
                                if (totalPages > 0 && pageIndex >= totalPages - 1) {
                                    viewModelScope.launch {
                                        libraryRepository.setEpisodesWatched(
                                            item = item,
                                            subjectIds = subjectIds,
                                            season = 1,
                                            episodes = listOf(chapter.number),
                                            watched = true,
                                        )
                                    }
                                }
                            },
                            onPreviousChapter = launchPrev,
                            onNextChapter = launchNext,
                            onPrefetchNextChapter = prefetchNext,
                            nextChapterPrefetchPages = nextPreview,
                            onRetry = chapterRetryAction,
                        )
                        currentPayloadRef
                    }

                if (cachedPages.isNotEmpty()) {
                    _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0) }
                    onLaunchMangaReader(buildLoadedPayload(cachedPages, emptyList()))
                    return@launch
                }

                onLaunchMangaReader(
                    MangaReaderPayload(
                        title = resolvedTitle,
                        chapterTitle = chapter.title,
                        pages = emptyList(),
                        isLoading = true,
                        onPreviousChapter = launchPrev,
                        onNextChapter = launchNext,
                        onRetry = chapterRetryAction,
                    ),
                )
                val res = if (ExtensionBridgeContract.isBridgeProvider(prov)) {
                    extensionBridgeClient.fetchBridgeReadingPages(prov, chapter.url)
                } else {
                    jsReadingBridge.fetchMangaPages(manifest, prov, chapter.url)
                }
                val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                _uiState.update { it.copy(isResolvingPlayback = false, resolvingEpisode = 0) }
                val pages = res.getOrNull().orEmpty().sortedBy { it.index }
                if (pages.isNotEmpty()) {
                    addonRepository.recordProviderSuccess(manifest.id, prov.id, latencyMs)
                    prefetchedChapterPages[chapterCacheKey] = pages
                    while (prefetchedChapterPages.size > 4) {
                        val eldest = prefetchedChapterPages.keys.firstOrNull() ?: break
                        prefetchedChapterPages.remove(eldest)
                    }
                    val existingNextPreview = nextChapter?.let { next ->
                        prefetchedChapterPages["${manifest.id}:${prov.id}:${next.url}"]?.take(6).orEmpty()
                    }.orEmpty()
                    onLaunchMangaReader(buildLoadedPayload(pages, existingNextPreview))
                } else {
                    val errMsg = res.exceptionOrNull()?.message ?: "Could not load manga pages."
                    addonRepository.recordProviderFailureAndAutoDisable(
                        addonId = manifest.id,
                        providerId = prov.id,
                        url = chapter.url,
                        status = errMsg,
                        reason = ProviderFailureReason.NETWORK_ERROR,
                    )
                    _uiState.update {
                        it.copy(playbackError = errMsg)
                    }
                    onLaunchMangaReader(
                        MangaReaderPayload(
                            title = resolvedTitle,
                            chapterTitle = chapter.title,
                            pages = emptyList(),
                            isLoading = false,
                            error = errMsg,
                            onPreviousChapter = launchPrev,
                            onNextChapter = launchNext,
                            onRetry = chapterRetryAction,
                        ),
                    )
                }
            }
        }
    }

    fun setPreferredLanguage(lang: String) {
        val clean = lang.lowercase().let { if (it == "dub" || it == "raw") it else "sub" }
        _uiState.update { it.copy(preferredLanguage = clean) }
    }

    fun setPreferredQuality(quality: String) {
        val clean = quality.trim().lowercase().ifBlank { "auto" }
        _uiState.update { it.copy(preferredQuality = clean) }
    }

    fun buildEmbedPayload(
        item: MediaItem,
        detail: AddonSeriesDetail?,
        episode: Int,
        meta: AniListMediaMeta? = _uiState.value.selectedAniListMeta ?: aniListMetaCache[item.id],
    ): EmbedPlaybackPayload? {
        val manifest = _uiState.value.addon?.manifest ?: return null
        val state = _uiState.value
        val resolvedTotalEpisodes = maxOf(
            detail?.totalEpisodes ?: 1,
            meta?.episodes ?: 1,
        ).coerceAtLeast(1)
        val availableLanguages = detail?.availableLanguages?.takeIf { it.isNotEmpty() }
            ?: listOf("sub", "dub")
        val availableQualities = detail?.availableQualities?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_EMBED_QUALITIES

        return EmbedPlaybackPayload(
            addonId = manifest.id,
            addonName = manifest.name,
            animeId = detail?.animeId?.ifBlank { meta?.anilistId?.toString() ?: item.id }
                ?: meta?.anilistId?.toString()
                ?: item.id,
            title = meta?.title?.ifBlank { item.title }
                ?: detail?.title?.ifBlank { item.title }
                ?: item.title,
            episode = episode.coerceAtLeast(1),
            totalEpisodes = resolvedTotalEpisodes,
            embedSdkUrl = manifest.endpoints.embedSdkUrl,
            embedPageTemplate = manifest.endpoints.embedPageTemplate,
            allowedEmbedHosts = manifest.allowedEmbedHosts,
            preferredLanguage = state.preferredLanguage,
            preferredQuality = state.preferredQuality,
            availableLanguages = availableLanguages,
            availableQualities = availableQualities,
            posterUrl = meta?.posterUrl?.ifBlank { item.posterUrl } ?: item.posterUrl,
            backdropUrl = meta?.backdropUrl?.ifBlank { item.backdropUrl } ?: item.backdropUrl,
            sourceItemId = item.id,
        )
    }

    private fun sanitize(items: List<MediaItem>, allowNsfw: Boolean): List<MediaItem> =
        items
            .let { list -> if (allowNsfw) list else list.filter { ContentSafetyFilter.isSafe(it) } }
            .distinctBy { it.id }

    private fun extractStremioMetaSkips(
        stremioMeta: StremioMetaDetail?,
        season: Int,
        epNumber: Int,
        isSeries: Boolean,
    ): List<SkipSegment> {
        val epSkips = stremioMeta?.seasons?.get(season)
            ?.firstOrNull { it.episode == epNumber }
            ?.skipSegments
            .orEmpty()
        val rootSkips = if (!isSeries) stremioMeta?.skipSegments.orEmpty() else emptyList()
        return SkipSegmentParser.merge(epSkips, rootSkips)
    }

    private fun normalizeQualityPref(raw: String): String = when (raw.trim().lowercase()) {
        "2160p", "4k" -> "1080p"
        "1080p" -> "1080p"
        "720p" -> "720p"
        "480p" -> "480p"
        "360p" -> "360p"
        else -> "auto"
    }
}
