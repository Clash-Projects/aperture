package com.aperture.app.ui.screens.player

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.addon.AddonHubConfig
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.NuvioJsRunner
import com.aperture.app.data.addon.StremioHttpClient
import com.aperture.app.data.addon.addonContentCategoriesFor
import com.aperture.app.data.addon.isStreamCategoryCompatible
import com.aperture.app.data.addon.primaryCategory
import com.aperture.app.data.addon.supportedCategories
import com.aperture.app.data.local.WatchProgressEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.provider.IntroDbClient
import com.aperture.app.data.provider.PlaybackProviderManager
import com.aperture.app.data.repository.EpisodeMetadataRepository
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.MediaRepository
import com.aperture.app.domain.model.ContentSafetyFilter
import com.aperture.app.domain.model.DubTrack
import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.MediaDetail
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.domain.model.PlaybackPreferenceResolver
import com.aperture.app.domain.model.ProviderResolutionResult
import com.aperture.app.domain.model.SeasonInfo
import com.aperture.app.domain.model.SkipSegment
import com.aperture.app.domain.model.SkipSegmentParser
import com.aperture.app.domain.model.SubtitleTrack
import com.aperture.app.domain.model.UserPreferences
import com.aperture.app.ui.screens.details.EpisodePlaybackHint
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val okHttpClient: OkHttpClient,
    private val libraryRepository: LibraryRepository,
    private val mediaRepository: MediaRepository,
    private val episodeMetadataRepository: EpisodeMetadataRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val providerManager: PlaybackProviderManager,
    private val addonRepository: AddonRepository,
    private val addonWatchHistoryRepository: AddonWatchHistoryRepository,
    private val nuvioJsRunner: NuvioJsRunner,
    private val stremioHttpClient: StremioHttpClient,
    private val introDbClient: IntroDbClient,
    private val appLogger: AppLogger,
) : ViewModel() {

    /** Derived from the shared OkHttpClient (reuses pool and TrackerBlockInterceptor; fast connect timeout avoids long stalls on dead stream hosts). */
    val playbackOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .cache(null)
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .addInterceptor(
            PlaybackHttpDiagnosticInterceptor { detail ->
                appLogger.w("PlayerHttp", ClearKeyDrmHelper.redactSensitiveInfo(detail))
            },
        )
        .addNetworkInterceptor { chain ->
            val resp = chain.proceed(chain.request())
            if (resp.code in 301..308 && resp.request.url.isHttps) {
                val loc = resp.header("Location")?.trim()
                if (!loc.isNullOrEmpty()) {
                    val resolved = resp.request.url.resolve(loc)
                    if (resolved != null && resolved.scheme.equals("http", ignoreCase = true)) {
                        resp.close()
                        throw ScopedCleartextRedirectException(resolved.toString())
                    }
                }
            }
            resp
        }
        .build()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _savedPositionMs = MutableStateFlow(0L)
    val savedPositionMs: StateFlow<Long> = _savedPositionMs.asStateFlow()

    private val _resumeLoaded = MutableStateFlow(false)
    val resumeLoaded: StateFlow<Boolean> = _resumeLoaded.asStateFlow()

    private val _isSwitchingEpisode = MutableStateFlow(false)
    val isSwitchingEpisode: StateFlow<Boolean> = _isSwitchingEpisode.asStateFlow()

    private val _switchingTarget = MutableStateFlow<Pair<Int, Int>?>(null)
    val switchingTarget: StateFlow<Pair<Int, Int>?> = _switchingTarget.asStateFlow()

    private val _isSwitchingDub = MutableStateFlow(false)
    val isSwitchingDub: StateFlow<Boolean> = _isSwitchingDub.asStateFlow()

    private val _subtitleCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val subtitleCues: StateFlow<List<SubtitleCue>> = _subtitleCues.asStateFlow()

    private val _useExoFallbackSubtitle = MutableStateFlow(false)
    val useExoFallbackSubtitle: StateFlow<Boolean> = _useExoFallbackSubtitle.asStateFlow()

    private val _isLoadingSubtitle = MutableStateFlow(false)
    val isLoadingSubtitle: StateFlow<Boolean> = _isLoadingSubtitle.asStateFlow()

    private val _introDbSkipSegments = MutableStateFlow<List<SkipSegment>>(emptyList())
    val introDbSkipSegments: StateFlow<List<SkipSegment>> = _introDbSkipSegments.asStateFlow()

    private val _seasons = MutableStateFlow<List<SeasonInfo>>(emptyList())
    val seasons: StateFlow<List<SeasonInfo>> = _seasons.asStateFlow()

    private val _episodeMetadataBySeason = MutableStateFlow<Map<Int, Map<Int, EpisodeMetadata>>>(emptyMap())
    val episodeMetadataBySeason: StateFlow<Map<Int, Map<Int, EpisodeMetadata>>> = _episodeMetadataBySeason.asStateFlow()

    private val _isLoadingSeasonEpisodes = MutableStateFlow(false)
    val isLoadingSeasonEpisodes: StateFlow<Boolean> = _isLoadingSeasonEpisodes.asStateFlow()

    private val activeSubjectIds = MutableStateFlow<Pair<String, String>>("" to "")
    val episodeProgressMap: StateFlow<Map<Pair<Int, Int>, WatchProgressEntity>> =
        activeSubjectIds.flatMapLatest { (primary, source) ->
            when {
                primary.isBlank() && source.isBlank() -> flowOf(emptyMap())
                source.isBlank() || source == primary -> {
                    val target = primary.ifBlank { source }
                    libraryRepository.observeEpisodeProgress(target).map { list ->
                        list.associateBy { it.season to it.episode }
                    }
                }
                else -> combine(
                    libraryRepository.observeEpisodeProgress(primary),
                    libraryRepository.observeEpisodeProgress(source),
                ) { a, b ->
                    (b + a).associateBy { it.season to it.episode }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val subtitleCueCache = LinkedHashMap<String, List<SubtitleCue>>(8)
    private var subtitleLoadJob: Job? = null
    private var introDbLoadJob: Job? = null
    private var activeIntroDbKey: String? = null
    private var seriesSyncJob: Job? = null
    private var lastSyncedSeriesKey: String? = null
    private val attemptedSeasonLookups = ConcurrentHashMap.newKeySet<String>()
    private val discoveredHints = ConcurrentHashMap<Pair<Int, Int>, EpisodePlaybackHint>()

    fun syncSeriesContext(payload: PlaybackLaunchPayload) {
        activeSubjectIds.value = payload.subjectId to payload.sourceItemId
        payload.episodePlaybackHints.forEach { (k, v) -> discoveredHints[k] = v }

        val syncKey = "${payload.subjectId}|${payload.sourceItemId}|${payload.addonId}|${payload.detailPath}"
        val isNewSeries = lastSyncedSeriesKey != null && lastSyncedSeriesKey != syncKey
        if (isNewSeries) {
            _seasons.value = emptyList()
            _episodeMetadataBySeason.value = emptyMap()
            attemptedSeasonLookups.clear()
            discoveredHints.clear()
        }

        val seedSeasons = payload.seasons.ifEmpty {
            if (payload.season > 0) {
                listOf(
                    SeasonInfo(
                        seasonNumber = payload.season,
                        totalEpisodes = maxOf(payload.totalEpisodesInSeason, payload.episode, 1),
                        resolutions = emptyList(),
                    )
                )
            } else {
                emptyList()
            }
        }
        _seasons.value = PlayerSeriesNavigation.mergeSeasons(_seasons.value, seedSeasons)

        val currentSeasonTitlesMap = payload.episodeTitles
            .filterValues { it.isNotBlank() }
            .mapValues { (epNum, epTitle) ->
                EpisodeMetadata(
                    seasonNumber = payload.season,
                    episodeNumber = epNum,
                    title = epTitle,
                )
            }
        var mergedMeta = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
            _episodeMetadataBySeason.value,
            payload.episodeMetadataBySeason,
        )
        if (payload.season > 0 && currentSeasonTitlesMap.isNotEmpty()) {
            mergedMeta = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
                mergedMeta,
                mapOf(payload.season to currentSeasonTitlesMap),
            )
        }
        _episodeMetadataBySeason.value = mergedMeta

        if (payload.season <= 0 && payload.seasons.isEmpty()) return
        val hasSparseStructure = _seasons.value.size <= 1 &&
            (_seasons.value.firstOrNull()?.totalEpisodes ?: 0) <= 1
        if (lastSyncedSeriesKey == syncKey && _seasons.value.isNotEmpty() && !hasSparseStructure) {
            // Still ensure active season has titles if empty
            if (payload.season > 0) loadSeasonEpisodesIfNeeded(payload, payload.season)
            return
        }
        lastSyncedSeriesKey = syncKey
        seriesSyncJob?.cancel()
        seriesSyncJob = viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val needsFullSeasonDiscovery = payload.seasons.size <= 1 ||
                payload.seasons.all { it.totalEpisodes <= 1 } ||
                hasSparseStructure
            if (needsFullSeasonDiscovery) {
                _isLoadingSeasonEpisodes.value = true
                runCatching {
                    enrichSeriesStructure(payload, allowNsfw = prefs.allowNsfwContent)
                }
                _isLoadingSeasonEpisodes.value = false
            }
            if (payload.season > 0) {
                loadSeasonEpisodesIfNeeded(payload, payload.season)
            }
        }
    }

    private fun hasMeaningfulSeasons(list: List<SeasonInfo>): Boolean =
        list.size > 1 || list.any { it.totalEpisodes > 1 }

    private suspend fun enrichSeriesStructure(
        payload: PlaybackLaunchPayload,
        allowNsfw: Boolean,
    ) {
        val enabledAddons = runCatching { addonRepository.getEnabledAddons() }.getOrDefault(emptyList())
        val jsDecoded = PlayerSeriesNavigation.decodeJsDetailPath(payload.detailPath)
        if (jsDecoded != null) {
            val (addonId, providerId, itemUrl) = jsDecoded
            val addon = enabledAddons.firstOrNull { it.manifest.id == addonId }
                ?: runCatching { addonRepository.getAddonById(addonId) }.getOrNull()
            val provider = addon?.manifest?.resolvedProviders?.firstOrNull { it.id == providerId }
            if (addon != null && provider != null) {
                val jsDetail = nuvioJsRunner.fetchJsDetail(
                    manifest = addon.manifest,
                    provider = provider,
                    itemUrl = itemUrl,
                    fallbackTitle = payload.title,
                ).getOrNull()
                if (jsDetail != null && jsDetail.episodes.isNotEmpty()) {
                    val grouped = jsDetail.episodes.groupBy { it.season.coerceAtLeast(1) }
                    val jsSeasons = PlayerSeriesNavigation.sortSeasonKeys(grouped.keys).map { s ->
                        SeasonInfo(s, grouped[s]?.size?.coerceAtLeast(1) ?: 1, emptyList())
                    }
                    val jsMeta = grouped.mapValues { (s, eps) ->
                        eps.associate { ep ->
                            discoveredHints[s to ep.number] = (discoveredHints[s to ep.number] ?: EpisodePlaybackHint())
                                .copy(episodeUrl = ep.url)
                            ep.number to EpisodeMetadata(
                                seasonNumber = s,
                                episodeNumber = ep.number,
                                title = ep.title,
                                thumbnailUrl = ep.thumbnailUrl,
                            )
                        }
                    }
                    _seasons.value = PlayerSeriesNavigation.mergeSeasons(_seasons.value, jsSeasons)
                    _episodeMetadataBySeason.value = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
                        _episodeMetadataBySeason.value,
                        jsMeta,
                    )
                    if (hasMeaningfulSeasons(_seasons.value)) return
                }
            }
        }

        val stremioTargetId = listOf(payload.sourceItemId, payload.subjectId, payload.detailPath)
            .firstOrNull { it.contains(":") || it.startsWith("tt", ignoreCase = true) }
        val stremioMetaAddons = buildList {
            val primary = enabledAddons.firstOrNull { it.manifest.id == payload.addonId && it.manifest.supportsStremioMeta }
            if (primary != null) add(primary.manifest)
            enabledAddons.forEach { if (it.manifest.supportsStremioMeta && it.manifest.id != primary?.manifest?.id) add(it.manifest) }
        }
        if (stremioTargetId != null && stremioMetaAddons.isNotEmpty()) {
            val cleanType = payload.detailPath.trim().lowercase()
                .takeIf { it in setOf("series", "anime", "tv", "movie") } ?: "series"
            for (manifest in stremioMetaAddons) {
                val meta = runCatching {
                    stremioHttpClient.fetchMeta(manifest, cleanType, stremioTargetId, allowNsfw)
                }.getOrNull() ?: continue
                if (meta.seasons.isNotEmpty()) {
                    val sList = PlayerSeriesNavigation.sortSeasonKeys(meta.seasons.keys).map { s ->
                        SeasonInfo(s, meta.seasons[s]?.size?.coerceAtLeast(1) ?: 1, emptyList())
                    }
                    val metaMap = meta.seasons.mapValues { (s, eps) ->
                        eps.associate { ep ->
                            if (ep.videoId.isNotBlank()) {
                                discoveredHints[s to ep.episode] = (discoveredHints[s to ep.episode] ?: EpisodePlaybackHint())
                                    .copy(videoId = ep.videoId)
                            }
                            ep.episode to EpisodeMetadata(
                                seasonNumber = s,
                                episodeNumber = ep.episode,
                                title = ep.title,
                                overview = ep.overview,
                                airDate = ep.released,
                                durationMinutes = ep.durationMinutes,
                                thumbnailUrl = ep.thumbnail,
                                rating = ep.rating,
                            )
                        }
                    }
                    _seasons.value = PlayerSeriesNavigation.mergeSeasons(_seasons.value, sList)
                    _episodeMetadataBySeason.value = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
                        _episodeMetadataBySeason.value,
                        metaMap,
                    )
                    if (hasMeaningfulSeasons(_seasons.value)) return
                }
            }
        }

        val hasDirectCatalog = enabledAddons.any { it.manifest.isDirectRestCatalog }
        if (hasDirectCatalog && payload.subjectId.isNotBlank()) {
            val detail = mediaRepository.getDetails(
                subjectId = payload.subjectId,
                detailPath = payload.detailPath,
                fallbackTitle = payload.title,
            ).getOrNull()
            if (detail != null && detail.seasons.isNotEmpty()) {
                _seasons.value = PlayerSeriesNavigation.mergeSeasons(_seasons.value, detail.seasons)
                if (hasMeaningfulSeasons(_seasons.value)) return
            }
        }

        if (payload.title.isNotBlank() && !hasMeaningfulSeasons(_seasons.value)) {
            val pseudoDetail = buildPseudoMediaDetail(payload, _seasons.value)
            val discovered = episodeMetadataRepository.getAllSeasonsAndEpisodes(pseudoDetail)
            if (discovered.isNotEmpty()) {
                val discoveredSeasons = PlayerSeriesNavigation.sortSeasonKeys(discovered.keys).map { s ->
                    val count = maxOf(
                        discovered[s]?.keys?.filter { it > 0 }?.maxOrNull() ?: 0,
                        discovered[s]?.size ?: 0,
                        1,
                    )
                    SeasonInfo(s, count, emptyList())
                }
                _seasons.value = PlayerSeriesNavigation.mergeSeasons(_seasons.value, discoveredSeasons)
                _episodeMetadataBySeason.value = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
                    _episodeMetadataBySeason.value,
                    discovered,
                )
            }
        }
    }

    fun loadSeasonEpisodesIfNeeded(payload: PlaybackLaunchPayload, seasonNumber: Int) {
        if (seasonNumber <= 0) return
        val existingForSeason = _episodeMetadataBySeason.value[seasonNumber].orEmpty()
        val expectedCount = _seasons.value.firstOrNull { it.seasonNumber == seasonNumber }?.totalEpisodes ?: 0
        val minNeeded = if (expectedCount > 0) minOf(expectedCount, 3) else 1
        val hasRealTitles = existingForSeason.isNotEmpty() &&
            existingForSeason.count { (epNum, meta) ->
                meta.title.isNotBlank() && !meta.title.equals("Episode $epNum", ignoreCase = true)
            } >= minNeeded
        val hasThumbnails = existingForSeason.values.any { it.thumbnailUrl.isNotBlank() }
        if (hasRealTitles && hasThumbnails) return

        val key = "${payload.subjectId}|${payload.title}|$seasonNumber"
        if (!attemptedSeasonLookups.add(key)) return

        viewModelScope.launch {
            _isLoadingSeasonEpisodes.value = true
            runCatching {
                val pseudoDetail = buildPseudoMediaDetail(payload, _seasons.value)
                episodeMetadataRepository.getEpisodeTitlesForSeason(
                    detail = pseudoDetail,
                    seasonNumber = seasonNumber,
                    targetEpisodeHint = if (seasonNumber == payload.season) payload.episode else 1,
                )
            }.onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    val discoveredCount = maxOf(
                        expectedCount,
                        fetched.keys.filter { it > 0 }.maxOrNull() ?: 0,
                        fetched.size,
                    )
                    _seasons.value = PlayerSeriesNavigation.mergeSeasons(
                        _seasons.value,
                        listOf(SeasonInfo(seasonNumber, discoveredCount, emptyList())),
                    )
                    _episodeMetadataBySeason.value = PlayerSeriesNavigation.mergeEpisodeMetadataBySeason(
                        _episodeMetadataBySeason.value,
                        mapOf(seasonNumber to fetched),
                    )
                }
            }
            _isLoadingSeasonEpisodes.value = false
        }
    }

    private fun buildPseudoMediaDetail(
        payload: PlaybackLaunchPayload,
        seasonList: List<SeasonInfo>,
    ): MediaDetail {
        val category = MediaCategory.fromSubjectType(payload.categoryValue)
        return MediaDetail(
            item = MediaItem(
                id = payload.subjectId,
                detailPath = payload.detailPath,
                title = payload.title,
                posterUrl = payload.posterUrl,
                backdropUrl = payload.backdropUrl,
                releaseYear = payload.releaseYear,
                category = category,
            ),
            originalTitle = payload.originalTitle,
            totalSeasons = maxOf(seasonList.size, payload.season, 1),
            seasons = seasonList,
        )
    }

    fun loadIntroDbFallbackIfNeeded(
        payload: PlaybackLaunchPayload,
        hasAddonSegments: Boolean,
    ) {
        val key = "${payload.subjectId}|${payload.sourceItemId}|${payload.season}|${payload.episode}"
        if (hasAddonSegments) {
            introDbLoadJob?.cancel()
            activeIntroDbKey = null
            _introDbSkipSegments.value = emptyList()
            return
        }
        if (activeIntroDbKey == key && (introDbLoadJob?.isActive == true || _introDbSkipSegments.value.isNotEmpty())) {
            return
        }
        introDbLoadJob?.cancel()
        activeIntroDbKey = key
        _introDbSkipSegments.value = emptyList()
        introDbLoadJob = viewModelScope.launch {
            val fetched = runCatching {
                introDbClient.fetchFallbackSkipSegments(
                    subjectId = payload.subjectId,
                    sourceItemId = payload.sourceItemId,
                    detailPath = payload.detailPath,
                    title = payload.title,
                    categoryValue = payload.categoryValue,
                    season = payload.season,
                    episode = payload.episode,
                )
            }.getOrDefault(emptyList())
            if (activeIntroDbKey == key) {
                _introDbSkipSegments.value = fetched
            }
        }
    }

    fun loadResumePosition(payload: PlaybackLaunchPayload, resumeEnabled: Boolean, isLive: Boolean = false) {
        _resumeLoaded.value = false
        val streamIsLive = isLive || payload.streams.getOrNull(payload.initialStreamIndex)?.isLive == true
        if (!resumeEnabled || streamIsLive) {
            _savedPositionMs.value = 0L
            _resumeLoaded.value = true
            return
        }
        viewModelScope.launch {
            _savedPositionMs.value = libraryRepository.getSavedPositionMs(
                subjectId = payload.subjectId,
                season = payload.season,
                episode = payload.episode,
            )
            _resumeLoaded.value = true
        }
    }

    fun loadSubtitleTrack(track: SubtitleTrack?, headers: Map<String, String>) {
        subtitleLoadJob?.cancel()
        if (track == null || track.url.isBlank()) {
            _subtitleCues.value = emptyList()
            _useExoFallbackSubtitle.value = false
            _isLoadingSubtitle.value = false
            return
        }

        if (SubtitleParser.isAssOrSsaUrl(track.url)) {
            _subtitleCues.value = emptyList()
            _useExoFallbackSubtitle.value = true
            _isLoadingSubtitle.value = false
            return
        }

        subtitleCueCache[track.url]?.let { cached ->
            _subtitleCues.value = cached
            _useExoFallbackSubtitle.value = false
            _isLoadingSubtitle.value = false
            return
        }

        subtitleLoadJob = viewModelScope.launch {
            _isLoadingSubtitle.value = true
            _useExoFallbackSubtitle.value = false
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val isLocalUri = track.url.startsWith("content://", ignoreCase = true) ||
                        track.url.startsWith("file://", ignoreCase = true)
                    val body = if (isLocalUri) {
                        val parsedUri = Uri.parse(track.url)
                        val fromResolver = runCatching {
                            context.contentResolver.openInputStream(parsedUri)
                                ?.bufferedReader()
                                ?.use { it.readText() }
                        }.getOrNull()
                        if (!fromResolver.isNullOrBlank()) {
                            fromResolver
                        } else if (parsedUri.scheme.equals("file", ignoreCase = true) && !parsedUri.path.isNullOrBlank()) {
                            java.io.File(parsedUri.path!!).takeIf { it.canRead() }?.readText().orEmpty()
                        } else {
                            ""
                        }
                    } else {
                        val reqBuilder = Request.Builder().url(track.url).get()
                        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                throw IllegalStateException("HTTP ${resp.code}")
                            }
                            resp.body?.string().orEmpty()
                        }
                    }
                    SubtitleParser.parse(body)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    appLogger.w("PlayerViewModel", "Client subtitle parse failed for ${track.url}: ${err.message}")
                }.getOrNull()
            }

            currentCoroutineContext().ensureActive()
            if (parsed != null && parsed.isNotEmpty()) {
                if (subtitleCueCache.size >= 8) {
                    val firstKey = subtitleCueCache.keys.firstOrNull()
                    if (firstKey != null) subtitleCueCache.remove(firstKey)
                }
                subtitleCueCache[track.url] = parsed
                _subtitleCues.value = parsed
                _useExoFallbackSubtitle.value = false
            } else {
                _subtitleCues.value = emptyList()
                _useExoFallbackSubtitle.value = true
            }
            _isLoadingSubtitle.value = false
        }
    }

    fun saveProgress(
        payload: PlaybackLaunchPayload,
        positionMs: Long,
        durationMs: Long,
        isLive: Boolean = false,
    ) {
        val streamIsLive = isLive || payload.streams.getOrNull(payload.initialStreamIndex)?.isLive == true
        if (streamIsLive || durationMs <= 0L || positionMs < 0L) return
        progressSaveScope.launch {
            val effectiveAddonId = payload.addonId.ifBlank {
                addonRepository.activeCatalogAddonId.first()
            }
            if (effectiveAddonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = payload.subjectId,
                    addonId = effectiveAddonId,
                    sourceItemId = payload.sourceItemId,
                    sourceDetailPath = payload.detailPath,
                )
            }
            libraryRepository.saveWatchProgress(
                subjectId = payload.subjectId,
                detailPath = payload.detailPath,
                title = payload.title,
                posterUrl = payload.posterUrl,
                backdropUrl = payload.backdropUrl,
                categoryValue = payload.categoryValue,
                season = payload.season,
                episode = payload.episode,
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }
    }

    fun switchEpisode(
        current: PlaybackLaunchPayload,
        targetEpisode: Int,
        targetSeason: Int = current.season,
        onResolved: (PlaybackLaunchPayload) -> Unit,
        onError: (String) -> Unit,
    ) {
        val resolvedSeason = if (targetSeason >= 0) targetSeason else current.season
        if (_isSwitchingEpisode.value || targetEpisode < 1) return
        viewModelScope.launch {
            _isSwitchingEpisode.value = true
            _switchingTarget.value = resolvedSeason to targetEpisode
            runCatching {
                val prefs = preferencesRepository.preferences.first()
                if (!prefs.allowNsfwContent && !ContentSafetyFilter.isSafeMetadata(current.title, current.detailPath)) {
                    throw IllegalStateException("Playback blocked: NSFW / 18+ content is turned off in Settings.")
                }

                val mergedHints = LinkedHashMap<Pair<Int, Int>, EpisodePlaybackHint>(current.episodePlaybackHints)
                discoveredHints.forEach { (k, v) -> mergedHints.putIfAbsent(k, v) }
                val hint = mergedHints[resolvedSeason to targetEpisode]

                val collectedResults = mutableListOf<ProviderResolutionResult>()
                val jsDecoded = PlayerSeriesNavigation.decodeJsDetailPath(current.detailPath)
                val hintUrl = hint?.episodeUrl.orEmpty()
                val isConcreteAddon = current.addonId.isNotBlank() &&
                    !AddonHubConfig.isBuiltInAniListCatalog(current.addonId)
                val restrictedAddonId = current.addonId.takeIf { isConcreteAddon }
                val activeAddonManifest = restrictedAddonId?.let { aid ->
                    addonRepository.getEnabledAddons().firstOrNull { it.manifest.id == aid }?.manifest
                        ?: runCatching { addonRepository.getAddonById(aid)?.manifest }.getOrNull()
                }
                val strictAllowedCategories = activeAddonManifest?.primaryCategory()?.let(::setOf)
                    ?: addonContentCategoriesFor(MediaCategory.fromSubjectType(current.categoryValue))
                        .primaryCategory()?.let(::setOf)
                if (hintUrl.isNotBlank()) {
                    val targetAddonId = jsDecoded?.first ?: current.addonId
                    val targetAddon = addonRepository.getEnabledAddons().firstOrNull { it.manifest.id == targetAddonId }
                        ?: runCatching { addonRepository.getAddonById(targetAddonId) }.getOrNull()
                    val targetProvider = jsDecoded?.second?.let { pid ->
                        targetAddon?.manifest?.resolvedProviders?.firstOrNull { it.id == pid }
                    } ?: targetAddon?.manifest?.resolvedProviders?.firstOrNull {
                        it.isEnabled && (it.format.equals("js", true) || it.inlineScript.isNotBlank() || it.scriptFormat in setOf("nuvio", "zangetsu", "sora", "seanime"))
                    }
                    if (targetAddon != null && targetProvider != null) {
                        val jsRes = nuvioJsRunner.resolveJsEpisodeStreams(
                            manifest = targetAddon.manifest,
                            provider = targetProvider,
                            episodeUrl = hintUrl,
                            episodeNumber = targetEpisode,
                            title = current.title,
                            season = resolvedSeason.coerceAtLeast(1),
                        )
                        if (jsRes.streams.isNotEmpty()) {
                            collectedResults.add(jsRes)
                        } else {
                            throw IllegalStateException(
                                jsRes.error?.ifBlank { null }
                                    ?: "No playable streams found on ${targetProvider.name} for S${resolvedSeason} E${targetEpisode}",
                            )
                        }
                    } else {
                        throw IllegalStateException("The active provider for \"${current.title}\" is unavailable.")
                    }
                }

                if (collectedResults.none { it.streams.isNotEmpty() }) {
                    val standardResults = providerManager.resolveAll(
                        subjectId = current.subjectId,
                        detailPath = current.detailPath,
                        season = resolvedSeason,
                        episode = targetEpisode,
                        title = current.title,
                        releaseYear = current.releaseYear,
                        allowedCategories = strictAllowedCategories,
                        restrictedAddonId = restrictedAddonId,
                        restrictedProviderId = jsDecoded?.second,
                    )
                    collectedResults.addAll(standardResults)
                }

                val hintVideoId = hint?.videoId.orEmpty()
                if (collectedResults.none { it.streams.isNotEmpty() } && hintVideoId.isNotBlank()) {
                    val enabled = addonRepository.getEnabledAddons()
                    val stremioType = current.detailPath.trim().lowercase()
                        .takeIf { it in setOf("series", "anime", "tv", "movie") }
                        ?: if (resolvedSeason > 0) "series" else "movie"
                    val scopedStremioAddons = enabled.filter { addon ->
                        addon.manifest.supportsStremioStream && when {
                            restrictedAddonId != null -> addon.manifest.id == restrictedAddonId
                            strictAllowedCategories != null -> isStreamCategoryCompatible(
                                strictAllowedCategories,
                                addon.manifest.supportedCategories(),
                            )
                            else -> true
                        }
                    }
                    val stremioResults = coroutineScope {
                        scopedStremioAddons.map { addon ->
                            async {
                                stremioHttpClient.fetchStreams(addon.manifest, stremioType, hintVideoId)
                            }
                        }.awaitAll()
                    }
                    stremioResults.forEach { res ->
                        if (res.streams.isNotEmpty()) {
                            collectedResults.add(
                                ProviderResolutionResult(
                                    providerId = "stremio_hint",
                                    providerName = "Stremio",
                                    streams = res.streams,
                                    subtitles = res.subtitles,
                                    skipSegments = res.skipSegments,
                                )
                            )
                        }
                    }
                }

                val allStreams = collectedResults.flatMap { it.streams }.distinctBy { it.url }
                val allSubtitles = collectedResults.flatMap { it.subtitles }.distinctBy { it.url }
                val allSkipSegments = SkipSegmentParser.merge(
                    collectedResults.flatMap { it.skipSegments },
                    allStreams.flatMap { it.skipSegments },
                )
                if (allStreams.isEmpty()) {
                    throw IllegalStateException(
                        "No playable streams found for S${resolvedSeason} E${targetEpisode}",
                    )
                }
                val preferredIdx = PlaybackPreferenceResolver.selectPreferredStreamIndex(
                    streams = allStreams,
                    preferredQuality = prefs.preferredQuality,
                )

                val knownSeasons = PlayerSeriesNavigation.mergeSeasons(_seasons.value, current.seasons)
                val targetSeasonTotalEps = knownSeasons
                    .firstOrNull { it.seasonNumber == resolvedSeason }
                    ?.totalEpisodes
                    ?: if (resolvedSeason == current.season) current.totalEpisodesInSeason else 0
                val latestMetaBySeason = _episodeMetadataBySeason.value
                val seasonTitles = latestMetaBySeason[resolvedSeason]
                    ?.mapValues { it.value.title }
                    ?.filterValues { it.isNotBlank() }
                    ?: if (resolvedSeason == current.season) current.episodeTitles else emptyMap()

                current.copy(
                    season = resolvedSeason,
                    episode = targetEpisode,
                    totalEpisodesInSeason = maxOf(targetSeasonTotalEps, targetEpisode),
                    streams = allStreams,
                    subtitles = allSubtitles,
                    initialStreamIndex = preferredIdx,
                    skipSegments = allSkipSegments,
                    episodeTitles = seasonTitles,
                    seasons = knownSeasons,
                    episodeMetadataBySeason = latestMetaBySeason,
                    episodePlaybackHints = mergedHints,
                )
            }.onSuccess { nextPayload ->
                _isSwitchingEpisode.value = false
                _switchingTarget.value = null
                onResolved(nextPayload)
            }.onFailure { err ->
                _isSwitchingEpisode.value = false
                _switchingTarget.value = null
                appLogger.e("PlayerViewModel", "Episode switch failed (s=$resolvedSeason ep=$targetEpisode)", err)
                onError(err.message ?: "Failed to load S${resolvedSeason} E${targetEpisode}")
            }
        }
    }

    fun switchDubTrack(
        current: PlaybackLaunchPayload,
        dub: DubTrack,
        onResolved: (PlaybackLaunchPayload) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSwitchingDub.value || dub.subjectId == current.subjectId) return
        viewModelScope.launch {
            _isSwitchingDub.value = true
            runCatching {
                val prefs = preferencesRepository.preferences.first()
                if (!prefs.allowNsfwContent && !ContentSafetyFilter.isSafeMetadata(current.title, current.detailPath)) {
                    throw IllegalStateException("Playback blocked: NSFW / 18+ content is turned off in Settings.")
                }
                val dubDetail = mediaRepository.getDetails(
                    subjectId = dub.subjectId,
                    detailPath = dub.detailPath,
                    fallbackTitle = current.title,
                    strictIdMatch = true,
                ).getOrNull()
                val candidateSlugs = listOf(
                    dub.detailPath.trim(),
                    dubDetail?.item?.detailPath?.trim().orEmpty(),
                    dub.subjectId.trim(),
                    current.detailPath.trim(),
                ).filter { it.isNotBlank() }.distinct()
                val dubTitle = dubDetail?.item?.title?.ifBlank { current.title } ?: current.title

                val restrictedAddonId = current.addonId.takeIf {
                    it.isNotBlank() && !AddonHubConfig.isBuiltInAniListCatalog(it)
                }
                val jsDecodedDub = PlayerSeriesNavigation.decodeJsDetailPath(current.detailPath)
                val activeAddonManifest = restrictedAddonId?.let { aid ->
                    addonRepository.getEnabledAddons().firstOrNull { it.manifest.id == aid }?.manifest
                        ?: runCatching { addonRepository.getAddonById(aid)?.manifest }.getOrNull()
                }
                val strictAllowedCategories = activeAddonManifest?.primaryCategory()?.let(::setOf)
                    ?: addonContentCategoriesFor(MediaCategory.fromSubjectType(current.categoryValue))
                        .primaryCategory()?.let(::setOf)
                var resolvedSlug = candidateSlugs.firstOrNull().orEmpty().ifBlank { dub.subjectId }
                var results: List<ProviderResolutionResult> = emptyList()
                for (candidateSlug in candidateSlugs) {
                    val attempt = providerManager.resolveAll(
                        subjectId = dub.subjectId,
                        detailPath = candidateSlug,
                        season = current.season,
                        episode = current.episode,
                        title = dubTitle,
                        releaseYear = current.releaseYear,
                        allowedCategories = strictAllowedCategories,
                        restrictedAddonId = restrictedAddonId,
                        restrictedProviderId = jsDecodedDub?.second,
                    )
                    if (attempt.any { it.streams.isNotEmpty() }) {
                        results = attempt
                        resolvedSlug = candidateSlug
                        break
                    }
                }
                val allStreams = results.flatMap { it.streams }
                val allSubtitles = results.flatMap { it.subtitles }.distinctBy { it.url }
                val allSkipSegments = SkipSegmentParser.merge(
                    results.flatMap { it.skipSegments },
                    allStreams.flatMap { it.skipSegments },
                )
                if (allStreams.isEmpty()) {
                    throw IllegalStateException("No playable streams found for ${dub.languageName}")
                }
                val preferredIdx = PlaybackPreferenceResolver.selectPreferredStreamIndex(
                    streams = allStreams,
                    preferredQuality = prefs.preferredQuality,
                )
                val mergedDubs = (current.dubs + dubDetail?.dubs.orEmpty())
                    .distinctBy { it.subjectId }
                val mergedSeasons = PlayerSeriesNavigation.mergeSeasons(
                    dubDetail?.seasons.orEmpty(),
                    current.seasons,
                )
                val updatedTotalEps = dubDetail?.seasons
                    ?.firstOrNull { it.seasonNumber == current.season }
                    ?.totalEpisodes
                    ?: current.totalEpisodesInSeason
                current.copy(
                    subjectId = dub.subjectId,
                    detailPath = resolvedSlug,
                    totalEpisodesInSeason = updatedTotalEps,
                    streams = allStreams,
                    subtitles = allSubtitles.ifEmpty { current.subtitles },
                    initialStreamIndex = preferredIdx,
                    dubs = mergedDubs,
                    skipSegments = allSkipSegments,
                    seasons = mergedSeasons,
                )
            }.onSuccess { nextPayload ->
                _isSwitchingDub.value = false
                onResolved(nextPayload)
            }.onFailure { err ->
                _isSwitchingDub.value = false
                appLogger.e("PlayerViewModel", "Dub switch failed (dub=${dub.languageName})", err)
                onError(err.message ?: "Failed to switch audio to ${dub.languageName}")
            }
        }
    }

    fun updateSubtitleFontSize(sizeSp: Float) {
        viewModelScope.launch {
            preferencesRepository.updateSubtitleFontSize(sizeSp)
        }
    }

    fun updateAudioNightMode(modeKey: String) {
        viewModelScope.launch {
            preferencesRepository.updateAudioNightMode(modeKey)
        }
    }

    fun logPlaybackError(message: String, throwable: Throwable? = null) {
        appLogger.e("PlayerScreen", ClearKeyDrmHelper.redactSensitiveInfo(message), throwable)
    }

    companion object {
        private val progressSaveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
