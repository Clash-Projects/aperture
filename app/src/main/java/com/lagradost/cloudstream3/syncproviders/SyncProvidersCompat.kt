package com.lagradost.cloudstream3.syncproviders

/**
 * Isolated compatibility stubs for CloudStream's `syncproviders` package.
 * Never exposes Aperture's real Trakt, SIMKL, MDBList, or AniList accounts/tokens to extensions.
 */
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

data class AuthUser(
    val id: Int = 0,
    val name: String = "",
    val profilePicture: String? = null,
)

interface SyncAPI {
    val name: String
    val idPrefix: String
    val mainUrl: String

    data class LibraryList(
        val name: String = "",
        val items: List<LibraryMetadata> = emptyList(),
    )

    data class LibraryMetadata(
        val title: String = "",
        val url: String = "",
        val posterUrl: String? = null,
        val rating: Int? = null,
    )
}

class SyncRepo(val repo: SyncAPI? = null) {
    val idPrefix: String get() = repo?.idPrefix.orEmpty()
    val name: String get() = repo?.name.orEmpty()
    fun authUser(): AuthUser? = null
}

open class AccountManager(val defIndex: Int = 0) {
    fun authUser(): AuthUser? = null
    fun loginInfo(): AuthUser? = null

    companion object {
        val malApi: SyncAPI? = null
        val aniListApi: SyncAPI? = null
        val simklApi: SyncAPI? = null
        val oAuth2Apis: List<SyncAPI> = emptyList()
        val syncApis: List<SyncRepo> = emptyList()
        val traktApi: SyncAPI? = null
    }
}
