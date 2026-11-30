package dev.gsm.backend

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Job
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class WebhookHandler(
    private val config: Config,
    private val json: Json,
    private val discord: DiscordClient,
    private val releaseCache: ReleaseCache,
    private val scope: CoroutineScope,
    private val mergeDelayMillis: Long = 2000,
) {
    private val logger = LoggerFactory.getLogger(WebhookHandler::class.java)

    private val mergedPrShas = LinkedHashSet<Pair<String, String>>()
    private val postedPushShas = LinkedHashSet<Pair<String, String>>()
    private val repoLocks = Array(128) { Mutex() }
    private var activeJobs = 0

    private fun repoLock(repo: String) = repoLocks[Math.floorMod(repo.hashCode(), repoLocks.size)]

    private fun LinkedHashSet<Pair<String, String>>.remember(key: Pair<String, String>) {
        add(key)
        if (size > 4096) remove(first())
    }

    private val inFlight = mutableSetOf<String>()
    private val completed = LinkedHashSet<String>()

    @Synchronized
    fun handle(event: String, body: String, delivery: String? = null): Boolean {
        if (delivery in completed || delivery in inFlight) return true
        if (activeJobs >= 4096) return false
        val job = when (event) {
            "pull_request" -> handlePull(body)
            "push" -> handlePush(body)
            "release" -> handleRelease(body)
            else -> {
                json.parseToJsonElement(body)
                null
            }
        }
        val id = delivery?.takeIf(String::isNotBlank)
        if (id != null) {
            if (completed.size + inFlight.size == 4096) completed.remove(completed.first())
            if (job == null) completed.add(id) else inFlight.add(id)
        }
        if (job != null) {
            activeJobs++
            job.invokeOnCompletion { failure ->
                synchronized(this) {
                    activeJobs--
                    if (id != null) {
                        inFlight.remove(id)
                        if (failure == null) completed.add(id)
                    }
                    if (failure != null) logger.error("Webhook delivery {} failed", id, failure)
                }
            }
        }
        return true
    }

    private fun handlePush(body: String): Job? {
        val payload = json.decodeFromString<PushWebhookPayload>(body)
        if (payload.deleted || payload.commits.isEmpty()) return null
        if (!payload.ref.startsWith("refs/heads/")) return null

        val branch = payload.ref.removePrefix("refs/heads/")
        if (branch != "main") return null

        if (!watched(payload.repository)) return null
        val repo = payload.repository.fullName.lowercase()
        val keys = listOfNotNull(payload.after, payload.headCommit?.id?.takeIf { payload.commits.size == 1 })
            .filter(String::isNotBlank).map { repo to it }

        val added = linkedSetOf<String>()
        val modified = linkedSetOf<String>()
        val removed = linkedSetOf<String>()
        for (commit in payload.commits) {
            added.addAll(commit.added)
            modified.addAll(commit.modified)
            removed.addAll(commit.removed)
        }

        val pusher = display(payload.sender?.takeIf { it.login != null } ?: payload.pusher)
        val authors = payload.commits.flatMap { commit ->
            (listOfNotNull(commit.author) + AuthorSanitizer.coauthors(commit.message)).mapNotNull(::display)
        }.distinctBy { it.lowercase() }
        val head = payload.headCommit ?: payload.commits.last()
        val merge = head.committer?.username.equals("web-flow", true) ||
            head.message.startsWith("Merge pull request #") || squash.containsMatchIn(head.message.lineSequence().first())
        val actor = pusher?.takeIf { authors.any { author -> !author.equals(it, true) } }?.let {
            DiscordEmbedField(if (merge) "Merged by" else "Pushed by", it, true)
        }
        val authorDisplay = authors.joinToString(", ").take(1024).ifEmpty { pusher ?: "Unknown" }

        return scope.async {
            if (merge) kotlinx.coroutines.delay(mergeDelayMillis)
            repoLock(repo).withLock {
                if (synchronized(this@WebhookHandler) { keys.any(mergedPrShas::contains) }) return@async
                discord.postGitPush(
                    repoName = payload.repository.name,
                    compareUrl = payload.compare,
                    added = added.size,
                    modified = modified.size,
                    removed = removed.size,
                    authorDisplay = authorDisplay,
                    commitCount = payload.commits.size,
                    actor = actor,
                )
                synchronized(this@WebhookHandler) {
                    for (key in keys) postedPushShas.remember(key)
                    for (commit in payload.commits) if (commit.id.isNotBlank()) postedPushShas.remember(repo to commit.id)
                }
            }
        }
    }

    private fun handleRelease(body: String): Job? {
        val payload = json.decodeFromString<ReleaseWebhookPayload>(body)
        if (payload.action != "published") return null
        if (payload.release.draft || payload.release.prerelease) return null

        val isModRepo = payload.repository.fullName.equals(config.modFullRepo, ignoreCase = true)
        if (!isModRepo) return null

        val version = payload.release.tagName.removePrefix("v")
        releaseCache.invalidate()

        return scope.async {
            releaseCache.list(forceRefresh = true)
            try {
                discord.postRelease(version, payload.release.htmlUrl, payload.release.body.orEmpty())
            } finally {
                discord.closeShippedThreads(version)
            }
        }
    }

    private val githubLogin = Regex("[A-Za-z0-9-]+")
    private val squash = Regex("""\(#\d+\)""")

    private fun watched(repo: WebhookRepo) = config.watchedRepos.isEmpty() ||
        repo.name.lowercase() in config.watchedRepos || repo.fullName.lowercase() in config.watchedRepos

    private fun display(user: WebhookUser?): String? {
        if (user == null || !AuthorSanitizer.human(user)) return null
        val login = user.login ?: user.username
        for (alias in listOfNotNull(login, user.name)) {
            config.githubDiscordMap[alias.lowercase()]?.let { return "<@$it>" }
        }
        return login?.takeIf { it.matches(githubLogin) }?.let { "[${AuthorSanitizer.escapeMarkdown(it)}](https://github.com/$it)" }
            ?: (login ?: user.name)?.let(AuthorSanitizer::escapeMarkdown)
    }

    private fun handlePull(body: String): Job? {
        val payload = json.decodeFromString<PullPayload>(body)
        val pr = payload.pr
        if (payload.action != "closed" || !pr.merged || !watched(payload.repository) || pr.base.ref != "main") return null
        val fullName = payload.repository.fullName.lowercase()
        val key = pr.mergeCommitSha?.takeIf(String::isNotBlank)?.let { fullName to it }
        val author = display(pr.user)
        val merger = display(pr.mergedBy)
        val fields = buildList {
            add(DiscordEmbedField("Changes", "${pr.changedFiles} files · +${pr.additions} -${pr.deletions}"))
            if (author != null) add(DiscordEmbedField(if (author.equals(merger, true)) "Author" else "Contributor", author, true))
            if (merger != null && !merger.equals(author, true)) add(DiscordEmbedField("Merged by", merger, true))
            if (pr.commits > 1) add(DiscordEmbedField("Commits", pr.commits.toString(), true))
        }
        val repo = payload.repository.name
        val title = "PR #${payload.number} · ${AuthorSanitizer.escapeMarkdown(pr.title)}"
        return scope.async {
            repoLock(fullName).withLock {
                if (synchronized(this@WebhookHandler) { key in mergedPrShas || key in postedPushShas }) return@async
                discord.postGitEmbed(DiscordEmbed(
                    title = if (title.length <= 256) title else title.take(255).trimEnd { it.isHighSurrogate() || it.isWhitespace() } + "…",
                    url = pr.htmlUrl,
                    description = "$repo\n\nThis does not mean a update has been pushed",
                    color = config.embedColor,
                    fields = fields,
                    footer = DiscordEmbedFooter(config.embedFooter, config.embedIconUrl),
                    timestamp = java.time.Instant.now().toString(),
                ))
                if (key != null) synchronized(this@WebhookHandler) { mergedPrShas.remember(key) }
            }
        }
    }
}
