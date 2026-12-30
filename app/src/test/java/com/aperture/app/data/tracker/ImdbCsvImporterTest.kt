package com.aperture.app.data.tracker

import com.aperture.app.domain.model.MediaCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ImdbCsvImporterTest {

    @Test
    fun parseCsv_parsesQuotedTitlesTypesRatingsAndSkipsInvalidRows() {
        val csv = "\uFEFF" + """
            Position,Const,Created,Modified,Description,Title,Original Title,URL,Title Type,IMDb Rating,Runtime (mins),Year,Genres,Num Votes,Release Date,Directors,Your Rating
            1,tt0133093,2024-01-01,2024-01-01,,"The Matrix, Reloaded",The Matrix,https://www.imdb.com/title/tt0133093/,movie,8.7,136,1999,"Action, Sci-Fi",2000000,1999-03-31,Wachowski,9
            2,tt0944947,2024-01-02,2024-01-02,,Game of Thrones,Game of Thrones,https://www.imdb.com/title/tt0944947/,tvSeries,9.2,57,2011,"Action, Adventure, Drama",2200000,2011-04-17,,
            3,invalid_id,2024-01-03,2024-01-03,,Should Skip,Should Skip,,movie,5.0,90,2020,Drama,100,2020-01-01,,
            4,tt0133093,2024-01-04,2024-01-04,,Duplicate Entry,Duplicate Entry,,movie,8.7,136,1999,Action,2000000,1999-03-31,,
        """.trimIndent()

        val parsed = ImdbCsvImporter.parseCsv(csv)
        assertEquals(2, parsed.size)

        assertEquals("tt0133093", parsed[0].imdbId)
        assertEquals("The Matrix, Reloaded", parsed[0].title)
        assertEquals("1999", parsed[0].year)
        assertEquals(MediaCategory.MOVIE, parsed[0].category)
        assertEquals("9", parsed[0].rating)

        assertEquals("tt0944947", parsed[1].imdbId)
        assertEquals("Game of Thrones", parsed[1].title)
        assertEquals(MediaCategory.TV_SERIES, parsed[1].category)
        assertEquals("9.2", parsed[1].rating)
    }
}
