package com.wadii.domain.provider

import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.domain.shared.NamedRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.TargetStatus
import com.wadii.ui.Tone

/**
 * Provider workspace models (API_REFERENCE §5.3 / §5.4 / §7 / §20). Mirrors backend `provider/dto/ProviderDtos`
 * and `response/dto/ResponseDtos`. Unknown server values map to UNKNOWN.
 */

// ── Statuses ───────────────────────────────────────────────────────────────────────────────────────
/** Account status of a provider profile (backend `ProviderStatus`). */
enum class ProviderStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.Success),
    SUSPENDED("Suspended", Tone.Warning),
    BANNED("Banned", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val known = entries.filter { it != UNKNOWN }
    }
}

/** Verification of the provider's documents (backend `VerificationStatus`). */
enum class VerificationStatus(private val en: String, val tone: Tone) {
    PENDING("Pending review", Tone.Warning),
    VERIFIED("Verified", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    SUSPENDED("Suspended", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val known = entries.filter { it != UNKNOWN }
    }
}

/** Kind of uploaded verification document (backend `DocumentType`). */
enum class DocumentType(private val en: String) {
    NATIONAL_ID_FRONT("National ID (front)"),
    NATIONAL_ID_BACK("National ID (back)"),
    TAX_CARD_FRONT("Tax card (front)"),
    TAX_CARD_BACK("Tax card (back)"),
    COMMERCIAL_REGISTER("Commercial register"),
    OTHER("Other document"),
    UNKNOWN("Document");

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val uploadable = entries.filter { it != UNKNOWN }
    }
}

enum class DocumentStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for review", Tone.Warning),
    ACCEPTED("Accepted", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** Methods a provider can receive money with (`PUT /providers/me/payment-accounts/{method}` accepts only these two). */
enum class ReceivingMethod(private val en: String, private val identifierEn: String) {
    VODAFONE_CASH("Vodafone Cash", "Wallet phone number"),
    INSTAPAY("InstaPay", "InstaPay address or phone"),
    UNKNOWN("Other", "Identifier");

    val label: String get() = tr(en)
    val identifierLabel: String get() = tr(identifierEn)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val supported = listOf(VODAFONE_CASH, INSTAPAY)
    }
}

/** Status of an offer on an order (backend `ResponseStatus`). CANCELED means the provider withdrew it. */
enum class ResponseStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for the customer", Tone.Brand),
    ACCEPTED("Accepted", Tone.Success),
    DECLINED("Declined by the customer", Tone.Neutral),
    EXPIRED("Expired", Tone.Neutral),
    CANCELED("Withdrawn", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** `GET /providers/me/orders?scope=` (backend OrderService.forProvider). */
enum class InvitedScope(private val en: String, private val emptyEn: String) {
    OPEN("Open", "No invitations are waiting for an offer right now."),
    ASSIGNED("Won", "You have no accepted or in-progress orders."),
    CLOSED("Closed", "Completed, canceled and expired orders show up here."),
    ALL("All", "Orders you are invited to will show up here.");

    val label: String get() = tr(en)
    val empty: String get() = tr(emptyEn)
}

// ── Own profile ────────────────────────────────────────────────────────────────────────────────────
/** One weekly opening slot. [dayOfWeek] is ISO (1 = Monday ... 7 = Sunday); times are `HH:mm` local. */
data class WorkingHours(val dayOfWeek: Int, val opensAt: String, val closesAt: String) {
    companion object {
        val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        fun dayName(day: Int): String = dayNames.getOrNull(day - 1)?.let { tr(it) } ?: tr("Day {0}", day)
    }
}

data class Branch(
    val id: Long,
    val name: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String,
    val active: Boolean,
    val workingHours: List<WorkingHours>
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
}

/** Body of add / edit branch. On edit, [workingHours] replaces all hours; null fields are left unchanged. */
data class BranchDraft(
    val name: String,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String?,
    val active: Boolean?,
    val workingHours: List<WorkingHours>
)

/** `ProviderOwnView`: what the owner (or a support admin) sees. */
data class ProviderProfile(
    val id: Long,
    val userId: Long?,
    val name: String,
    val description: String,
    val status: ProviderStatus,
    val verificationStatus: VerificationStatus,
    val statusReason: String?,
    val acceptingOrders: Boolean,
    val eligibleForOrders: Boolean,
    val serviceRadiusKm: Double?,
    val ratingAvg: Double,
    val ratingCount: Int,
    val followersCount: Int,
    val verifiedAt: String?,
    val services: List<NamedRef>,
    val branches: List<Branch>,
    val links: List<String>,
    val createdAt: String?
) {
    val activeBranches: List<Branch> get() = branches.filter { it.active }

    /**
     * Why the server does not send this provider new orders (§5.3: ACTIVE + VERIFIED + accepting orders).
     * Empty when eligible. Display only; the server decides via [eligibleForOrders].
     */
    val ineligibilityReasons: List<String>
        get() = if (eligibleForOrders) emptyList() else listOfNotNull(
            if (status != ProviderStatus.ACTIVE) tr("Your account is {0}.", status.label.lowercase()) else null,
            if (verificationStatus != VerificationStatus.VERIFIED) tr("Your verification is {0}.", verificationStatus.label.lowercase()) else null,
            if (!acceptingOrders) tr("You turned off accepting orders.") else null
        ).ifEmpty { listOf(tr("Your user account is not active.")) }
}

data class PaymentAccount(
    val id: Long,
    val method: ReceivingMethod,
    val accountName: String,
    val accountIdentifier: String,
    val instructions: String,
    val active: Boolean
)

data class ProviderDocument(
    val id: Long,
    val type: DocumentType,
    val contentType: String?,
    val status: DocumentStatus,
    val uploadedAt: String?,
    val reviewedAt: String?
) {
    /** Private file (owner or support admin): render with `PrivateFile`. */
    val filePath: String get() = "/providers/documents/$id/file"
}

/** `StatsView`: own reliability. Rates are 0..1; [reliabilityScore] is 0..100. */
data class ProviderStats(
    val targetedCount: Int,
    val respondedCount: Int,
    val acceptedCount: Int,
    val completedCount: Int,
    val providerCancelCount: Int,
    val noShowCount: Int,
    val disputeCount: Int,
    val avgResponseMinutes: Double?,
    val responseRate: Double?,
    val acceptanceRate: Double?,
    val completionRate: Double?,
    val cancellationRate: Double?,
    val noShowRate: Double?,
    val disputeRate: Double?,
    val reliabilityScore: Double?,
    val updatedAt: String?
)

// ── Invited orders ─────────────────────────────────────────────────────────────────────────────────
/**
 * An order as a provider sees it (`OrderView`). [customerName] is null for invited-only orders: the server hides the
 * customer's identity until the provider's offer is accepted.
 */
data class InvitedOrder(
    val id: Long,
    val status: OrderStatus,
    val relation: OrderRelation,
    val myTargetStatus: TargetStatus,
    val myDistanceKm: Double?,
    val carTypeName: String?,
    val carDescription: String,
    val requestedDate: String?,
    val address: String?,
    val comment: String?,
    val services: List<NamedRef>,
    /** Parts the customer asked for; ids are the order's own part ids used in per-part pricing. */
    val spareParts: List<NamedRef>,
    val currency: String,
    val responseDeadline: String?,
    val createdAt: String?,
    val customerName: String?
) {
    /** Server rule (`OrderStatus.acceptsOffers`): only QUOTING and RESPONSES_AVAILABLE take offers. */
    val takesOffers: Boolean get() = status == OrderStatus.QUOTING || status == OrderStatus.RESPONSES_AVAILABLE

    /** `POST /orders/{id}/decline-invitation` is allowed while the invitation is TARGETED or VIEWED. */
    val canDeclineInvitation: Boolean
        get() = relation == OrderRelation.TARGETED_PROVIDER &&
            (myTargetStatus == TargetStatus.TARGETED || myTargetStatus == TargetStatus.VIEWED) && !status.isTerminal
}

// ── Offers on orders (§7) ──────────────────────────────────────────────────────────────────────────
data class PartPrice(val sparePartId: Long, val name: String, val price: Double)

data class OfferBranch(val id: Long, val name: String, val address: String?, val distanceKm: Double?)

/** `ResponseView` of the caller's own offer. [price] is the server's figure; never recompute it. */
data class MyOffer(
    val id: Long,
    val orderId: Long,
    val branch: OfferBranch?,
    val laborCost: Double,
    val partsCost: Double,
    val discount: Double,
    val price: Double,
    val currency: String,
    val description: String,
    val estimatedDurationMinutes: Int?,
    val proposedAppointmentAt: String?,
    val expiresAt: String?,
    val status: ResponseStatus,
    val statusChangedAt: String?,
    val partPrices: List<PartPrice>,
    val createdAt: String?,
    val updatedAt: String?
) {
    val isPending: Boolean get() = status == ResponseStatus.PENDING
}

/**
 * What the provider types into the offer form. With [partPrices] the server sums them into partsCost
 * (each id must be one of the order's spare parts); otherwise [partsCost] is a lump sum.
 */
data class OfferDraft(
    val description: String,
    val laborCost: Double?,
    val partsCost: Double?,
    val discount: Double?,
    val partPrices: List<Pair<Long, Double>>?,
    val estimatedDurationMinutes: Int?,
    /** ISO instant; null = server default (48 h, capped at the order deadline). */
    val expiresAt: String?,
    val branchId: Long?,
    val proposedAppointmentAt: String?
)

/** Client-side preview of `labor + parts - discount`. Labelled as an estimate: the server computes the real price. */
object OfferEstimate {
    fun of(labor: Double?, parts: Double?, discount: Double?): Double = (labor ?: 0.0) + (parts ?: 0.0) - (discount ?: 0.0)

    /** Server rule (§7): expiresAt must be between now + 1 h and now + 7 days. Returns an error sentence or null. */
    fun expiryProblem(expiresAtMs: Double?, nowMs: Double): String? {
        if (expiresAtMs == null) return null
        val hour = 3_600_000.0
        return when {
            expiresAtMs < nowMs + hour -> tr("Keep the offer open for at least 1 hour.")
            expiresAtMs > nowMs + 7 * 24 * hour -> tr("An offer can stay open for at most 7 days.")
            else -> null
        }
    }
}

// ── Promotional offers (§20) ───────────────────────────────────────────────────────────────────────
data class Promotion(
    val id: Long,
    val providerId: Long?,
    val providerName: String?,
    val title: String,
    val description: String,
    /** Calendar date `yyyy-MM-dd`. */
    val endDate: String?,
    val services: List<NamedRef>
)

data class PromotionDraft(val title: String, val description: String, val endDate: String, val serviceIds: List<Long>)

// ── Admin (§5.4) ───────────────────────────────────────────────────────────────────────────────────
/** `StatusChangeResult`: what suspending / banning did, so support can follow up. */
data class ProviderStatusChange(val provider: ProviderProfile, val withdrawnOffers: Int, val assignedOrdersNeedingAction: Long)
