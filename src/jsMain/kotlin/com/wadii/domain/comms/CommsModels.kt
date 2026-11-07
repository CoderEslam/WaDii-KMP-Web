package com.wadii.domain.comms

import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.ui.Icons
import com.wadii.ui.Tone

// ── Chat (API_REFERENCE §17, backend chat/ChatService) ─────────────────────────────────────────────

enum class MessageType { TEXT, IMAGE, AUDIO, SYSTEM, UNKNOWN;
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** `MessageView`. [senderId] is null for SYSTEM messages. */
data class ChatMessage(
    val id: Long,
    val conversationId: Long,
    val senderId: Long?,
    val type: MessageType,
    val text: String?,
    val hasFile: Boolean,
    val contentType: String?,
    val createdAt: String?,
    val readAt: String?
) {
    val isSystem: Boolean get() = type == MessageType.SYSTEM || senderId == null
    val isRead: Boolean get() = readAt != null
    /** Private path of the attachment (`GET /messages/{id}/file`), fetched with the token. */
    val filePath: String? get() = if (hasFile) "/messages/$id/file" else null
    /** One-line preview, mirroring what the server stores as `lastMessagePreview`. */
    val preview: String get() = when (type) {
        MessageType.IMAGE -> tr("Photo")
        MessageType.AUDIO -> tr("Voice message")
        else -> text.orEmpty()
    }
}

/**
 * `ConversationView`: one per order, between the customer ([customerId]) and the accepted provider's user
 * ([providerUserId]). The backend gives no names, avatars or per-conversation unread count.
 */
data class Conversation(
    val id: Long,
    val orderId: Long,
    val customerId: Long,
    val providerId: Long?,
    val providerUserId: Long,
    val lastMessageAt: String?,
    val lastMessagePreview: String?,
    val createdAt: String?
) {
    fun isParticipant(userId: Long?): Boolean = userId != null && (userId == customerId || userId == providerUserId)
    /** The other side as seen by [userId]; a non-participant (support admin) gets null. */
    fun counterpartLabel(userId: Long?): String = when (userId) {
        customerId -> tr("Provider")
        providerUserId -> tr("Customer")
        else -> tr("Customer and provider")
    }
}

/** STOMP `/user/queue/typing`. */
data class TypingSignal(val conversationId: Long, val userId: Long, val typing: Boolean)

/** STOMP `/user/queue/read-receipts`: [readBy] read everything the other side sent in [conversationId]. */
data class ReadReceipt(val conversationId: Long, val readBy: Long)

/** STOMP `/user/queue/errors`. */
data class RealtimeError(val code: String?, val message: String)

// ── Calls ──────────────────────────────────────────────────────────────────────────────────────────

enum class CallType { AUDIO, VIDEO, UNKNOWN;
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

enum class CallStatus { RINGING, ONGOING, ENDED, REJECTED, MISSED, UNKNOWN;
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** RTC vendor of the backend (`RtcTokenService.Vendor`). The web client uses LiveKit. */
enum class RtcVendor { AGORA, LIVEKIT }

data class Call(
    val id: Long,
    val conversationId: Long,
    val callerId: Long,
    val calleeId: Long,
    val type: CallType,
    val status: CallStatus,
    val channelName: String?,
    val startedAt: String?,
    val answeredAt: String?,
    val endedAt: String?,
    val durationSeconds: Long?
) {
    val isVideo: Boolean get() = type == CallType.VIDEO
}

/** Short-lived RTC credentials issued by the server for the caller's own uid. Never logged. */
data class RtcToken(val vendor: String?, val token: String, val channelName: String?, val uid: Long, val appId: String?, val url: String?)

data class CallSession(val call: Call, val token: RtcToken?)

enum class CallSignalKind { CALL_INVITE, CALL_ACCEPT, CALL_REJECT, CALL_END, UNKNOWN;
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** STOMP `/user/queue/calls`. */
data class CallSignal(val kind: CallSignalKind, val call: Call)

// ── Notifications (§19, backend notification/) ─────────────────────────────────────────────────────

/** Where a notification leads. Resolved in features/comms (it knows the screens). */
enum class NotificationTarget { ORDER, PAYMENT, REFUND, DISPUTE, PROVIDER, CHAT, NONE }

enum class NotificationType(private val en: String, val icon: String, val tone: Tone, val target: NotificationTarget) {
    ORDER_CREATED("Order created", Icons.PACKAGE, Tone.Info, NotificationTarget.ORDER),
    ORDER_TARGETED("New order request", Icons.INBOX, Tone.Brand, NotificationTarget.ORDER),
    NEW_RESPONSE("New offer", Icons.TAG, Tone.Brand, NotificationTarget.ORDER),
    RESPONSE_ACCEPTED("Offer accepted", Icons.HANDSHAKE, Tone.Success, NotificationTarget.ORDER),
    RESPONSE_DECLINED("Offer declined", Icons.X_CIRCLE, Tone.Neutral, NotificationTarget.ORDER),
    RESPONSE_EXPIRED("Offer expired", Icons.HOURGLASS, Tone.Neutral, NotificationTarget.ORDER),
    ORDER_EXPIRED("Order expired", Icons.HOURGLASS, Tone.Neutral, NotificationTarget.ORDER),
    ORDER_CANCELED("Order canceled", Icons.X_CIRCLE, Tone.Danger, NotificationTarget.ORDER),
    ORDER_STARTED("Service started", Icons.WRENCH, Tone.Info, NotificationTarget.ORDER),
    SERVICE_MARKED_DONE("Service done", Icons.CHECK_CIRCLE, Tone.Info, NotificationTarget.ORDER),
    ORDER_COMPLETED("Order completed", Icons.TROPHY, Tone.Success, NotificationTarget.ORDER),
    APPOINTMENT_SCHEDULED("Appointment set", Icons.CALENDAR, Tone.Info, NotificationTarget.ORDER),
    APPOINTMENT_RESCHEDULED("Appointment moved", Icons.CALENDAR, Tone.Warning, NotificationTarget.ORDER),
    NO_SHOW_REPORTED("No-show reported", Icons.FLAG, Tone.Danger, NotificationTarget.ORDER),
    PAYMENT_CREATED("Payment due", Icons.WALLET, Tone.Warning, NotificationTarget.PAYMENT),
    PAYMENT_PROOF_SUBMITTED("Payment proof", Icons.RECEIPT, Tone.Info, NotificationTarget.PAYMENT),
    PAYMENT_CONFIRMED("Payment confirmed", Icons.BANKNOTE, Tone.Success, NotificationTarget.PAYMENT),
    PAYMENT_REJECTED("Payment not received", Icons.ALERT, Tone.Danger, NotificationTarget.PAYMENT),
    PAYMENT_DISPUTED("Payment disputed", Icons.SCALE, Tone.Danger, NotificationTarget.DISPUTE),
    PAYMENT_EXPIRED("Payment expired", Icons.HOURGLASS, Tone.Neutral, NotificationTarget.PAYMENT),
    ADDITIONAL_CHARGE_REQUESTED("Extra charge requested", Icons.PLUS, Tone.Warning, NotificationTarget.ORDER),
    ADDITIONAL_CHARGE_DECIDED("Extra charge decided", Icons.CHECK, Tone.Info, NotificationTarget.ORDER),
    REFUND_REQUESTED("Refund", Icons.UNDO, Tone.Warning, NotificationTarget.REFUND),
    REFUND_UPDATED("Refund update", Icons.UNDO, Tone.Info, NotificationTarget.REFUND),
    DISPUTE_OPENED("Dispute opened", Icons.SCALE, Tone.Danger, NotificationTarget.DISPUTE),
    DISPUTE_UPDATED("Dispute update", Icons.SCALE, Tone.Warning, NotificationTarget.DISPUTE),
    WARRANTY_CLAIM("Warranty claim", Icons.SHIELD_CHECK, Tone.Warning, NotificationTarget.ORDER),
    RETURN_REQUEST("Return request", Icons.PACKAGE_RETURN, Tone.Warning, NotificationTarget.ORDER),
    NEW_MESSAGE("New message", Icons.CHAT, Tone.Brand, NotificationTarget.CHAT),
    PROVIDER_APPROVED("Provider approved", Icons.BADGE_CHECK, Tone.Success, NotificationTarget.PROVIDER),
    PROVIDER_REJECTED("Provider not approved", Icons.X_CIRCLE, Tone.Danger, NotificationTarget.PROVIDER),
    PROVIDER_SUSPENDED("Provider suspended", Icons.LOCK, Tone.Danger, NotificationTarget.PROVIDER),
    SYSTEM("WaDii", Icons.INFO, Tone.Neutral, NotificationTarget.NONE),
    UNKNOWN("Notification", Icons.BELL, Tone.Neutral, NotificationTarget.NONE);

    /** Display name in the UI language (the brand name is not translated). */
    val label: String get() = if (this == SYSTEM) en else tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/**
 * `NotificationView`. [data] is the server's free-form extra. No sender fills it today, so it is null in practice; if
 * one does it arrives as a Java `Map.toString()` such as `{disputeId=5}`, and [extra] is its parsed key/value form.
 */
data class AppNotification(
    val id: Long,
    val type: NotificationType,
    val title: String,
    val body: String,
    val orderId: Long?,
    val data: String?,
    val read: Boolean,
    val readAt: String?,
    val createdAt: String?
) {
    val extra: Map<String, String> get() = parseNotificationData(data)
    fun extraId(key: String): Long? = extra[key]?.toLongOrNull()
}

/** Accepts `{k=v, k2=v2}` (Java Map.toString) and flat JSON objects `{"k":"v","k2":2}`. */
fun parseNotificationData(raw: String?): Map<String, String> {
    val s = raw?.trim()?.removePrefix("{")?.removeSuffix("}")?.trim()
    if (s.isNullOrEmpty()) return emptyMap()
    return s.split(',').mapNotNull { part ->
        val sep = part.indexOfFirst { it == '=' || it == ':' }
        if (sep <= 0) null
        else part.substring(0, sep).trim().trim('"') to part.substring(sep + 1).trim().trim('"')
    }.toMap()
}
