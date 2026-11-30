package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Instant

class ReleaseCache(
    private val http: HttpClient,
    private val config: Config,
    private val json: Json,
) {
    private val logger = LoggerFactory.getLogger(ReleaseCache::class.java)
    private val mutex = Mutex()
    private val checksumsByTag = mutableMapOf<Pair<String, GitHubAsset>, Map<String, String>>()

    @Volatile
    private var cachedReleases: List<ReleaseInfo> = emptyList()

    @Volatile
    private var fetchedAtEpochSeconds: Long = 0L

    private var retryAfter = 0L

    suspend fun list(forceRefresh: Boolean = false): List<ReleaseInfo> {
        return mutex.withLock {
            val lockedNow = Instant.now().epochSecond
            if (lockedNow < retryAfter || (!forceRefresh && fetchedAtEpochSeconds != 0L &&
                    lockedNow - fetchedAtEpochSeconds < config.releaseCacheTtlSeconds)) {
                return@withLock cachedReleases
            }
            val fresh = fetchFromGitHub()
            if (fresh != null) {
                cachedReleases = fresh
                fetchedAtEpochSeconds = Instant.now().epochSecond
            } else {
                retryAfter = Instant.now().epochSecond + 15
            }
            cachedReleases
        }
    }

    suspend fun latest(mcVersion: String? = null, forceRefresh: Boolean = false): LatestReleaseResponse? {
        val releases = list(forceRefresh)
        val selected = releases.asSequence()
            .filter { VersionCompare.isValid(it.version) }
            .filter { mcVersion.isNullOrBlank() || it.files.any { file -> file.mcVersion == mcVersion } }
            .maxWithOrNull(compareBy(VersionCompare) { it.version }) ?: return null

        val artifact = mcVersion?.takeIf { it.isNotBlank() }?.let { mc ->
            selected.files.firstOrNull { it.mcVersion == mc }
        }

        return LatestReleaseResponse(
            version = selected.version,
            tag = selected.tag,
            url = selected.url,
            notes = selected.notes,
            publishedAt = selected.publishedAt,
            files = selected.files,
            artifact = artifact,
        )
    }

    fun invalidate() {
        fetchedAtEpochSeconds = 0L
    }

    private suspend fun fetchFromGitHub(): List<ReleaseInfo>? {
        val url = "https://api.github.com/repos/${config.modFullRepo}/releases?per_page=100"
        return runCatching {
            val raw = mutableListOf<GitHubRelease>()
            for (page in 1..5) {
                val response = http.get("$url&page=$page") {
                    header(HttpHeaders.Accept, "application/vnd.github+json")
                    header(HttpHeaders.UserAgent, "gsm-backend/1.0")
                    config.githubToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                }
                if (!response.status.isSuccess()) {
                    logger.warn("GitHub releases fetch returned HTTP {}", response.status.value)
                    return null
                }
                val items = json.decodeFromString<List<GitHubRelease>>(response.bodyAsText())
                raw.addAll(items)
                if (items.size != 100 && response.headers["Link"]?.contains("rel=\"next\"") != true) break
            }
            val retained = raw.filter { !it.draft && !it.prerelease && VersionCompare.isValid(it.tagName) }
            checksumsByTag.keys.retainAll(retained.mapNotNull { release ->
                checksumAsset(release)?.let { release.tagName to it }
            }.toSet())
            retained.map { mapRelease(it) }
        }.onFailure {
            logger.warn("Failed fetching releases from GitHub: {}", it.message)
        }.getOrNull()
    }

    private suspend fun mapRelease(release: GitHubRelease): ReleaseInfo {
        val checksums = resolveChecksums(release)
        val artifacts = release.assets.mapNotNull { asset ->
            val match = JAR_PATTERN.matchEntire(asset.name) ?: return@mapNotNull null
            ReleaseArtifact(
                mcVersion = match.groupValues[1],
                name = asset.name,
                downloadUrl = asset.browserDownloadUrl,
                size = asset.size,
                sha256 = checksums[asset.name],
            )
        }.sortedBy { it.mcVersion }

        return ReleaseInfo(
            version = release.tagName.removePrefix("v"),
            tag = release.tagName,
            url = release.htmlUrl,
            notes = AuthorSanitizer.notes(release.body.orEmpty()),
            publishedAt = release.publishedAt.orEmpty(),
            files = artifacts,
        )
    }

    private suspend fun resolveChecksums(release: GitHubRelease): Map<String, String> {
        val sumsAsset = checksumAsset(release) ?: return emptyMap()
        val key = release.tagName to sumsAsset
        checksumsByTag[key]?.let { return it }
        val parsed = runCatching {
            val response = http.get(sumsAsset.browserDownloadUrl) {
                header(HttpHeaders.UserAgent, "gsm-backend/1.0")
            }
            if (!response.status.isSuccess()) return emptyMap()
            parseChecksums(response.bodyAsText())
        }.getOrDefault(emptyMap())
        if (parsed.isNotEmpty()) {
            checksumsByTag[key] = parsed
        }
        return parsed
    }

    private fun checksumAsset(release: GitHubRelease) =
        release.assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }

    companion object {
        private val JAR_PATTERN = Regex("""^gsm-([0-9]+(?:\.[0-9]+)*)-.*\.jar$""")
        private val SUM_LINE = Regex("""^([a-fA-F0-9]{64})\s+\*?(.+)$""")

        fun parseChecksums(text: String): Map<String, String> =
            text.lineSequence()
                .map { it.trim() }
                .mapNotNull { line ->
                    val match = SUM_LINE.matchEntire(line) ?: return@mapNotNull null
                    val fileName = match.groupValues[2].trim().substringAfterLast('/')
                    fileName to match.groupValues[1].lowercase()
                }
                .groupBy({ it.first }, { it.second })
                .mapNotNull { (name, hashes) -> hashes.singleOrNull()?.let { name to it } }
                .toMap()
    }
}
