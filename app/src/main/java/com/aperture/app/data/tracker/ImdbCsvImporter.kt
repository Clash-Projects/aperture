package com.aperture.app.data.tracker

import android.content.Context
import android.net.Uri
import com.aperture.app.data.local.LibraryItemEntity
import com.aperture.app.data.cloud.ActiveProfileStore
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.domain.model.MediaCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ImdbCsvEntry(
    val imdbId: String,
    val title: String,
    val year: String,
    val category: MediaCategory,
    val genresCsv: String,
    val rating: String,
)

data class ImdbImportSummary(
    val importedCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
)

/**
 * Imports standard IMDb Watchlist / Ratings CSV exports directly into Aperture's Library
 * without requiring paid enterprise API keys or scraping/bypassing anti-bot protections.
 */
@Singleton
class ImdbCsvImporter @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val activeProfileStore: ActiveProfileStore,
) {
    suspend fun importFromUri(context: Context, uri: Uri): Result<ImdbImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("Could not open the selected CSV file.")

                val entries = parseCsv(raw)
                if (entries.isEmpty()) {
                    throw IllegalArgumentException("No valid IMDb titles (tt...) found in this CSV file.")
                }

                val profileKey = activeProfileStore.currentKey()
                val existingById = libraryRepository.getAllLibraryItemsForProfile(profileKey)
                    .associateBy { it.subjectId }
                val now = System.currentTimeMillis()
                val entities = entries.mapIndexed { idx, entry ->
                    val existing = existingById[entry.imdbId]
                    LibraryItemEntity(
                        subjectId = entry.imdbId,
                        detailPath = existing?.detailPath?.ifBlank { entry.imdbId } ?: entry.imdbId,
                        title = existing?.title?.ifBlank { entry.title } ?: entry.title,
                        posterUrl = existing?.posterUrl.orEmpty(),
                        backdropUrl = existing?.backdropUrl.orEmpty(),
                        releaseYear = existing?.releaseYear?.ifBlank { entry.year } ?: entry.year,
                        rating = existing?.rating?.ifBlank { entry.rating } ?: entry.rating,
                        categoryValue = existing?.categoryValue ?: entry.category.subjectTypeValue,
                        genresCsv = existing?.genresCsv?.ifBlank { entry.genresCsv } ?: entry.genresCsv,
                        inWatchlist = true,
                        isFavorite = existing?.isFavorite ?: false,
                        addedAtMs = existing?.addedAtMs ?: (now - idx),
                        profileId = profileKey,
                    )
                }
                libraryRepository.restoreLibraryItems(entities)
                val movies = entries.count { it.category == MediaCategory.MOVIE }
                val series = entries.count { it.category == MediaCategory.TV_SERIES }
                ImdbImportSummary(
                    importedCount = entities.size,
                    movieCount = movies,
                    seriesCount = series,
                )
            }
        }

    companion object {
        private val IMDB_ID_REGEX = Regex("^tt\\d{4,}$", RegexOption.IGNORE_CASE)

        fun parseCsv(rawCsv: String): List<ImdbCsvEntry> {
            val cleaned = rawCsv.removePrefix("\uFEFF")
            val rows = parseRfc4180Rows(cleaned)
            if (rows.size < 2) return emptyList()

            val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }
            val idIdx = headers.indexOfFirst { it == "const" || it == "imdb id" || it == "imdbid" }
            val titleIdx = headers.indexOfFirst { it == "title" || it == "original title" }
            val yearIdx = headers.indexOfFirst { it == "year" }
            val typeIdx = headers.indexOfFirst { it == "title type" || it == "type" }
            val genresIdx = headers.indexOfFirst { it == "genres" }
            val ratingIdx = headers.indexOfFirst { it == "imdb rating" || it == "rating" }
            val userRatingIdx = headers.indexOfFirst { it == "your rating" }

            if (idIdx < 0 || titleIdx < 0) return emptyList()

            val out = ArrayList<ImdbCsvEntry>()
            val seen = HashSet<String>()
            for (i in 1 until rows.size) {
                val cols = rows[i]
                val imdbId = cols.getOrNull(idIdx)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
                if (!IMDB_ID_REGEX.matches(imdbId) || title.isBlank() || !seen.add(imdbId)) continue

                val rawType = cols.getOrNull(typeIdx)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val category = when {
                    rawType.contains("series") || rawType.contains("episode") || rawType.contains("mini") ->
                        MediaCategory.TV_SERIES
                    else -> MediaCategory.MOVIE
                }
                val year = cols.getOrNull(yearIdx)?.trim().orEmpty().take(4).filter { it.isDigit() }
                val genres = cols.getOrNull(genresIdx)?.trim().orEmpty()
                val rating = cols.getOrNull(userRatingIdx)?.trim().orEmpty()
                    .ifBlank { cols.getOrNull(ratingIdx)?.trim().orEmpty() }

                out.add(
                    ImdbCsvEntry(
                        imdbId = imdbId,
                        title = title,
                        year = year,
                        category = category,
                        genresCsv = genres,
                        rating = rating,
                    ),
                )
            }
            return out
        }

        private fun parseRfc4180Rows(input: String): List<List<String>> {
            val rows = ArrayList<List<String>>()
            val row = ArrayList<String>()
            val field = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < input.length) {
                val c = input[i]
                when {
                    inQuotes -> {
                        if (c == '"') {
                            if (i + 1 < input.length && input[i + 1] == '"') {
                                field.append('"')
                                i++
                            } else {
                                inQuotes = false
                            }
                        } else {
                            field.append(c)
                        }
                    }
                    c == '"' -> inQuotes = true
                    c == ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    c == '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotBlank() }) rows.add(row.toList())
                        row.clear()
                    }
                    c == '\r' -> Unit
                    else -> field.append(c)
                }
                i++
            }
            if (field.isNotEmpty() || row.isNotEmpty()) {
                row.add(field.toString())
                if (row.any { it.isNotBlank() }) rows.add(row.toList())
            }
            return rows
        }
    }
}
