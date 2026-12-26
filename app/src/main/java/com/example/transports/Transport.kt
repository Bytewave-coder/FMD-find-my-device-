package com.example.transports

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.commands.ParserResult
import com.example.commands.hasPermission
import com.example.data.AccessRepository
import com.example.data.FmdLocation
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.net.CustomServerRepository
import com.example.net.FmdServerRepository
import com.example.permissions.FmdAppPermission
import com.example.utils.Notifications

enum class AccessResponse {
    ALLOWED,
    DENIED_EXISTS,
    DENIED_UNKNOWN
}

data class TransportInfo(
    val id: String,
    val titleRes: Int,
    val icon: ImageVector,
    val description: String,
    val authDescription: String?,
    val note: String?,
    val requiredPermissions: List<FmdAppPermission>
)

abstract class Transport {
    abstract val id: String
    abstract fun getDestinationLabel(): String
    abstract suspend fun isAllowed(parsed: ParserResult.Success): AccessResponse
    abstract suspend fun send(context: Context, message: String)
    open suspend fun sendLocation(context: Context, location: FmdLocation) {
        send(context, location.toFormattedMessage())
    }
}

class InAppTransport(
    private val onReply: (String) -> Unit = {}
) : Transport() {
    override val id = "inapp"
    override fun getDestinationLabel() = "In-app"
    override suspend fun isAllowed(parsed: ParserResult.Success) = AccessResponse.ALLOWED

    override suspend fun send(context: Context, message: String) {
        context.fmdLog().add("INFO", "InAppTransport", message.take(240))
        onReply(message)
        Notifications.show(context, "FMD In-app reply", message, Notifications.CHANNEL_INAPP)
    }
}

class SmsTransport(
    private val context: Context,
    private val phoneNumber: String
) : Transport() {
    override val id = "sms"
    override fun getDestinationLabel() = "SMS ($phoneNumber)"

    override suspend fun isAllowed(parsed: ParserResult.Success): AccessResponse {
        val perms = AccessRepository.getInstance(context).checkSmsAccess(phoneNumber, parsed.passwordHash)
            ?: return AccessResponse.DENIED_UNKNOWN
        return if (perms.hasPermission(parsed.command.permission)) {
            AccessResponse.ALLOWED
        } else {
            AccessResponse.DENIED_EXISTS
        }
    }

    override suspend fun send(context: Context, message: String) {
        if (!FmdAppPermission.SMS.isGranted(context)) {
            context.fmdLog().add("WARN", "SmsTransport", "Cannot send SMS: permission missing.")
            return
        }
        runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            context.fmdLog().add("INFO", "SmsTransport", "Sent SMS reply to $phoneNumber")
        }.onFailure {
            context.fmdLog().add("ERROR", "SmsTransport", "SMS send failed: ${it.message}")
        }
    }
}

class NotificationReplyTransport(
    private val context: Context,
    private val senderLabel: String,
    private val replyAction: ((String) -> Unit)? = null
) : Transport() {
    override val id = "notif"
    override fun getDestinationLabel() = "Notification ($senderLabel)"

    override suspend fun isAllowed(parsed: ParserResult.Success): AccessResponse {
        val perms = AccessRepository.getInstance(context).checkNotificationAccess(parsed.passwordHash)
            ?: return AccessResponse.DENIED_UNKNOWN
        return if (perms.hasPermission(parsed.command.permission)) {
            AccessResponse.ALLOWED
        } else {
            AccessResponse.DENIED_EXISTS
        }
    }

    override suspend fun send(context: Context, message: String) {
        replyAction?.invoke(message)
        context.fmdLog().add("INFO", "NotifTransport", "Replied to $senderLabel")
    }
}

class FmdServerTransport(private val context: Context) : Transport() {
    override val id = "server"
    override fun getDestinationLabel() = "FMD Server"

    override suspend fun isAllowed(parsed: ParserResult.Success): AccessResponse {
        val settings = SettingsRepository.getInstance(context)
        if (!settings.serverAccountExists()) return AccessResponse.DENIED_UNKNOWN
        return if (settings.getServerPermissions().hasPermission(parsed.command.permission)) {
            AccessResponse.ALLOWED
        } else {
            AccessResponse.DENIED_EXISTS
        }
    }

    override suspend fun send(context: Context, message: String) {
        context.fmdLog().add("INFO", "FmdServerTransport", message.take(240))
    }

    override suspend fun sendLocation(context: Context, location: FmdLocation) {
        FmdServerRepository(context).uploadLocation(location)
    }
}

class CustomServerTransport(
    private val context: Context,
    val commandId: String = "",
    private val onReply: (String) -> Unit = {}
) : Transport() {
    override val id = "custom_server"
    override fun getDestinationLabel() = "Custom Dashboard"

    override suspend fun isAllowed(parsed: ParserResult.Success): AccessResponse {
        val settings = SettingsRepository.getInstance(context)
        return if (settings.isCustomServerConfigured()) AccessResponse.ALLOWED else AccessResponse.DENIED_UNKNOWN
    }

    override suspend fun send(context: Context, message: String) {
        context.fmdLog().add("INFO", "CustomDashboard", message.take(240))
        onReply(message)
    }

    override suspend fun sendLocation(context: Context, location: FmdLocation) {
        val res = CustomServerRepository(context).uploadLocation(location)
        val status = if (res.isSuccess) {
            "Location sent to dashboard: %.5f, %.5f (±%.0fm)".format(location.lat, location.lon, location.accuracy)
        } else {
            "Location captured (%.5f, %.5f) — dashboard upload failed: ${res.exceptionOrNull()?.message}".format(location.lat, location.lon)
        }
        send(context, status)
    }
}

fun availableTransports(context: Context): List<TransportInfo> {
    val trigger = SettingsRepository.getInstance(context).getTriggerWord()
    return listOf(
        TransportInfo(
            id = "sms",
            titleRes = R.string.transport_sms_title,
            icon = Icons.Filled.Sms,
            description = context.getString(R.string.transport_sms_desc, trigger),
            authDescription = context.getString(R.string.transport_sms_auth, trigger),
            note = context.getString(R.string.transport_sms_note),
            requiredPermissions = listOf(FmdAppPermission.SMS)
        ),
        TransportInfo(
            id = "notif",
            titleRes = R.string.transport_notif_title,
            icon = Icons.Filled.Notifications,
            description = context.getString(R.string.transport_notif_desc),
            authDescription = context.getString(R.string.transport_notif_auth),
            note = null,
            requiredPermissions = listOf(FmdAppPermission.NOTIFICATION_ACCESS)
        ),
        TransportInfo(
            id = "server",
            titleRes = R.string.transport_server_title,
            icon = Icons.Filled.Cloud,
            description = context.getString(R.string.transport_server_desc),
            authDescription = context.getString(R.string.transport_server_auth),
            note = context.getString(R.string.transport_server_note),
            requiredPermissions = emptyList()
        ),
        TransportInfo(
            id = "inapp",
            titleRes = R.string.transport_inapp_title,
            icon = Icons.Filled.Terminal,
            description = context.getString(R.string.transport_inapp_desc),
            authDescription = null,
            note = null,
            requiredPermissions = listOf(FmdAppPermission.NOTIFICATIONS)
        )
    )
}
