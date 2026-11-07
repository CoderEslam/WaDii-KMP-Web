package com.wadii.domain.provider

import com.wadii.core.i18n.tr
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Part
import com.wadii.domain.shared.Pricing
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.VehicleSnapshot
import com.wadii.domain.shared.Warranty
import com.wadii.ui.Tone

/*
 * Provider-mode models (API_V1 §5, §7, §13). Shared shapes (ProviderApplication, Pricing, Warranty, LedgerEntry,
 * ProviderSubscription, …) come from domain/shared. Every wire enum has UNKNOWN, a label and a tone.
 */

// ── Application & profile (§5) ─────────────────────────────────────────────────────────────────────
/** Body of `PUT /provider/application`. */
data class ApplicationInput(
    val businessName: String,
    val description: String?,
    val phone: String,
    val areaId: Long,
    val address: String,
    val categoryIds: List<Long>
)

data class VehicleSupport(val id: Long, val make: String, val model: String?, val yearFrom: Int?, val yearTo: Int?)

/** One row of `PUT /provider/vehicle-support`. */
data class VehicleSupportInput(val make: String, val model: String?, val yearFrom: Int?, val yearTo: Int?)

data class ProviderPolicy(
    val version: Int,
    val cancellationTerms: String,
    val noShowTerms: String,
    val serviceConditions: String,
    val returnTerms: String,
    val createdAt: String?
)

data class PolicyInput(val cancellationTerms: String, val noShowTerms: String, val serviceConditions: String, val returnTerms: String)

// ── Branches (§5) ──────────────────────────────────────────────────────────────────────────────────
/** dayOfWeek 1 = Monday … 7 = Sunday; times are `HH:mm` in Africa/Cairo. */
data class WorkingHours(val dayOfWeek: Int, val opensAt: String, val closesAt: String)

data class BranchInput(
    val name: String,
    val areaId: Long,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String,
    val serviceRadiusKm: Int?,
    val slotMinutes: Int,
    val maxBookingsPerSlot: Int,
    val active: Boolean
)

data class Branch(
    val id: Long,
    val name: String,
    val areaId: Long?,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String,
    val serviceRadiusKm: Int?,
    val slotMinutes: Int,
    val maxBookingsPerSlot: Int,
    val active: Boolean,
    val hours: List<WorkingHours>
)

// ── Inbox (§7) ─────────────────────────────────────────────────────────────────────────────────────
/** This provider's position on a request (`targetStatus`). */
enum class TargetStatus(private val en: String, val tone: Tone) {
    INVITED("New", Tone.WARN), VIEWED("Viewed", Tone.INFO), OFFERED("Offer sent", Tone.OK),
    DECLINED("Declined", Tone.MUTED), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    companion object { val filters = listOf(INVITED, VIEWED, OFFERED, DECLINED) }
}

enum class ServiceItemStatus(private val en: String, val tone: Tone) {
    MATCHING("Open", Tone.INFO), OFFERS_AVAILABLE("Open, has offers", Tone.INFO), ACCEPTED("Accepted", Tone.OK),
    CANCELED("Canceled", Tone.MUTED), EXPIRED("Expired", Tone.MUTED), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    val open: Boolean get() = this == MATCHING || this == OFFERS_AVAILABLE
}

data class ProviderRequestSummary(
    val requestId: Long,
    val targetStatus: TargetStatus,
    val requestStatus: RequestStatus,
    val areaId: Long?,
    val vehicleLabel: String?,
    val matchingCategories: List<String>,
    val responseDeadline: String?,
    val distanceKm: Double?,
    val invitedAt: String?,
    val myOfferId: Long?
)

data class ProviderRequestItem(val id: Long, val category: Category?, val description: String, val status: ServiceItemStatus)

data class ProviderRequestView(
    val requestId: Long,
    val requestStatus: RequestStatus,
    val targetStatus: TargetStatus,
    val vehicle: VehicleSnapshot?,
    val areaId: Long?,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val preferredDate: String?,
    val preferredTimeFrom: String?,
    val preferredTimeTo: String?,
    val notes: String?,
    val photoKeys: List<String>,
    val responseDeadline: String?,
    val items: List<ProviderRequestItem>,
    val myOffer: ProviderOffer?
)

// ── Offers (§7) ────────────────────────────────────────────────────────────────────────────────────
enum class OfferStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.OK), WITHDRAWN("Withdrawn", Tone.MUTED), EXPIRED("Expired", Tone.MUTED),
    CLOSED("Closed", Tone.INFO), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    companion object { val filters = listOf(ACTIVE, WITHDRAWN, EXPIRED, CLOSED) }
}

enum class OfferLineStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for customer", Tone.WARN), UNAVAILABLE("Not offered", Tone.MUTED), ACCEPTED("Accepted", Tone.OK),
    DECLINED("Declined by customer", Tone.MUTED), WITHDRAWN("Withdrawn", Tone.MUTED), EXPIRED("Expired", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class OfferLine(
    val lineId: Long,
    val serviceItemId: Long,
    val categoryCode: String,
    val status: OfferLineStatus,
    val available: Boolean,
    val pricing: Pricing,
    val parts: List<Part>,
    val estimatedMinutes: Int?,
    val proposedStart: String?,
    val notes: String?,
    val warranty: Warranty,
    val orderId: Long?
)

data class ProviderOffer(
    val id: Long,
    val requestId: Long,
    val status: OfferStatus,
    val branchId: Long?,
    val notes: String?,
    val expiresAt: String?,
    val createdAt: String?,
    val lines: List<OfferLine>
) {
    /** `PUT /provider/offers/{id}` is refused once a line is ACCEPTED (`OFFER_LOCKED`). */
    val locked: Boolean get() = lines.any { it.status == OfferLineStatus.ACCEPTED }
}

data class PartInput(val name: String, val quantity: Int, val unitPrice: Double)

/** One line of the offer body. When [available] is false, prices are not sent. */
data class OfferLineInput(
    val serviceItemId: Long,
    val available: Boolean,
    val servicePrice: Double,
    val laborCost: Double,
    val discount: Double,
    val parts: List<PartInput>,
    val estimatedMinutes: Int?,
    val proposedStart: String?,
    val notes: String?,
    val warranty: Warranty
)

data class OfferInput(val branchId: Long, val validHours: Int?, val notes: String?, val lines: List<OfferLineInput>)

// ── Dashboard (§13) ────────────────────────────────────────────────────────────────────────────────
/** Counts arrive as JSON numbers; kept as Double so a server sending `3.0` never breaks decoding. */
data class DashboardOperations(
    val invited: Double, val viewed: Double, val offersSubmitted: Double, val responseRate: Double?,
    val avgResponseMinutes: Double?, val offersAccepted: Double, val completedOrders: Double,
    val providerCancellations: Double, val customerCancellations: Double, val noShows: Double, val activeOrders: Double
)

data class DashboardQuality(
    val ratingAverage: Double?, val ratingCount: Double, val recentRatingAverage: Double?, val disputes: Double,
    val disputeRate: Double?, val warrantyClaims: Double, val completionRate: Double?
)

data class DashboardFinance(
    val grossAccepted: Double, val grossCompleted: Double, val cashReportedCollected: Double, val cashConfirmed: Double,
    val cashDisputed: Double, val commissionAccrued: Double, val commissionSettled: Double, val outstandingBalance: Double
)

data class ProviderDashboard(
    val windowDays: Int,
    val operations: DashboardOperations,
    val quality: DashboardQuality,
    val finance: DashboardFinance,
    val subscription: ProviderSubscription?
)
