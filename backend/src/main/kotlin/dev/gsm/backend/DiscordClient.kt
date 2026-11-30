package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Instant

class DiscordClient(
    private val http: HttpClient,
    private val config: Config,
    private val json: Json,
) {
    private val logger = LoggerFactory.getLogger(DiscordClient::class.java)

    suspend fun postGitPush(
        repoName: String,
        compareUrl: String?,
        added: Int,
        modified: Int,
        removed: Int,
        authorDisplay: String,
        commitCount: Int,
        actor: DiscordEmbedField? = null,
    ) {
        val fields = buildList {
            add(DiscordEmbedField("Files", "$added added · $modified modified · $removed removed", inline = false))
            add(DiscordEmbedField("Author", authorDisplay, inline = true))
            actor?.let(::add)
            if (commitCount > 1) {
                add(DiscordEmbedField("Commits", commitCount.toString(), inline = true))
            }
        }
        val embed = DiscordEmbed(
            title = "Github Code Push",
            url = compareUrl?.takeIf { it.startsWith("https://") },
            description = "$repoName\n\nThis does not mean a update has been pushed",
            color = config.embedColor,
            fields = fields,
            footer = DiscordEmbedFooter(config.embedFooter, config.embedIconUrl),
            timestamp = Instant.now().toString(),
        )
        postGitEmbed(embed)
    }

    suspend fun postGitEmbed(embed: DiscordEmbed) {
        val channelId = config.gitLogChannelId ?: return
        val payload = DiscordMessagePayload(
            allowedMentions = DiscordAllowedMentions(parse = emptyList()),
            embeds = listOf(embed),
        )
        call(HttpMethod.Post, "/channels/$channelId/messages", json.encodeToString(payload))
    }

    suspend fun postRelease(version: String, releaseUrl: String, rawNotes: String) {
        val channelId = config.releasesChannelId ?: return
        val trimmedNotes = trimNotes(rawNotes)
        val roleId = config.updatesRoleId
        val payload = DiscordMessagePayload(
            content = roleId?.let { "<@&$it>" },
            allowedMentions = roleId?.let { DiscordAllowedMentions(roles = listOf(it)) },
            embeds = listOf(
                DiscordEmbed(
                    title = "gsm v$version",
                    url = releaseUrl,
                    description = trimmedNotes,
                    color = config.embedColor,
                    footer = DiscordEmbedFooter(config.embedFooter, config.embedIconUrl),
                    timestamp = Instant.now().toString(),
                ),
            ),
            components = listOf(
                DiscordActionRow(
                    components = listOf(DiscordButton(label = "download", url = releaseUrl)),
                ),
            ),
        )
        val body = call(HttpMethod.Post, "/channels/$channelId/messages", json.encodeToString(payload)) ?: return
        val message = runCatching { json.decodeFromString<DiscordMessageResponse>(body) }.getOrNull() ?: return
        runCatching {
            call(HttpMethod.Post, "/channels/$channelId/messages/${message.id}/crosspost")
        }.onFailure {
            logger.debug("Crosspost skipped for release {}: {}", version, it.message)
        }
    }

    private val closeMutex = Mutex()

    suspend fun closeShippedThreads(version: String) = closeMutex.withLock {
        var failure: Exception? = null
        val forums = buildList {
            config.bugForumId?.let { add(Triple(it, "fixed", "fixed in v$version")) }
            config.suggestionForumId?.let { add(Triple(it, "done", "added in v$version")) }
        }
        for ((forumId, shippedTagName, messageText) in forums) {
            try {
                closeForum(forumId, shippedTagName, messageText)
            } catch (it: Exception) {
                if (it is CancellationException) throw it
                failure = it
                logger.warn("Failed closing shipped threads in forum {}: {}", forumId, it.message)
            }
        }
        failure?.let { throw it }
        Unit
    }

    private suspend fun closeForum(forumId: String, shippedTagName: String, messageText: String) {
        val forumRaw = call(HttpMethod.Get, "/channels/$forumId") ?: return
        val forum = json.decodeFromString<DiscordForumChannel>(forumRaw)
        val tagsByName = forum.availableTags.associate { it.name to it.id }
        val shippedId = tagsByName[shippedTagName] ?: return
        val releasedId = tagsByName["released"] ?: return

        val activeRaw = call(HttpMethod.Get, "/guilds/${forum.guildId}/threads/active") ?: return
        val active = json.decodeFromString<DiscordThreadsResponse>(activeRaw).threads
        val archived = mutableListOf<DiscordThread>()
        val cursors = mutableSetOf<String>()
        var query = "?limit=100"
        while (true) {
            val raw = call(HttpMethod.Get, "/channels/$forumId/threads/archived/public$query") ?: break
            val page = json.decodeFromString<DiscordThreadsResponse>(raw)
            archived.addAll(page.threads)
            if (!page.hasMore) break
            val cursor = requireNotNull(page.threads.lastOrNull()?.threadMetadata?.archiveTimestamp)
            check(cursors.add(cursor))
            query = "?limit=100&before=${cursor.encodeURLParameter()}"
        }
        val threads = (active + archived).distinctBy { it.id }.filter { it.parentId == forumId }

        var failure: Exception? = null
        for (thread in threads) {
            if (shippedId !in thread.appliedTags) continue
            try {
                if (thread.threadMetadata.archived) {
                    call(HttpMethod.Patch, "/channels/${thread.id}", json.encodeToString(DiscordThreadPatch(archived = false)))
                }
                call(HttpMethod.Post, "/channels/${thread.id}/messages", json.encodeToString(DiscordMessagePayload(content = messageText)))
                val updatedTags = thread.appliedTags.filter { it != shippedId && it != releasedId } + releasedId
                call(
                    HttpMethod.Patch,
                    "/channels/${thread.id}",
                    json.encodeToString(DiscordThreadPatch(appliedTags = updatedTags, archived = true, locked = true)),
                )
                logger.info("Closed shipped thread {}", thread.name)
            } catch (it: Exception) {
                if (it is CancellationException) throw it
                failure = it
                logger.warn("Failed closing thread {}", thread.id, it)
            }
        }
        failure?.let { throw it }
    }

    private suspend fun call(method: HttpMethod, path: String, jsonBody: String? = null): String? {
        val token = config.discordBotToken
        if (token.isNullOrBlank()) {
            logger.warn("DISCORD_BOT_TOKEN not configured; skipping {} {}", method.value, path)
            return null
        }
        repeat(5) {
            val response = http.request("$DISCORD_API$path") {
                this.method = method
                header(HttpHeaders.Authorization, "Bot $token")
                header(HttpHeaders.UserAgent, "DiscordBot (https://github.com/${config.modFullRepo}, 1.0)")
                if (jsonBody != null) {
                    contentType(ContentType.Application.Json)
                    setBody(jsonBody)
                }
            }
            val text = response.bodyAsText()
            if (response.status.isSuccess()) {
                return text.takeIf { it.isNotEmpty() }
            }
            if (response.status.value == 429) {
                val waitSec = runCatching { json.decodeFromString<DiscordRateLimit>(text).retryAfter }.getOrDefault(1.0)
                delay(((waitSec + 0.2) * 1000).toLong())
            } else {
                throw IllegalStateException("Discord ${method.value} $path failed with ${response.status.value}: ${text.take(300)}")
            }
        }
        throw IllegalStateException("Discord ${method.value} $path kept hitting rate limits")
    }

    companion object {
        private const val DISCORD_API = "https://discord.com/api/v10"
        private const val EMBED_LIMIT = 4000

        fun trimNotes(rawNotes: String): String {
            val notes = AuthorSanitizer.notes(rawNotes).ifEmpty { "no changes listed" }
            if (notes.length <= EMBED_LIMIT) return notes
            val clipped = notes.substring(0, EMBED_LIMIT)
            val newline = clipped.lastIndexOf('\n')
            val head = if (newline > 0) clipped.substring(0, newline) else clipped
            return "$head\n..."
        }
    }
}
