package com.aperture.app.data.addon

import com.aperture.app.data.remote.model.H5SubjectModel
import com.aperture.app.data.repository.MediaRepository
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StreamCandidateMatcherAndMovieBoxTest {

    @Test
    fun `normalizeTitle strips language tags season ranges ampersands and leading The`() {
        assertEquals(
            "avengers endgame",
            StreamCandidateMatcher.normalizeTitle("Avengers: Endgame [Hindi]"),
        )
        assertEquals(
            "fast and furious",
            StreamCandidateMatcher.normalizeTitle("The Fast & Furious [English]"),
        )
        assertEquals(
            "stranger things",
            StreamCandidateMatcher.normalizeTitle("Stranger Things S1-S5"),
        )
        assertEquals(
            "black clover",
            StreamCandidateMatcher.normalizeTitle("Black Clover [S1-S4] (English)"),
        )
        assertEquals(
            "jailer 2",
            StreamCandidateMatcher.normalizeTitle("Jailer 2 (2026)"),
        )
    }

    @Test
    fun `pickVerifiedCandidate rejects Coolie for Jailer 2 instead of falling back`() {
        val picked = StreamCandidateMatcher.pickVerifiedCandidate(
            queryTitle = "Jailer 2",
            targetType = "movie",
            targetYearRaw = "2026",
            candidates = listOf(
                StreamMatchCandidate(id = "1", title = "Coolie", type = "movie", year = "2025"),
                StreamMatchCandidate(id = "2", title = "Jailer", type = "movie", year = "2023"),
            ),
        )
        assertNull(picked)
    }

    @Test
    fun `pickVerifiedCandidate rejects Black Clover movie for series S1E1`() {
        val picked = StreamCandidateMatcher.pickVerifiedCandidate(
            queryTitle = "Black Clover",
            targetType = "series",
            targetYearRaw = "2017",
            candidates = listOf(
                StreamMatchCandidate(id = "1", title = "Black Clover", type = "movie", year = "2023"),
                StreamMatchCandidate(
                    id = "2",
                    title = "Black Clover: Sword of the Wizard King",
                    type = "movie",
                    year = "2023",
                ),
            ),
        )
        assertNull(picked)
    }

    @Test
    fun `pickVerifiedCandidate rejects Avengers Endgame Encore for Endgame 2019`() {
        val picked = StreamCandidateMatcher.pickVerifiedCandidate(
            queryTitle = "Avengers: Endgame",
            targetType = "movie",
            targetYearRaw = "2019",
            candidates = listOf(
                StreamMatchCandidate(
                    id = "1",
                    title = "Avengers Endgame: Encore",
                    type = "movie",
                    year = "2019",
                ),
                StreamMatchCandidate(
                    id = "2",
                    title = "Avengers: Endgame: Encore",
                    type = "movie",
                    year = "2026",
                ),
                StreamMatchCandidate(
                    id = "3",
                    title = "Avengers: Endgame",
                    type = "movie",
                    year = "2016",
                ),
            ),
        )
        assertNull(picked)
    }

    @Test
    fun `pickVerifiedCandidate accepts matching normalized title type and year within plus minus one`() {
        val picked = StreamCandidateMatcher.pickVerifiedCandidate(
            queryTitle = "The Fast & Furious",
            targetType = "movie",
            targetYearRaw = "2001",
            candidates = listOf(
                StreamMatchCandidate(
                    id = "wrong_type",
                    title = "Fast and Furious [English]",
                    type = "series",
                    year = "2001",
                ),
                StreamMatchCandidate(
                    id = "ok",
                    title = "Fast and Furious [Hindi]",
                    type = "movie",
                    year = "2002",
                ),
            ),
        )
        assertNotNull(picked)
        assertEquals("ok", picked?.id)
    }

    @Test
    fun `filterRestDirectSubjects drops music videos and unverified movie clones when verified exist`() {
        val subjects = listOf(
            H5SubjectModel(subjectId = "mv", subjectType = 6, title = "Song Lyric Video", duration = 200),
            H5SubjectModel(subjectId = "clone", subjectType = 1, title = "Real Movie", duration = 0),
            H5SubjectModel(
                subjectId = "real",
                subjectType = 1,
                title = "Real Movie",
                durationSeconds = 7200,
                imdbRatingCount = JsonPrimitive(12500),
            ),
            H5SubjectModel(subjectId = "show", subjectType = 2, title = "Show", duration = 0),
        )
        val filtered = MediaRepository.filterRestDirectSubjects(subjects)
        assertEquals(listOf("real", "show"), filtered.map { it.subjectId })
    }

    @Test
    fun `filterRestDirectSubjects keeps unverified movie when no verified results exist`() {
        val subjects = listOf(
            H5SubjectModel(subjectId = "mv", subjectType = 6, title = "Lyric Video"),
            H5SubjectModel(subjectId = "only_movie", subjectType = 1, title = "Upcoming Movie", duration = 0),
        )
        val filtered = MediaRepository.filterRestDirectSubjects(subjects)
        assertEquals(listOf("only_movie"), filtered.map { it.subjectId })
    }

    @Test
    fun `AddonHubConfig prefers MovieBox Redesign over MovieBox Aperture by default`() {
        val aperture = InstalledAddon(
            manifest = AddonManifest(
                id = AddonHubConfig.MOVIEBOX_ADDON_ID,
                name = "MovieBox Aperture",
                version = "1.0.0",
                type = AddonManifest.TYPE_REST_DIRECT,
                baseUrl = "https://aperture.example",
                endpoints = AddonEndpoints(searchPath = "/search"),
            ),
        )
        val redesign = InstalledAddon(
            manifest = AddonManifest(
                id = "ph.moviebox.redesign",
                name = "MovieBox Redesign",
                version = "1.0.0",
                type = AddonManifest.TYPE_REST_DIRECT,
                baseUrl = "https://redesign.example",
                endpoints = AddonEndpoints(searchPath = "/search"),
            ),
        )
        val other = InstalledAddon(
            manifest = AddonManifest(
                id = "com.example.other",
                name = "Other Addon",
                version = "1.0.0",
                type = AddonManifest.TYPE_REST_DIRECT,
                baseUrl = "https://other.example",
                endpoints = AddonEndpoints(searchPath = "/search"),
            ),
        )

        assertEquals("MovieBox Redesign", AddonHubConfig.displayNameFor(redesign.manifest))
        assertEquals("MovieBox Aperture", AddonHubConfig.displayNameFor(aperture.manifest))
        assertEquals(
            redesign.manifest.id,
            AddonHubConfig.selectPreferredDirectCatalogAddon(listOf(aperture, redesign), "")?.manifest?.id,
        )
        assertEquals(
            redesign.manifest.id,
            AddonHubConfig.selectPreferredDirectCatalogAddon(
                listOf(aperture, redesign),
                aperture.manifest.id,
            )?.manifest?.id,
        )
        assertEquals(
            other.manifest.id,
            AddonHubConfig.selectPreferredAddon(
                enabled = listOf(aperture, redesign, other),
                activeHomeAddonId = other.manifest.id,
                activeCatalogAddonId = aperture.manifest.id,
            )?.manifest?.id,
        )
    }
}
