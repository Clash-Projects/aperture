package com.aperture.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.1", "2.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.1.0", "2.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.10.0", "2.2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0.0", "2.0.0-beta.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0.1-alpha", "2.0.0"))

        assertFalse(AppUpdateChecker.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.9.9", "2.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0.0-rc1", "2.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("invalid-tag", "2.0.0"))
    }

    @Test
    fun `selectBestApkAsset chooses exact variant among all four release apks`() {
        // Put tv-safe first to verify it never steals standard tv or mobile safe matches.
        val assets = listOf(
            GitHubReleaseAssetDto(
                name = "aperture-tv-safe-release.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.3.0/aperture-tv-safe-release.apk",
                size = 25_500_000L,
            ),
            GitHubReleaseAssetDto(
                name = "aperture-tv-release.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.3.0/aperture-tv-release.apk",
                size = 25_000_000L,
            ),
            GitHubReleaseAssetDto(
                name = "aperture-safe-release.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.3.0/aperture-safe-release.apk",
                size = 24_000_000L,
            ),
            GitHubReleaseAssetDto(
                name = "aperture-mobile-release.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.3.0/aperture-mobile-release.apk",
                size = 24_500_000L,
            ),
            GitHubReleaseAssetDto(
                name = "evil-redirect.apk",
                browserDownloadUrl = "https://evil.example.com/payload.apk",
                size = 100L,
            ),
        )

        assertEquals(
            "aperture-mobile-release.apk",
            AppUpdateChecker.selectBestApkAsset(assets, isTv = false, isSafeOnly = false)?.name,
        )
        assertEquals(
            "aperture-safe-release.apk",
            AppUpdateChecker.selectBestApkAsset(assets, isTv = false, isSafeOnly = true)?.name,
        )
        assertEquals(
            "aperture-tv-release.apk",
            AppUpdateChecker.selectBestApkAsset(assets, isTv = true, isSafeOnly = false)?.name,
        )
        assertEquals(
            "aperture-tv-safe-release.apk",
            AppUpdateChecker.selectBestApkAsset(assets, isTv = true, isSafeOnly = true)?.name,
        )

        // Legacy V2.0.0 filenames (aperture-release.apk, aperture-safe.apk, aperture-tv.apk)
        val legacy = listOf(
            GitHubReleaseAssetDto(
                name = "aperture-release.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/V2.0.0/aperture-release.apk",
            ),
            GitHubReleaseAssetDto(
                name = "aperture-safe.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/V2.0.0/aperture-safe.apk",
            ),
            GitHubReleaseAssetDto(
                name = "aperture-tv.apk",
                browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/V2.0.0/aperture-tv.apk",
            ),
        )
        assertEquals(
            "aperture-release.apk",
            AppUpdateChecker.selectBestApkAsset(legacy, isTv = false, isSafeOnly = false)?.name,
        )
        assertEquals(
            "aperture-safe.apk",
            AppUpdateChecker.selectBestApkAsset(legacy, isTv = false, isSafeOnly = true)?.name,
        )
        assertEquals(
            "aperture-tv.apk",
            AppUpdateChecker.selectBestApkAsset(legacy, isTv = true, isSafeOnly = false)?.name,
        )
    }

    @Test
    fun `evaluateRelease ignores drafts and non-github urls`() {
        val draft = GitHubReleaseDto(
            tagName = "v2.5.0",
            name = "Draft Release",
            htmlUrl = "https://github.com/Clash-Projects/aperture/releases/tag/v2.5.0",
            draft = true,
        )
        assertTrue(AppUpdateChecker.evaluateRelease(draft, "2.0.0", isTv = false, isSafeOnly = false) is UpdateCheckState.UpToDate)

        val live = GitHubReleaseDto(
            tagName = "v2.1.0",
            name = "Aperture 2.1.0",
            body = "- Added improvements",
            htmlUrl = "https://github.com/Clash-Projects/aperture/releases/tag/v2.1.0",
            assets = listOf(
                GitHubReleaseAssetDto(
                    name = "aperture-release.apk",
                    browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.1.0/aperture-release.apk",
                    size = 20_000_000L,
                ),
            ),
        )
        val result = AppUpdateChecker.evaluateRelease(live, "2.0.0", isTv = false, isSafeOnly = false)
        assertTrue(result is UpdateCheckState.UpdateAvailable)
        val info = (result as UpdateCheckState.UpdateAvailable).info
        assertEquals("2.1.0", info.latestVersion)
        assertEquals(
            "https://github.com/Clash-Projects/aperture/releases/download/v2.1.0/aperture-release.apk",
            info.apkDownloadUrl,
        )
        assertNull(AppUpdateChecker.sanitizeGitHubHttpsUrl("http://github.com/Clash-Projects/aperture"))
        assertNull(AppUpdateChecker.sanitizeGitHubHttpsUrl("https://evil.com/aperture.apk"))
    }

    @Test
    fun `evaluateReleases detects newer beta updates and prefers stable over equal beta`() {
        val olderBeta = GitHubReleaseDto(
            tagName = "V2.1.2",
            name = "v2.1.2 beta release",
            prerelease = true,
            htmlUrl = "https://github.com/Clash-Projects/aperture/releases/tag/V2.1.2",
        )
        val newerBeta = GitHubReleaseDto(
            tagName = "v2.3.0-beta.1",
            name = "Aperture 2.3.0 Beta 1",
            prerelease = true,
            htmlUrl = "https://github.com/Clash-Projects/aperture/releases/tag/v2.3.0-beta.1",
            assets = listOf(
                GitHubReleaseAssetDto(
                    name = "aperture-release.apk",
                    browserDownloadUrl = "https://github.com/Clash-Projects/aperture/releases/download/v2.3.0-beta.1/aperture-release.apk",
                    size = 26_000_000L,
                ),
            ),
        )
        val betaOnly = AppUpdateChecker.evaluateReleases(
            releases = listOf(olderBeta, newerBeta),
            currentVersion = "2.2.0",
            isTv = false,
            isSafeOnly = false,
        )
        assertTrue(betaOnly is UpdateCheckState.UpdateAvailable)
        val betaInfo = (betaOnly as UpdateCheckState.UpdateAvailable).info
        assertEquals("2.3.0-beta.1", betaInfo.latestVersion)
        assertTrue(betaInfo.isBeta)

        // When a stable release of the same numeric version exists, prefer stable.
        val stableSameVersion = GitHubReleaseDto(
            tagName = "v2.3.0",
            name = "Release v2.3.0",
            prerelease = false,
            htmlUrl = "https://github.com/Clash-Projects/aperture/releases/tag/v2.3.0",
        )
        val withStable = AppUpdateChecker.evaluateReleases(
            releases = listOf(newerBeta, stableSameVersion),
            currentVersion = "2.2.0",
            isTv = false,
            isSafeOnly = false,
        )
        assertTrue(withStable is UpdateCheckState.UpdateAvailable)
        val stableInfo = (withStable as UpdateCheckState.UpdateAvailable).info
        assertEquals("2.3.0", stableInfo.latestVersion)
        assertFalse(stableInfo.isBeta)

        // Also detects beta keyword even when prerelease flag is false.
        val misflaggedBeta = GitHubReleaseDto(
            tagName = "v2.4.0",
            name = "v2.4.0 beta release",
            prerelease = false,
        )
        assertTrue(AppUpdateChecker.isBetaRelease(misflaggedBeta))
    }
}
