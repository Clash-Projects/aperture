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
    Documentary,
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
    Video,
}

fun TvType.isMovieType(): Boolean = when (this) {
    TvType.Movie, TvType.AnimeMovie, TvType.Documentary, TvType.Documentaries,
    TvType.Torrent, TvType.Live, TvType.Others, TvType.Video -> true
    else -> false
}

fun TvType.isAudioType(): Boolean = when (this) {
    TvType.Audio, TvType.AudioBook, TvType.Music, TvType.Podcast -> true
    else -> false
}

fun TvType.isLiveStream(): Boolean = this == TvType.Live

fun TvType.isAnimeOp(): Boolean = this == TvType.Anime || this == TvType.OVA

fun TvType.getFolderPrefix(): String = when (this) {
    TvType.Anime -> "Anime"
    TvType.AnimeMovie -> "Movies"
    TvType.AsianDrama -> "AsianDramas"
    TvType.Audio -> "Audio"
    TvType.AudioBook -> "AudioBooks"
    TvType.Cartoon -> "Cartoons"
    TvType.CustomMedia -> "Media"
    TvType.Documentary, TvType.Documentaries -> "Documentaries"
    TvType.Live -> "LiveStreams"
    TvType.Movie -> "Movies"
    TvType.Music -> "Music"
    TvType.NSFW -> "NSFW"
    TvType.OVA -> "OVAs"
    TvType.Others -> "Others"
    TvType.Podcast -> "Podcasts"
    TvType.Torrent -> "Torrents"
    TvType.TvSeries -> "TvSeries"
    TvType.Video -> "Videos"
}

enum class AutoDownloadMode(val value: Int) {
    Disable(0),
    FilterByLang(1),
    All(2),
    NsfwOnly(3);

    companion object {
        infix fun getEnum(value: Int): AutoDownloadMode? =
            entries.firstOrNull { it.value == value }
    }
}

interface IDownloadableMinimum {
    val url: String
    val referer: String
    val headers: Map<String, String>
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

enum class SimklSyncServices(val originalName: String) {
    Mal("mal"),
    AniList("anilist"),
    Tmdb("tmdb"),
    Imdb("imdb"),
    Simkl("simkl"),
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

class Score(private val data: Int) {
    val value: Double get() = toDouble(10)

    override fun hashCode(): Int = data.hashCode()
    override fun equals(other: Any?): Boolean = other is Score && this.data == other.data

    fun toOld(): Int = toInt(10000)
    fun toByte(maxScore: Int): Byte = toLong(maxScore).toByte()
    fun toInt(maxScore: Int = 10): Int = toLong(maxScore).toInt()
    fun toLong(maxScore: Int = 10): Long = (data.toLong() * maxScore.toLong()) / MAX.toLong()
    fun toFloat(maxScore: Int = 10): Float = (data.toDouble() * maxScore.toDouble() / MAX.toDouble()).toFloat()
    fun toDouble(maxScore: Int = 10): Double = (data.toDouble() * maxScore.toDouble()) / MAX.toDouble()

    fun toDouble(): Double = toDouble(10)
    fun toInt(): Int = toInt(10)

    override fun toString(): String = toString(10)

    fun toString(
        maxScore: Int = 10,
        decimals: Int = 1,
        removeTrailingZeros: Boolean = true,
    ): String {
        val raw = toDouble(maxScore)
        val formatted = "%.${decimals.coerceIn(0, 6)}f".format(Locale.US, raw)
        return if (removeTrailingZeros && formatted.contains('.')) {
            formatted.trimEnd('0').trimEnd('.')
        } else {
            formatted
        }
    }

    fun toStringNull(
        maxScore: Int = 10,
        decimals: Int = 1,
        minValue: Int = 0,
        removeTrailingZeros: Boolean = true,
    ): String? {
        if (data <= minValue) return null
        return toString(maxScore, decimals, removeTrailingZeros)
    }

    companion object {
        const val MAX: Int = 1000_000_000
        const val MIN: Int = 0
        const val MAX_ZEROS: Int = 9

        fun fromOld(value: Int?): Score? = from(value, 10000)

        fun from(value: Int?, maxScore: Int): Score? {
            value ?: return null
            if (maxScore <= 0) return null
            val scaled = ((value.toLong() * MAX.toLong()) / maxScore.toLong()).coerceIn(MIN.toLong(), MAX.toLong())
            return Score(scaled.toInt())
        }

        fun from(value: Double?, maxScore: Int): Score? {
            value ?: return null
            if (maxScore <= 0 || value.isNaN()) return null
            val scaled = ((value * MAX.toDouble()) / maxScore.toDouble()).toLong().coerceIn(MIN.toLong(), MAX.toLong())
            return Score(scaled.toInt())
        }

        fun from(value: Float?, maxScore: Int): Score? = from(value?.toDouble(), maxScore)

        fun from(value: String?, maxScore: Int): Score? =
            from(value?.trim()?.replace(',', '.')?.toDoubleOrNull(), maxScore)

        fun from5(value: Int?): Score? = from(value, 5)
        fun from10(value: Int?): Score? = from(value, 10)
        fun from100(value: Int?): Score? = from(value, 100)

        fun from5(value: Double?): Score? = from(value, 5)
        fun from10(value: Double?): Score? = from(value, 10)
        fun from100(value: Double?): Score? = from(value, 100)

        fun from5(value: Float?): Score? = from(value, 5)
        fun from10(value: Float?): Score? = from(value, 10)
        fun from100(value: Float?): Score? = from(value, 100)

        fun from5(value: String?): Score? = from(value, 5)
        fun from10(value: String?): Score? = from(value, 10)
        fun from100(value: String?): Score? = from(value, 100)

        // Backwards compat overloads for Number callers
        fun from10(score: Number?): Score? = from(score?.toDouble(), 10)
        fun from100(score: Number?): Score? = from(score?.toDouble(), 100)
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
        const val malIdPrefix = "mal_id"
        const val kitsuIdPrefix = "kitsu_id"
        const val aniListIdPrefix = "anilist_id"
        const val simklIdPrefix = "simkl_id"
        private const val MAL_ID_PREFIX = malIdPrefix
        private const val KITSU_ID_PREFIX = kitsuIdPrefix
        private const val ANILIST_ID_PREFIX = aniListIdPrefix
        private const val SIMKL_ID_PREFIX = simklIdPrefix

        var isTrailersEnabled: Boolean = true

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
