package com.lagradost.cloudstream3

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.module.kotlin.kotlinModule
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.getQualityFromName
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

const val AllLanguagesName = "universal"

const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

const val PROVIDER_STATUS_KEY = "PROVIDER_STATUS_KEY"
const val PROVIDER_STATUS_BETA_ONLY = 3
const val PROVIDER_STATUS_SLOW = 2
const val PROVIDER_STATUS_OK = 1
const val PROVIDER_STATUS_DOWN = 0

@OptIn(ExperimentalSerializationApi::class)
val json: Json = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
}

val mapper: JsonMapper = JsonMapper.builder()
    .addModule(kotlinModule())
    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    .build()!!

/**
 * Compatibility implementation of CloudStream 3's core `MainAPI` abstract class.
 * Helper builders (`fixUrl`, `new*SearchResponse`, `new*LoadResponse`, `newEpisode`, etc.)
 * are declared as top-level extension functions below so they compile directly into
 * `com.lagradost.cloudstream3.MainAPIKt` with exact JVM descriptors matching official CloudStream.
 */
abstract class MainAPI {
    companion object {
        var overrideData: HashMap<String, ProvidersInfoJson>? = null
        var settingsForProvider: SettingsJson = SettingsJson()
    }

    fun init() {
        overrideData?.get(this::class.simpleName)?.let { data ->
            overrideWithNewData(data)
        }
    }

    fun overrideWithNewData(data: ProvidersInfoJson) {
        if (!canBeOverridden) return
        this.name = data.name
        if (data.url.isNotBlank() && data.url != "NONE") {
            this.mainUrl = data.url
        }
        this.storedCredentials = data.credentials
    }

    open var name: String = "NONE"
    open var mainUrl: String = "NONE"
    open var storedCredentials: String? = null
    open var canBeOverridden: Boolean = true
    open var lang: String = "en"
    open var hasMainPage: Boolean = false
    open var hasQuickSearch: Boolean = false
    open var hasChromecastSupport: Boolean = true
    open var hasDownloadSupport: Boolean = true
    open var instantLinkLoading: Boolean = false
    open var usesWebView: Boolean = false
    open var sequentialMainPage: Boolean = false
    open var sequentialMainPageDelay: Long = 0L
    open var sequentialMainPageScrollDelay: Long = 0L
    var lastHomepageRequest: Long = 0L
    var sourcePlugin: String? = null
    open var loadLinksTimeoutMs: Long? = null
    open var getMainPageTimeoutMs: Long? = null
    open var searchTimeoutMs: Long? = null
    open var quickSearchTimeoutMs: Long? = null
    open var loadTimeoutMs: Long? = null
    open var supportedSyncNames: Set<SyncIdName> = setOf()
    open var vpnStatus: VPNStatus = VPNStatus.None
    open var providerType: ProviderType = ProviderType.DirectProvider
    open var supportedTypes: Set<TvType> = setOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.Cartoon,
        TvType.Anime,
        TvType.OVA,
    )
    open var mainPage: List<MainPageData> = listOf(MainPageData("", "", false))
    open var storedData: String? = null

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        throw NotImplementedError()
    }

    open suspend fun search(query: String, page: Int): SearchResponseList? {
        val searchResults = search(query) ?: return null
        return newSearchResponseList(searchResults, false)
    }

    open suspend fun search(query: String): List<SearchResponse>? {
        throw NotImplementedError()
    }

    open suspend fun quickSearch(query: String): List<SearchResponse>? {
        throw NotImplementedError()
    }

    open suspend fun load(url: String): LoadResponse? {
        throw NotImplementedError()
    }

    open suspend fun extractorVerifierJob(extractorData: String?) {
        throw NotImplementedError()
    }

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        throw NotImplementedError()
    }

    open fun getVideoInterceptor(extractorLink: ExtractorLink): Interceptor? = null

    open suspend fun getLoadUrl(name: SyncIdName, id: String): String? = null
}

// ---------------------------------------------------------------------------
// Top-level helpers compiled directly into com.lagradost.cloudstream3.MainAPIKt
// ---------------------------------------------------------------------------

fun mainPage(url: String, name: String, horizontalImages: Boolean = false): MainPageData =
    MainPageData(name = name, data = url, horizontalImages = horizontalImages)

fun mainPageOf(vararg elements: MainPageData): List<MainPageData> =
    elements.toList()

fun mainPageOf(vararg elements: Pair<String, String>): List<MainPageData> =
    elements.map { (url, name) -> MainPageData(name = name, data = url) }

fun newHomePageResponse(
    name: String,
    list: List<SearchResponse>,
    hasNext: Boolean? = null,
): HomePageResponse = HomePageResponse(
    items = listOf(HomePageList(name, list)),
    hasNext = hasNext ?: list.isNotEmpty(),
)

fun newHomePageResponse(
    data: MainPageRequest,
    list: List<SearchResponse>,
    hasNext: Boolean? = null,
): HomePageResponse = HomePageResponse(
    items = listOf(HomePageList(data.name, list, data.horizontalImages)),
    hasNext = hasNext ?: list.isNotEmpty(),
)

fun newHomePageResponse(
    list: HomePageList,
    hasNext: Boolean? = null,
): HomePageResponse = HomePageResponse(
    items = listOf(list),
    hasNext = hasNext ?: list.list.isNotEmpty(),
)

fun newHomePageResponse(
    list: List<HomePageList>,
    hasNext: Boolean? = null,
): HomePageResponse = HomePageResponse(
    items = list,
    hasNext = hasNext ?: list.any { it.list.isNotEmpty() },
)

fun newSearchResponseList(
    list: List<SearchResponse>,
    hasNext: Boolean? = null,
): SearchResponseList = SearchResponseList(
    items = list,
    hasNext = hasNext ?: list.isNotEmpty(),
)

fun List<SearchResponse>.toNewSearchResponseList(hasNext: Boolean? = null): SearchResponseList =
    newSearchResponseList(this, hasNext)

fun MainAPI.fixUrlNull(url: String?): String? {
    if (url.isNullOrEmpty()) return null
    return fixUrl(url)
}

fun MainAPI.fixUrl(url: String): String {
    if (url.startsWith("http") || url.startsWith("{\"") || url.startsWith("[")) return url
    if (url.isEmpty()) return ""
    if (url.startsWith("//")) return "https:$url"
    val base = mainUrl.trimEnd('/')
    return if (url.startsWith('/')) "$base$url" else "$base/$url"
}

fun fixUrl(baseUrl: String, url: String): String {
    val clean = url.trim()
    if (clean.isEmpty()) return ""
    if (clean.startsWith("http://", true) || clean.startsWith("https://", true) ||
        clean.startsWith("{\"") || clean.startsWith("[")
    ) {
        return clean
    }
    if (clean.startsWith("//")) return "https:$clean"
    val cleanBase = baseUrl.trimEnd('/')
    return if (clean.startsWith("/")) "$cleanBase$clean" else "$cleanBase/$clean"
}

fun fixUrlNull(baseUrl: String, url: String?): String? {
    if (url.isNullOrBlank()) return null
    return fixUrl(baseUrl, url)
}

fun base64Decode(string: String): String {
    val bytes = base64DecodeArray(string)
    return buildString(bytes.size) {
        for (b in bytes) append((b.toInt() and 0xFF).toChar())
    }
}

fun base64DecodeArray(string: String): ByteArray =
    android.util.Base64.decode(string, android.util.Base64.DEFAULT)

fun base64Encode(array: ByteArray): String =
    android.util.Base64.encodeToString(array, android.util.Base64.NO_WRAP)

suspend fun newSubtitleFile(
    lang: String,
    url: String,
    initializer: suspend SubtitleFile.() -> Unit = {},
): SubtitleFile {
    val builder = SubtitleFile(lang = lang, url = url)
    builder.initializer()
    return builder
}

fun getQualityFromString(string: String?): SearchQuality? {
    val check = (string ?: return null).trim().lowercase(Locale.ROOT).replace(" ", "")
    return when (check) {
        "cam" -> SearchQuality.Cam
        "camrip" -> SearchQuality.CamRip
        "hdcam", "hdtc", "hdts" -> SearchQuality.HdCam
        "highquality", "hq" -> SearchQuality.HQ
        "highdefinition", "hdrip", "hd", "hdtv", "fhd" -> SearchQuality.HD
        "rip" -> SearchQuality.CamRip
        "telecine", "tc" -> SearchQuality.Telecine
        "telesync", "ts" -> SearchQuality.Telesync
        "dvd", "dvdrip", "dvdscr" -> SearchQuality.DVD
        "blueray", "bluray", "blu", "br", "blue" -> SearchQuality.BlueRay
        "standard", "sd" -> SearchQuality.SD
        "4k" -> SearchQuality.FourK
        "uhd" -> SearchQuality.UHD
        "wp", "workprint" -> SearchQuality.WorkPrint
        "webrip", "webdl", "web" -> SearchQuality.WebRip
        "hdr" -> SearchQuality.HDR
        "sdr" -> SearchQuality.SDR
        else -> null
    }
}

fun MainAPI.newTorrentSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Torrent,
    fix: Boolean = true,
    initializer: TorrentSearchResponse.() -> Unit = {},
): TorrentSearchResponse = TorrentSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type,
    posterUrl = null,
).apply(initializer)

fun MainAPI.newMovieSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Movie,
    fix: Boolean = true,
    initializer: MovieSearchResponse.() -> Unit = {},
): MovieSearchResponse = MovieSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type,
).apply(initializer)

fun MainAPI.newLiveSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Live,
    fix: Boolean = true,
    initializer: LiveSearchResponse.() -> Unit = {},
): LiveSearchResponse = LiveSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type,
).apply(initializer)

fun MainAPI.newTvSeriesSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.TvSeries,
    fix: Boolean = true,
    initializer: TvSeriesSearchResponse.() -> Unit = {},
): TvSeriesSearchResponse = TvSeriesSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type,
).apply(initializer)

fun MainAPI.newAnimeSearchResponse(
    name: String,
    url: String,
    type: TvType = TvType.Anime,
    fix: Boolean = true,
    initializer: AnimeSearchResponse.() -> Unit = {},
): AnimeSearchResponse = AnimeSearchResponse(
    name = name,
    url = if (fix) fixUrl(url) else url,
    apiName = this.name,
    type = type,
).apply(initializer)

fun SearchResponse.addQuality(quality: String) {
    this.quality = getQualityFromString(quality)
}

fun SearchResponse.addPoster(url: String?, headers: Map<String, String>? = null) {
    this.posterUrl = url
    this.posterHeaders = headers
}

fun LoadResponse.addPoster(url: String?, headers: Map<String, String>? = null) {
    this.posterUrl = url
    this.posterHeaders = headers
}

fun AnimeSearchResponse.addDubStatus(status: DubStatus, episodes: Int? = null) {
    this.dubStatus = dubStatus?.also { it.add(status) } ?: mutableSetOf(status)
    if (this.type?.isMovieType() != true && episodes != null && episodes > 0) {
        this.episodes[status] = episodes
    }
}

fun AnimeSearchResponse.addDubStatus(isDub: Boolean, episodes: Int? = null) {
    addDubStatus(if (isDub) DubStatus.Dubbed else DubStatus.Subbed, episodes)
}

fun AnimeSearchResponse.addDub(episodes: Int?) {
    if (episodes != null && episodes > 0) addDubStatus(DubStatus.Dubbed, episodes)
}

fun AnimeSearchResponse.addSub(episodes: Int?) {
    if (episodes != null && episodes > 0) addDubStatus(DubStatus.Subbed, episodes)
}

fun AnimeSearchResponse.addDubStatus(
    dubExist: Boolean,
    subExist: Boolean,
    dubEpisodes: Int? = null,
    subEpisodes: Int? = null,
) {
    if (dubExist) {
        addDubStatus(DubStatus.Dubbed, dubEpisodes)
    }
    if (subExist) {
        addDubStatus(DubStatus.Subbed, subEpisodes)
    }
}

fun AnimeSearchResponse.addDubStatus(status: String, episodes: Int? = null) {
    val lower = status.lowercase(Locale.ROOT)
    when {
        lower.contains("dub") -> addDubStatus(DubStatus.Dubbed, episodes)
        lower.contains("sub") -> addDubStatus(DubStatus.Subbed, episodes)
        else -> addDubStatus(DubStatus.None, episodes)
    }
}

fun AnimeLoadResponse.addEpisodes(status: DubStatus, episodes: List<Episode>?) {
    if (episodes.isNullOrEmpty()) return
    this.episodes[status] = (this.episodes[status] ?: emptyList()) + episodes
}

@JvmName("addSeasonNamesString")
fun EpisodeResponse.addSeasonNames(names: List<String>) {
    this.seasonNames = if (names.isEmpty()) null else names.mapIndexed { idx, name -> SeasonData(season = idx + 1, name = name) }
}

@JvmName("addSeasonNamesSeasonData")
fun EpisodeResponse.addSeasonNames(names: List<SeasonData>) {
    this.seasonNames = names.ifEmpty { null }
}

suspend fun MainAPI.newTorrentLoadResponse(
    name: String,
    url: String,
    magnet: String? = null,
    torrent: String? = null,
    initializer: suspend TorrentLoadResponse.() -> Unit = {},
): TorrentLoadResponse = TorrentLoadResponse(
    name = name,
    url = url,
    apiName = this.name,
    magnet = magnet,
    torrent = torrent,
    comingSoon = magnet.isNullOrBlank() && torrent.isNullOrBlank(),
).apply { initializer() }

suspend fun MainAPI.newAnimeLoadResponse(
    name: String,
    url: String,
    type: TvType,
    comingSoonIfNone: Boolean = true,
    initializer: suspend AnimeLoadResponse.() -> Unit = {},
): AnimeLoadResponse {
    val builder = AnimeLoadResponse(
        name = name,
        url = url,
        apiName = this.name,
        type = type,
    )
    builder.initializer()
    if (comingSoonIfNone) {
        builder.comingSoon = builder.episodes.values.all { it.isEmpty() }
    }
    return builder
}

suspend fun MainAPI.newLiveStreamLoadResponse(
    name: String,
    url: String,
    dataUrl: String,
    initializer: suspend LiveStreamLoadResponse.() -> Unit = {},
): LiveStreamLoadResponse = LiveStreamLoadResponse(
    name = name,
    url = url,
    apiName = this.name,
    dataUrl = dataUrl,
    comingSoon = dataUrl.isBlank(),
).apply { initializer() }

suspend fun <T> MainAPI.newMovieLoadResponse(
    name: String,
    url: String,
    type: TvType,
    data: T?,
    initializer: suspend MovieLoadResponse.() -> Unit = {},
): MovieLoadResponse {
    if (data is String) {
        return newMovieLoadResponse(name, url, type, dataUrl = data, initializer = initializer)
    }
    val dataUrl = data?.toJson() ?: ""
    return MovieLoadResponse(
        name = name,
        url = url,
        apiName = this.name,
        type = type,
        dataUrl = dataUrl,
        comingSoon = dataUrl.isBlank(),
    ).apply { initializer() }
}

suspend fun MainAPI.newMovieLoadResponse(
    name: String,
    url: String,
    type: TvType,
    dataUrl: String,
    initializer: suspend MovieLoadResponse.() -> Unit = {},
): MovieLoadResponse = MovieLoadResponse(
    name = name,
    url = url,
    apiName = this.name,
    type = type,
    dataUrl = dataUrl,
    comingSoon = dataUrl.isBlank(),
).apply { initializer() }

suspend fun MainAPI.newTvSeriesLoadResponse(
    name: String,
    url: String,
    type: TvType,
    episodes: List<Episode>,
    initializer: suspend TvSeriesLoadResponse.() -> Unit = {},
): TvSeriesLoadResponse = TvSeriesLoadResponse(
    name = name,
    url = url,
    apiName = this.name,
    type = type,
    episodes = episodes,
    comingSoon = episodes.isEmpty(),
).apply { initializer() }

fun MainAPI.newEpisode(
    url: String,
    initializer: Episode.() -> Unit = {},
    fix: Boolean = true,
): Episode = Episode(
    data = if (fix) fixUrl(url) else url,
).apply(initializer)

fun <T> MainAPI.newEpisode(
    data: T,
    initializer: Episode.() -> Unit = {},
): Episode {
    if (data is String) {
        return newEpisode(url = data, initializer = initializer)
    }
    return Episode(
        data = data?.toJson() ?: throw ErrorLoadingException("invalid newEpisode"),
    ).apply(initializer)
}

fun Episode.addDate(date: String?, format: String = "yyyy-MM-dd") {
    if (date.isNullOrBlank()) return
    this.date = runCatching {
        SimpleDateFormat(format, Locale.US).parse(date.trim())?.time
    }.getOrNull()
}

fun Episode.addDate(date: Date?) {
    if (date != null) this.date = date.time
}

fun fetchUrls(text: String?): List<String> {
    if (text.isNullOrEmpty()) return emptyList()
    val linkRegex = Regex(
        """(https?://(www\.)?[-a-zA-Z0-9@:%._+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_+.~#?&/=]*))""",
    )
    return linkRegex.findAll(text).map { it.value.trim().removeSurrounding("\"") }.toList()
}

fun getDurationFromString(input: String?): Int? {
    if (input.isNullOrBlank()) return null
    val clean = input.trim().lowercase(Locale.ROOT)
    val hours = Regex("""(\d+)\s*h""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val mins = Regex("""(\d+)\s*m""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: if (hours == 0) Regex("""(\d+)""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0 else 0
    val total = hours * 60 + mins
    return total.takeIf { it > 0 }
}

fun LoadResponse.addActors(actors: List<String>?) {
    if (actors.isNullOrEmpty()) return
    this.actors = actors.filter { it.isNotBlank() }.map { ActorData(Actor(it.trim())) }
}

fun LoadResponse.addTrailer(url: String?, referer: String? = null, addRaw: Boolean = false) {
    if (url.isNullOrBlank()) return
    this.trailers.add(TrailerData(extractorUrl = url, referer = referer, raw = addRaw))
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
    Regex("""tt\d+""").find(url)?.value?.let { syncData["imdb"] = it }
}

fun LoadResponse.addDuration(input: String?) {
    getDurationFromString(input)?.let { this.duration = it }
}

fun LoadResponse.addBackgroundPoster(url: String?, headers: Map<String, String>? = null) {
    this.backgroundPosterUrl = url
    if (headers != null && this.posterHeaders == null) this.posterHeaders = headers
}

fun LoadResponse.addRating(text: String?) {
    text.toRatingInt()?.let { this.rating = it }
}

fun LoadResponse.addYear(text: String?) {
    text?.let { Regex("""\b(19|20)\d{2}\b""").find(it)?.value?.toIntOrNull() }?.let { this.year = it }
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

fun httpsify(url: String): String = when {
    url.startsWith("//") -> "https:$url"
    url.startsWith("http://", ignoreCase = true) -> "https://${url.substring(7)}"
    else -> url
}

fun String?.toRatingInt(): Int? =
    this?.replace(" ", "")?.trim()?.toDoubleOrNull()?.absoluteValue?.times(1000f)?.toInt()

fun capitalizeString(str: String): String = capitalizeStringNullable(str) ?: str

fun capitalizeStringNullable(str: String?): String? {
    if (str == null) return null
    return try {
        str.replaceFirstChar(Char::titlecase)
    } catch (_: Exception) {
        str
    }
}

fun fixTitle(str: String): String =
    str.split(" ").joinToString(" ") {
        it.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)
    }

suspend fun getRhinoContext(): org.mozilla.javascript.Context =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        val rhino = org.mozilla.javascript.Context.enter()
        rhino.initSafeStandardObjects()
        rhino.setInterpretedMode(true)
        rhino
    }

fun imdbUrlToId(url: String): String? =
    Regex("/title/(tt[0-9]*)").find(url)?.groupValues?.get(1)
        ?: Regex("tt[0-9]{5,}").find(url)?.groupValues?.get(0)

fun imdbUrlToIdNullable(url: String?): String? =
    if (url == null) null else imdbUrlToId(url)

fun sortUrls(urls: Set<ExtractorLink>): List<ExtractorLink> =
    urls.sortedBy { t -> -t.quality }

fun splitUrlParameters(url: Url): Map<String, String> =
    url.parameters.entries().associate { (key, values) -> key to values.firstOrNull().orEmpty() }

fun splitUrlParameters(url: String): Map<String, String> =
    splitUrlParameters(Url(url))

fun MainAPI.updateUrl(url: String): String = try {
    val original = Url(url)
    val updated = Url(mainUrl)
    URLBuilder().apply {
        takeFrom(updated)
        user = original.user
        password = original.password
        encodedPath = original.encodedPath
        fragment = original.fragment
        parameters.clear()
        parameters.appendAll(original.parameters)
    }.buildString()
} catch (_: Throwable) {
    url
}

suspend fun newAudioFile(
    url: String,
    initializer: suspend AudioFile.() -> Unit = {},
): AudioFile {
    val builder = AudioFile(lang = "", url = url)
    builder.initializer()
    return builder
}

fun isUpcoming(dateString: String?): Boolean {
    if (dateString.isNullOrBlank()) return false
    val clean = dateString.trim().take(10)
    return runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = fmt.parse(clean) ?: return false
        parsed.time > System.currentTimeMillis()
    }.getOrDefault(false)
}

@Suppress("unused")
internal fun _keepQualityHelper(name: String?): Int = getQualityFromName(name)
