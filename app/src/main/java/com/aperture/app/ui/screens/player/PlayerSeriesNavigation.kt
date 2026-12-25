package com.aperture.app.ui.screens.player

import com.aperture.app.domain.model.EpisodeMetadata
import com.aperture.app.domain.model.SeasonInfo

internal object PlayerSeriesNavigation {

    fun sortSeasonKeys(keys: Iterable<Int>): List<Int> {
        val distinct = keys.distinct()
        return distinct.filter { it > 0 }.sorted() + distinct.filter { it <= 0 }.sorted()
    }

    fun sortSeasons(seasons: List<SeasonInfo>): List<SeasonInfo> {
        val byNum = LinkedHashMap<Int, SeasonInfo>()
        seasons.forEach { season ->
            val prev = byNum[season.seasonNumber]
            if (prev == null || season.totalEpisodes > prev.totalEpisodes) {
                byNum[season.seasonNumber] = season
            }
        }
        return sortSeasonKeys(byNum.keys).mapNotNull { byNum[it] }
    }

    fun mergeSeasons(
        primary: List<SeasonInfo>,
        secondary: List<SeasonInfo>,
    ): List<SeasonInfo> {
        if (primary.isEmpty()) return sortSeasons(secondary)
        if (secondary.isEmpty()) return sortSeasons(primary)
        val merged = LinkedHashMap<Int, SeasonInfo>()
        (primary + secondary).forEach { entry ->
            val existing = merged[entry.seasonNumber]
            if (existing == null) {
                merged[entry.seasonNumber] = entry
            } else {
                merged[entry.seasonNumber] = existing.copy(
                    totalEpisodes = maxOf(existing.totalEpisodes, entry.totalEpisodes),
                    resolutions = if (existing.resolutions.isNotEmpty()) existing.resolutions else entry.resolutions,
                )
            }
        }
        return sortSeasonKeys(merged.keys).mapNotNull { merged[it] }
    }

    fun mergeEpisodeMetadataBySeason(
        existing: Map<Int, Map<Int, EpisodeMetadata>>,
        incoming: Map<Int, Map<Int, EpisodeMetadata>>,
    ): Map<Int, Map<Int, EpisodeMetadata>> {
        if (incoming.isEmpty()) return existing
        if (existing.isEmpty()) return incoming
        val out = LinkedHashMap<Int, Map<Int, EpisodeMetadata>>()
        val allKeys = sortSeasonKeys(existing.keys + incoming.keys)
        for (seasonNum in allKeys) {
            val baseMap = existing[seasonNum].orEmpty()
            val extraMap = incoming[seasonNum].orEmpty()
            if (baseMap.isEmpty()) {
                out[seasonNum] = extraMap
            } else if (extraMap.isEmpty()) {
                out[seasonNum] = baseMap
            } else {
                val mergedEp = LinkedHashMap<Int, EpisodeMetadata>(baseMap)
                extraMap.forEach { (epNum, extra) ->
                    val prev = mergedEp[epNum]
                    mergedEp[epNum] = if (prev == null) {
                        extra
                    } else {
                        prev.copy(
                            title = prev.title.ifBlank { extra.title },
                            overview = prev.overview.ifBlank { extra.overview },
                            airDate = prev.airDate.ifBlank { extra.airDate },
                            durationMinutes = if (prev.durationMinutes > 0) prev.durationMinutes else extra.durationMinutes,
                            thumbnailUrl = prev.thumbnailUrl.ifBlank { extra.thumbnailUrl },
                            rating = prev.rating.ifBlank { extra.rating },
                            isFiller = prev.isFiller || extra.isFiller,
                            isRecap = prev.isRecap || extra.isRecap,
                        )
                    }
                }
                out[seasonNum] = mergedEp
            }
        }
        return out
    }

    /**
     * Resolves the ordered list of episode numbers to display for [seasonNumber].
     * Preserves offset/continuous episode numbering (e.g. episodes 25..48 in Season 2) when
     * season metadata starts above Episode 1, instead of padding phantom episodes from 1.
     */
    fun resolveSeasonEpisodeNumbers(
        seasonNumber: Int,
        totalEpisodesInSeason: Int,
        seasonMeta: Map<Int, EpisodeMetadata>,
        progressEpisodesInSeason: Set<Int> = emptySet(),
        currentSeason: Int = 0,
        currentEpisode: Int = 0,
    ): List<Int> {
        val metaKeys = seasonMeta.keys.filter { it > 0 }.sorted()
        val progressKeys = progressEpisodesInSeason.filter { it > 0 }
        val activeEp = if (seasonNumber == currentSeason && currentEpisode > 0) currentEpisode else null
        val minMeta = metaKeys.firstOrNull()
        val maxMeta = metaKeys.lastOrNull() ?: 0
        val maxProgress = progressKeys.maxOrNull() ?: 0
        val safeCount = totalEpisodesInSeason.coerceAtLeast(1)

        val usesOffsetNumbering = minMeta != null &&
            minMeta > 1 &&
            (activeEp == null || activeEp >= minMeta) &&
            progressKeys.none { it in 1 until minMeta }

        val startEp = if (usesOffsetNumbering) minMeta!! else 1
        val endEp = maxOf(
            startEp + safeCount - 1,
            maxMeta,
            maxProgress,
            activeEp ?: 0,
        )
        return (startEp..endEp).toList()
    }

    /**
     * Resolves the next playable `(season, episode)` pair after `(currentSeason, currentEpisode)`.
     * Advances within the current season while episodes remain, or rolls over to the first episode
     * of the next regular season if the current season has finished and another season exists.
     */
    fun findNextEpisodeTarget(
        currentSeason: Int,
        currentEpisode: Int,
        seasons: List<SeasonInfo>,
        totalEpisodesInSeason: Int,
        episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap(),
    ): Pair<Int, Int>? {
        if (currentSeason <= 0) return null
        val sorted = sortSeasons(seasons)
        val seasonEpCount = maxOf(
            sorted.firstOrNull { it.seasonNumber == currentSeason }?.totalEpisodes ?: 0,
            totalEpisodesInSeason,
        )
        val currentSeasonMeta = episodeMetadataBySeason[currentSeason].orEmpty()
        if (currentSeasonMeta.isNotEmpty()) {
            val seasonEpisodes = resolveSeasonEpisodeNumbers(
                seasonNumber = currentSeason,
                totalEpisodesInSeason = seasonEpCount,
                seasonMeta = currentSeasonMeta,
                currentSeason = currentSeason,
                currentEpisode = currentEpisode,
            )
            val curIdx = seasonEpisodes.indexOf(currentEpisode)
            if (curIdx >= 0 && curIdx + 1 < seasonEpisodes.size) {
                return currentSeason to seasonEpisodes[curIdx + 1]
            }
            if (curIdx < 0 && seasonEpisodes.any { it > currentEpisode }) {
                return currentSeason to seasonEpisodes.first { it > currentEpisode }
            }
        } else if (seasonEpCount <= 0 || currentEpisode < seasonEpCount) {
            return currentSeason to (currentEpisode.coerceAtLeast(0) + 1)
        }
        val regularAfter = sorted.firstOrNull { it.seasonNumber > currentSeason && it.totalEpisodes > 0 }
        return if (regularAfter != null) {
            val nextFirst = episodeMetadataBySeason[regularAfter.seasonNumber]
                ?.keys
                ?.filter { it > 0 }
                ?.minOrNull()
                ?: 1
            regularAfter.seasonNumber to nextFirst
        } else {
            null
        }
    }

    /**
     * Resolves the previous playable `(season, episode)` pair before `(currentSeason, currentEpisode)`.
     */
    fun findPreviousEpisodeTarget(
        currentSeason: Int,
        currentEpisode: Int,
        seasons: List<SeasonInfo>,
        episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap(),
    ): Pair<Int, Int>? {
        if (currentSeason <= 0) return null
        val currentSeasonMeta = episodeMetadataBySeason[currentSeason].orEmpty()
        val firstKnownInCurrent = currentSeasonMeta.keys.filter { it > 0 }.minOrNull() ?: 1
        if (currentEpisode > firstKnownInCurrent) {
            val seasonCount = seasons.firstOrNull { it.seasonNumber == currentSeason }?.totalEpisodes ?: 0
            val seasonEpisodes = if (currentSeasonMeta.isNotEmpty()) {
                resolveSeasonEpisodeNumbers(
                    seasonNumber = currentSeason,
                    totalEpisodesInSeason = seasonCount,
                    seasonMeta = currentSeasonMeta,
                    currentSeason = currentSeason,
                    currentEpisode = currentEpisode,
                )
            } else {
                emptyList()
            }
            val curIdx = seasonEpisodes.indexOf(currentEpisode)
            if (curIdx > 0) {
                return currentSeason to seasonEpisodes[curIdx - 1]
            }
            return currentSeason to (currentEpisode - 1)
        }
        val sorted = sortSeasons(seasons)
        val prevSeason = sorted
            .filter { it.seasonNumber in 1 until currentSeason && it.totalEpisodes > 0 }
            .maxByOrNull { it.seasonNumber }
        return if (prevSeason != null) {
            val prevMeta = episodeMetadataBySeason[prevSeason.seasonNumber].orEmpty()
            val prevEpisodes = if (prevMeta.isNotEmpty()) {
                resolveSeasonEpisodeNumbers(
                    seasonNumber = prevSeason.seasonNumber,
                    totalEpisodesInSeason = prevSeason.totalEpisodes,
                    seasonMeta = prevMeta,
                )
            } else {
                emptyList()
            }
            val lastEp = prevEpisodes.lastOrNull() ?: prevSeason.totalEpisodes.coerceAtLeast(1)
            prevSeason.seasonNumber to lastEp
        } else {
            null
        }
    }

    fun formatSeasonLabel(seasonNumber: Int): String = when {
        seasonNumber == 0 -> "Specials"
        seasonNumber < 0 -> "Extra"
        else -> "Season $seasonNumber"
    }

    fun decodeJsDetailPath(detailPath: String): Triple<String, String, String>? {
        if (!detailPath.startsWith("js::")) return null
        val rest = detailPath.removePrefix("js::")
        val firstSep = rest.indexOf("::")
        if (firstSep <= 0) return null
        val addonId = rest.substring(0, firstSep)
        val afterAddon = rest.substring(firstSep + 2)
        val secondSep = afterAddon.indexOf("::")
        if (secondSep <= 0) return null
        val providerId = afterAddon.substring(0, secondSep)
        val rawUrl = afterAddon.substring(secondSep + 2)
        if (rawUrl.isBlank()) return null
        return Triple(addonId, providerId, rawUrl)
    }

    /**
     * Resolves the best poster/thumbnail URL for an episode row, preferring the episode's own
     * thumbnail and falling back to the series poster or backdrop so episodes always display artwork.
     */
    fun resolveEpisodePosterUrl(
        metadata: EpisodeMetadata?,
        seriesPosterUrl: String,
        seriesBackdropUrl: String,
    ): String {
        val epThumb = metadata?.thumbnailUrl?.trim().orEmpty()
        if (epThumb.isNotBlank()) return epThumb
        val poster = seriesPosterUrl.trim()
        if (poster.isNotBlank()) return poster
        return seriesBackdropUrl.trim()
    }

    /**
     * Filters episode numbers against a search query matching episode number, shorthand tags
     * (e.g. "E12", "S2E12", "Episode 12"), title, or overview.
     */
    fun filterEpisodes(
        episodeNumbers: List<Int>,
        seasonMeta: Map<Int, EpisodeMetadata>,
        query: String,
        seasonNumber: Int = 1,
    ): List<Int> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return episodeNumbers
        val lower = trimmed.lowercase()
        val compact = lower.replace(Regex("""\s+"""), "")
        return episodeNumbers.filter { epNum ->
            val epStr = epNum.toString()
            val meta = seasonMeta[epNum]
            val numberMatch = epStr.contains(lower) ||
                "e$epStr" == compact ||
                "ep$epStr" == compact ||
                "episode$epStr" == compact ||
                "s${seasonNumber}e$epStr" == compact ||
                "e$epStr".contains(compact) ||
                "s${seasonNumber}e$epStr".contains(compact)
            if (numberMatch) return@filter true
            val titleMatch = meta?.title?.contains(trimmed, ignoreCase = true) == true
            val overviewMatch = meta?.overview?.contains(trimmed, ignoreCase = true) == true
            titleMatch || overviewMatch
        }
    }
}
