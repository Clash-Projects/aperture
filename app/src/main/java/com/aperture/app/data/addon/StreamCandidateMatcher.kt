package com.aperture.app.data.addon

import kotlin.math.abs

data class StreamMatchCandidate(
    val id: String,
    val title: String,
    val type: String = "",
    val year: String = "",
    val url: String = "",
    val subjectType: Int = 0,
)

/**
 * Strict candidate verification for addon search & `mode=streams` resolution.
 *
 * Ensures auto-picked stream lookups never fall back to a wrong movie, sequel,
 * spin-off, or mismatched media type (e.g. `Coolie` for `Jailer 2`, a
 * `Black Clover` movie for `S1E1`, or `Avengers Endgame: Encore` for
 * `Avengers: Endgame` 2019).
 */
object StreamCandidateMatcher {
    private val YEAR_REGEX = Regex("""\b((?:19|20)\d{2})\b""")
    private val BRACKET_NOISE_REGEX = Regex(
        """[\[(][^\]\)]*?\b(?:hindi|english|tamil|telugu|malayalam|kannada|bengali|marathi|punjabi|dual\s*audio|sub(?:bed)?|dub(?:bed)?|eng|4k|uhd|hd|cam|ts|rip|webrip|bluray|hdr|hevc|x264|x265|dv|(?:19|20)\d{2})\b[^\]\)]*[\])]""",
        RegexOption.IGNORE_CASE,
    )
    private val BRACKET_SEASON_REGEX = Regex(
        """[\[(]\s*s\d{1,2}(?:\s*[-–—to]+\s*s?\d{1,2})?\s*[\])]""",
        RegexOption.IGNORE_CASE,
    )
    private val SEASON_RANGE_REGEX = Regex(
        """\bs0?[1-9]\d?\s*[-–—]\s*s?0?[1-9]\d?\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SEASON_TAG_REGEX = Regex(
        """\bs0?[1-9]\d?\b""",
        RegexOption.IGNORE_CASE,
    )
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""", RegexOption.IGNORE_CASE)
    private val LEADING_THE_REGEX = Regex("""^the\s+""")
    private val TRAILING_MOVIE_TAG_REGEX = Regex("""[\[(\s]movie[\])\s]?$""", RegexOption.IGNORE_CASE)
    private val URL_MOVIE_REGEX = Regex("""/(?:movie|movies|film)/""", RegexOption.IGNORE_CASE)
    private val URL_SERIES_REGEX = Regex("""/(?:series|tv|show|shows)/""", RegexOption.IGNORE_CASE)
    private val MOVIE_WORD_REGEX = Regex("""\bmovie\b""", RegexOption.IGNORE_CASE)

    fun extractYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val y = YEAR_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        return y.takeIf { it in 1900..2100 }
    }

    fun normalizeTitle(raw: String): String {
        var out = raw.replace("&", " and ")
        out = BRACKET_NOISE_REGEX.replace(out, " ")
        out = BRACKET_SEASON_REGEX.replace(out, " ")
        out = SEASON_RANGE_REGEX.replace(out, " ")
        out = SEASON_TAG_REGEX.replace(out, " ")
        out = NON_ALNUM_REGEX.replace(out.lowercase(), " ").trim()
        out = LEADING_THE_REGEX.replace(out, "")
        return out
    }

    fun normalizeType(
        rawType: String?,
        subjectType: Int = 0,
        urlOrId: String = "",
    ): String {
        when (rawType?.trim()?.lowercase().orEmpty()) {
            "movie", "film", "movies" -> return "movie"
            "series", "tv", "tv_series", "tv-series", "show", "tvshow", "tv show", "anime", "season" -> return "series"
        }
        when (subjectType) {
            1 -> return "movie"
            2, 5, 10 -> return "series"
        }
        if (urlOrId.isNotBlank()) {
            if (URL_MOVIE_REGEX.containsMatchIn(urlOrId)) return "movie"
            if (URL_SERIES_REGEX.containsMatchIn(urlOrId)) return "series"
        }
        return ""
    }

    fun pickVerifiedCandidate(
        queryTitle: String,
        targetType: String,
        targetYearRaw: String?,
        candidates: List<StreamMatchCandidate>,
    ): StreamMatchCandidate? {
        val targetNorm = normalizeTitle(queryTitle)
        if (targetNorm.isEmpty() || candidates.isEmpty()) return null
        val normalizedTargetType = if (normalizeType(targetType) == "movie") "movie" else "series"
        val targetYear = extractYear(targetYearRaw)
        val targetMentionsMovie = MOVIE_WORD_REGEX.containsMatchIn(queryTitle)

        val anyHasType = candidates.any {
            normalizeType(it.type, it.subjectType, it.url.ifBlank { it.id }).isNotEmpty()
        }

        val ranked = mutableListOf<Pair<StreamMatchCandidate, Int>>()
        for (cand in candidates) {
            if (normalizeTitle(cand.title) != targetNorm) continue
            val candType = normalizeType(cand.type, cand.subjectType, cand.url.ifBlank { cand.id })
            if (candType.isNotEmpty() && candType != normalizedTargetType) continue
            if (anyHasType && candType.isEmpty()) continue
            if (normalizedTargetType == "series" &&
                !targetMentionsMovie &&
                TRAILING_MOVIE_TAG_REGEX.containsMatchIn(cand.title)
            ) {
                continue
            }
            val candYear = extractYear(cand.year) ?: extractYear(cand.title)
            if (targetYear != null && candYear != null && abs(candYear - targetYear) > 1) continue

            val score = (if (candType == normalizedTargetType) 4 else 0) +
                when {
                    targetYear != null && candYear == targetYear -> 2
                    targetYear != null && candYear != null -> 1
                    else -> 0
                }
            ranked.add(cand to score)
        }
        return ranked.maxByOrNull { it.second }?.first
    }
}
