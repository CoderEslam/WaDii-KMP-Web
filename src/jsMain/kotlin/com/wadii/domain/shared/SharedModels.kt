package com.wadii.domain.shared

import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.ui.Tone

/*
 * Domain models used by more than one feature (API_V1 §2–§14). Plain Kotlin; DTOs live in data/shared.
 * Every wire enum has UNKNOWN (a new server value never crashes the app), a user-facing `label` and a `tone`.
 * Money is Double in EGP, computed by the server; timestamps are ISO strings formatted at display time.
 */

// ── Catalog & config (§2) ──────────────────────────────────────────────────────────────────────────
data class Category(
    val id: Long,
    val code: String,
    val nameEn: String,
    val nameAr: String,
    val vehicleRequired: Boolean,
    val active: Boolean,
    val sortOrder: Int
) {
    val name: String get() = if (I18n.isRtl && nameAr.isNotBlank()) nameAr else nameEn
}

data class Area(val id: Long, val nameEn: String, val nameAr: String) {
    val name: String get() = if (I18n.isRtl && nameAr.isNotBlank()) nameAr else nameEn
}

enum class CommissionMode { NONE, FIXED, PERCENT, UNKNOWN }
enum class FeeTiming { ON_PUBLISH, ON_SOLD, UNKNOWN }

data class CommissionConfig(val mode: CommissionMode, val value: Double, val payer: CommissionPayer)
data class SellerConfig(val maxActiveListings: Int, val feeMode: CommissionMode, val feeValue: Double, val feeTiming: FeeTiming, val listingDurationDays: Int)

data class PublicConfig(
    val responseDeadlineHours: Int,
    val offerValidityDefaultHours: Int,
    val offerValidityMinHours: Int,
    val offerValidityMaxHours: Int,
    val noShowGraceMinutes: Int,
    val commission: CommissionConfig,
    val seller: SellerConfig,
    val listingCategories: List<String>,
    val listingConditions: List<String>
) {
    companion object {
        /** Used only until `/config/public` answers; mirrors the contract's example values. */
        val Defaults = PublicConfig(
            48, 24, 1, 48, 30, CommissionConfig(CommissionMode.NONE, 0.0, CommissionPayer.CUSTOMER),
            SellerConfig(3, CommissionMode.NONE, 0.0, FeeTiming.ON_PUBLISH, 30),
            listOf("SPARE_PARTS", "BATTERIES", "TIRES", "ACCESSORIES", "TOOLS", "OTHER"),
            listOf("NEW", "LIKE_NEW", "GOOD", "FAIR", "FOR_PARTS")
        )
    }
}

// ── Files (§4) ─────────────────────────────────────────────────────────────────────────────────────
enum class FilePurpose { PROVIDER_DOCUMENT, EVIDENCE, LISTING_PHOTO, CHAT, REQUEST_PHOTO }

data class FileRef(val key: String, val contentType: String, val size: Long, val public: Boolean)

// ── Money pieces (§6) ──────────────────────────────────────────────────────────────────────────────
enum class CommissionPayer(private val en: String) {
    CUSTOMER("Paid by the customer"), PROVIDER("Paid by the provider"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

data class Part(val name: String, val quantity: Int, val unitPrice: Double, val total: Double)

/** Server-computed price of one offer line / order. Never recompute these totals on the client. */
data class Pricing(
    val servicePrice: Double,
    val laborCost: Double,
    val partsTotal: Double,
    val discount: Double,
    val providerTotal: Double,
    val commissionAmount: Double,
    val commissionPayer: CommissionPayer,
    val customerTotal: Double
)

enum class WarrantyCoverage(private val en: String) {
    PARTS("Parts"), LABOR("Labour"), PARTS_AND_LABOR("Parts and labour"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

data class Warranty(
    val provided: Boolean,
    val durationDays: Int?,
    val coverage: WarrantyCoverage?,
    val exclusions: String?,
    val conditions: String?
) {
    /** "180 days · Parts" or "No warranty". */
    val summary: String
        get() = if (!provided) tr("No warranty")
        else listOfNotNull(durationDays?.let { tr("{0} days", it) }, coverage?.label).joinToString(", ")
}

data class VehicleSnapshot(val make: String, val model: String, val year: Int?, val label: String)

// ── Ratings (§8) ───────────────────────────────────────────────────────────────────────────────────
data class Rating(
    val id: Long,
    val orderId: Long?,
    val stars: Int,
    val comment: String?,
    val customerName: String,
    val createdAt: String?,
    val hidden: Boolean
)

// ── Requests (§6) ──────────────────────────────────────────────────────────────────────────────────
enum class RequestStatus(private val en: String, val tone: Tone) {
    MATCHING("Finding providers", Tone.INFO),
    OFFERS_AVAILABLE("Offers available", Tone.WARN),
    PARTIALLY_MATCHED("Partly accepted", Tone.INFO),
    CLOSED("Closed", Tone.OK),
    CANCELED("Canceled", Tone.MUTED),
    EXPIRED("Expired", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class RequestSummary(
    val id: Long,
    val status: RequestStatus,
    val vehicleLabel: String?,
    val areaId: Long?,
    val itemCount: Int,
    val categories: List<String>,
    val offerCount: Int,
    val acceptedCount: Int,
    val responseDeadline: String?,
    val createdAt: String?
)

// ── Orders (§8) ────────────────────────────────────────────────────────────────────────────────────
enum class OrderStatus(private val en: String, val tone: Tone) {
    ACCEPTED("Accepted", Tone.INFO),
    IN_PROGRESS("In progress", Tone.INFO),
    PROVIDER_MARKED_COMPLETED("Marked completed by provider", Tone.WARN),
    COMPLETED("Completed", Tone.OK),
    INTERRUPTION_REQUESTED("Stop requested", Tone.WARN),
    INTERRUPTION_STATEMENT_SUBMITTED("Stop statement submitted", Tone.WARN),
    INTERRUPTED("Stopped early", Tone.MUTED),
    DISPUTED("In dispute", Tone.BAD),
    CANCELED("Canceled", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

/** Cash collection (§7.2 of the business rules): self-declared by the parties, never verified by WaDii. */
enum class CashStatus(private val en: String, val tone: Tone) {
    NOT_DUE("Not due yet", Tone.MUTED),
    DUE("Due", Tone.WARN),
    REPORTED_COLLECTED("Reported as collected", Tone.INFO),
    CONFIRMED("Customer confirmed the cash", Tone.OK),
    PARTIAL("Partly collected (reported)", Tone.WARN),
    DISPUTED("Cash disputed", Tone.BAD),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class OrderSummary(
    val id: Long,
    val requestId: Long?,
    val category: Category?,
    val status: OrderStatus,
    val cashStatus: CashStatus,
    val counterpartName: String,
    val customerTotal: Double,
    val appointmentStart: String?,
    val createdAt: String?
)

// ── Ledger (§13) ───────────────────────────────────────────────────────────────────────────────────
enum class LedgerType(private val en: String) {
    SUBSCRIPTION("Subscription"), COMMISSION("Commission"), SELLER_FEE("Seller fee"),
    CANCELLATION_FEE("Cancellation fee"), ADJUSTMENT("Adjustment"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

enum class LedgerStatus(private val en: String, val tone: Tone) {
    DUE("Due", Tone.WARN), REPORTED_PAID("Reported paid", Tone.INFO), SETTLED("Settled", Tone.OK),
    WAIVED("Waived", Tone.MUTED), CANCELED("Canceled", Tone.MUTED), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

enum class PaymentMethod(private val en: String) {
    CASH("Cash"), BANK_TRANSFER("Bank transfer"), WALLET("Mobile wallet"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
    companion object { val selectable = listOf(CASH, BANK_TRANSFER, WALLET) }
}

data class LedgerEntry(
    val id: Long,
    val type: LedgerType,
    val status: LedgerStatus,
    val amount: Double,
    val currency: String,
    val payerUserId: Long?,
    val providerId: Long?,
    val orderId: Long?,
    val requestId: Long?,
    val listingId: Long?,
    val ruleDescription: String?,
    val configVersionId: Long?,
    val dueDate: String?,
    val reportedAt: String?,
    val settledAt: String?,
    val method: PaymentMethod?,
    val reference: String?,
    val note: String?,
    val createdAt: String?
)

// ── Disputes (§10) ─────────────────────────────────────────────────────────────────────────────────
enum class DisputeType(private val en: String) {
    SERVICE_QUALITY("Service quality"), INTERRUPTION("Stopped service"), CASH_COLLECTION("Cash collection"),
    WARRANTY("Warranty"), CANCELLATION("Cancellation"), LISTING("Listing"), OTHER("Other"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
    companion object { /** Types a user opens directly with `POST /disputes`; the rest come from order/warranty actions. */
        val openable = listOf(CANCELLATION, LISTING, OTHER) }
}

enum class DisputeStatus(private val en: String, val tone: Tone) {
    OPEN("Open", Tone.WARN), UNDER_REVIEW("Under review", Tone.INFO), RESOLVED("Resolved", Tone.OK),
    REJECTED("Rejected", Tone.MUTED), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

enum class PartyRole(private val en: String) {
    CUSTOMER("Customer"), PROVIDER("Provider"), SELLER("Seller"), BUYER("Buyer"), ADMIN("Admin"), SYSTEM("System"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

data class DisputeEvidence(val id: Long, val byUserId: Long?, val note: String?, val fileKey: String?, val createdAt: String?)

data class Dispute(
    val id: Long,
    val type: DisputeType,
    val status: DisputeStatus,
    val orderId: Long?,
    val requestId: Long?,
    val listingId: Long?,
    val warrantyClaimId: Long?,
    val openedByUserId: Long?,
    val openedByRole: PartyRole,
    val description: String,
    val evidence: List<DisputeEvidence>,
    val assignedAdminId: Long?,
    val outcome: String?,
    val resolutionNote: String?,
    val finalAmount: Double?,
    val createdAt: String?,
    val resolvedAt: String?
)

// ── Warranty claims (§9) ───────────────────────────────────────────────────────────────────────────
enum class WarrantyClaimStatus(private val en: String, val tone: Tone) {
    OPEN("Waiting for provider", Tone.WARN), ACCEPTED("Accepted by provider", Tone.INFO), REJECTED("Rejected by provider", Tone.BAD),
    ESCALATED("Escalated to WaDii", Tone.BAD), RESOLVED("Resolved", Tone.OK), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class WarrantyClaim(
    val id: Long,
    val warrantyId: Long,
    val orderId: Long?,
    val status: WarrantyClaimStatus,
    val description: String,
    val evidenceKeys: List<String>,
    val providerNote: String?,
    val createdAt: String?,
    val respondedAt: String?,
    /** Set once the claim was escalated to support. */
    val disputeId: Long?
)

// ── Provider subscription (§13) ────────────────────────────────────────────────────────────────────
enum class SubscriptionStatus(private val en: String, val tone: Tone) {
    FREE_OR_DISABLED("No subscription required", Tone.MUTED), ACTIVE("Active", Tone.OK), REMINDER_DUE("Payment due soon", Tone.WARN),
    PAYMENT_OVERDUE("Payment overdue", Tone.BAD), RESTRICTED("Restricted for non-payment", Tone.BAD), EXEMPT("Exempt", Tone.INFO),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class ProviderSubscription(
    val status: SubscriptionStatus,
    val monthlyPrice: Double,
    val currentPeriodStart: String?,
    val nextDueDate: String?,
    val graceEndsOn: String?,
    val exemptUntil: String?,
    val lastPaidAt: String?
)

// ── Provider application (§5) ──────────────────────────────────────────────────────────────────────
enum class ApplicationStatus(private val en: String, val tone: Tone) {
    DRAFT("Draft", Tone.MUTED), SUBMITTED("Submitted", Tone.INFO), UNDER_REVIEW("Under review", Tone.INFO),
    VERIFIED("Verified", Tone.OK), REJECTED("Rejected", Tone.BAD), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    /** `PUT /provider/application` and document changes are allowed only in these states. */
    val editable: Boolean get() = this == DRAFT || this == REJECTED
}

enum class ProviderStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.OK), SUSPENDED("Suspended", Tone.BAD), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

enum class DocumentType(private val en: String) {
    COMMERCIAL_REGISTER("Commercial register"), TAX_CARD("Tax card"), NATIONAL_ID("National ID"),
    SHOP_PHOTO("Shop photo"), OTHER("Other document"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
    companion object { val selectable = listOf(COMMERCIAL_REGISTER, TAX_CARD, NATIONAL_ID, SHOP_PHOTO, OTHER) }
}

data class ProviderDocument(val id: Long, val type: DocumentType, val fileKey: String, val contentType: String?, val uploadedAt: String?)

data class ProviderApplication(
    val providerId: Long,
    val businessName: String,
    val description: String?,
    val phone: String?,
    val areaId: Long?,
    val address: String?,
    val categories: List<Category>,
    val documents: List<ProviderDocument>,
    val applicationStatus: ApplicationStatus,
    val providerStatus: ProviderStatus,
    val rejectionReason: String?,
    val submittedAt: String?,
    val reviewedAt: String?,
    val acceptingOrders: Boolean
)

// ── Listings (§11) ─────────────────────────────────────────────────────────────────────────────────
enum class ListingStatus(private val en: String, val tone: Tone) {
    DRAFT("Draft", Tone.MUTED), PENDING_REVIEW("Waiting for review", Tone.INFO), ACTIVE("Active", Tone.OK),
    SOLD("Sold", Tone.INFO), CLOSED("Closed", Tone.MUTED), REJECTED("Rejected", Tone.BAD), EXPIRED("Expired", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

enum class ContactMethod(private val en: String) {
    CHAT("Chat in WaDii"), PHONE("Phone call"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

data class Listing(
    val id: Long,
    val sellerId: Long,
    val sellerName: String,
    val title: String,
    val category: String,
    val condition: String,
    val description: String,
    val price: Double,
    val areaId: Long?,
    val locationText: String?,
    val contactMethod: ContactMethod,
    val phone: String?,
    val photoKeys: List<String>,
    val status: ListingStatus,
    val rejectionReason: String?,
    val publishedAt: String?,
    val expiresAt: String?,
    val createdAt: String?,
    val mine: Boolean
)

/** Display names for the listing category / condition codes of `/config/public`. */
object ListingVocabulary {
    fun category(code: String): String = tr(
        when (code) {
            "SPARE_PARTS" -> "Spare parts"; "BATTERIES" -> "Batteries"; "TIRES" -> "Tyres"; "ACCESSORIES" -> "Accessories"
            "TOOLS" -> "Tools"; "OTHER" -> "Other"; else -> code
        }
    )

    fun condition(code: String): String = tr(
        when (code) {
            "NEW" -> "New"; "LIKE_NEW" -> "Like new"; "GOOD" -> "Good"; "FAIR" -> "Fair"; "FOR_PARTS" -> "For parts"; else -> code
        }
    )
}
