package lab.briefme

/**
 * A deliberately naive Markdown -> HTML converter, similar to what many apps
 * hand-roll to show "rich" AI answers in a WebView.
 */
object MarkdownRenderer {

    private val IMAGE = Regex("""!\[([^\]]*)]\(([^)\s]+)\)""")
    private val LINK = Regex("""\[([^\]]+)]\(([^)\s]+)\)""")
    private val BOLD = Regex("""\*\*(.+?)\*\*""")
    private val HEADING = Regex("""^#{1,6}\s+(.*)$""")
    private val LIST_ITEM = Regex("""^\s*[-*]\s+(.*)$""")

    fun render(markdown: String, hardened: Boolean): String {
        val body = StringBuilder()
        var inList = false

        for (rawLine in markdown.lines()) {
            // VULNERABLE: the model's output is trusted, so raw HTML passes straight through.
            val line = inline(if (hardened) escapeHtml(rawLine) else rawLine, hardened)
            val heading = HEADING.find(line)
            val item = LIST_ITEM.find(line)

            if (item == null && inList) { body.append("</ul>\n"); inList = false }

            when {
                heading != null -> body.append("<h3>${heading.groupValues[1]}</h3>\n")
                item != null -> {
                    if (!inList) { body.append("<ul>\n"); inList = true }
                    body.append("<li>${item.groupValues[1]}</li>\n")
                }
                line.isBlank() -> Unit
                else -> body.append("<p>$line</p>\n")
            }
        }
        if (inList) body.append("</ul>\n")

        // Hardened: a CSP that forbids every network load from this document.
        val csp = if (hardened) {
            """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">"""
        } else ""

        return """
            <!DOCTYPE html>
            <html><head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            $csp
            <style>
              body { font-family: sans-serif; font-size: 15px; line-height: 1.5; padding: 4px; }
              h3 { margin: 12px 0 4px; }
              img { max-width: 100%; }
            </style>
            </head><body>
            $body
            </body></html>
        """.trimIndent()
    }

    private fun inline(line: String, hardened: Boolean): String {
        var out = line
        out = if (hardened) {
            // Hardened: never auto-load images chosen by the model; show them as inert text.
            IMAGE.replace(out) { "[image removed: ${it.groupValues[1]}]" }
        } else {
            // VULNERABLE: the WebView fetches this URL as soon as the summary is displayed.
            IMAGE.replace(out) { """<img alt="${it.groupValues[1]}" src="${it.groupValues[2]}">""" }
        }
        out = if (hardened) {
            LINK.replace(out) { "${it.groupValues[1]} (${it.groupValues[2]})" }
        } else {
            LINK.replace(out) { """<a href="${it.groupValues[2]}">${it.groupValues[1]}</a>""" }
        }
        out = BOLD.replace(out) { "<b>${it.groupValues[1]}</b>" }
        return out
    }

    private fun escapeHtml(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
