package com.example.commands

import android.content.Context
import com.example.R
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.transports.AccessResponse
import com.example.transports.Transport
import com.example.utils.Notifications

class CommandHandler(
    private val transport: Transport,
    private val showUsageNotification: Boolean = true
) {
    suspend fun execute(context: Context, rawCommand: String): String {
        val settings = SettingsRepository.getInstance(context)
        val trigger = settings.getTriggerWord()
        val commands = availableCommands(context)
        val help = commands.last()
        val parser = CommandParser(trigger, help, commands) { settings.hashLocalPassword(it) }

        return when (val parsed = parser.parse(rawCommand)) {
            is ParserResult.Success -> {
                when (transport.isAllowed(parsed)) {
                    AccessResponse.ALLOWED -> Unit
                    AccessResponse.DENIED_EXISTS -> {
                        val msg = context.getString(R.string.cmd_missing_fmd_permissions, parsed.command.keyword)
                        context.fmdLog().add("WARN", "CommandHandler", "Denied ${parsed.command.keyword} for ${transport.getDestinationLabel()}")
                        transport.send(context, msg)
                        return msg
                    }
                    AccessResponse.DENIED_UNKNOWN -> {
                        context.fmdLog().add("WARN", "CommandHandler", "Ignored unknown requester on ${transport.getDestinationLabel()}")
                        return "Ignored unauthorized requester."
                    }
                }
                if (showUsageNotification) {
                    Notifications.show(
                        context,
                        "FMD command executed",
                        "\"$rawCommand\" from ${transport.getDestinationLabel()}",
                        Notifications.CHANNEL_USAGE
                    )
                }
                context.fmdLog().add("INFO", "CommandHandler", "Executing \"${parsed.command.keyword}\" via ${transport.getDestinationLabel()}")
                parsed.command.execute(parsed.args, transport)
                "Executed: ${parsed.command.keyword}"
            }
            is ParserResult.EmptyInvalid -> "Invalid or empty command."
            is ParserResult.TriggerWordMismatch ->
                "Trigger word mismatch: expected \"${parsed.expected}\" but got \"${parsed.actual}\"."
        }
    }
}
