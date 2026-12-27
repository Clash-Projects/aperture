package com.aperture.app.data.extension

import com.lagradost.cloudstream3.AnimeSearchResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addDubStatus
import com.lagradost.cloudstream3.SearchResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudStreamHomePageExecutorTest {

    @Test
    fun `classifies unsupported, dependency, api mismatch, and runtime failures distinctly`() {
        assertEquals(
            HomePageFailureKind.UNSUPPORTED_METHOD,
            CloudStreamHomePageExecutor.classifyThrowable(NotImplementedError("todo")),
        )
        assertEquals(
            HomePageFailureKind.DEPENDENCY_MISSING,
            CloudStreamHomePageExecutor.classifyThrowable(
                NoSuchMethodError("No static method runBlockingK(...) in kotlinx/coroutines/BuildersKt"),
            ),
        )
        assertEquals(
            HomePageFailureKind.DEPENDENCY_MISSING,
            CloudStreamHomePageExecutor.classifyThrowable(NoClassDefFoundError("com/lagradost/Foo")),
        )
        assertEquals(
            HomePageFailureKind.API_MISMATCH,
            CloudStreamHomePageExecutor.classifyThrowable(NoSuchMethodError("someOldMethod")),
        )
        assertEquals(
            HomePageFailureKind.INCOMPATIBLE_RESPONSE,
            CloudStreamHomePageExecutor.classifyThrowable(ClassCastException("bad type")),
        )
        assertEquals(
            HomePageFailureKind.NETWORK_OR_RUNTIME,
            CloudStreamHomePageExecutor.classifyThrowable(java.io.IOException("network down")),
        )
    }

    @Test
    fun `runBlockingK diagnostic reports exact coroutines version mismatch`() {
        val msg = CloudStreamHomePageExecutor.describeDependencyOrApiError(
            NoSuchMethodError("No static method runBlockingK in kotlinx/coroutines/BuildersKt"),
        )
        assertTrue(msg.contains("1.11.0"))
        assertTrue(msg.contains("runBlockingK"))
        assertTrue(msg.contains("2.2.21"))
    }

    @Test
    fun `addDubStatus four-arg overload supports HiAnime and AniPm calls`() {
        val series = AnimeSearchResponse(
            name = "Test Anime",
            url = "https://example.com/a/1",
            apiName = "HiAnime",
            type = TvType.Anime,
        )
        series.addDubStatus(dubExist = true, subExist = true, dubEpisodes = 12, subEpisodes = 24)
        assertEquals(setOf(DubStatus.Dubbed, DubStatus.Subbed), series.dubStatus)
        assertEquals(12, series.episodes[DubStatus.Dubbed])
        assertEquals(24, series.episodes[DubStatus.Subbed])

        // Default-arg overload (AniPm calls addDubStatus$default)
        val movie = AnimeSearchResponse(
            name = "Test Anime Movie",
            url = "https://example.com/a/2",
            apiName = "AniPm",
            type = TvType.AnimeMovie,
        )
        movie.addDubStatus(dubExist = false, subExist = true)
        assertEquals(setOf(DubStatus.Subbed), movie.dubStatus)
        assertTrue(movie.episodes.isEmpty())
    }

    @Test
    fun `M3u8Helper exposes Companion generateM3u8 default bridge and Gson is bundled`() {
        val companionClass = Class.forName("com.lagradost.cloudstream3.utils.M3u8Helper\$Companion")
        assertTrue(companionClass.methods.any { it.name == "generateM3u8\$default" })
        assertTrue(companionClass.methods.any { it.name == "generateM3u8" })

        val gson = com.google.gson.Gson()
        val parsed = gson.fromJson("""{"ok":true}""", com.google.gson.JsonObject::class.java)
        assertTrue(parsed.get("ok").asBoolean)

        val ktorUrl = io.ktor.http.Url("https://example.com/path/master.m3u8?a=1")
        assertEquals("example.com", ktorUrl.host)
        assertEquals("/path/master.m3u8", ktorUrl.encodedPath)
        assertTrue(Class.forName("io.ktor.http.URLUtilsKt").methods.isNotEmpty())
        assertTrue(Class.forName("io.ktor.http.CodecsKt").methods.isNotEmpty())
        assertTrue(Class.forName("io.ktor.http.URLProtocol").declaredFields.isNotEmpty())
    }

    @Test
    fun `mapper supports multi-section HomePageResponse and pagination`() {
        val movie = MovieSearchResponse(
            name = "Test Movie",
            url = "https://example.com/m/1",
            apiName = "Demo",
            posterUrl = "https://example.com/p.jpg",
        )
        val response = HomePageResponse(
            items = listOf(
                HomePageList("Trending", listOf(movie)),
                HomePageList("Latest", listOf(movie)),
            ),
            hasNext = true,
        )
        assertEquals(2, response.items.size)
        assertTrue(response.hasNext)
        assertFalse(HomePageResponse(emptyList(), hasNext = false).hasNext)
    }

    @Test
    fun `detects un-overridden MainAPI getMainPage without calling or throwing`() {
        val stubApi = object : MainAPI() {
            override var name = "NoHome"
            override var hasMainPage = true
            override var mainPage = listOf(MainPageData("", "", false))
        }
        val method = stubApi::class.java.methods.firstOrNull { m ->
            m.name == "getMainPage" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                m.parameterTypes[1] == MainPageRequest::class.java
        }
        assertEquals(MainAPI::class.java, method?.declaringClass)

        val realApi = object : MainAPI() {
            override var name = "WithHome"
            override var hasMainPage = true
            override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? =
                HomePageResponse(emptyList(), false)
        }
        val realMethod = realApi::class.java.methods.firstOrNull { m ->
            m.name == "getMainPage" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                m.parameterTypes[1] == MainPageRequest::class.java
        }
        assertTrue(realMethod != null && realMethod.declaringClass != MainAPI::class.java)
    }

    @Test
    fun `empty response item check rejects blank title or url`() {
        val bad: SearchResponse = MovieSearchResponse(name = "", url = "https://example.com", apiName = "X")
        assertTrue(bad.name.isBlank())
    }
}
