package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.SubtitleFile

/**
 * Compatibility implementation of CloudStream 3's core `MainAPI` abstract class.
 * Plugins subclass this and register instances via `BasePlugin.registerMainAPI(...)`.
 */
abstract class MainAPI {
    open var name: String = "NONE"
    open var mainUrl: String = "NONE"
    open var lang: String = "en"
    open var hasMainPage: Boolean = false
    open var hasQuickSearch: Boolean = false
    open var hasChromecastSupport: Boolean = true
    open var hasDownloadSupport: Boolean = true
    open var instantLinkLoading: Boolean = false
    open var sequentialMainPage: Boolean = false
    open var sequentialMainPageDelay: Long = 0L
    open var sequentialMainPageScrollDelay: Long = 0L
    open var vpnStatus: VPNStatus = VPNStatus.None
    open var providerType: ProviderType = ProviderType.DirectProvider
    open var supportedTypes: Set<TvType> = setOf(TvType.Movie, TvType.TvSeries)
    open var mainPage: List<MainPageData> = emptyList()
    open var storedData: String? = null

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? = null

    open suspend fun search(query: String): List<SearchResponse>? = null

    open suspend fun search(query: String, page: Int): SearchResponseList? {
        val list = search(query) ?: return null
        return SearchResponseList(items = list, hasNext = false)
    }

    open suspend fun quickSearch(query: String): List<SearchResponse>? = search(query)

    open suspend fun load(url: String): LoadResponse? = null

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean = false

    fun fixUrl(url: String): String = com.lagradost.cloudstream3.fixUrl(mainUrl, url)

    fun fixUrlNull(url: String?): String? = com.lagradost.cloudstream3.fixUrlNull(mainUrl, url)

    fun newMovieSearchResponse(
        name: String,
        url: String,
        type: TvType = TvType.Movie,
        initializer: MovieSearchResponse.() -> Unit = {},
    ): MovieSearchResponse = MovieSearchResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
    ).apply(initializer)

    fun newTvSeriesSearchResponse(
        name: String,
        url: String,
        type: TvType = TvType.TvSeries,
        initializer: TvSeriesSearchResponse.() -> Unit = {},
    ): TvSeriesSearchResponse = TvSeriesSearchResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
    ).apply(initializer)

    fun newAnimeSearchResponse(
        name: String,
        url: String,
        type: TvType = TvType.Anime,
        initializer: AnimeSearchResponse.() -> Unit = {},
    ): AnimeSearchResponse = AnimeSearchResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
    ).apply(initializer)

    fun newLiveSearchResponse(
        name: String,
        url: String,
        type: TvType = TvType.Live,
        initializer: LiveSearchResponse.() -> Unit = {},
    ): LiveSearchResponse = LiveSearchResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
    ).apply(initializer)

    suspend fun newMovieLoadResponse(
        name: String,
        url: String,
        type: TvType,
        dataUrl: Any,
        initializer: suspend MovieLoadResponse.() -> Unit = {},
    ): MovieLoadResponse = MovieLoadResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
        dataUrl = dataUrl.toString(),
    ).apply { initializer() }

    suspend fun newTvSeriesLoadResponse(
        name: String,
        url: String,
        type: TvType,
        episodes: List<Episode>,
        initializer: suspend TvSeriesLoadResponse.() -> Unit = {},
    ): TvSeriesLoadResponse = TvSeriesLoadResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
        episodes = episodes,
    ).apply { initializer() }

    suspend fun newAnimeLoadResponse(
        name: String,
        url: String,
        type: TvType,
        comingSoonIfNone: Boolean = true,
        initializer: suspend AnimeLoadResponse.() -> Unit = {},
    ): AnimeLoadResponse = AnimeLoadResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        type = type,
    ).apply {
        initializer()
        if (comingSoonIfNone && episodes.values.all { it.isEmpty() }) {
            comingSoon = true
        }
    }

    suspend fun newLiveStreamLoadResponse(
        name: String,
        url: String,
        dataUrl: String,
        initializer: suspend LiveStreamLoadResponse.() -> Unit = {},
    ): LiveStreamLoadResponse = LiveStreamLoadResponse(
        name = name,
        url = fixUrl(url),
        apiName = this.name,
        dataUrl = dataUrl,
    ).apply { initializer() }

    fun newEpisode(
        data: Any,
        initializer: Episode.() -> Unit = {},
    ): Episode = Episode(data = data.toString()).apply(initializer)
}
