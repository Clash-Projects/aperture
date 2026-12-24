package com.aperture.app.domain.model

data class EpisodeSearchMatch(
    val targetSeason: Int? = null,
    val exactEpisode: Int? = null,
    val filteredEpisodes: List<Int> = emptyList(),
)

object EpisodeQueryParser {

    private val seasonEpisodeRegex = Regex(
        """(?i)(?:s|season\s*)(\d{1,3})\s*[:x\s.-]*\s*(?:ep|episode|e|ch|chapter)\s*#?(\d{1,4})|(\d{1,3})x(\d{1,4})"""
    )
    private val seasonOnlyRegex = Regex(
        """(?i)^(?:s|season)\s*#?(\d{1,3})$"""
    )
    private val episodeOnlyRegex = Regex(
        """(?i)^(?:ep|episode|e|ch|chapter|#)?\s*(\d{1,4})$"""
    )

    fun filterEpisodes(
        query: String,
        availableSeasons: List<Int>,
        currentSeason: Int,
        totalEpisodes: Int,
        episodeTitles: Map<Int, String> = emptyMap(),
        availableEpisodes: List<Int> = emptyList(),
        episodeOverviews: Map<Int, String> = emptyMap(),
    ): EpisodeSearchMatch {
        val pool = if (availableEpisodes.isNotEmpty()) {
            availableEpisodes.distinct()
        } else {
            (1..totalEpisodes.coerceAtLeast(1)).toList()
        }
        val poolSet = pool.toHashSet()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return EpisodeSearchMatch(
                filteredEpisodes = pool,
            )
        }

        val seMatch = seasonEpisodeRegex.find(trimmed)
        if (seMatch != null) {
            val sStr = seMatch.groupValues[1].ifEmpty { seMatch.groupValues[3] }
            val eStr = seMatch.groupValues[2].ifEmpty { seMatch.groupValues[4] }
            val parsedSeason = sStr.toIntOrNull()
            val parsedEp = eStr.toIntOrNull()
            val validSeason = parsedSeason?.takeIf { it in availableSeasons }
            val exact = parsedEp?.takeIf { it in poolSet }
            val matches = if (parsedEp != null) {
                buildEpisodeList(parsedEp.toString(), pool, exact)
            } else {
                pool
            }
            return EpisodeSearchMatch(
                targetSeason = validSeason,
                exactEpisode = exact,
                filteredEpisodes = matches,
            )
        }

        val seasonOnlyMatch = seasonOnlyRegex.matchEntire(trimmed)
        if (seasonOnlyMatch != null) {
            val parsedSeason = seasonOnlyMatch.groupValues[1].toIntOrNull()
            val validSeason = parsedSeason?.takeIf { it in availableSeasons }
            if (validSeason != null) {
                return EpisodeSearchMatch(
                    targetSeason = validSeason,
                    exactEpisode = null,
                    filteredEpisodes = pool,
                )
            }
        }

        val qLower = trimmed.lowercase()
        val titleMatches = if (episodeTitles.isNotEmpty()) {
            pool.filter { ep ->
                episodeTitles[ep]?.lowercase()?.contains(qLower) == true
            }
        } else {
            emptyList()
        }
        val overviewMatches = if (episodeOverviews.isNotEmpty()) {
            pool.filter { ep ->
                ep !in titleMatches && episodeOverviews[ep]?.lowercase()?.contains(qLower) == true
            }
        } else {
            emptyList()
        }
        val textMatches = titleMatches + overviewMatches

        val epMatch = episodeOnlyRegex.find(trimmed)
        if (epMatch != null) {
            val digits = epMatch.groupValues.getOrNull(1).orEmpty()
            val num = digits.toIntOrNull()
            val exact = num?.takeIf { it in poolSet }
            val numMatches = if (digits.isNotEmpty()) buildEpisodeList(digits, pool, exact) else emptyList()
            return EpisodeSearchMatch(
                targetSeason = null,
                exactEpisode = exact,
                filteredEpisodes = (numMatches + textMatches).distinct(),
            )
        }

        // Non-numeric text query: match episode names first, then overview text, else embedded digits.
        if (textMatches.isNotEmpty()) {
            val exactTitleEp = titleMatches.firstOrNull { ep ->
                episodeTitles[ep]?.trim()?.equals(trimmed, ignoreCase = true) == true
            } ?: textMatches.firstOrNull()
            return EpisodeSearchMatch(
                targetSeason = null,
                exactEpisode = exactTitleEp,
                filteredEpisodes = textMatches,
            )
        }

        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) {
            return EpisodeSearchMatch(filteredEpisodes = emptyList())
        }

        val num = digits.toIntOrNull()
        val exact = num?.takeIf { it in poolSet }
        return EpisodeSearchMatch(
            targetSeason = null,
            exactEpisode = exact,
            filteredEpisodes = buildEpisodeList(digits, pool, exact),
        )
    }

    private fun buildEpisodeList(digits: String, pool: List<Int>, exact: Int?): List<Int> {
        val substringMatches = pool.filter { ep ->
            ep.toString().contains(digits)
        }
        return if (exact != null && exact in substringMatches) {
            listOf(exact) + substringMatches.filter { it != exact }
        } else {
            substringMatches
        }
    }
}
