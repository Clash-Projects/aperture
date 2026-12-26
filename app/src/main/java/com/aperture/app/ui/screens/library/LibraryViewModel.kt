package com.aperture.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AniListMediaType
import com.aperture.app.data.addon.AniListMetadataClient
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.cloud.AccountRepository
import com.aperture.app.data.download.DownloadItemUi
import com.aperture.app.data.download.MediaDownloadManager
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.preferences.AddonWatchAttribution
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.tracker.MdblistClient
import com.aperture.app.data.tracker.SimklClient
import com.aperture.app.data.tracker.TraktClient
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SavedSource(val label: String, val catalogAddonId: String? = null) {
    APERTURE("Aperture", null),
    TRAKT("Trakt", AddonHubConfig.TRAKT_MOVIES_TV_CATALOG_ID),
    SIMKL("SIMKL", AddonHubConfig.SIMKL_MOVIES_TV_CATALOG_ID),
    MDBLIST("MDBList", AddonHubConfig.MDBLIST_MOVIES_TV_CATALOG_ID),
    ANILIST("AniList", AddonHubConfig.ANILIST_ANIME_CATALOG_ID),
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadManager: MediaDownloadManager,
    preferencesRepository: UserPreferencesRepository,
    accountRepository: AccountRepository,
    addonWatchHistoryRepository: AddonWatchHistoryRepository,
    addonRepository: AddonRepository,
    private val traktClient: TraktClient,
    private val simklClient: SimklClient,
    private val mdblistClient: MdblistClient,
    private val aniListMetadataClient: AniListMetadataClient,
) : ViewModel() {

    private val _selectedSource = MutableStateFlow(SavedSource.APERTURE)
    val selectedSource: StateFlow<SavedSource> = _selectedSource.asStateFlow()

    private val _remoteSections = MutableStateFlow<List<HomeSection>>(emptyList())
    val remoteSections: StateFlow<List<HomeSection>> = _remoteSections.asStateFlow()

    private val _isLoadingRemote = MutableStateFlow(false)
    val isLoadingRemote: StateFlow<Boolean> = _isLoadingRemote.asStateFlow()

    private val _remoteError = MutableStateFlow<String?>(null)
    val remoteError: StateFlow<String?> = _remoteError.asStateFlow()

    fun selectSource(source: SavedSource) {
        _selectedSource.value = source
        if (source == SavedSource.APERTURE) {
            _remoteSections.value = emptyList()
            _remoteError.value = null
            _isLoadingRemote.value = false
            return
        }
        loadRemoteSource(source)
    }

    fun refreshSelectedSource() {
        val current = _selectedSource.value
        if (current != SavedSource.APERTURE) loadRemoteSource(current)
    }

    private fun loadRemoteSource(source: SavedSource) {
        viewModelScope.launch {
            _isLoadingRemote.value = true
            _remoteError.value = null
            _remoteSections.value = emptyList()
            val result: Result<List<HomeSection>> = when (source) {
                SavedSource.APERTURE -> Result.success(emptyList())
                SavedSource.TRAKT -> traktClient.fetchHomeFeed().map { it.second }
                SavedSource.SIMKL -> simklClient.fetchHomeFeed().map { it.second }
                SavedSource.MDBLIST -> mdblistClient.fetchHomeFeed().map { it.second }
                SavedSource.ANILIST -> runCatching {
                    val trending = aniListMetadataClient.fetchAllPage(
                        mediaType = AniListMediaType.ANIME,
                        page = 1,
                        perPage = 20,
                        sort = AniListMetadataClient.SORT_TRENDING,
                        allowNsfwContent = false,
                    ).items
                    val popular = aniListMetadataClient.fetchAllPage(
                        mediaType = AniListMediaType.ANIME,
                        page = 1,
                        perPage = 20,
                        sort = AniListMetadataClient.SORT_POPULAR,
                        allowNsfwContent = false,
                    ).items
                    buildList {
                        if (trending.isNotEmpty()) add(HomeSection(title = "Trending Anime", items = trending))
                        if (popular.isNotEmpty()) add(HomeSection(title = "Popular Anime", items = popular))
                    }
                }
            }
            if (_selectedSource.value == source) {
                result.onSuccess { sections ->
                    _remoteSections.value = sections
                    _remoteError.value = if (sections.isEmpty()) "No items found on ${source.label}. Sign in under Settings → ${source.label}." else null
                }.onFailure { err ->
                    _remoteError.value = err.message ?: "Unable to load ${source.label}."
                }
                _isLoadingRemote.value = false
            }
        }
    }

    private val addonAttributions: StateFlow<Map<String, AddonWatchAttribution>> =
        addonWatchHistoryRepository.attributions
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val installedAddons: StateFlow<List<InstalledAddon>> =
        addonRepository.addons
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeProfileLabel: StateFlow<String?> = accountRepository.sessionState
        .map { session -> if (session.signedIn) session.effectiveDisplayName else null }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val allowNsfwFlow = preferencesRepository.preferences
        .map { it.allowNsfwContent }
        .distinctUntilChanged()

    private val _downloadNotice = MutableStateFlow<String?>(null)
    val downloadNotice: StateFlow<String?> = _downloadNotice.asStateFlow()

    val continueWatching: StateFlow<List<WatchProgressEntity>> =
        combine(libraryRepository.observeContinueWatching(), allowNsfwFlow) { list, allowNsfw ->
            if (allowNsfw) list else list.filter { ContentSafetyFilter.isSafeMetadata(it.title, it.detailPath) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchlist: StateFlow<List<MediaItem>> =
        combine(libraryRepository.observeWatchlist(), allowNsfwFlow) { list, allowNsfw ->
            list.map { it.toMediaItem() }.let { items ->
                if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<MediaItem>> =
        combine(libraryRepository.observeFavorites(), allowNsfwFlow) { list, allowNsfw ->
            list.map { it.toMediaItem() }.let { items ->
                if (allowNsfw) items else items.filter { ContentSafetyFilter.isSafe(it) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<WatchProgressEntity>> =
        combine(libraryRepository.observeHistory(), allowNsfwFlow) { list, allowNsfw ->
            if (allowNsfw) list else list.filter { ContentSafetyFilter.isSafeMetadata(it.title, it.detailPath) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadItemUi>> =
        combine(downloadManager.observeDownloads(), allowNsfwFlow) { list, allowNsfw ->
            if (allowNsfw) list else list.filter {
                ContentSafetyFilter.isSafeMetadata(it.entity.title, it.entity.detailPath)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearHistory() {
        viewModelScope.launch {
            libraryRepository.clearHistory()
        }
    }

    fun removeProgressEntry(entry: WatchProgressEntity, onRemoved: (WatchProgressEntity) -> Unit = {}) {
        viewModelScope.launch {
            libraryRepository.removeProgressEntry(entry.key)
            onRemoved(entry)
        }
    }

    fun restoreProgressEntries(entries: List<WatchProgressEntity>) {
        viewModelScope.launch {
            libraryRepository.restoreProgressEntries(entries)
        }
    }

    fun playDownloadInApp(item: DownloadItemUi, onLaunchPlayer: (PlaybackLaunchPayload) -> Unit) {
        val payload = downloadManager.buildInAppPlaybackPayload(item.entity)
        if (payload == null) {
            _downloadNotice.value = "Downloaded file could not be found."
            return
        }
        onLaunchPlayer(payload)
    }

    fun playDownloadExternally(item: DownloadItemUi) {
        val opened = downloadManager.openWithExternalPlayer(item.entity)
        if (!opened) {
            _downloadNotice.value = "Could not find the file or a compatible video player app."
        }
    }

    fun pauseDownload(item: DownloadItemUi) {
        viewModelScope.launch {
            downloadManager.pauseDownload(item.entity.downloadId)
                .onSuccess {
                    _downloadNotice.value = if (item.isResumable) {
                        "Paused ${item.entity.title}"
                    } else {
                        "Paused ${item.entity.title} (server may restart from 0% on resume)"
                    }
                }
                .onFailure { err ->
                    _downloadNotice.value = err.message ?: "Could not pause download."
                }
        }
    }

    fun resumeDownload(item: DownloadItemUi) {
        viewModelScope.launch {
            val allowNsfw = allowNsfwFlow.first()
            downloadManager.resumeDownload(item.entity.downloadId, allowNsfwContent = allowNsfw)
                .onSuccess {
                    _downloadNotice.value = if (item.bytesDownloaded > 0L) {
                        "Resuming ${item.entity.title} from ${item.progressPercent}%"
                    } else {
                        "Restarting ${item.entity.title}"
                    }
                }
                .onFailure { err ->
                    _downloadNotice.value = err.message ?: "Could not resume download."
                }
        }
    }

    fun deleteDownload(item: DownloadItemUi) {
        viewModelScope.launch {
            downloadManager.removeDownload(item.entity)
        }
    }

    fun clearDownloadNotice() {
        _downloadNotice.value = null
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
