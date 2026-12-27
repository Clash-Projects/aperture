package com.lagradost.cloudstream3

import java.util.Locale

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

fun TvType.isMovieType(): Boolean = when (this) {
    TvType.Movie, TvType.AnimeMovie, TvType.Documentaries, TvType.Torrent, TvType.Others -> true
    else -> false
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

enum class SyncIdName {
    Anilist,
    MyAnimeList,
    Trakt,
    Imdb,
    Tmdb,
    Kitsu,
    Simkl,
    LocalList,
}

enum class SimklSyncServices {
    Mal,
    AniList,
    Tmdb,
    Imdb,
    Simkl,
}

@Suppress("UNUSED_PARAMETER")
enum class SearchQuality(value: Int? = null) {
    Cam(1),
    CamRip(2),
    HdCam(3),
    Telesync(4),
    WorkPrint(5),
    Telecine(6),
    HQ(7),
    HD(8),
    HDR(9),
    BlueRay(10),
    DVD(11),
    SD(12),
    FourK(13),
    UHD(14),
    SDR(15),
    WebRip(16),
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

/**
 * Matches CloudStream 3's `com.lagradost.cloudstream3.SubtitleFile` package and constructors.
 */
data class SubtitleFile(
    var lang: String,
    var url: String,
    var headers: Map<String, String>? = null,
) {
    constructor(lang: String, url: String) : this(lang = lang, url = url, headers = null)

    val langTag: String?
        get() = lang.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }

    fun copy(lang: String = this.lang, url: String = this.url): SubtitleFile =
        SubtitleFile(lang = lang, url = url, headers = this.headers)
}

data class AudioFile(
    var lang: String,
    var url: String,
    var label: String? = null,
    var headers: Map<String, String>? = null,
)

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

data class ProvidersInfoJson(
    val name: String = "",
    val url: String = "",
    val credentials: String? = null,
)

data class SettingsJson(
    val enableAdult: Boolean = false,
)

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

interface EpisodeResponse {
    var showStatus: ShowStatus?
    var nextAiring: NextAiring?
    var seasonNames: List<SeasonData>?
    fun getLatestEpisodes(): Map<DubStatus, Int?>
    fun getTotalEpisodeIndex(episode: Int, season: Int): Int
}

interface LoadResponse {
    var name: String
    var url: String
    var apiName: String
    var type: TvType
    var posterUrl: String?
    var backgroundPosterUrl: String?
    var logoUrl: String?
    var contentRating: String?
    var uniqueUrl: String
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

    companion object {
        private const val MAL_ID_PREFIX = "mal_id"
        private const val KITSU_ID_PREFIX = "kitsu_id"
        private const val ANILIST_ID_PREFIX = "anilist_id"
        private const val SIMKL_ID_PREFIX = "simkl_id"

        fun LoadResponse.isMovie(): Boolean =
            this.type.isMovieType() || this is MovieLoadResponse

        @JvmName("addActorNames")
        fun LoadResponse.addActors(actors: List<String>?) {
            this.actors = actors?.filter { it.isNotBlank() }?.map { ActorData(Actor(it.trim())) }
        }

        @JvmName("addActors")
        fun LoadResponse.addActors(actors: List<Pair<Actor, String?>>?) {
            this.actors = actors?.map { (actor, role) -> ActorData(actor, roleString = role) }
        }

        @JvmName("addActorsRole")
        fun LoadResponse.addActors(actors: List<Pair<Actor, ActorRole?>>?) {
            this.actors = actors?.map { (actor, role) -> ActorData(actor, role = role) }
        }

        @JvmName("addActorsOnly")
        fun LoadResponse.addActors(actors: List<Actor>?) {
            this.actors = actors?.map { actor -> ActorData(actor) }
        }

        fun LoadResponse.getMalId(): String? = this.syncData[MAL_ID_PREFIX] ?: this.syncData["mal"]
        fun LoadResponse.getKitsuId(): String? = this.syncData[KITSU_ID_PREFIX] ?: this.syncData["kitsu"]
        fun LoadResponse.getAniListId(): String? = this.syncData[ANILIST_ID_PREFIX] ?: this.syncData["anilist"]
        fun LoadResponse.getImdbId(): String? = this.syncData["imdb"]
        fun LoadResponse.getTMDbId(): String? = this.syncData["tmdb"]

        fun LoadResponse.addMalId(id: Int?) {
            if (id != null && id > 0) {
                syncData[MAL_ID_PREFIX] = id.toString()
                syncData["mal"] = id.toString()
            }
        }

        fun LoadResponse.addKitsuId(id: Int?) {
            if (id != null && id > 0) {
                syncData[KITSU_ID_PREFIX] = id.toString()
                syncData["kitsu"] = id.toString()
            }
        }

        fun LoadResponse.addKitsuId(id: String?) {
            if (!id.isNullOrBlank()) {
                syncData[KITSU_ID_PREFIX] = id.trim()
                syncData["kitsu"] = id.trim()
            }
        }

        fun LoadResponse.addAniListId(id: Int?) {
            if (id != null && id > 0) {
                syncData[ANILIST_ID_PREFIX] = id.toString()
                syncData["anilist"] = id.toString()
            }
        }

        fun LoadResponse.addSimklId(id: Int?) {
            if (id != null && id > 0) {
                syncData[SIMKL_ID_PREFIX] = id.toString()
                syncData["simkl"] = id.toString()
            }
        }

        fun LoadResponse.addImdbId(id: String?) {
            if (!id.isNullOrBlank()) syncData["imdb"] = id.trim()
        }

        fun LoadResponse.addTMDbId(id: String?) {
            if (!id.isNullOrBlank()) syncData["tmdb"] = id.trim()
        }

        fun LoadResponse.addTraktId(id: String?) {
            if (!id.isNullOrBlank()) syncData["trakt"] = id.trim()
        }

        fun LoadResponse.addImdbUrl(url: String?) {
            if (url.isNullOrBlank()) return
            Regex("""tt\d+""").find(url)?.value?.let { syncData["imdb"] = it }
        }

        suspend fun LoadResponse.addTrailer(
            trailerUrl: String?,
            referer: String? = null,
            addRaw: Boolean = false,
        ) {
            if (!trailerUrl.isNullOrBlank()) {
                trailers.add(TrailerData(extractorUrl = trailerUrl, referer = referer, raw = addRaw))
            }
        }

        suspend fun LoadResponse.addTrailer(
            trailerUrls: List<String>?,
            referer: String? = null,
            addRaw: Boolean = false,
        ) {
            trailerUrls.orEmpty().forEach { url ->
                if (url.isNotBlank()) trailers.add(TrailerData(extractorUrl = url, referer = referer, raw = addRaw))
            }
        }

        fun LoadResponse.addScore(score: String?, maxValue: Int = 10) {
            this.score = Score.from(score, maxValue)
        }

        fun LoadResponse.addScore(score: Score?) {
            this.score = score
        }

        fun LoadResponse.addRating(text: String?) {
            val parsed = text.toRatingInt()
            if (parsed != null) this.rating = parsed
        }

        fun LoadResponse.addRating(value: Int?) {
            if (value != null) this.rating = value
        }

        fun LoadResponse.addDuration(input: String?) {
            val parsed = getDurationFromString(input)
            if (parsed != null && parsed > 0) this.duration = parsed
        }
    }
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
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url,
) : LoadResponse

data class TorrentLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    var magnet: String? = null,
    var torrent: String? = null,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var type: TvType = TvType.Torrent,
    override var rating: Int? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url,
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
    override var showStatus: ShowStatus? = null,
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
    override var nextAiring: NextAiring? = null,
    override var seasonNames: List<SeasonData>? = null,
    override var score: Score? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url,
) : LoadResponse, EpisodeResponse {
    override fun getLatestEpisodes(): Map<DubStatus, Int?> {
        val maxSeason = episodes.maxOfOrNull { it.season ?: Int.MIN_VALUE }.takeUnless { it == Int.MIN_VALUE }
        val max = episodes.filter { it.season == maxSeason }
            .maxOfOrNull { it.episode ?: Int.MIN_VALUE }
            .takeUnless { it == Int.MIN_VALUE }
        return mapOf(DubStatus.None to max)
    }

    override fun getTotalEpisodeIndex(episode: Int, season: Int): Int {
        val displayMap = this.seasonNames?.associate { it.season to it.displaySeason } ?: emptyMap()
        return episodes.count { ep ->
            val epSeason = displayMap[ep.season] ?: ep.season ?: Int.MIN_VALUE
            epSeason in 1 until season
        } + episode
    }
}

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
    override var showStatus: ShowStatus? = null,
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
    override var nextAiring: NextAiring? = null,
    override var seasonNames: List<SeasonData>? = null,
    override var score: Score? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url,
) : LoadResponse, EpisodeResponse {
    override fun getLatestEpisodes(): Map<DubStatus, Int?> =
        episodes.mapValues { (_, list) -> list.maxOfOrNull { it.episode ?: Int.MIN_VALUE }.takeUnless { it == Int.MIN_VALUE } }

    override fun getTotalEpisodeIndex(episode: Int, season: Int): Int {
        val displayMap = this.seasonNames?.associate { it.season to it.displaySeason } ?: emptyMap()
        val all = episodes.values.firstOrNull().orEmpty()
        return all.count { ep ->
            val epSeason = displayMap[ep.season] ?: ep.season ?: Int.MIN_VALUE
            epSeason in 1 until season
        } + episode
    }
}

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
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url,
) : LoadResponse
