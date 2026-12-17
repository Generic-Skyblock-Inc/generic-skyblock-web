package dev.gsm.backend

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray

@Serializable
data class HealthResponse(
    val status: String,
)

@Serializable
data class ErrorResponse(
    val error: String,
)

@Serializable
data class WebhookAck(
    val ok: Boolean,
    val event: String,
)

@Serializable
data class ReleaseArtifact(
    val mcVersion: String,
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String? = null,
)

@Serializable
data class ReleaseInfo(
    val version: String,
    val tag: String,
    val url: String,
    val notes: String,
    val publishedAt: String,
    val files: List<ReleaseArtifact>,
)

@Serializable
data class LatestReleaseResponse(
    val version: String,
    val tag: String,
    val url: String,
    val notes: String,
    val publishedAt: String,
    val files: List<ReleaseArtifact>,
    val artifact: ReleaseArtifact? = null,
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    @SerialName("html_url") val htmlUrl: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
data class GitHubAsset(
    val name: String,
    val size: Long = 0,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)

@Serializable
data class WebhookRepo(
    val name: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class WebhookUser(
    val login: String? = null,
    val name: String? = null,
    val username: String? = null,
    val email: String? = null,
)

@Serializable
data class PullBranch(val ref: String)

@Serializable
data class PullRequest(
    val title: String,
    @SerialName("html_url") val htmlUrl: String,
    val base: PullBranch,
    val merged: Boolean = false,
    @SerialName("merge_commit_sha") val mergeCommitSha: String? = null,
    @SerialName("changed_files") val changedFiles: Int = 0,
    val additions: Int = 0,
    val deletions: Int = 0,
    val commits: Int = 0,
    val user: WebhookUser? = null,
    @SerialName("merged_by") val mergedBy: WebhookUser? = null,
)

@Serializable
data class PullPayload(val action: String, val repository: WebhookRepo, val number: Int, @SerialName("pull_request") val pr: PullRequest)

@Serializable
data class PushCommit(
    val id: String = "",
    val message: String = "",
    val added: List<String> = emptyList(),
    val modified: List<String> = emptyList(),
    val removed: List<String> = emptyList(),
    val author: WebhookUser? = null,
    val committer: WebhookUser? = null,
)

@Serializable
data class PushWebhookPayload(
    val ref: String = "",
    val deleted: Boolean = false,
    val compare: String? = null,
    val repository: WebhookRepo,
    val pusher: WebhookUser? = null,
    val sender: WebhookUser? = null,
    val commits: List<PushCommit> = emptyList(),
    val after: String = "",
    @SerialName("head_commit") val headCommit: PushCommit? = null,
)

@Serializable
data class ReleaseWebhookPayload(
    val action: String = "",
    val repository: WebhookRepo,
    val release: GitHubRelease,
)

@Serializable
data class DiscordAllowedMentions(
    val parse: List<String> = emptyList(),
    val roles: List<String> = emptyList(),
)

@Serializable
data class DiscordEmbedField(
    val name: String,
    val value: String,
    val inline: Boolean = false,
)

@Serializable
data class DiscordEmbedFooter(
    val text: String,
    @SerialName("icon_url") val iconUrl: String? = null,
)

@Serializable
data class DiscordEmbed(
    val title: String? = null,
    val url: String? = null,
    val description: String? = null,
    val color: Int? = null,
    val fields: List<DiscordEmbedField>? = null,
    val footer: DiscordEmbedFooter? = null,
    val timestamp: String? = null,
)

@Serializable
data class DiscordButton(
    val type: Int = 2,
    val style: Int = 5,
    val label: String,
    val url: String,
)

@Serializable
data class DiscordActionRow(
    val type: Int = 1,
    val components: List<DiscordButton>,
)

@Serializable
data class DiscordMessagePayload(
    val content: String? = null,
    @SerialName("allowed_mentions") val allowedMentions: DiscordAllowedMentions? = null,
    val embeds: List<DiscordEmbed>? = null,
    val components: List<DiscordActionRow>? = null,
)

@Serializable
data class DiscordMessageResponse(
    val id: String,
)

@Serializable
data class DiscordForumTag(
    val id: String,
    val name: String,
)

@Serializable
data class DiscordForumChannel(
    val id: String,
    @SerialName("guild_id") val guildId: String,
    @SerialName("available_tags") val availableTags: List<DiscordForumTag> = emptyList(),
)

@Serializable
data class DiscordThreadMetadata(
    val archived: Boolean = false,
    val locked: Boolean = false,
    @SerialName("archive_timestamp") val archiveTimestamp: String? = null,
)

@Serializable
data class DiscordThread(
    val id: String,
    val name: String = "",
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("applied_tags") val appliedTags: List<String> = emptyList(),
    @SerialName("thread_metadata") val threadMetadata: DiscordThreadMetadata = DiscordThreadMetadata(),
)

@Serializable
data class DiscordThreadsResponse(
    val threads: List<DiscordThread> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class DiscordThreadPatch(
    val archived: Boolean? = null,
    val locked: Boolean? = null,
    @SerialName("applied_tags") val appliedTags: List<String>? = null,
)

@Serializable
data class DiscordRateLimit(
    @SerialName("retry_after") val retryAfter: Double = 1.0,
)

@Serializable
data class UpdateCheck(
    val updateAvailable: Boolean,
    val current: String,
    val latest: String,
    val tag: String,
    val url: String,
    val notes: String,
    val publishedAt: String,
    val artifact: ReleaseArtifact,
)

@Serializable
data class AuthChallengeResponse(
    val serverId: String,
    val expiresInSeconds: Long,
)

@Serializable
data class AuthVerifyRequest(
    val username: String,
    val serverId: String,
    val nonce: String? = null,
)

@Serializable
data class AuthVerifyResponse(
    val token: String,
    val uuid: String,
    val name: String,
    val expiresInSeconds: Long,
)

@Serializable
data class MojangHasJoinedResponse(
    val id: String? = null,
    val name: String? = null,
)

@Serializable
data class PvResponse(
    val uuid: String,
    val name: String,
    val profiles: JsonArray,
)

@Serializable
data class SecretsResponse(
    val uuid: String,
    val name: String,
    val secrets: Long,
)
