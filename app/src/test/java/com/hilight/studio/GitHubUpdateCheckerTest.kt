package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun `experimental prerelease is offered when its version is newer`() {
        val result = GitHubUpdateChecker.resolve(
            currentVersionName = "1.0.6",
            response = releases(
                release("v1.0.7-experimental", prerelease = true),
                release("v1.0.6-experimental", prerelease = true),
            ),
        )

        assertTrue(result is UpdateCheckResult.Available)
        val available = result as UpdateCheckResult.Available
        assertEquals("1.0.7", available.release.versionName)
        assertEquals("v1.0.7-experimental", available.release.tagName)
        assertEquals(
            "https://github.com/saboooor/Beacon/releases/tag/v1.0.7-experimental",
            available.release.pageUrl,
        )
    }

    @Test
    fun `same or older published version reports current`() {
        val result = GitHubUpdateChecker.resolve(
            currentVersionName = "1.0.6",
            response = releases(
                release("v1.0.5-experimental", prerelease = true),
                release("v1.0.6-experimental", prerelease = true),
            ),
        )

        assertTrue(result is UpdateCheckResult.Current)
        assertEquals("1.0.6", (result as UpdateCheckResult.Current).latestVersionName)

        val developerBuildAhead = GitHubUpdateChecker.resolve(
            currentVersionName = "1.0.6",
            response = releases(release("v1.0.5-experimental", prerelease = true)),
        )
        assertTrue(developerBuildAhead is UpdateCheckResult.Current)
        assertEquals(
            "1.0.5",
            (developerBuildAhead as UpdateCheckResult.Current).latestVersionName,
        )
    }

    @Test
    fun `draft and malformed releases are ignored`() {
        val result = GitHubUpdateChecker.resolve(
            currentVersionName = "1.0.6",
            response = releases(
                release("v99.0.0-experimental", draft = true),
                release("nightly/latest"),
                release("v1.0.7-experimental"),
            ),
        )

        assertTrue(result is UpdateCheckResult.Available)
        assertEquals("1.0.7", (result as UpdateCheckResult.Available).release.versionName)
    }

    @Test
    fun `targeted root test release is not offered to ordinary users`() {
        val result = GitHubUpdateChecker.resolve(
            currentVersionName = "1.0.14",
            response = releases(
                release("test/issue-19-root-cleanup-1.0.15-1", prerelease = true),
                release("v1.0.14-experimental", prerelease = true),
            ),
        )
        assertTrue(result is UpdateCheckResult.Current)
        assertEquals("1.0.14", (result as UpdateCheckResult.Current).latestVersionName)
    }

    @Test
    fun `empty list and invalid response have distinct safe results`() {
        assertEquals(
            UpdateCheckResult.NoPublishedRelease,
            GitHubUpdateChecker.resolve("1.0.6", "[]"),
        )
        assertEquals(
            UpdateCheckResult.Failed,
            GitHubUpdateChecker.resolve("1.0.6", "not json"),
        )
    }

    @Test
    fun `release candidates compare numerically and display the selected suffix`() {
        val result = GitHubUpdateChecker.resolve("1.0.15-rc.1", releases(
            release("v1.0.15-rc.2"), release("v1.0.15-rc.10"), release("v1.0.15-rc.3"),
        )) as UpdateCheckResult.Available
        assertEquals("1.0.15-rc.10", result.release.versionName)
        assertEquals("v1.0.15-rc.10", result.release.tagName)
    }

    @Test
    fun `malformed version components cannot hide a valid release candidate`() {
        val result = GitHubUpdateChecker.resolve("1.0.15-rc.1", releases(
            release("v01.0.16"), release("v1.01.0"), release("v1.0.016-experimental"),
            release("v1.0.15--experimental"), release("v1.0.15-rc.3.-experimental"),
            release("v1.0.15-rc.2"),
        )) as UpdateCheckResult.Available
        assertEquals("v1.0.15-rc.2", result.release.tagName)
    }

    @Test
    fun `numbered and experimental releases outrank their own candidates`() {
        for (tag in listOf("v1.0.15", "v1.0.15-experimental")) {
            val published = releases(release("v1.0.15-rc.2"), release(tag))
            val result = GitHubUpdateChecker.resolve("1.0.15-rc.1", published) as UpdateCheckResult.Available
            assertEquals(tag, result.release.tagName)
            assertEquals("1.0.15", result.release.versionName)
            assertTrue(GitHubUpdateChecker.resolve("1.0.15", published) is UpdateCheckResult.Current)
        }
    }

    @Test
    fun `older candidates and build metadata do not trigger an update`() {
        val result = GitHubUpdateChecker.resolve("1.0.15-rc.2", releases(
            release("v1.0.15-rc.2+build.99"), release("v1.0.15-rc.1"), release("v1.0.15-beta.9"),
            release("v1.0.15-rc.03"), release("v1.0.15-rc..9"),
        ))
        assertEquals(UpdateCheckResult.Current("1.0.15-rc.2"), result)
    }

    @Test
    fun `candidate tags from the experimental release script keep their candidate number`() {
        val published = releases(release("v1.0.15-rc.1-experimental"))
        assertEquals(UpdateCheckResult.Current("1.0.15-rc.1"), GitHubUpdateChecker.resolve("1.0.15-rc.1", published))
        val result = GitHubUpdateChecker.resolve("1.0.14", published) as UpdateCheckResult.Available
        assertEquals("1.0.15-rc.1", result.release.versionName)
        assertEquals(
            "https://github.com/saboooor/Beacon/releases/tag/v1.0.15-rc.1-experimental",
            result.release.pageUrl,
        )
    }

    private fun releases(vararg entries: String): String = entries.joinToString(
        prefix = "[",
        postfix = "]",
    )

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
    ): String = """
        {
          "tag_name": "$tag",
          "draft": $draft,
          "prerelease": $prerelease
        }
    """.trimIndent()
}
