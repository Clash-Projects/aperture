package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.plugins.ExtensionRuntimeContextHolder
import com.lagradost.nicehttp.Requests

/**
 * Global CloudStream `app` HTTP client entry point.
 * Delegates to the currently executing extension's isolated [ExtensionNetworkClient]
 * via [ExtensionRuntimeContextHolder] (thread-local + coroutine safe), falling back
 * to a strictly SSRF-guarded default client.
 */
val app: Requests = Requests().apply {
    attachNetworkClientProvider { ExtensionRuntimeContextHolder.currentNetworkClient() }
}

enum class TvType {
    Movie,
    AnimeMovie,
    TvSeries,
    Cartoon,
    Anime,
    OVA,
    Torrent,
    Documentaries,
    AsianDrama,
    Live,
    NSFW,
    Others,
    Music,
    AudioBook,
    CustomMedia,
    Audio,
    Podcast,
}

enum class DubStatus {
    None,
    Subbed,
    Dubbed,
}

enum class ShowStatus {
    Completed,
    Ongoing,
}

enum class VPNStatus {
    None,
    MightBeNeeded,
    Torrent,
}

enum class ProviderType {
    DirectProvider,
    MetaProvider,
}

enum class SearchQuality {
    Cam,
    CamRip,
    HdCam,
    Telesync,
    WorkPrint,
    Telecine,
    HQ,
    HD,
    HDR,
    BlueRay,
    DVD,
    SD,
    FourK,
    UHD,
    SDR,
    WebRip,
}

enum class ActorRole {
    Main,
    Supporting,
    Background,
}

class Score(val value: Double) {
    fun toDouble(): Double = value
    fun toInt(): Int = value.toInt()
    override fun toString(): String = value.toString()

    companion object {
        fun from10(score: String?): Score? = score?.trim()?.toDoubleOrNull()?.let { Score(it) }
        fun from10(score: Number?): Score? = score?.toDouble()?.let { Score(it) }
        fun from100(score: String?): Score? = score?.trim()?.toDoubleOrNull()?.let { Score(it / 10.0) }
        fun from100(score: Number?): Score? = score?.toDouble()?.let { Score(it / 10.0) }
        fun from(score: String?, outOf: Int): Score? =
            if (outOf <= 0) null else score?.trim()?.toDoubleOrNull()?.let { Score((it / outOf) * 10.0) }
    }
}

class ErrorLoadingException(message: String? = null) : Exception(message)

data class Actor(
    val name: String,
    val image: String? = null,
)

data class ActorData(
    val actor: Actor,
    val role: ActorRole? = null,
    val roleString: String? = null,
    val voiceActor: Actor? = null,
)

data class NextAiring(
    val episode: Int,
    val unixTime: Long,
    val season: Int? = null,
)

data class TrailerData(
    val mirrortype: String? = null,
    val extractorUrl: String,
    val referer: String? = null,
    val raw: Boolean = false,
)

data class MainPageData(
    val name: String,
    val data: String,
    val horizontalImages: Boolean = false,
)

data class MainPageRequest(
    val name: String,
    val data: String,
    val horizontalImages: Boolean = false,
)

fun mainPageOf(vararg elements: Pair<String, String>): List<MainPageData> =
    elements.map { MainPageData(name = it.second, data = it.first) }

interface SearchResponse {
    val name: String
    val url: String
    val apiName: String
    var type: TvType?
    var posterUrl: String?
    var posterHeaders: Map<String, String>?
    var id: Int?
    var quality: SearchQuality?
    var score: Score?
}

data class MovieSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = TvType.Movie,
    override var posterUrl: String? = null,
    var year: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null,
) : SearchResponse

data class TvSeriesSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = TvType.TvSeries,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var episodes: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null,
) : SearchResponse

data class AnimeSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = TvType.Anime,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var dubStatus: MutableSet<DubStatus>? = null,
    var otherName: String? = null,
    var episodes: MutableMap<DubStatus, Int> = mutableMapOf(),
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null,
) : SearchResponse

data class LiveSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = TvType.Live,
    override var posterUrl: String? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    var lang: String? = null,
    override var score: Score? = null,
) : SearchResponse

data class TorrentSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = TvType.Torrent,
    override var posterUrl: String? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null,
) : SearchResponse

data class SeasonData(
    val season: Int,
    val name: String? = null,
    val displaySeason: Int? = null,
)

data class HomePageList(
    val name: String,
    val list: List<SearchResponse>,
    val isHorizontalImages: Boolean = false,
)

data class HomePageResponse(
    val items: List<HomePageList>,
    val hasNext: Boolean = false,
)

data class SearchResponseList(
    val items: List<SearchResponse>,
    val hasNext: Boolean = false,
)

data class Episode(
    var data: String,
    var name: String? = null,
    var season: Int? = null,
    var episode: Int? = null,
    var posterUrl: String? = null,
    var rating: Int? = null,
    var description: String? = null,
    var date: Long? = null,
    var runTime: Int? = null,
    var score: Score? = null,
)

interface LoadResponse {
    var name: String
    var url: String
    var apiName: String
    var type: TvType
    var posterUrl: String?
    var backgroundPosterUrl: String?
    var year: Int?
    var plot: String?
    var rating: Int?
    var score: Score?
    var tags: List<String>?
    var duration: Int?
    var trailers: MutableList<TrailerData>
    var recommendations: List<SearchResponse>?
    var actors: List<ActorData>?
    var comingSoon: Boolean
    var posterHeaders: Map<String, String>?
    var syncData: MutableMap<String, String>
}

data class MovieLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var rating: Int? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var score: Score? = null,
) : LoadResponse

data class TvSeriesLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var episodes: List<Episode>,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    var showStatus: ShowStatus? = null,
    override var rating: Int? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    var nextAiring: NextAiring? = null,
    var seasonNames: List<SeasonData>? = null,
    override var score: Score? = null,
) : LoadResponse

data class AnimeLoadResponse(
    var engName: String? = null,
    var japName: String? = null,
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    var episodes: MutableMap<DubStatus, List<Episode>> = mutableMapOf(),
    var showStatus: ShowStatus? = null,
    override var plot: String? = null,
    override var tags: List<String>? = null,
    var synonyms: List<String>? = null,
    override var rating: Int? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    var nextAiring: NextAiring? = null,
    var seasonNames: List<SeasonData>? = null,
    override var score: Score? = null,
) : LoadResponse

data class LiveStreamLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var type: TvType = TvType.Live,
    override var rating: Int? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var score: Score? = null,
) : LoadResponse

// Top-level convenience helpers used widely by CloudStream providers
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
