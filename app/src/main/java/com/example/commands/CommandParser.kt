package com.example.commands

sealed class ParserResult {
    data class Success(
        val triggerWord: String,
        val passwordHash: String?,
        val command: FmdCommand,
        val args: List<String>
    ) : ParserResult()

    data object EmptyInvalid : ParserResult()

    data class TriggerWordMismatch(
        val actual: String,
        val expected: String
    ) : ParserResult()
}

/**
 * Parses a raw command string such as "fmd mypass locate gps" into a [ParserResult].
 */
class CommandParser(
    private val expectedTriggerWord: String,
    private val helpCommand: FmdCommand,
    private val availableCommands: List<FmdCommand>,
    private val hashPassword: suspend (String) -> String
) {
    suspend fun parse(raw: String): ParserResult {
        val tokens = splitBySpaceWithQuotes(raw.trim())
        if (tokens.isEmpty()) return ParserResult.EmptyInvalid

        val first = tokens[0]
        if (!first.equals(expectedTriggerWord, ignoreCase = true)) {
            return ParserResult.TriggerWordMismatch(first, expectedTriggerWord)
        }

        if (tokens.size == 1) {
            return ParserResult.Success(expectedTriggerWord, null, helpCommand, emptyList())
        }

        // Prevent help reply loops when message contains many command keywords
        val keywordMatches = availableCommands.count { cmd ->
            raw.contains(cmd.keyword, ignoreCase = true)
        }
        if (keywordMatches >= 4) {
            return ParserResult.EmptyInvalid
        }

        val second = tokens[1]
        val secondIsCommand = availableCommands.any { it.keyword.equals(second, ignoreCase = true) }

        val passwordHash: String?
        val commandIndex: Int
        if (secondIsCommand) {
            passwordHash = null
            commandIndex = 1
        } else {
            passwordHash = hashPassword(second)
            if (tokens.size < 3) {
                return ParserResult.Success(expectedTriggerWord, passwordHash, helpCommand, emptyList())
            }
            commandIndex = 2
        }

        val keyword = tokens[commandIndex]
        val args = tokens.drop(commandIndex + 1)
        val matched = availableCommands.firstOrNull { it.keyword.equals(keyword, ignoreCase = true) }
            ?: helpCommand

        return ParserResult.Success(expectedTriggerWord, passwordHash, matched, args)
    }

    private fun splitBySpaceWithQuotes(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in input) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }
}
