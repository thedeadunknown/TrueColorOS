package com.truecoloros.app.update

/**
 * Release bodies are written in Markdown. The update sheet and the notification use plain text,
 * so headings, emphasis, bullets and links are flattened instead of showing raw markers.
 */
object UpdateNotes {
    private val HIDDEN = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
    private val HEADING = Regex("""^[ \t]{0,3}#{1,6}[ \t]*""", RegexOption.MULTILINE)
    private val BULLET = Regex("""^[ \t]*[-*+][ \t]+""", RegexOption.MULTILINE)
    private val LINK = Regex("""\[([^\]]+)]\((?:https?://)?[^)\s]+\)""")
    private val IMAGE = Regex("""!\[[^\]]*]\([^)]*\)""")
    private val BOLD = Regex("""(\*\*|__)(.+?)\1""", RegexOption.DOT_MATCHES_ALL)
    private val ITALIC = Regex("""(?<![\w*_])([*_])(?!\s)(.+?)(?<!\s)\1(?![\w*_])""", RegexOption.DOT_MATCHES_ALL)
    private val CODE = Regex("""`([^`\n]+)`""")
    private val RULE = Regex("""^[ \t]*([-*_])(?:[ \t]*\1){2,}[ \t]*$""", RegexOption.MULTILINE)
    private val BLANK_RUN = Regex("""\n{3,}""")

    fun toPlainText(notes: String): String =
        notes
            .replace(HIDDEN, "")
            .replace(IMAGE, "")
            .replace(LINK) { it.groupValues[1] }
            .replace(RULE, "")
            .replace(HEADING, "")
            .replace(BULLET, "• ")
            .replace(BOLD) { it.groupValues[2] }
            .replace(ITALIC) { it.groupValues[2] }
            .replace(CODE) { it.groupValues[1] }
            .replace(BLANK_RUN, "\n\n")
            .trim()
}
