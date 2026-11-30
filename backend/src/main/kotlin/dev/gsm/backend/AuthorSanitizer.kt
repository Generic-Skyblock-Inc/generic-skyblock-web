package dev.gsm.backend

internal object AuthorSanitizer {
    private val blocked = Regex("""\b(?:claude|chatgpt|openai|anthropic|codex|copilot|gemini|cursor|windsurf|devin-ai|coderabbit|dependabot|renovate|github-actions|web-flow|anthropic\.com|openai\.com|renovateapp\.com)\b|\[bot\]""", RegexOption.IGNORE_CASE)
    private val trailer = Regex("""(?im)^\h*Co-Authored-By:\h*([^<>\r\n]+?)\h*<([^<>\r\n]+)>\h*$""")
    private val attribution = Regex("""(?i)co-authored-by:|(?:generated|written|created|assisted|authored)\s+(?:with|by)""")

    fun escapeMarkdown(text: String) = buildString {
        for (character in text) {
            if (character in "\\`*_~[]<>") append('\\')
            append(character)
        }
    }

    fun human(user: WebhookUser) = listOfNotNull(user.login, user.username, user.name, user.email).none(blocked::containsMatchIn)

    fun coauthors(message: String) = trailer.findAll(message).map {
        val email = it.groupValues[2].trim()
        val login = if (email.endsWith("@users.noreply.github.com", true)) email.substringBefore('@').substringAfter('+') else null
        WebhookUser(login = login, name = it.groupValues[1].trim(), email = email)
    }.filter(::human).toList()

    fun notes(text: String) = text.lineSequence().filterNot {
        it.contains("[bot]", ignoreCase = true) || attribution.containsMatchIn(it) && blocked.containsMatchIn(it)
    }.joinToString("\n").trim()
}
