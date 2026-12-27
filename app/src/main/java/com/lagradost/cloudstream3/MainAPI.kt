package com.lagradost.cloudstream3

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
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

// Top-level convenience helpers compiled directly into com.lagradost.cloudstream3.MainAPIKt
val mapper: JsonMapper = JsonMapper.builder()
    .addModule(KotlinModule.Builder().build())
    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    .build()

fun mainPageOf(vararg elements: Pair<String, String>): List<MainPageData> =
    elements.map { MainPageData(name = it.second, data = it.first) }

fun fixUrl(baseUrl: String, url: String): String {
    val clean = url.trim()
    if (clean.isEmpty()) return ""
    if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
    if (clean.startsWith("//")) return "https:$clean"
    val cleanBase = baseUrl.trimEnd('/')
    return if (clean.startsWith("/")) "$cleanBase$clean" else "$cleanBase/$clean"
}

fun fixUrlNull(baseUrl: String, url: String?): String? {
    if (url.isNullOrBlank()) return null
    return fixUrl(baseUrl, url)
}

fun newHomePageResponse(name: String, list: List<SearchResponse>, hasNext: Boolean = false): HomePageResponse =
    HomePageResponse(listOf(HomePageList(name, list)), hasNext = hasNext)

fun newHomePageResponse(list: HomePageList, hasNext: Boolean = false): HomePageResponse =
    HomePageResponse(listOf(list), hasNext = hasNext)

fun newHomePageResponse(items: List<HomePageList>, hasNext: Boolean = false): HomePageResponse =
    HomePageResponse(items, hasNext = hasNext)

fun newSearchResponseList(items: List<SearchResponse>, hasNext: Boolean = false): SearchResponseList =
    SearchResponseList(items, hasNext = hasNext)

fun LoadResponse.addActors(actors: List<String>?) {
    if (actors.isNullOrEmpty()) return
    this.actors = actors.filter { it.isNotBlank() }.map { ActorData(Actor(it.trim())) }
}

fun LoadResponse.addTrailer(url: String?, referer: String? = null, addRaw: Boolean = false) {
    if (url.isNullOrBlank()) return
    this.trailers.add(TrailerData(extractorUrl = url, referer = referer, raw = addRaw))
}

fun LoadResponse.addPoster(url: String?, headers: Map<String, String>? = null) {
    this.posterUrl = url
    if (headers != null) this.posterHeaders = headers
}

fun LoadResponse.addImdbId(id: String?) {
    if (!id.isNullOrBlank()) syncData["imdb"] = id.trim()
}

fun LoadResponse.addTMDbId(id: String?) {
    if (!id.isNullOrBlank()) syncData["tmdb"] = id.trim()
}

fun LoadResponse.addMalId(id: Int?) {
    if (id != null && id > 0) syncData["mal"] = id.toString()
}

fun LoadResponse.addAniListId(id: Int?) {
    if (id != null && id > 0) syncData["anilist"] = id.toString()
}

fun LoadResponse.addKitsuId(id: String?) {
    if (!id.isNullOrBlank()) syncData["kitsu"] = id.trim()
}

fun LoadResponse.addImdbUrl(url: String?) {
    if (url.isNullOrBlank()) return
    val id = Regex("""tt\d+""").find(url)?.value ?: return
    syncData["imdb"] = id
}

fun LoadResponse.addDuration(input: String?) {
    if (input.isNullOrBlank()) return
    val clean = input.trim().lowercase()
    val hours = Regex("""(\d+)\s*h""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val mins = Regex("""(\d+)\s*m""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: if (hours == 0) Regex("""(\d+)""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0 else 0
    val total = hours * 60 + mins
    if (total > 0) this.duration = total
}

fun LoadResponse.addBackgroundPoster(url: String?, headers: Map<String, String>? = null) {
    this.backgroundPosterUrl = url
    if (headers != null && this.posterHeaders == null) this.posterHeaders = headers
}

fun LoadResponse.addRating(text: String?) {
    val parsed = text.toRatingInt()
    if (parsed != null) this.rating = parsed
}

fun LoadResponse.addYear(text: String?) {
    val y = text?.let { Regex("""\b(19|20)\d{2}\b""").find(it)?.value?.toIntOrNull() }
    if (y != null) this.year = y
}

fun LoadResponse.addTags(tags: List<String>?) {
    if (!tags.isNullOrEmpty()) this.tags = tags.filter { it.isNotBlank() }.distinct()
}

fun LoadResponse.addPlot(text: String?) {
    if (!text.isNullOrBlank()) this.plot = text.trim()
}

fun LoadResponse.addNextAiring(episode: Int, unixTime: Long, season: Int? = null) {
    val next = NextAiring(episode = episode, unixTime = unixTime, season = season)
    when (this) {
        is TvSeriesLoadResponse -> this.nextAiring = next
        is AnimeLoadResponse -> this.nextAiring = next
    }
}

fun TvSeriesLoadResponse.addSeasonNames(names: List<SeasonData>) {
    this.seasonNames = names
}

fun AnimeLoadResponse.addSeasonNames(names: List<SeasonData>) {
    this.seasonNames = names
}

fun httpsify(url: String): String = when {
    url.startsWith("//") -> "https:$url"
    url.startsWith("http://", ignoreCase = true) -> "https://${url.substring(7)}"
    else -> url
}

fun AnimeLoadResponse.addEpisodes(status: DubStatus, episodes: List<Episode>) {
    this.episodes[status] = episodes
}

fun String?.toRatingInt(): Int? {
    val raw = this?.trim()?.toDoubleOrNull() ?: return null
    return if (raw <= 10.0) (raw * 1000).toInt() else raw.toInt()
}
