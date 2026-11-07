package com.wadii.core.network

import com.wadii.core.i18n.tr

/**
 * Stable error codes of API_V1 §15. The wire value is kept on [com.wadii.utils.RequestState.Error.apiCode]; screens
 * branch on it, never on the message. This object maps the known codes to sentences a user can act on; unknown codes
 * fall back to the server message.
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
    const val RATE_LIMITED = "RATE_LIMITED"
    const val PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"
    const val PROVIDER_NOT_FOUND = "PROVIDER_NOT_FOUND"
    const val VEHICLE_REQUIRED = "VEHICLE_REQUIRED"
    const val ORDER_INVALID_STATE = "ORDER_INVALID_STATE"
    const val OFFER_EXPIRED = "OFFER_EXPIRED"
    const val OFFER_NOT_PENDING = "OFFER_NOT_PENDING"
    const val SLOT_FULL = "SLOT_FULL"
    const val OUTSIDE_WORKING_HOURS = "OUTSIDE_WORKING_HOURS"
    const val LISTING_LIMIT_REACHED = "LISTING_LIMIT_REACHED"

    /** Client-side codes for transport failures. */
    const val NETWORK = "NETWORK"
    const val PARSE = "PARSE"

    /** Codes after which the screen must re-fetch, because the server state moved on. */
    val staleState = setOf(
        ORDER_INVALID_STATE, OFFER_EXPIRED, OFFER_NOT_PENDING, CONCURRENT_MODIFICATION, "ITEM_NOT_OPEN",
        "OFFER_LOCKED", "REQUEST_NOT_EDITABLE", "REQUEST_DEADLINE_PASSED", "CASH_INVALID_STATE", "CLAIM_INVALID_STATE",
        "DISPUTE_INVALID_STATE", "LISTING_INVALID_STATE", "LEDGER_INVALID_STATE", "APPLICATION_INVALID_STATE",
        "APPLICATION_NOT_EDITABLE", "WARRANTY_NOT_ACTIVE", "RATING_ALREADY_EXISTS"
    )

    /** Codes whose server sentence carries specifics the user needs (field limits, which rule failed). */
    private val serverMessageFirst = setOf(VALIDATION_FAILED, CONFLICT, "INVALID_EXPIRY", "CONFIG_INVALID", MALFORMED_REQUEST)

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
        NOT_FOUND to "We couldn't find that. It may have been removed.",
        CONFLICT to "That conflicts with existing data.",
        CONCURRENT_MODIFICATION to "Someone changed this at the same time. We reloaded the latest version.",
        RATE_LIMITED to "Too many attempts. Wait a minute and try again.",
        PAYLOAD_TOO_LARGE to "That file is too large. The limit is 10 MB.",
        INTERNAL_ERROR to "The server had a problem. Please try again in a moment.",
        "EMAIL_ALREADY_USED" to "An account with this email already exists.",
        "PHONE_ALREADY_USED" to "An account with this phone number already exists.",
        "FILE_REQUIRED" to "Choose a file first.",
        "FILE_TYPE_NOT_ALLOWED" to "That file type isn't allowed here. Use JPG, PNG or WebP (PDF for documents).",
        "FILE_CONTENT_MISMATCH" to "That file's content doesn't match its type.",
        PROVIDER_NOT_FOUND to "There's no provider profile yet.",
        "PROVIDER_NOT_ACTIVE" to "Your provider account isn't active, so this isn't available.",
        "PROVIDER_NOT_ELIGIBLE" to "This provider can't take this request right now.",
        "APPLICATION_NOT_EDITABLE" to "The application can only change while it's a draft or after a rejection.",
        "APPLICATION_INCOMPLETE" to "Add at least one service and one document before submitting.",
        "APPLICATION_INVALID_STATE" to "The application has moved on. We reloaded it.",
        "CATEGORY_NOT_FOUND" to "That service category doesn't exist.",
        VEHICLE_REQUIRED to "One of the services you picked needs your vehicle details.",
        "REQUEST_NOT_FOUND" to "That request doesn't exist or isn't yours.",
        "REQUEST_NOT_EDITABLE" to "This request already has offers, so it can't be edited.",
        "REQUEST_DEADLINE_PASSED" to "The response deadline for this request has passed.",
        "ITEM_NOT_OPEN" to "This service item is no longer open.",
        "NOT_TARGETED" to "This request wasn't sent to you.",
        "CATEGORY_NOT_OFFERED" to "You don't offer one of these services. Update your services first.",
        "OFFER_ALREADY_EXISTS" to "You already sent an offer on this request. Edit it instead.",
        "OFFER_NOT_FOUND" to "That offer doesn't exist.",
        "OFFER_LOCKED" to "A line of this offer was accepted, so it can't change.",
        OFFER_NOT_PENDING to "This offer line is no longer pending.",
        OFFER_EXPIRED to "This offer has expired.",
        "INVALID_EXPIRY" to "The validity period is outside the allowed range.",
        "SELF_DEALING_FORBIDDEN" to "You can't accept an offer from your own provider account.",
        OUTSIDE_WORKING_HOURS to "That time is outside the branch's working hours.",
        SLOT_FULL to "That time slot is full. Pick another time.",
        "APPOINTMENT_IN_PAST" to "Pick a time in the future.",
        "ORDER_NOT_FOUND" to "That order doesn't exist or isn't yours.",
        ORDER_INVALID_STATE to "This order has moved on. We reloaded it.",
        "NO_SHOW_TOO_EARLY" to "It's too early to report a no-show. Wait until the grace period after the appointment ends.",
        "CASH_INVALID_STATE" to "The cash record can't change right now. We reloaded it.",
        "RATING_NOT_ALLOWED" to "You can rate once you've confirmed the service is completed.",
        "RATING_ALREADY_EXISTS" to "You already rated this order.",
        "WARRANTY_NOT_FOUND" to "That warranty doesn't exist.",
        "WARRANTY_NOT_ACTIVE" to "This warranty isn't active.",
        "CLAIM_INVALID_STATE" to "This claim can't change right now. We reloaded it.",
        "DISPUTE_NOT_FOUND" to "That dispute doesn't exist.",
        "DISPUTE_INVALID_STATE" to "This dispute can't change right now.",
        "DISPUTE_ALREADY_OPEN" to "There's already an open dispute for this.",
        "LISTING_NOT_FOUND" to "That listing doesn't exist.",
        "LISTING_INVALID_STATE" to "This listing can't change in its current status.",
        LISTING_LIMIT_REACHED to "You've reached your limit of active listings. Close or mark one sold first.",
        "LEDGER_INVALID_STATE" to "This entry can't change in its current status.",
        "CONFIG_INVALID" to "Those settings aren't valid.",
        "CONVERSATION_NOT_FOUND" to "That conversation doesn't exist.",
        "SUBSCRIPTION_RESTRICTED" to "Your subscription is overdue, so this is restricted until it's paid.",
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
                429 -> tr(friendly.getValue(RATE_LIMITED))
                in 500..599 -> tr(friendly.getValue(INTERNAL_ERROR))
                else -> tr("Something went wrong (code {0}).", httpStatus)
            }
}
