package com.lagradost.cloudstream3.metaproviders

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.Actor
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addImdbId
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.ProviderType
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addDate
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.runAllAsync
import com.lagradost.cloudstream3.toNewSearchResponseList
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TmdbLink(
    @JsonProperty("imdbID") @SerialName("imdbID") val imdbID: String?,
    @JsonProperty("tmdbID") @SerialName("tmdbID") val tmdbID: Int?,
    @JsonProperty("episode") @SerialName("episode") val episode: Int?,
    @JsonProperty("season") @SerialName("season") val season: Int?,
    @JsonProperty("movieName") @SerialName("movieName") val movieName: String? = null,
)

/**
 * Compatibility base class for extensions extending `TmdbProvider`.
 * Intentionally ships without an embedded third-party API key; subclasses or runtime config
 * may provide [tmdbApiKey].
 */
open class TmdbProvider : MainAPI() {
    open val includeAdult = false
    open val useMetaLoadResponse = false
    open val apiName = "TMDB"
    open val disableSeasonZero = true

    override var hasMainPage = true
    override var providerType = ProviderType.MetaProvider

    open val tmdbApiKey: String = ""
    private val tmdbApiUrl = "https://api.themoviedb.org/3"

    @Serializable
    data class TmdbIds(
        @JsonProperty("imdb_id") @SerialName("imdb_id") val imdbId: String? = null,
        @JsonProperty("tvdb_id") @SerialName("tvdb_id") val tvdbId: Int? = null,
    )

    @Serializable
    data class TmdbGenre(
        @JsonProperty("id") @SerialName("id") val id: Int? = null,
        @JsonProperty("name") @SerialName("name") val name: String? = null,
    )

    @Serializable
    data class TmdbCastMember(
        @JsonProperty("name") @SerialName("name") val name: String? = null,
        @JsonProperty("character") @SerialName("character") val character: String? = null,
        @JsonProperty("profile_path") @SerialName("profile_path") val profilePath: String? = null,
    )

    @Serializable
    data class TmdbCredits(
        @JsonProperty("cast") @SerialName("cast") val cast: List<TmdbCastMember>? = null,
    )

    @Serializable
    data class TmdbVideo(
        @JsonProperty("key") @SerialName("key") val key: String? = null,
        @JsonProperty("site") @SerialName("site") val site: String? = null,
        @JsonProperty("type") @SerialName("type") val type: String? = null,
    )

    @Serializable
    data class TmdbVideos(
        @JsonProperty("results") @SerialName("results") val results: List<TmdbVideo>? = null,
    )

    @Serializable
    data class TmdbSearchResult(
        @JsonProperty("id") @SerialName("id") val id: Int? = null,
        @JsonProperty("title") @SerialName("title") val title: String? = null,
        @JsonProperty("original_title") @SerialName("original_title") val originalTitle: String? = null,
        @JsonProperty("name") @SerialName("name") val name: String? = null,
        @JsonProperty("original_name") @SerialName("original_name") val originalName: String? = null,
        @JsonProperty("poster_path") @SerialName("poster_path") val posterPath: String? = null,
        @JsonProperty("vote_average") @SerialName("vote_average") val voteAverage: Double? = null,
        @JsonProperty("release_date") @SerialName("release_date") val releaseDate: String? = null,
        @JsonProperty("first_air_date") @SerialName("first_air_date") val firstAirDate: String? = null,
        @JsonProperty("media_type") @SerialName("media_type") val mediaType: String? = null,
    ) {
        @get:JsonIgnore val isTv get() = name != null || mediaType == "tv"
        @get:JsonIgnore val displayTitle get() = title ?: originalTitle ?: name ?: originalName ?: ""
        @get:JsonIgnore val year get() = (releaseDate ?: firstAirDate)?.take(4)?.toIntOrNull()
    }

    @Serializable
    data class TmdbPageResult(
        @JsonProperty("results") @SerialName("results") val results: List<TmdbSearchResult>? = null,
        @JsonProperty("total_pages") @SerialName("total_pages") val totalPages: Int? = null,
        @JsonProperty("total_results") @SerialName("total_results") val totalResults: Int? = null,
    )

    @Serializable
    data class TmdbMultiResult(
        @JsonProperty("results") @SerialName("results") val results: List<TmdbSearchResult>? = null,
    )

    @Serializable
    data class TmdbEpisode(
        @JsonProperty("id") @SerialName("id") val id: Int? = null,
        @JsonProperty("name") @SerialName("name") val name: String? = null,
        @JsonProperty("overview") @SerialName("overview") val overview: String? = null,
        @JsonProperty("episode_number") @SerialName("episode_number") val episodeNumber: Int? = null,
        @JsonProperty("season_number") @SerialName("season_number") val seasonNumber: Int? = null,
        @JsonProperty("still_path") @SerialName("still_path") val stillPath: String? = null,
        @JsonProperty("air_date") @SerialName("air_date") val airDate: String? = null,
        @JsonProperty("vote_average") @SerialName("vote_average") val voteAverage: Double? = null,
        @JsonProperty("external_ids") @SerialName("external_ids") val externalIds: TmdbIds? = null,
    )

    @Serializable
    data class TmdbSeasonDetail(
        @JsonProperty("season_number") @SerialName("season_number") val seasonNumber: Int? = null,
        @JsonProperty("episodes") @SerialName("episodes") val episodes: List<TmdbEpisode>? = null,
    )

    @Serializable
    data class TmdbSeasonSummary(
        @JsonProperty("season_number") @SerialName("season_number") val seasonNumber: Int? = null,
        @JsonProperty("episode_count") @SerialName("episode_count") val episodeCount: Int? = null,
    )

    @Serializable
    data class TmdbContentRating(
        @JsonProperty("iso_3166_1") @SerialName("iso_3166_1") val country: String? = null,
        @JsonProperty("rating") @SerialName("rating") val rating: String? = null,
    )

    @Serializable
    data class TmdbContentRatings(
        @JsonProperty("results") @SerialName("results") val results: List<TmdbContentRating>? = null,
    )

    @Serializable
    data class TmdbReleaseDateEntry(
        @JsonProperty("certification") @SerialName("certification") val certification: String? = null,
        @JsonProperty("type") @SerialName("type") val type: Int? = null,
    )

    @Serializable
    data class TmdbReleaseDateResult(
        @JsonProperty("iso_3166_1") @SerialName("iso_3166_1") val country: String? = null,
        @JsonProperty("release_dates") @SerialName("release_dates") val releaseDates: List<TmdbReleaseDateEntry>? = null,
    )

    @Serializable
    data class TmdbReleaseDates(
        @JsonProperty("results") @SerialName("results") val results: List<TmdbReleaseDateResult>? = null,
    )

    @Serializable
    data class TmdbTvDetail(
        @JsonProperty("id") @SerialName("id") val id: Int? = null,
        @JsonProperty("name") @SerialName("name") val name: String? = null,
        @JsonProperty("original_name") @SerialName("original_name") val originalName: String? = null,
        @JsonProperty("overview") @SerialName("overview") val overview: String? = null,
        @JsonProperty("poster_path") @SerialName("poster_path") val posterPath: String? = null,
        @JsonProperty("first_air_date") @SerialName("first_air_date") val firstAirDate: String? = null,
        @JsonProperty("vote_average") @SerialName("vote_average") val voteAverage: Double? = null,
        @JsonProperty("genres") @SerialName("genres") val genres: List<TmdbGenre>? = null,
        @JsonProperty("episode_run_time") @SerialName("episode_run_time") val episodeRunTime: List<Int>? = null,
        @JsonProperty("seasons") @SerialName("seasons") val seasons: List<TmdbSeasonSummary>? = null,
        @JsonProperty("external_ids") @SerialName("external_ids") val externalIds: TmdbIds? = null,
        @JsonProperty("videos") @SerialName("videos") val videos: TmdbVideos? = null,
        @JsonProperty("credits") @SerialName("credits") val credits: TmdbCredits? = null,
        @JsonProperty("recommendations") @SerialName("recommendations") val recommendations: TmdbPageResult? = null,
        @JsonProperty("similar") @SerialName("similar") val similar: TmdbPageResult? = null,
        @JsonProperty("content_ratings") @SerialName("content_ratings") val contentRatings: TmdbContentRatings? = null,
    ) {
        @get:JsonIgnore val displayTitle get() = name ?: originalName ?: ""
        @get:JsonIgnore val year get() = firstAirDate?.take(4)?.toIntOrNull()
    }

    @Serializable
    data class TmdbMovieDetail(
        @JsonProperty("id") @SerialName("id") val id: Int? = null,
        @JsonProperty("title") @SerialName("title") val title: String? = null,
        @JsonProperty("original_title") @SerialName("original_title") val originalTitle: String? = null,
        @JsonProperty("overview") @SerialName("overview") val overview: String? = null,
        @JsonProperty("poster_path") @SerialName("poster_path") val posterPath: String? = null,
        @JsonProperty("release_date") @SerialName("release_date") val releaseDate: String? = null,
        @JsonProperty("vote_average") @SerialName("vote_average") val voteAverage: Double? = null,
        @JsonProperty("genres") @SerialName("genres") val genres: List<TmdbGenre>? = null,
        @JsonProperty("runtime") @SerialName("runtime") val runtime: Int? = null,
        @JsonProperty("imdb_id") @SerialName("imdb_id") val imdbId: String? = null,
        @JsonProperty("external_ids") @SerialName("external_ids") val externalIds: TmdbIds? = null,
        @JsonProperty("videos") @SerialName("videos") val videos: TmdbVideos? = null,
        @JsonProperty("credits") @SerialName("credits") val credits: TmdbCredits? = null,
        @JsonProperty("recommendations") @SerialName("recommendations") val recommendations: TmdbPageResult? = null,
        @JsonProperty("similar") @SerialName("similar") val similar: TmdbPageResult? = null,
        @JsonProperty("release_dates") @SerialName("release_dates") val releaseDates: TmdbReleaseDates? = null,
    ) {
        @get:JsonIgnore val displayTitle get() = title ?: originalTitle ?: ""
        @get:JsonIgnore val year get() = releaseDate?.take(4)?.toIntOrNull()
    }

    private fun getImageUrl(link: String?): String? =
        link?.let { if (it.startsWith("/")) "https://image.tmdb.org/t/p/w500$it" else it }

    private fun getUrl(id: Int?, tvShow: Boolean): String =
        if (tvShow) "https://www.themoviedb.org/tv/${id ?: -1}"
        else "https://www.themoviedb.org/movie/${id ?: -1}"

    private suspend fun getApi(path: String, extraParams: Map<String, String> = emptyMap()): String {
        val key = tmdbApiKey.trim()
        if (key.isEmpty()) throw ErrorLoadingException("TMDB API key is not configured for $name.")
        val params = buildMap {
            put("api_key", key)
            putAll(extraParams)
        }
        return app.get(url = "$tmdbApiUrl$path", params = params).text
    }

    private fun TmdbSearchResult.toSearchResponse() = if (isTv) {
        newTvSeriesSearchResponse(displayTitle, getUrl(id, true), TvType.TvSeries, fix = false) {
            this.id = this@toSearchResponse.id
            this.posterUrl = getImageUrl(posterPath)
            this.score = Score.from10(voteAverage)
            this.year = this@toSearchResponse.year
        }
    } else {
        newMovieSearchResponse(displayTitle, getUrl(id, false), TvType.Movie, fix = false) {
            this.id = this@toSearchResponse.id
            this.posterUrl = getImageUrl(posterPath)
            this.score = Score.from10(voteAverage)
            this.year = this@toSearchResponse.year
        }
    }

    private fun List<TmdbCastMember?>?.toActors(): List<Pair<Actor, String?>>? =
        this?.mapNotNull {
            it ?: return@mapNotNull null
            Pair(Actor(it.name ?: return@mapNotNull null, getImageUrl(it.profilePath)), it.character)
        }

    private fun TmdbVideos?.toTrailers(): List<String>? =
        this?.results
            ?.filter { it.type !in setOf("Opening Credits", "Featurette") }
            ?.sortedBy { it.type }
            ?.mapNotNull {
                if (it.site?.trim()?.lowercase() == "youtube" && !it.key.isNullOrBlank()) {
                    "https://www.youtube.com/watch?v=${it.key}"
                } else null
            }

    open suspend fun fetchContentRating(id: Int?, country: String): String? {
        id ?: return null
        val tvRating = parseJson<TmdbContentRatings>(getApi("/tv/$id/content_ratings"))
            .results?.firstOrNull { it.country == country }?.rating
        if (tvRating != null) return tvRating
        return parseJson<TmdbReleaseDates>(getApi("/movie/$id/release_dates"))
            .results?.firstOrNull { it.country == country }
            ?.releaseDates?.firstOrNull { !it.certification.isNullOrBlank() }
            ?.certification
    }

    private suspend fun TmdbTvDetail.toLoadResponse(): TvSeriesLoadResponse {
        val episodes = mutableListOf<Episode>()
        val validSeasons = seasons?.filter { !disableSeasonZero || (it.seasonNumber ?: 0) != 0 }.orEmpty()
        for (season in validSeasons) {
            val seasonNum = season.seasonNumber ?: continue
            val fullSeason = parseJson<TmdbSeasonDetail>(
                getApi("/tv/$id/season/$seasonNum", mapOf("append_to_response" to "external_ids")),
            )
            fullSeason.episodes?.forEach { ep ->
                episodes += newEpisode(
                    TmdbLink(
                        ep.externalIds?.imdbId ?: externalIds?.imdbId,
                        id,
                        ep.episodeNumber,
                        ep.seasonNumber,
                        displayTitle,
                    ).toJson(),
                ) {
                    this.name = ep.name
                    this.season = ep.seasonNumber
                    this.episode = ep.episodeNumber
                    this.score = Score.from10(ep.voteAverage)
                    this.description = ep.overview
                    this.posterUrl = getImageUrl(ep.stillPath)
                    this.addDate(ep.airDate)
                }
            }
        }
        return newTvSeriesLoadResponse(displayTitle, getUrl(id, true), TvType.TvSeries, episodes) {
            posterUrl = getImageUrl(posterPath)
            this.year = this@toLoadResponse.year
            plot = overview
            addImdbId(externalIds?.imdbId)
            tags = genres?.mapNotNull { it.name }
            duration = episodeRunTime?.takeIf { it.isNotEmpty() }?.average()?.toInt()
            score = Score.from10(voteAverage)
            addTrailer(videos.toTrailers())
            recommendations = (this@toLoadResponse.recommendations ?: this@toLoadResponse.similar)
                ?.results?.map { it.toSearchResponse() }
            addActors(credits?.cast?.toList().toActors())
            contentRating = contentRatings?.results?.firstOrNull { it.country == "US" }?.rating
                ?: fetchContentRating(id, "US")
        }
    }

    private suspend fun TmdbMovieDetail.toLoadResponse(): MovieLoadResponse =
        newMovieLoadResponse(
            displayTitle,
            getUrl(id, false),
            TvType.Movie,
            TmdbLink(imdbId ?: externalIds?.imdbId, id, null, null, displayTitle).toJson(),
        ) {
            posterUrl = getImageUrl(posterPath)
            this.year = this@toLoadResponse.year
            plot = overview
            addImdbId(imdbId ?: externalIds?.imdbId)
            tags = genres?.mapNotNull { it.name }
            duration = runtime
            score = Score.from10(voteAverage)
            addTrailer(videos.toTrailers())
            recommendations = (this@toLoadResponse.recommendations ?: this@toLoadResponse.similar)
                ?.results?.map { it.toSearchResponse() }
            addActors(credits?.cast?.toList().toActors())
            contentRating = releaseDates?.results
                ?.firstOrNull { it.country == "US" }
                ?.releaseDates?.firstOrNull { !it.certification.isNullOrBlank() }
                ?.certification
        }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        var discoverMovies: List<MovieSearchResponse> = emptyList()
        var discoverSeries: List<TvSeriesSearchResponse> = emptyList()
        var topMovies: List<MovieSearchResponse> = emptyList()
        var topSeries: List<TvSeriesSearchResponse> = emptyList()
        runAllAsync(
            {
                discoverMovies = parseJson<TmdbPageResult>(
                    getApi("/discover/movie", mapOf("page" to "$page")),
                ).results?.mapNotNull { it.toSearchResponse() as? MovieSearchResponse }.orEmpty()
            },
            {
                discoverSeries = parseJson<TmdbPageResult>(
                    getApi("/discover/tv", mapOf("page" to "$page")),
                ).results?.mapNotNull { it.toSearchResponse() as? TvSeriesSearchResponse }.orEmpty()
            },
            {
                topMovies = parseJson<TmdbPageResult>(
                    getApi("/movie/top_rated", mapOf("page" to "$page", "language" to "en-US", "region" to "US")),
                ).results?.mapNotNull { it.toSearchResponse() as? MovieSearchResponse }.orEmpty()
            },
            {
                topSeries = parseJson<TmdbPageResult>(
                    getApi("/tv/top_rated", mapOf("page" to "$page", "language" to "en-US")),
                ).results?.mapNotNull { it.toSearchResponse() as? TvSeriesSearchResponse }.orEmpty()
            },
        )
        return newHomePageResponse(
            listOf(
                HomePageList("Popular Movies", discoverMovies),
                HomePageList("Popular Series", discoverSeries),
                HomePageList("Top Movies", topMovies),
                HomePageList("Top Series", topSeries),
            ),
        )
    }

    open fun loadFromImdb(imdb: String, seasons: List<TmdbSeasonSummary>): LoadResponse? = null
    open fun loadFromTmdb(tmdbId: Int, seasons: List<TmdbSeasonSummary>): LoadResponse? = null
    open fun loadFromImdb(imdb: String): LoadResponse? = null
    open fun loadFromTmdb(tmdbId: Int): LoadResponse? = null

    override suspend fun load(url: String): LoadResponse? {
        val found = Regex("""themoviedb\.org/(.*)/(\d+)""").find(url)
        val isTvSeries = found?.groupValues?.getOrNull(1).equals("tv", ignoreCase = true)
        val id = found?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: throw ErrorLoadingException("No id found")
        return if (useMetaLoadResponse) {
            if (isTvSeries) {
                parseJson<TmdbTvDetail>(
                    getApi("/tv/$id", mapOf("language" to "en-US", "append_to_response" to "external_ids,videos,credits,recommendations,similar,content_ratings")),
                ).toLoadResponse()
            } else {
                parseJson<TmdbMovieDetail>(
                    getApi("/movie/$id", mapOf("language" to "en-US", "append_to_response" to "external_ids,videos,credits,recommendations,similar,release_dates")),
                ).toLoadResponse()
            }
        } else {
            loadFromTmdb(id)?.let { return it }
            if (isTvSeries) {
                val imdbId = parseJson<TmdbIds>(getApi("/tv/$id/external_ids")).imdbId
                if (imdbId != null) loadFromImdb(imdbId)?.let { return it }
                val seasons = parseJson<TmdbTvDetail>(getApi("/tv/$id")).seasons.orEmpty()
                if (imdbId != null) loadFromImdb(imdbId, seasons) ?: loadFromTmdb(id, seasons)
                else loadFromTmdb(id, seasons)
            } else {
                val imdbId = parseJson<TmdbMovieDetail>(getApi("/movie/$id")).imdbId
                if (imdbId != null) loadFromImdb(imdbId) else null
            }
        }
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? =
        parseJson<TmdbMultiResult>(
            getApi(
                "/search/multi",
                mapOf("query" to query, "page" to "$page", "language" to "en-US", "include_adult" to "$includeAdult"),
            ),
        ).results?.mapNotNull {
            if (it.mediaType == "person") null else it.toSearchResponse()
        }?.toNewSearchResponseList()
}
