package com.wadii.domain.shared

import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.ui.Tone

/**
 * Types shared across features. Feature-specific models live in `domain/<feature>/model`.
 * Everything here mirrors API_REFERENCE.md; unknown server values map to UNKNOWN.
 */

/** Order lifecycle (§6.1). The UI renders from this server value; it never computes a status. */
enum class OrderStatus(private val en: String, val tone: Tone) {
    CREATED("Created", Tone.Neutral),
    MATCHING("Finding providers", Tone.Warning),
    QUOTING("Waiting for offers", Tone.Warning),
    RESPONSES_AVAILABLE("Offers received", Tone.Brand),
    ACCEPTED("Accepted", Tone.Info),
    IN_PROGRESS("In progress", Tone.Info),
    COMPLETED("Completed", Tone.Success),
    CANCELED("Canceled", Tone.Danger),
    EXPIRED("Expired", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)
    val isTerminal: Boolean get() = this == COMPLETED || this == CANCELED || this == EXPIRED
    /** Still waiting for a provider (includes MATCHING, where nobody has been invited yet). */
    val isOpenForOffers: Boolean get() = this == MATCHING || this == QUOTING || this == RESPONSES_AVAILABLE
    /** The backend's `acceptsOffers()`: offers can be sent, accepted or declined only now. */
    val acceptsOffers: Boolean get() = this == QUOTING || this == RESPONSES_AVAILABLE

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** How the caller relates to an order (`OrderView.relation`, §6.3). Decides which actions a screen offers. */
enum class OrderRelation {
    CUSTOMER, ACCEPTED_PROVIDER, TARGETED_PROVIDER, ADMIN, UNKNOWN;

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** Provider invitation state on an order (§6.2). Shown to providers and admins only. */
enum class TargetStatus(private val en: String, val tone: Tone) {
    TARGETED("Invited", Tone.Brand),
    VIEWED("Viewed", Tone.Info),
    RESPONDED("Offer sent", Tone.Success),
    DECLINED("Declined", Tone.Neutral),
    EXPIRED("Expired", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/**
 * The minimum another feature needs to know about an order to render its section of the order screen
 * (payments, disputes, offers panel, chat). Built by the orders feature from `OrderView`.
 */
data class OrderRef(
    val id: Long,
    val status: OrderStatus,
    val relation: OrderRelation,
    val currency: String = "EGP",
    val acceptedResponseId: Long? = null,
    val acceptedProviderId: Long? = null,
    val completedAt: String? = null,
    /** True once the provider marked the job done (`providerCompletedAt` set). */
    val providerMarkedDone: Boolean = false
) {
    val isCustomer: Boolean get() = relation == OrderRelation.CUSTOMER
    val isAcceptedProvider: Boolean get() = relation == OrderRelation.ACCEPTED_PROVIDER
    val isAdmin: Boolean get() = relation == OrderRelation.ADMIN
    /** Customer or accepted provider. */
    val isParty: Boolean get() = isCustomer || isAcceptedProvider
}

/** `{id, name}` reference used across the API. */
data class NamedRef(val id: Long, val name: String)

/** Provider as embedded in offers, ratings and lists. */
data class ProviderSummary(
    val id: Long,
    val name: String,
    val image: String? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val verified: Boolean = false
)
