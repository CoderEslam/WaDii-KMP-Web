package com.wadii.core.network

import com.wadii.core.i18n.tr
/**
 * Business error codes of the backend (API_REFERENCE §1.3, backend `common/error/ErrorCode`). The wire value is
 * kept as a string on [com.wadii.utils.RequestState.Error.apiCode]; this object only gives the known names a
 * type-safe spelling and maps them to sentences a user can act on. Unknown codes fall back to the server message.
 */
object ErrorCodes {
    const val VALIDATION_FAILED = "VALIDATION_FAILED"
    const val MALFORMED_REQUEST = "MALFORMED_REQUEST"
    const val UNAUTHENTICATED = "UNAUTHENTICATED"
    const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    const val TOKEN_EXPIRED = "TOKEN_EXPIRED"
    const val TOKEN_INVALID = "TOKEN_INVALID"
    const val ACCESS_DENIED = "ACCESS_DENIED"
    const val ACCOUNT_SUSPENDED = "ACCOUNT_SUSPENDED"
    const val NOT_FOUND = "NOT_FOUND"
    const val CONFLICT = "CONFLICT"
    const val CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION"
    const val PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"
    const val EMAIL_ALREADY_USED = "EMAIL_ALREADY_USED"
    const val ORDER_INVALID_STATE = "ORDER_INVALID_STATE"
    const val OFFER_EXPIRED = "OFFER_EXPIRED"
    const val RESPONSE_ALREADY_ACCEPTED = "RESPONSE_ALREADY_ACCEPTED"
    const val RESPONSE_NOT_PENDING = "RESPONSE_NOT_PENDING"
    const val RATING_ALREADY_EXISTS = "RATING_ALREADY_EXISTS"
    const val NETWORK = "NETWORK"
    const val PARSE = "PARSE"

    /** Codes after which the screen must re-fetch, because the server state moved on (§13 of the frontend brief). */
    val staleState = setOf(
        ORDER_INVALID_STATE, OFFER_EXPIRED, RESPONSE_ALREADY_ACCEPTED, RESPONSE_NOT_PENDING,
        CONCURRENT_MODIFICATION, "ORDER_DEADLINE_PASSED", "PAYMENT_INVALID_STATE", "REFUND_INVALID_STATE",
        "DISPUTE_INVALID_STATE", "APPOINTMENT_INVALID_STATE", "CHARGE_INVALID_STATE",
        "WARRANTY_CLAIM_INVALID_STATE", "RETURN_INVALID_STATE"
    )

    /**
     * Codes whose server message carries the specifics a user needs ("At most 300.00 can be refunded",
     * "warranty must be at least 7 days", "change endAt first"). For these the server sentence wins.
     */
    private val serverMessageFirst = setOf(
        CONFLICT, VALIDATION_FAILED, "REFUND_AMOUNT_INVALID", "POLICY_VIOLATES_PLATFORM_RULES", "INVALID_EXPIRY",
        "APPOINTMENT_OUTSIDE_WORKING_HOURS", "PAYMENT_PROOF_LIMIT"
    )

    /** Codes that end the session. */
    val sessionEnded = setOf(UNAUTHENTICATED, TOKEN_EXPIRED, TOKEN_INVALID, ACCOUNT_SUSPENDED)

    /** English keys; translated with [tr] when a message is produced. */
    private val friendly = mapOf(
        VALIDATION_FAILED to "Some fields need fixing.",
        MALFORMED_REQUEST to "The request couldn't be read. Please try again.",
        UNAUTHENTICATED to "Please sign in to continue.",
        INVALID_CREDENTIALS to "That email and password don't match.",
        TOKEN_EXPIRED to "Your session expired. Please sign in again.",
        TOKEN_INVALID to "Your session ended. Please sign in again.",
        ACCESS_DENIED to "You don't have permission to do that.",
        ACCOUNT_SUSPENDED to "This account is suspended. Contact support.",
        "ADMIN_REGISTRATION_FORBIDDEN" to "Admin accounts can't be created here.",
        NOT_FOUND to "We couldn't find that. It may have been removed.",
        CONFLICT to "That conflicts with existing data.",
        CONCURRENT_MODIFICATION to "Someone changed this at the same time. We reloaded the latest version.",
        PAYLOAD_TOO_LARGE to "That file is too large.",
        INTERNAL_ERROR to "The server had a problem. Please try again in a moment.",
        EMAIL_ALREADY_USED to "An account with this email already exists.",
        "FILE_REQUIRED" to "Choose a file first.",
        "FILE_TYPE_NOT_ALLOWED" to "That file type isn't allowed here.",
        "FILE_CONTENT_MISMATCH" to "That file's content doesn't match its type.",
        "PROVIDER_NOT_FOUND" to "That provider no longer exists.",
        "PROVIDER_NOT_ELIGIBLE" to "This provider isn't taking orders right now.",
        "PROVIDER_SERVICES_MISMATCH" to "This provider doesn't offer every service you picked.",
        "PROVIDER_ALREADY_EXISTS" to "You already have a provider profile.",
        "PAYMENT_ACCOUNT_MISSING" to "The provider hasn't set up this payment method yet. Pick another one.",
        "ORDER_NOT_FOUND" to "That order doesn't exist or isn't yours.",
        ORDER_INVALID_STATE to "This order has moved on. We reloaded it.",
        "ORDER_DEADLINE_PASSED" to "The deadline for offers on this order has passed.",
        "ORDER_NOT_FULLY_PAID" to "Everything due must be paid first.",
        "SELF_ORDER_FORBIDDEN" to "You can't order from your own provider profile.",
        "RESPONSE_NOT_FOUND" to "That offer no longer exists.",
        "RESPONSE_ALREADY_EXISTS" to "You already sent an offer on this order.",
        "RESPONSE_NOT_TARGETED" to "You weren't invited to this order, or the invitation ended.",
        RESPONSE_NOT_PENDING to "Only pending offers can change.",
        OFFER_EXPIRED to "This offer has expired.",
        RESPONSE_ALREADY_ACCEPTED to "Another offer was already accepted for this order.",
        "RESPONSE_ORDER_MISMATCH" to "That offer belongs to a different order.",
        "INVALID_EXPIRY" to "The offer must stay open between 1 hour and 7 days.",
        "APPOINTMENT_NOT_FOUND" to "There's no appointment yet.",
        "APPOINTMENT_OUTSIDE_WORKING_HOURS" to "That time is outside the branch's working hours.",
        "APPOINTMENT_IN_PAST" to "Pick a time in the future.",
        "APPOINTMENT_INVALID_STATE" to "The appointment can't change right now.",
        "NO_SHOW_TOO_EARLY" to "You can report a no-show 30 minutes after the appointment starts.",
        "POLICY_VIOLATES_PLATFORM_RULES" to "This policy is weaker than the platform rules allow.",
        "PAYMENT_NOT_FOUND" to "That payment doesn't exist.",
        "PAYMENT_INVALID_STATE" to "This payment can't change right now. We reloaded it.",
        "PAYMENT_METHOD_NOT_SUPPORTED" to "That payment method isn't available yet.",
        "PAYMENT_METHOD_REQUIRED" to "Choose a payment method first.",
        "PAYMENT_NOTHING_DUE" to "Nothing is due on this order.",
        "PAYMENT_PROOF_LIMIT" to "You've reached the limit of proofs for this payment.",
        "PAYMENT_PROOF_NOT_ALLOWED" to "Proofs are only for Vodafone Cash and InstaPay.",
        "REFUND_NOT_FOUND" to "That refund doesn't exist.",
        "REFUND_AMOUNT_INVALID" to "That's more than can be refunded.",
        "REFUND_INVALID_STATE" to "A refund isn't possible right now.",
        "CHARGE_NOT_FOUND" to "That charge doesn't exist.",
        "CHARGE_INVALID_STATE" to "That charge was already decided.",
        "INVOICE_NOT_FOUND" to "The invoice is issued when the order is completed.",
        "DISPUTE_NOT_FOUND" to "That dispute doesn't exist.",
        "DISPUTE_INVALID_STATE" to "This dispute can't change right now.",
        "DISPUTE_ALREADY_OPEN" to "There's already an open dispute of this type on the order.",
        "WARRANTY_NOT_FOUND" to "This order has no warranty.",
        "WARRANTY_EXPIRED" to "The warranty has expired.",
        "WARRANTY_CLAIM_INVALID_STATE" to "This claim can't change right now.",
        "RETURN_NOT_FOUND" to "That return doesn't exist.",
        "RETURN_INVALID_STATE" to "This return can't change right now.",
        "RETURN_WINDOW_CLOSED" to "The return window has closed.",
        "RATING_NOT_ALLOWED" to "You can rate once the order is completed.",
        RATING_ALREADY_EXISTS to "You already rated this order.",
        "ALREADY_FOLLOWING" to "You already follow this provider.",
        "OFFER_ALREADY_SAVED" to "This offer is already saved.",
        "CONVERSATION_NOT_FOUND" to "There's no chat for this order yet.",
        NETWORK to "Can't reach the server. Check your connection and try again.",
        PARSE to "We couldn't read the server's answer."
    )

    /** The sentence to show for [code]; falls back to the server's own message, then to a generic line. */
    fun messageFor(code: String?, serverMessage: String?, httpStatus: Int): String =
        serverMessage?.takeIf { code in serverMessageFirst && it.isNotBlank() }
            ?: friendly[code]?.let { tr(it) }
            ?: serverMessage?.takeIf { it.isNotBlank() }
            ?: when (httpStatus) {
                401 -> tr(friendly.getValue(UNAUTHENTICATED))
                403 -> tr(friendly.getValue(ACCESS_DENIED))
                404 -> tr(friendly.getValue(NOT_FOUND))
                409 -> tr("That isn't possible in the current state.")
                413 -> tr(friendly.getValue(PAYLOAD_TOO_LARGE))
                422 -> tr("That isn't allowed.")
                in 500..599 -> tr(friendly.getValue(INTERNAL_ERROR))
                else -> tr("Something went wrong (code {0}).", httpStatus)
            }
}
