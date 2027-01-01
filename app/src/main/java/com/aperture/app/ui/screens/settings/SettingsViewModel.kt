package com.aperture.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import com.aperture.app.data.addon.AddonRepository
import com.aperture.app.data.addon.AddonTestMode
import com.aperture.app.data.addon.AddonTestResult
import com.aperture.app.data.addon.InstalledAddon
import com.aperture.app.data.addon.SavedAddonRepository
import com.aperture.app.data.addon.TvAddonTransferClient
import com.aperture.app.data.addon.TvAddonTransferServer
import com.aperture.app.data.addon.TvTransferState
import com.aperture.app.data.cloud.AccountRepository
import com.aperture.app.data.cloud.AccountSessionState
import com.aperture.app.data.cloud.WatchProfile
import com.aperture.app.data.extension.InstalledNativeExtension
import com.aperture.app.data.extension.NativeExtensionManager
import com.aperture.app.data.local.ProviderEntity
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.logging.DiagnosticsLogFilter
import com.aperture.app.data.logging.DiagnosticsLogSummary
import com.aperture.app.data.preferences.HiddenCategoriesRepository
import com.aperture.app.data.preferences.RememberedReadingChoice
import com.aperture.app.data.preferences.RememberedReadingStore
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.provider.PlaybackProviderManager
import com.aperture.app.data.repository.ApertureUserDataExport
import com.aperture.app.data.repository.ExportSummary
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.data.repository.MediaRepository
import com.aperture.app.data.repository.UserDataExportRepository
import com.aperture.app.data.tracker.AniListAuthRepository
import com.aperture.app.data.tracker.AniListSessionState
import com.aperture.app.data.tracker.ImdbCsvImporter
import com.aperture.app.data.tracker.ImdbImportSummary
import com.aperture.app.data.tracker.MdblistAuthRepository
import com.aperture.app.data.tracker.MdblistClient
import com.aperture.app.data.tracker.MdblistListSummary
import com.aperture.app.data.tracker.MdblistSessionState
import com.aperture.app.data.tracker.SimklAuthRepository
import com.aperture.app.data.tracker.SimklSessionState
import com.aperture.app.data.tracker.TrackerFullSyncManager
import com.aperture.app.data.tracker.TraktAuthRepository
import com.aperture.app.data.tracker.TraktSessionState
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.data.update.AppUpdateChecker
import com.aperture.app.data.update.UpdateCheckState
import com.aperture.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val rememberedReadingStore: RememberedReadingStore,
    private val hiddenCategoriesRepository: HiddenCategoriesRepository,
    private val providerManager: PlaybackProviderManager,
    private val mediaRepository: MediaRepository,
    private val libraryRepository: LibraryRepository,
    private val accountRepository: AccountRepository,
    private val addonRepository: AddonRepository,
    private val nativeExtensionManager: NativeExtensionManager,
    private val appUpdateChecker: AppUpdateChecker,
    private val appLogger: AppLogger,
    private val userDataExportRepository: UserDataExportRepository,
    private val traktAuthRepository: TraktAuthRepository,
    private val mdblistAuthRepository: MdblistAuthRepository,
    private val mdblistClient: MdblistClient,
    private val simklAuthRepository: SimklAuthRepository,
    private val aniListAuthRepository: AniListAuthRepository,
    private val imdbCsvImporter: ImdbCsvImporter,
    private val trackerFullSyncManager: TrackerFullSyncManager,
    private val tvAddonTransferServer: TvAddonTransferServer,
    private val tvAddonTransferClient: TvAddonTransferClient,
) : ViewModel() {

    val accountSession: StateFlow<AccountSessionState> = accountRepository.sessionState

    val traktSession: StateFlow<TraktSessionState> = traktAuthRepository.sessionState

    val mdblistSession: StateFlow<MdblistSessionState> = mdblistAuthRepository.sessionState

    val simklSession: StateFlow<SimklSessionState> = simklAuthRepository.sessionState

    val aniListSession: StateFlow<AniListSessionState> = aniListAuthRepository.sessionState

    val trackerSyncStatus: StateFlow<Map<String, String>> = trackerFullSyncManager.statusByTracker
    val trackerSyncing: StateFlow<Set<String>> = trackerFullSyncManager.syncingTrackers

    private val _mdblistWatchlist = MutableStateFlow<List<MediaItem>>(emptyList())
    val mdblistWatchlist: StateFlow<List<MediaItem>> = _mdblistWatchlist.asStateFlow()

    private val _mdblistUserLists = MutableStateFlow<List<MdblistListSummary>>(emptyList())
    val mdblistUserLists: StateFlow<List<MdblistListSummary>> = _mdblistUserLists.asStateFlow()

    private val _mdblistTopLists = MutableStateFlow<List<MdblistListSummary>>(emptyList())
    val mdblistTopLists: StateFlow<List<MdblistListSummary>> = _mdblistTopLists.asStateFlow()

    private val _mdblistListItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val mdblistListItems: StateFlow<List<MediaItem>> = _mdblistListItems.asStateFlow()

    private val _mdblistSelectedListName = MutableStateFlow("")
    val mdblistSelectedListName: StateFlow<String> = _mdblistSelectedListName.asStateFlow()

    private val _mdblistLoading = MutableStateFlow(false)
    val mdblistLoading: StateFlow<Boolean> = _mdblistLoading.asStateFlow()

    private val _mdblistError = MutableStateFlow<String?>(null)
    val mdblistError: StateFlow<String?> = _mdblistError.asStateFlow()

    val updateState: StateFlow<UpdateCheckState> = appUpdateChecker.state

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val hiddenCategories: StateFlow<List<String>> = hiddenCategoriesRepository.hiddenCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providers: StateFlow<List<ProviderEntity>> = providerManager.observeProviders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val installedAddons: StateFlow<List<InstalledAddon>> = addonRepository.addons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val addonRepositories: StateFlow<List<SavedAddonRepository>> = addonRepository.repositories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tvTransferState: StateFlow<TvTransferState> = tvAddonTransferServer.state

    private val _linkToTvState = MutableStateFlow(LinkToTvUiState())
    val linkToTvState: StateFlow<LinkToTvUiState> = _linkToTvState.asStateFlow()

    private var linkToTvJob: kotlinx.coroutines.Job? = null
    private var linkToTvPollJob: kotlinx.coroutines.Job? = null
    private var logDownloadJob: kotlinx.coroutines.Job? = null

    private val _addonTestResults = MutableStateFlow<Map<String, AddonTestResult>>(emptyMap())
    val addonTestResults: StateFlow<Map<String, AddonTestResult>> = _addonTestResults.asStateFlow()

    private val _testingAddonIds = MutableStateFlow<Set<String>>(emptySet())
    val testingAddonIds: StateFlow<Set<String>> = _testingAddonIds.asStateFlow()

    private val _updatingAddonIds = MutableStateFlow<Set<String>>(emptySet())
    val updatingAddonIds: StateFlow<Set<String>> = _updatingAddonIds.asStateFlow()

    private val _isBulkUpdatingAddons = MutableStateFlow(false)
    val isBulkUpdatingAddons: StateFlow<Boolean> = _isBulkUpdatingAddons.asStateFlow()

    private val _cacheSizeLabel = MutableStateFlow("Calculating...")
    val cacheSizeLabel: StateFlow<String> = _cacheSizeLabel.asStateFlow()

    private val _logSizeLabel = MutableStateFlow("0.00 MB / 4.0 MB")
    val logSizeLabel: StateFlow<String> = _logSizeLabel.asStateFlow()

    private val _logContent = MutableStateFlow("")
    val logContent: StateFlow<String> = _logContent.asStateFlow()

    private val _logFilter = MutableStateFlow(DiagnosticsLogFilter.ALL)
    val logFilter: StateFlow<DiagnosticsLogFilter> = _logFilter.asStateFlow()

    private val _logSummary = MutableStateFlow(DiagnosticsLogSummary())
    val logSummary: StateFlow<DiagnosticsLogSummary> = _logSummary.asStateFlow()

    init {
        viewModelScope.launch {
            providerManager.ensureDefaultProviders()
            refreshCacheSize()
            refreshLogs()
        }
    }

    fun setLogFilter(filter: DiagnosticsLogFilter) {
        _logFilter.value = filter
        refreshLogs()
    }

    fun refreshLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            val mb = appLogger.getTotalLogBytes() / (1024.0 * 1024.0)
            val activeFilter = _logFilter.value
            _logSizeLabel.value = "%.2f MB / 4.0 MB".format(mb)
            _logSummary.value = appLogger.getLogSummary()
            val text = appLogger.readFilteredLogs(activeFilter)
            _logContent.value = text.ifBlank {
                if (activeFilter == DiagnosticsLogFilter.ALL) "No logs recorded yet."
                else "No ${activeFilter.label.lowercase()} logs recorded."
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            appLogger.clearLogs()
            refreshLogs()
        }
    }

    fun exportLogsForSharing(onResult: (Result<File>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { appLogger.exportFullLogFile() }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun suggestedExportFileName(): String = userDataExportRepository.suggestedFileName()

    fun exportUserDataToUri(uri: Uri, onResult: (Result<ExportSummary>) -> Unit) {
        viewModelScope.launch {
            onResult(userDataExportRepository.exportToUri(uri))
        }
    }

    fun readBackup(uri: Uri, onResult: (Result<ApertureUserDataExport>) -> Unit) {
        viewModelScope.launch { onResult(userDataExportRepository.readBackup(uri)) }
    }

    fun restoreBackup(backup: ApertureUserDataExport, onResult: (Result<List<String>>) -> Unit) {
        viewModelScope.launch { onResult(userDataExportRepository.restoreBackup(backup)) }
    }

    fun exportUserDataForSharing(onResult: (Result<Pair<File, ExportSummary>>) -> Unit) {
        viewModelScope.launch {
            onResult(userDataExportRepository.exportToCacheFile())
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val diskBytes = dirSize(context.cacheDir)
            val memBytes = mediaRepository.getApiCacheBytes()
            val totalMb = (diskBytes + memBytes) / (1024.0 * 1024.0)
            _cacheSizeLabel.value = "%.1f MB".format(totalMb)
        }
    }

    fun clearAllCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            mediaRepository.clearApiCache()
            runCatching {
                Coil.imageLoader(context).memoryCache?.clear()
                Coil.imageLoader(context).diskCache?.clear()
            }
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            refreshCacheSize()
        }
    }

    fun setAmoledBlack(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateAmoledBlack(enabled)
    }

    fun setSubtleBlur(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateSubtleBlur(enabled)
    }

    fun setNavBlur(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateNavBlur(enabled)
    }

    fun setStatusBarBlur(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateStatusBarBlur(enabled)
    }

    fun setPredictiveGesturesEnabled(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updatePredictiveGesturesEnabled(enabled)
    }

    fun setUiStyle(style: String) = viewModelScope.launch {
        preferencesRepository.updateUiStyle(style)
    }

    fun setExpressiveColorTheme(theme: String) = viewModelScope.launch {
        preferencesRepository.updateExpressiveColorTheme(theme)
    }

    fun setPlayerUiScale(scale: String) = viewModelScope.launch {
        preferencesRepository.updatePlayerUiScale(scale)
    }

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

    fun triggerSendLogsToMobile() {
        tvAddonTransferServer.triggerSendLogsToMobile()
    }

    fun pairWithTv(code: String, manualAddress: String = "") {
        linkToTvJob?.cancel()
        linkToTvPollJob?.cancel()
        linkToTvJob = viewModelScope.launch {
            _linkToTvState.value = LinkToTvUiState(isPairing = true)
            val pairResult = tvAddonTransferClient.findAndVerifyTv(
                rawCode = code,
                manualAddress = manualAddress,
                onProgress = { progress ->
                    _linkToTvState.value = _linkToTvState.value.copy(
                        isPairing = true,
                        progress = progress,
                        errorMessage = null,
                    )
                },
            )
            val session = pairResult.getOrElse { err ->
                _linkToTvState.value = LinkToTvUiState(
                    isPairing = false,
                    errorMessage = err.message ?: "Could not connect to TV.",
                )
                return@launch
            }
            _linkToTvState.value = LinkToTvUiState(
                pairedSession = session,
                lastHandledLogSeq = 0L,
            )
            startTvStatusPolling(session)
        }
    }

    private fun startTvStatusPolling(session: com.aperture.app.data.addon.TvPairedSession) {
        linkToTvPollJob?.cancel()
        linkToTvPollJob = viewModelScope.launch {
            var consecutiveFailures = 0
            while (true) {
                val delayMs = if (consecutiveFailures == 0) {
                    600L
                } else {
                    (600L * (1 shl minOf(consecutiveFailures, 4))).coerceAtMost(10_000L)
                }
                kotlinx.coroutines.delay(delayMs)
                val currentSession = _linkToTvState.value.pairedSession
                if (currentSession == null || currentSession.token != session.token) break
                val status = tvAddonTransferClient.fetchStatus(session).getOrNull()
                if (status == null) {
                    consecutiveFailures++
                    continue
                }
                consecutiveFailures = 0
                val cur = _linkToTvState.value
                if (cur.pairedSession?.token != session.token) break
                if (status.logTransferSeq > cur.lastHandledLogSeq && !cur.isDownloadingLogs) {
                    _linkToTvState.update { it.copy(lastHandledLogSeq = status.logTransferSeq) }
                    downloadLogsFromPairedTv()
                }
            }
        }
    }

    fun sendAddonsToPairedTv() {
        val session = _linkToTvState.value.pairedSession ?: return
        linkToTvJob?.cancel()
        linkToTvJob = viewModelScope.launch {
            _linkToTvState.value = _linkToTvState.value.copy(
                isSending = true,
                summary = null,
                errorMessage = null,
            )
            val sendResult = tvAddonTransferClient.sendAllAddonsToTv(
                session = session,
                onProgress = { progress ->
                    _linkToTvState.value = _linkToTvState.value.copy(isSending = true, progress = progress, errorMessage = null)
                },
            )
            sendResult.onSuccess { summary ->
                _linkToTvState.value = _linkToTvState.value.copy(
                    isSending = false,
                    summary = summary,
                )
            }.onFailure { err ->
                _linkToTvState.value = _linkToTvState.value.copy(
                    isSending = false,
                    errorMessage = err.message ?: "Transfer failed.",
                )
            }
        }
    }

    fun downloadLogsFromPairedTv() {
        val session = _linkToTvState.value.pairedSession ?: return
        if (_linkToTvState.value.isDownloadingLogs) return
        logDownloadJob?.cancel()
        logDownloadJob = viewModelScope.launch {
            _linkToTvState.update {
                it.copy(
                    isDownloadingLogs = true,
                    errorMessage = null,
                    downloadedLog = null,
                )
            }
            val result = tvAddonTransferClient.downloadLogsFromTv(
                session = session,
                onProgress = { progress ->
                    _linkToTvState.update { cur ->
                        if (cur.pairedSession?.token == session.token) cur.copy(progress = progress) else cur
                    }
                },
            )
            result.onSuccess { downloaded ->
                _linkToTvState.update { cur ->
                    if (cur.pairedSession?.token == session.token) {
                        cur.copy(
                            isDownloadingLogs = false,
                            progress = null,
                            downloadedLog = downloaded,
                        )
                    } else cur
                }
            }.onFailure { err ->
                _linkToTvState.update { cur ->
                    if (cur.pairedSession?.token == session.token) {
                        cur.copy(
                            isDownloadingLogs = false,
                            progress = null,
                            errorMessage = err.message ?: "Could not download TV logs.",
                        )
                    } else cur
                }
            }
        }
    }

    fun sendAllAddonsToTv(code: String, manualAddress: String = "") {
        val existing = _linkToTvState.value.pairedSession
        val hasNewTarget = code.any { it.isDigit() } || manualAddress.isNotBlank()
        if (existing != null && !hasNewTarget) {
            sendAddonsToPairedTv()
            return
        }
        linkToTvJob?.cancel()
        linkToTvPollJob?.cancel()
        linkToTvJob = viewModelScope.launch {
            _linkToTvState.value = LinkToTvUiState(isSending = true)
            val pairResult = tvAddonTransferClient.findAndVerifyTv(
                rawCode = code,
                manualAddress = manualAddress,
                onProgress = { progress ->
                    _linkToTvState.value = _linkToTvState.value.copy(isSending = true, progress = progress, errorMessage = null)
                },
            )
            val session = pairResult.getOrElse { err ->
                _linkToTvState.value = LinkToTvUiState(
                    isSending = false,
                    errorMessage = err.message ?: "Could not connect to TV.",
                )
                return@launch
            }
            _linkToTvState.value = _linkToTvState.value.copy(
                pairedSession = session,
                lastHandledLogSeq = 0L,
            )
            startTvStatusPolling(session)

            val sendResult = tvAddonTransferClient.sendAllAddonsToTv(
                session = session,
                onProgress = { progress ->
                    _linkToTvState.value = _linkToTvState.value.copy(isSending = true, progress = progress, errorMessage = null)
                },
            )
            sendResult.onSuccess { summary ->
                _linkToTvState.value = _linkToTvState.value.copy(
                    isSending = false,
                    summary = summary,
                )
            }.onFailure { err ->
                _linkToTvState.value = _linkToTvState.value.copy(
                    isSending = false,
                    errorMessage = err.message ?: "Transfer failed.",
                )
            }
        }
    }

    fun resetLinkToTvState() {
        linkToTvJob?.cancel()
        linkToTvJob = null
        linkToTvPollJob?.cancel()
        linkToTvPollJob = null
        logDownloadJob?.cancel()
        logDownloadJob = null
        _linkToTvState.value = LinkToTvUiState()
    }

    fun countNativeAddons(): Int =
        installedAddons.value.count { addon ->
            nativeExtensionManager.getInstalledForAddon(addon.manifest.id).isNotEmpty() ||
                addon.manifest.providers.any { it.format.equals("cs3", ignoreCase = true) }
        }

    fun setPlayerTarget(target: String, label: String) = viewModelScope.launch {
        preferencesRepository.updatePlayerTarget(target, label)
    }

    fun setShowRepoCreatorBadge(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateShowRepoCreatorBadge(enabled)
    }

    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateAutoCheckUpdates(enabled)
    }

    fun checkForUpdates(isTv: Boolean, onResult: (UpdateCheckState) -> Unit = {}) = viewModelScope.launch {
        onResult(appUpdateChecker.checkManually(isTv = isTv))
    }

    fun setAllowNsfwContent(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateAllowNsfwContent(enabled)
        mediaRepository.clearFeedCacheOnly()
    }

    fun setPlaybackSpeed(speed: Float) = viewModelScope.launch {
        preferencesRepository.updatePlaybackSpeed(speed)
    }

    fun setPreferredQuality(quality: String) = viewModelScope.launch {
        preferencesRepository.updatePreferredQuality(quality)
    }

    fun setPreferredAudioLanguage(language: String) = viewModelScope.launch {
        preferencesRepository.updatePreferredAudioLanguage(language)
    }

    fun setAudioNightMode(mode: String) = viewModelScope.launch {
        preferencesRepository.updateAudioNightMode(mode)
    }

    fun setMangaReadingMode(mode: String) = viewModelScope.launch {
        preferencesRepository.updateMangaReadingMode(mode)
    }

    fun setMangaPageAnimation(animation: String) = viewModelScope.launch {
        preferencesRepository.updateMangaPageAnimation(animation)
    }

    fun setMangaSpreadMode(spread: String) = viewModelScope.launch {
        preferencesRepository.updateMangaSpreadMode(spread)
    }

    fun setMangaReaderTheme(theme: String) = viewModelScope.launch {
        preferencesRepository.updateMangaReaderTheme(theme)
    }

    fun setMangaPageDim(dim: Float) = viewModelScope.launch {
        preferencesRepository.updateMangaPageDim(dim)
    }

    val savedReadingPreferences: StateFlow<List<Pair<String, RememberedReadingChoice>>> =
        rememberedReadingStore.savedTitleEntries
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearSavedReadingPreference(prefKeyName: String) = viewModelScope.launch {
        rememberedReadingStore.clearByPrefKey(prefKeyName)
    }

    fun clearAllSavedReadingPreferences() = viewModelScope.launch {
        rememberedReadingStore.clearAll()
    }

    fun setMangaPreferredLanguage(languageCode: String) = viewModelScope.launch {
        preferencesRepository.updateMangaPreferredLanguage(languageCode)
    }

    fun setDefaultAspectMode(mode: String) = viewModelScope.launch {
        preferencesRepository.updateDefaultAspectMode(mode)
    }

    fun setSeekStepSeconds(seconds: Int) = viewModelScope.launch {
        preferencesRepository.updateSeekStepSeconds(seconds)
    }

    fun setAutoEnterPip(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateAutoEnterPip(enabled)
    }

    fun setKeepScreenOn(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateKeepScreenOn(enabled)
    }

    fun setControlsAutoHideMs(delayMs: Long) = viewModelScope.launch {
        preferencesRepository.updateControlsAutoHideMs(delayMs)
    }

    fun setVolumeGestureEnabled(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateVolumeGestureEnabled(enabled)
    }

    fun setBrightnessGestureEnabled(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateBrightnessGestureEnabled(enabled)
    }

    fun setHoldTo2xEnabled(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateHoldTo2xEnabled(enabled)
    }

    fun setAutoPlayNext(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateAutoPlayNext(enabled)
    }

    fun setResumePlayback(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateResumePlayback(enabled)
    }

    fun setSubtitleEnabled(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.updateSubtitleEnabled(enabled)
    }

    fun setSubtitleLanguage(lang: String) = viewModelScope.launch {
        preferencesRepository.updateSubtitleLanguage(lang)
    }

    fun setSubtitleFontSize(sizeSp: Float) = viewModelScope.launch {
        preferencesRepository.updateSubtitleFontSize(sizeSp)
    }

    fun clearWatchHistory() = viewModelScope.launch {
        libraryRepository.clearHistory()
    }

    fun clearSearchHistory() = viewModelScope.launch {
        libraryRepository.clearSearchHistory()
    }

    fun restoreHiddenCategory(title: String) = viewModelScope.launch {
        hiddenCategoriesRepository.restoreCategory(title)
        mediaRepository.clearFeedCacheOnly()
    }

    fun restoreAllHiddenCategories() = viewModelScope.launch {
        hiddenCategoriesRepository.restoreAll()
        mediaRepository.clearFeedCacheOnly()
    }

    fun setProviderEnabled(id: String, enabled: Boolean) = viewModelScope.launch {
        providerManager.setProviderEnabled(id, enabled)
    }

    fun addProvider(name: String, url: String, type: String) = viewModelScope.launch {
        if (name.isNotBlank() && url.isNotBlank()) {
            providerManager.addProvider(name, url, type)
        }
    }

    fun removeProvider(id: String) = viewModelScope.launch {
        providerManager.removeProvider(id)
    }

    fun installAddonFromUrl(
        url: String,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.installFromUrl(url, ecosystemHint = ecosystemHint))
    }

    fun installAddonFromJson(
        rawJson: String,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.installFromJson(rawJson, ecosystemHint = ecosystemHint))
    }

    fun installAddonFromUri(
        uri: Uri,
        ecosystemHint: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.installFromUri(uri, ecosystemHint = ecosystemHint))
    }

    fun confirmNativeExtensionInstall(
        consentToken: String,
        consentedSha256: String,
        repositoryId: String = "",
        preferredLanguage: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(
            addonRepository.confirmNativeExtensionInstall(
                consentToken = consentToken,
                consentedSha256 = consentedSha256,
                repositoryId = repositoryId,
                preferredLanguage = preferredLanguage,
            ),
        )
    }

    fun cancelNativeExtensionInstall(consentToken: String) {
        addonRepository.cancelNativeExtensionInstall(consentToken)
    }

    fun getNativeExtensionInfo(addonId: String): InstalledNativeExtension? =
        nativeExtensionManager.getInstalledForAddon(addonId).firstOrNull()

    fun setNativeExecutionEnabled(addonId: String, enabled: Boolean) {
        nativeExtensionManager.setExecutionEnabled(addonId, enabled)
    }

    fun refreshAddon(addonId: String, onResult: (Result<InstalledAddon>) -> Unit = {}) {
        if (addonId in _updatingAddonIds.value) return
        viewModelScope.launch {
            _updatingAddonIds.value = _updatingAddonIds.value + addonId
            try {
                val res = addonRepository.refreshAddon(addonId)
                if (res.isSuccess) {
                    mediaRepository.clearApiCache()
                }
                onResult(res)
            } finally {
                _updatingAddonIds.value = _updatingAddonIds.value - addonId
            }
        }
    }

    fun setAddonEnabled(addonId: String, enabled: Boolean) = viewModelScope.launch {
        addonRepository.setAddonEnabled(addonId, enabled)
    }

    fun setAddonProviderEnabled(addonId: String, providerId: String, enabled: Boolean) = viewModelScope.launch {
        addonRepository.setProviderEnabled(addonId, providerId, enabled)
    }

    fun setAllAddonProvidersEnabled(addonId: String, enabled: Boolean) = viewModelScope.launch {
        addonRepository.setAllProvidersEnabled(addonId, enabled)
    }

    fun removeAddon(addonId: String) = viewModelScope.launch {
        addonRepository.removeAddon(addonId)
    }

    fun fetchRepositoryFromUrl(
        url: String,
        ecosystemHint: String = "",
        onResult: (Result<SavedAddonRepository>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.fetchRepositoryFromUrl(url, ecosystemHint = ecosystemHint))
    }

    fun fetchRepositoryFromJson(
        rawJson: String,
        ecosystemHint: String = "",
        onResult: (Result<SavedAddonRepository>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.fetchRepositoryFromJson(rawJson, ecosystemHint = ecosystemHint))
    }

    fun fetchRepositoryFromUri(
        uri: Uri,
        ecosystemHint: String = "",
        onResult: (Result<SavedAddonRepository>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.fetchRepositoryFromUri(uri, ecosystemHint = ecosystemHint))
    }

    fun refreshRepository(
        repoId: String,
        onResult: (Result<SavedAddonRepository>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(addonRepository.refreshRepository(repoId))
    }

    fun removeRepository(repoId: String) = viewModelScope.launch {
        addonRepository.removeRepository(repoId)
    }

    fun installSelectedProvidersFromRepository(
        repoId: String,
        selectedProviderIds: Set<String>,
        preferredLanguage: String = "",
        onResult: (Result<InstalledAddon>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(
            addonRepository.installSelectedProvidersFromRepository(
                repoId = repoId,
                selectedProviderIds = selectedProviderIds,
                preferredLanguage = preferredLanguage,
            ),
        )
    }

    fun setAddonPreferredLanguage(addonId: String, language: String) = viewModelScope.launch {
        addonRepository.setAddonPreferredLanguage(addonId, language)
    }

    fun reorderAddons(orderedIds: List<String>) = viewModelScope.launch {
        addonRepository.reorderAddons(orderedIds)
    }

    fun moveAddon(addonId: String, direction: Int) = viewModelScope.launch {
        addonRepository.moveAddon(addonId, direction)
    }

    fun checkForAddonUpdates(onResult: (Result<Int>) -> Unit = {}) {
        if (_isBulkUpdatingAddons.value) return
        viewModelScope.launch {
            _isBulkUpdatingAddons.value = true
            try {
                onResult(addonRepository.checkForAddonUpdates())
            } finally {
                _isBulkUpdatingAddons.value = false
            }
        }
    }

    fun updateAllPendingAddons(onResult: (Result<Int>) -> Unit = {}) {
        if (_isBulkUpdatingAddons.value) return
        viewModelScope.launch {
            _isBulkUpdatingAddons.value = true
            val pendingIds = installedAddons.value
                .filter { it.availableUpdateVersion.isNotBlank() }
                .map { it.manifest.id }
                .toSet()
            if (pendingIds.isNotEmpty()) {
                _updatingAddonIds.value = _updatingAddonIds.value + pendingIds
            }
            try {
                val res = addonRepository.updateAllPendingAddons()
                if (res.isSuccess && (res.getOrNull() ?: 0) > 0) {
                    mediaRepository.clearApiCache()
                }
                onResult(res)
            } finally {
                if (pendingIds.isNotEmpty()) {
                    _updatingAddonIds.value = _updatingAddonIds.value - pendingIds
                }
                _isBulkUpdatingAddons.value = false
            }
        }
    }

    fun testAddon(
        addonId: String,
        mode: AddonTestMode = AddonTestMode.BASIC,
        query: String = "Chainsaw Man",
    ) = viewModelScope.launch {
        _testingAddonIds.value = _testingAddonIds.value + addonId
        val result = addonRepository.testAddon(addonId = addonId, mode = mode, query = query)
        _addonTestResults.value = _addonTestResults.value + (addonId to result)
        _testingAddonIds.value = _testingAddonIds.value - addonId
    }

    fun testAllAddons(
        addonIds: List<String> = emptyList(),
        mode: AddonTestMode = AddonTestMode.BASIC,
        query: String = "Chainsaw Man",
    ) = viewModelScope.launch {
        val addons = if (addonIds.isNotEmpty()) {
            installedAddons.value.filter { it.manifest.id in addonIds }
        } else {
            installedAddons.value
        }
        if (addons.isEmpty()) return@launch
        val ids = addons.map { it.manifest.id }.toSet()
        _testingAddonIds.value = _testingAddonIds.value + ids
        addons.forEach { addon ->
            val result = addonRepository.testAddon(addonId = addon.manifest.id, mode = mode, query = query)
            _addonTestResults.value = _addonTestResults.value + (addon.manifest.id to result)
            _testingAddonIds.value = _testingAddonIds.value - addon.manifest.id
        }
    }

    fun signInWithGoogle(activityContext: Context) = viewModelScope.launch {
        accountRepository.signInWithGoogle(activityContext)
    }

    fun connectTrakt(activityContext: Context) {
        traktAuthRepository.startSignIn(activityContext)
    }

    fun disconnectTrakt() {
        traktAuthRepository.disconnect()
    }

    fun connectMdblistPkce(activityContext: Context) {
        mdblistAuthRepository.startPkceSignIn(activityContext)
    }

    fun connectMdblistDevice() {
        mdblistAuthRepository.startDeviceCodeSignIn()
    }

    fun connectMdblistApiKey(apiKey: String) {
        mdblistAuthRepository.signInWithApiKey(apiKey)
    }

    fun cancelMdblistSignIn() {
        mdblistAuthRepository.cancelPendingSignIn()
    }

    fun disconnectMdblist() {
        mdblistAuthRepository.disconnect()
        _mdblistWatchlist.value = emptyList()
        _mdblistUserLists.value = emptyList()
        _mdblistTopLists.value = emptyList()
        _mdblistListItems.value = emptyList()
        _mdblistSelectedListName.value = ""
        _mdblistError.value = null
    }

    fun saveSimklClientId(clientId: String) {
        simklAuthRepository.saveClientId(clientId)
    }

    fun connectSimklPkce(activityContext: Context) {
        simklAuthRepository.startPkceSignIn(activityContext)
    }

    fun connectSimklPin() {
        simklAuthRepository.startPinSignIn()
    }

    fun cancelSimklSignIn() {
        simklAuthRepository.cancelPendingSignIn()
    }

    fun disconnectSimkl() {
        simklAuthRepository.disconnect()
    }

    fun saveAniListClientId(clientId: String) {
        aniListAuthRepository.saveClientId(clientId)
    }

    fun connectAniListBrowser(activityContext: Context) {
        aniListAuthRepository.startBrowserSignIn(activityContext)
    }

    fun connectAniListToken(token: String) {
        aniListAuthRepository.signInWithToken(token)
    }

    fun refreshAniList() {
        aniListAuthRepository.refreshProfile()
    }

    fun cancelAniListSignIn() {
        aniListAuthRepository.cancelPendingSignIn()
    }

    fun disconnectAniList() {
        aniListAuthRepository.disconnect()
    }

    fun importImdbCsv(uri: Uri, onResult: (Result<ImdbImportSummary>) -> Unit) = viewModelScope.launch {
        onResult(imdbCsvImporter.importFromUri(context, uri))
    }

    fun syncTraktNow() {
        trackerFullSyncManager.syncTraktNow()
    }

    fun syncMdblistNow() {
        trackerFullSyncManager.syncMdblistNow()
    }

    fun syncSimklNow() {
        trackerFullSyncManager.syncSimklNow()
    }

    fun syncAllTrackersNow() {
        trackerFullSyncManager.syncAllConnectedNow()
    }

    fun refreshMdblistContent() = viewModelScope.launch {
        trackerFullSyncManager.syncMdblistNow()
        _mdblistLoading.value = true
        _mdblistError.value = null
        val wl = mdblistClient.fetchWatchlist()
        val ul = mdblistClient.fetchUserLists()
        val tl = mdblistClient.fetchTopLists()
        wl.onSuccess { _mdblistWatchlist.value = it }
        ul.onSuccess { _mdblistUserLists.value = it }
        tl.onSuccess { _mdblistTopLists.value = it }
        _mdblistError.value = wl.exceptionOrNull()?.message
            ?: ul.exceptionOrNull()?.message
            ?: tl.exceptionOrNull()?.message
        _mdblistLoading.value = false
    }

    fun openMdblistList(list: MdblistListSummary) = viewModelScope.launch {
        _mdblistLoading.value = true
        _mdblistSelectedListName.value = list.name
        _mdblistError.value = null
        mdblistClient.fetchListItems(list.id)
            .onSuccess { _mdblistListItems.value = it }
            .onFailure { _mdblistError.value = it.message }
        _mdblistLoading.value = false
    }

    fun clearMdblistSelectedList() {
        _mdblistSelectedListName.value = ""
        _mdblistListItems.value = emptyList()
    }

    fun searchMdblist(query: String) = viewModelScope.launch {
        if (query.isBlank()) return@launch
        _mdblistLoading.value = true
        _mdblistSelectedListName.value = "Search: $query"
        _mdblistError.value = null
        mdblistClient.search(query)
            .onSuccess { _mdblistListItems.value = it }
            .onFailure { _mdblistError.value = it.message }
        _mdblistLoading.value = false
    }

    fun signOut(activityContext: Context) = viewModelScope.launch {
        accountRepository.signOut(activityContext)
    }

    fun deleteAccount(
        activityContext: Context,
        onResult: (Result<Unit>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(accountRepository.deleteAccount(activityContext))
    }

    fun syncNow() = viewModelScope.launch {
        accountRepository.syncNow()
    }

    fun selectProfile(profileId: String) = viewModelScope.launch {
        accountRepository.selectActiveProfile(profileId)
    }

    fun createProfile(
        name: String,
        avatarData: String,
        accentColorHex: String,
        kidsProfile: Boolean,
        onResult: (Result<WatchProfile>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(accountRepository.createProfile(name, avatarData, accentColorHex, kidsProfile))
    }

    fun updateProfile(
        profile: WatchProfile,
        name: String,
        avatarData: String,
        accentColorHex: String,
        kidsProfile: Boolean,
        onResult: (Result<Unit>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(accountRepository.updateProfile(profile, name, avatarData, accentColorHex, kidsProfile))
    }

    fun deleteProfile(
        profileId: String,
        onResult: (Result<Unit>) -> Unit = {},
    ) = viewModelScope.launch {
        onResult(accountRepository.deleteProfile(profileId))
    }

    // TvQrTransferDialog's DisposableEffect stops the shared server when its dialog closes,
    // so leaving Settings will not tear down an active QR session opened from TV Home.
    override fun onCleared() {
        super.onCleared()
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
