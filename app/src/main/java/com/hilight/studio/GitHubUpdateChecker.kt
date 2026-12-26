package com.hilight.studio

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray

internal data class GitHubRelease(
    val tagName: String,
    val versionName: String,
    val pageUrl: String,
)

internal sealed interface UpdateCheckResult {
    data class Available(val release: GitHubRelease) : UpdateCheckResult
    data class Current(val latestVersionName: String) : UpdateCheckResult
    data object NoPublishedRelease : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

/**
 * Manual update lookup for the project's public GitHub releases.
 *
 * GitHub's `releases/latest` endpoint excludes prereleases, and every HiLight build is intentionally
 * published as an experimental prerelease. The list endpoint includes them, so we resolve the
 * greatest semantic version ourselves and ignore drafts and non-version tags.
 */
internal object GitHubUpdateChecker {
    private const val RELEASES_API =
        "https://api.github.com/repos/saboooor/Beacon/releases?per_page=10"
    private const val RELEASES_PAGE =
        "https://github.com/saboooor/Beacon/releases/tag/"

    fun check(currentVersionName: String): UpdateCheckResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(RELEASES_API).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2026-03-10")
            connection.setRequestProperty("User-Agent", "HiLight-Studio/$currentVersionName")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                connection.errorStream?.close()
                UpdateCheckResult.Failed
            } else {
                val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    it.readText()
                }
                resolve(currentVersionName, response)
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed
        } finally {
            connection?.disconnect()
        }
    }

    internal fun resolve(
        currentVersionName: String,
        response: String,
    ): UpdateCheckResult = try {
        val current = ReleaseVersion.parse(currentVersionName)
            ?: return UpdateCheckResult.Failed
        val releases = JSONArray(response)
        var latest: ResolvedRelease? = null

        for (index in 0 until releases.length()) {
            val entry = releases.optJSONObject(index) ?: continue
            if (entry.optBoolean("draft", false)) continue
            val tag = entry.optString("tag_name")
            val version = ReleaseVersion.parse(tag) ?: continue
            if (latest == null || version > latest.version) {
                latest = ResolvedRelease(tag, version)
            }
        }

        val published = latest ?: return UpdateCheckResult.NoPublishedRelease
        if (published.version > current) {
            UpdateCheckResult.Available(
                GitHubRelease(
                    tagName = published.tag,
                    versionName = published.version.displayName,
                    pageUrl = RELEASES_PAGE + published.tag,
                )
            )
        } else {
            UpdateCheckResult.Current(published.version.displayName)
        }
    } catch (_: Exception) {
        UpdateCheckResult.Failed
    }

    private data class ResolvedRelease(
        val tag: String,
        val version: ReleaseVersion,
    )

    private data class ReleaseVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val prerelease: List<String>,
    ) : Comparable<ReleaseVersion> {
        val displayName: String = "$major.$minor.$patch" +
            if (prerelease.isEmpty()) "" else prerelease.joinToString(".", prefix = "-")

        override fun compareTo(other: ReleaseVersion): Int {
            val core = compareValuesBy(this, other, ReleaseVersion::major, ReleaseVersion::minor, ReleaseVersion::patch)
            if (core != 0) return core
            if (prerelease.isEmpty() || other.prerelease.isEmpty()) {
                return prerelease.isEmpty().compareTo(other.prerelease.isEmpty())
            }
            for (index in 0 until minOf(prerelease.size, other.prerelease.size)) {
                val left = prerelease[index]
                val right = other.prerelease[index]
                if (left == right) continue
                val leftNumeric = left.all(Char::isDigit)
                val rightNumeric = right.all(Char::isDigit)
                if (leftNumeric != rightNumeric) return if (leftNumeric) -1 else 1
                // Numeric identifiers have no leading zeroes. Compare without integer overflow.
                if (leftNumeric && left.length != right.length) return left.length.compareTo(right.length)
                return left.compareTo(right)
            }
            return prerelease.size.compareTo(other.prerelease.size)
        }

        companion object {
            private const val NUMBER = "0|[1-9][0-9]*"
            private const val IDENTIFIERS = """[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*"""
            private val VERSION_TAG =
                Regex("""^v?($NUMBER)\.($NUMBER)\.($NUMBER)(?:-($IDENTIFIERS))?(?:\+$IDENTIFIERS)?$""")

            fun parse(value: String): ReleaseVersion? {
                val match = VERSION_TAG.matchEntire(value.trim()) ?: return null
                // Beacon tags its normal numbered APKs vX.Y.Z-experimental. The installed
                // versionName for those builds is X.Y.Z, while candidates include -rc.N.
                val prerelease = when (val suffix = match.groupValues[4]) {
                    "", "experimental" -> emptyList()
                    else -> suffix.removeSuffix("-experimental").split('.')
                }
                if (prerelease.any { it.isEmpty() || (it.length > 1 && it.startsWith('0') && it.all(Char::isDigit)) }) return null
                return ReleaseVersion(
                    major = match.groupValues[1].toIntOrNull() ?: return null,
                    minor = match.groupValues[2].toIntOrNull() ?: return null,
                    patch = match.groupValues[3].toIntOrNull() ?: return null,
                    prerelease = prerelease,
                )
            }
        }
    }
}
