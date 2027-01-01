package com.aritraflix.app.data.remote

/** A pasted GitHub page is not a file: find the manifest it stands for. */
object GithubSourceUrls {
    private val github = Regex(
        """^(?:https?://)?(?:www\.)?github\.com/([\w.-]+)/([\w.-]+?)(?:\.git)?(?:/tree/([^?#]+?))?/?(?:[?#].*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val bareFile = Regex(
        """^(?:https?://)?(?:www\.)?github\.com/([\w.-]+)/([\w.-]+)/(manifest\.json|repo\.json|plugins\.json)$""",
        RegexOption.IGNORE_CASE
    )
    private val files = listOf("manifest.json", "repo.json", "plugins.json")

    /** Raw file addresses to try in order; empty when [url] is not a GitHub repository or folder. */
    fun candidates(url: String): List<String> {
        val clean = url.trim()
        bareFile.matchEntire(clean)?.let {
            val (owner, repo, file) = it.destructured
            return listOf("https://raw.githubusercontent.com/$owner/$repo/HEAD/$file")
        }
        val match = github.matchEntire(clean) ?: return emptyList()
        val (owner, repo, tree) = match.destructured
        val base = "https://raw.githubusercontent.com/$owner/$repo/${tree.ifBlank { "HEAD" }}"
        return files.map { "$base/$it" }
    }
}
