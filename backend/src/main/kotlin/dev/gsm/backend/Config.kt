package dev.gsm.backend

data class Config(
    val host: String,
    val port: Int,
    val githubOrg: String,
    val modRepo: String,
    val githubToken: String?,
    val githubWebhookSecret: String?,
    val discordBotToken: String?,
    val gitLogChannelId: String?,
    val releasesChannelId: String?,
    val updatesRoleId: String?,
    val bugForumId: String?,
    val suggestionForumId: String?,
    val githubDiscordMap: Map<String, String>,
    val watchedRepos: Set<String>,
    val embedFooter: String,
    val embedIconUrl: String?,
    val embedColor: Int,
    val releaseCacheTtlSeconds: Long,
    val corsOrigins: Set<String>,
) {
    val modFullRepo: String get() = "$githubOrg/$modRepo"

    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            fun get(key: String): String? = env[key]?.trim()?.takeIf { it.isNotEmpty() }

            val map = env["GITHUB_DISCORD_MAP"]
                ?.split(',')
                ?.mapNotNull { entry ->
                    val parts = entry.split('=', limit = 2)
                    if (parts.size != 2) return@mapNotNull null
                    val gh = parts[0].trim().lowercase()
                    val discord = parts[1].trim()
                    if (gh.isEmpty() || discord.isEmpty()) null else gh to discord
                }
                ?.toMap()
                ?: emptyMap()

            val repos = get("WATCHED_REPOS")
                ?.split(',')
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()

            val origins = get("CORS_ORIGINS")
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()

            val color = get("EMBED_COLOR")
                ?.removePrefix("#")
                ?.removePrefix("0x")
                ?.toIntOrNull(16)
                ?: 0x9B6FCC

            return Config(
                host = get("HOST") ?: "127.0.0.1",
                port = get("PORT")?.toIntOrNull() ?: 8085,
                githubOrg = get("GITHUB_ORG") ?: "Generic-Skyblock-Incorporated",
                modRepo = get("MOD_REPO") ?: "generic-skyblock-mod",
                githubToken = get("GITHUB_TOKEN"),
                githubWebhookSecret = get("GITHUB_WEBHOOK_SECRET"),
                discordBotToken = get("DISCORD_BOT_TOKEN"),
                gitLogChannelId = get("GIT_LOG_CHANNEL_ID"),
                releasesChannelId = get("RELEASES_CHANNEL_ID"),
                updatesRoleId = get("UPDATES_ROLE_ID"),
                bugForumId = get("BUG_FORUM_ID"),
                suggestionForumId = get("SUGGESTION_FORUM_ID"),
                githubDiscordMap = map,
                watchedRepos = repos,
                embedFooter = get("EMBED_FOOTER") ?: "Generic Skyblock",
                embedIconUrl = get("EMBED_ICON_URL"),
                embedColor = color,
                releaseCacheTtlSeconds = get("RELEASE_CACHE_TTL_SECONDS")?.toLongOrNull() ?: 300L,
                corsOrigins = origins,
            )
        }
    }
}
