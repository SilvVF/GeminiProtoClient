package ios.silv.gembrowse

/** Every bar action, so button labels and typed commands can't drift apart. */
enum class BarAction(
    val label: String,
    val glyph: String,
    private vararg val aliases: String,
) {
    Home("home", "~"),
    Settings("settings", ":set"),
    Incognito("incog", "#", "incognito"),
    History("history", "!!"),
    Bookmarks("bookmarks", "bm"),
    NewTab("add", "+", "new"),
    Tabs("tabs", "ls");

    fun matches(input: String): Boolean =
        input.equals(label, ignoreCase = true) ||
                input.equals(glyph, ignoreCase = true) ||
                aliases.any { it.equals(input, ignoreCase = true) }

    fun startsWith(prefix: String): Boolean =
        (listOf(label, glyph) + aliases).any { it.startsWith(prefix, ignoreCase = true) }

    companion object {
        fun find(input: String): BarAction? = entries.firstOrNull { it.matches(input) }
    }
}

sealed interface TerminalCommand {
    data class Run(val action: BarAction) : TerminalCommand
    data object Back : TerminalCommand
    data class Open(val address: String) : TerminalCommand
}

private val whitespace = Regex("\\s+")

/** Returns null when the input isn't a command and should be opened as typed. */
fun parseTerminalCommand(input: String): TerminalCommand? {
    val text = input.trim()

    BarAction.find(text)?.let { return TerminalCommand.Run(it) }
    if (text.equals("cd..", ignoreCase = true)) return TerminalCommand.Back

    val parts = text.split(whitespace, limit = 2)
    if (!parts[0].equals("cd", ignoreCase = true)) return null

    val raw = parts.getOrNull(1).orEmpty()
    // "cd settings/" should match "settings"; a bare "/" becomes "" (home)
    return when (val target = raw.trimEnd('/')) {
        "", "~" -> TerminalCommand.Run(BarAction.Home)
        "..", "-" -> TerminalCommand.Back
        else -> BarAction.find(target)
            ?.let { TerminalCommand.Run(it) }
            ?: TerminalCommand.Open(raw)
    }
}

/** [input] is what gets submitted on tap, [hint] is shown beside it. */
data class CommandSuggestion(val input: String, val hint: String)

private val cdSuggestions: List<CommandSuggestion> =
    listOf(CommandSuggestion("cd ..", "back")) +
            listOf(BarAction.Home, BarAction.Settings, BarAction.History, BarAction.Bookmarks)
                .map { CommandSuggestion("cd ${it.label}", it.glyph) }

fun suggestCommands(input: String): List<CommandSuggestion> {
    val text = input.trim().replace(whitespace, " ")
    if (text.isEmpty()) return emptyList()

    val actions = BarAction.entries
        .filter { it.startsWith(text) }
        .map { CommandSuggestion(it.label, it.glyph) }

    return actions + cdSuggestions.filter { it.input.startsWith(text, ignoreCase = true) }
}