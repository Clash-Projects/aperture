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
import com.aperture.app.data.tracker.MdblistAuthRepository
import com.aperture.app.data.tracker.MdblistClient
import com.aperture.app.data.tracker.SimklAuthRepository
import com.aperture.app.data.tracker.SimklClient
import com.aperture.app.data.tracker.TraktAuthRepository
import com.aperture.app.data.tracker.TraktClient
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.HomeSection
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    private val traktAuthRepository: TraktAuthRepository,
    private val mdblistAuthRepository: MdblistAuthRepository,
    private val simklAuthRepository: SimklAuthRepository,
    private val traktClient: TraktClient,
    private val simklClient: SimklClient,
    private val mdblistClient: MdblistClient,
    private val aniListMetadataClient: AniListMetadataClient,
    private val trackerFullSyncManager: com.aperture.app.data.tracker.TrackerFullSyncManager,
) : ViewModel() {

    private val _selectedSource = MutableStateFlow(SavedSource.APERTURE)
    val selectedSource: StateFlow<SavedSource> = _selectedSource.asStateFlow()

    val trackerSyncStatus: StateFlow<Map<String, String>> = trackerFullSyncManager.statusByTracker

    private val _isSourceConnected = MutableStateFlow(true)
    val isSourceConnected: StateFlow<Boolean> = _isSourceConnected.asStateFlow()

    private val _isLoadingSource = MutableStateFlow(false)
    val isLoadingSource: StateFlow<Boolean> = _isLoadingSource.asStateFlow()

    private val _sourceError = MutableStateFlow<String?>(null)
    val sourceError: StateFlow<String?> = _sourceError.asStateFlow()

    private val _sourceNowWatching = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceNowWatching: StateFlow<List<MediaItem>> = _sourceNowWatching.asStateFlow()

    private val _sourceWatchLater = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceWatchLater: StateFlow<List<MediaItem>> = _sourceWatchLater.asStateFlow()

    private val _sourceLiked = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceLiked: StateFlow<List<MediaItem>> = _sourceLiked.asStateFlow()

    private val _sourceHistory = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceHistory: StateFlow<List<MediaItem>> = _sourceHistory.asStateFlow()

    fun selectSource(source: SavedSource) {
        _selectedSource.value = source
        _sourceError.value = null
        _sourceNowWatching.value = emptyList()
        _sourceWatchLater.value = emptyList()
        _sourceLiked.value = emptyList()
        _sourceHistory.value = emptyList()

        when (source) {
            SavedSource.APERTURE -> {
                _isSourceConnected.value = true
                _isLoadingSource.value = false
            }
            SavedSource.ANILIST -> {
                _isSourceConnected.value = false
                _isLoadingSource.value = false
            }
            SavedSource.TRAKT -> {
                val connected = traktAuthRepository.sessionState.value.isConnected
                _isSourceConnected.value = connected
                if (connected) loadSourceData(source)
            }
            SavedSource.SIMKL -> {
                val connected = simklAuthRepository.sessionState.value.isConnected
                _isSourceConnected.value = connected
                if (connected) loadSourceData(source)
            }
            SavedSource.MDBLIST -> {
                val connected = mdblistAuthRepository.sessionState.value.isConnected
                _isSourceConnected.value = connected
                if (connected) loadSourceData(source)
            }
        }
    }

    fun refreshSelectedSource() {
        val source = _selectedSource.value
        selectSource(source)
    }

    private fun loadSourceData(source: SavedSource) {
        viewModelScope.launch {
            _isLoadingSource.value = true
            _sourceError.value = null
            runCatching {
                when (source) {
                    SavedSource.TRAKT -> coroutineScope {
                        val token = traktAuthRepository.validAccessToken() ?: error("Not signed in to Trakt.")
                        val nw = async { traktClient.fetchCurrentlyWatching(token).getOrDefault(emptyList()) }
                        val wl = async { traktClient.fetchWatchlist(token).getOrDefault(emptyList()) }
                        val lk = async { traktClient.fetchFavorites(token).getOrDefault(emptyList()) }
                        val hi = async { traktClient.fetchRecentlyWatched(token).getOrDefault(emptyList()) }
                        Quadruple(nw.await(), wl.await(), lk.await(), hi.await())
                    }
                    SavedSource.SIMKL -> {
                        val buckets = simklClient.fetchUserBuckets().getOrDefault(emptyMap())
                        Quadruple(
                            buckets["Watching"].orEmpty(),
                            buckets["My Watchlist"].orEmpty(),
                            buckets["On Hold"].orEmpty(),
                            buckets["Recently Watched"].orEmpty(),
                        )
                    }
                    SavedSource.MDBLIST -> coroutineScope {
                        val nw = async { mdblistClient.fetchCurrentlyWatching().getOrDefault(emptyList()) }
                        val wl = async { mdblistClient.fetchWatchlist().getOrDefault(emptyList()) }
                        val lk = async { mdblistClient.fetchCollection().getOrDefault(emptyList()) }
                        val hi = async { mdblistClient.fetchRecentlyWatched().getOrDefault(emptyList()) }
                        Quadruple(nw.await(), wl.await(), lk.await(), hi.await())
                    }
                    else -> Quadruple(emptyList(), emptyList(), emptyList(), emptyList())
                }
            }.onSuccess { (nw, wl, lk, hi) ->
                if (_selectedSource.value == source) {
                    _sourceNowWatching.value = nw
                    _sourceWatchLater.value = wl
                    _sourceLiked.value = lk
                    _sourceHistory.value = hi
                }
            }.onFailure { err ->
                if (_selectedSource.value == source) {
                    _sourceError.value = err.message ?: "Unable to load ${source.label} data."
                }
            }
            if (_selectedSource.value == source) {
                _isLoadingSource.value = false
            }
        }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
