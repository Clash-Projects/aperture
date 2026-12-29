package com.aperture.app.ui.navigation

import com.aperture.app.data.addon.AniListMediaMeta
import com.aperture.app.data.provider.NovelChapterContent
import com.aperture.app.data.provider.ReadingPage
import com.aperture.app.domain.model.MediaItem
import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingAddonItemPayload(
    val addonId: String,
    val item: MediaItem,
    val aniListMeta: AniListMediaMeta? = null,
)

data class MangaReaderPayload(
    val title: String,
    val chapterTitle: String,
    val pages: List<ReadingPage>,
    val initialPage: Int = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
    val onSaveProgress: ((pageIndex: Int, totalPages: Int) -> Unit)? = null,
    val onPreviousChapter: (() -> Unit)? = null,
    val onNextChapter: (() -> Unit)? = null,
    val onPrefetchNextChapter: (() -> Unit)? = null,
    val nextChapterPrefetchPages: List<ReadingPage> = emptyList(),
    val onRetry: (() -> Unit)? = null,
)

data class NovelReaderPayload(
    val title: String,
    val chapterTitle: String,
    val content: NovelChapterContent? = null,
    val error: String? = null,
    val initialScrollIndex: Int = 0,
    val onSaveProgress: ((scrollIndex: Int) -> Unit)? = null,
    val onPreviousChapter: (() -> Unit)? = null,
    val onNextChapter: (() -> Unit)? = null,
    val onRetry: (() -> Unit)? = null,
)

@Singleton
class PlaybackSessionHolder @Inject constructor() {
    @Volatile
    var currentPayload: PlaybackLaunchPayload? = null

    @Volatile
    var currentEmbedPayload: EmbedPlaybackPayload? = null

    private val _mangaPayload = MutableStateFlow<MangaReaderPayload?>(null)
    val mangaPayloadFlow: StateFlow<MangaReaderPayload?> = _mangaPayload.asStateFlow()

    var currentMangaPayload: MangaReaderPayload?
        get() = _mangaPayload.value
        set(value) {
            _mangaPayload.value = value
        }

    private val _novelPayload = MutableStateFlow<NovelReaderPayload?>(null)
    val novelPayloadFlow: StateFlow<NovelReaderPayload?> = _novelPayload.asStateFlow()

    var currentNovelPayload: NovelReaderPayload?
        get() = _novelPayload.value
        set(value) {
            _novelPayload.value = value
        }

    @Volatile
    var pendingAddonItem: PendingAddonItemPayload? = null

    @Volatile
    var debugDisableAudio: Boolean = false

    @Volatile
    var pendingDebugLaunch: Boolean = false
}
