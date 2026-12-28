package com.lagradost.cloudstream3.metaproviders

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SyncIdName
import com.lagradost.cloudstream3.mvvm.safeAsync

object SyncRedirector {
    private val syncIds = listOf(
        SyncIdName.MyAnimeList to Regex("""myanimelist\.net/anime/(\d+)"""),
        SyncIdName.Anilist to Regex("""anilist\.co/anime/(\d+)"""),
    )

    suspend fun redirect(
        url: String,
        providerApi: MainAPI,
    ): String = syncIds.firstNotNullOfOrNull { (syncName, syncRegex) ->
        if (providerApi.supportedSyncNames.contains(syncName)) {
            syncRegex.find(url)?.value?.let { matched ->
                safeAsync { providerApi.getLoadUrl(syncName, matched) }
            }
        } else null
    } ?: url
}
