package com.wadii.data.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * Wire shapes shared by several features, field names exactly as API_V1. Null fields are omitted by the server,
 * so everything optional has a default. Enums stay String here and are mapped with `wireEnum` in SharedMappers.
 */

@Serializable
data class CategoryDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("code") val code: String = "",
    @SerialName("nameEn") val nameEn: String = "",
    @SerialName("nameAr") val nameAr: String = "",
    @SerialName("vehicleRequired") val vehicleRequired: Boolean = false,
    @SerialName("active") val active: Boolean = true,
    @SerialName("sortOrder") val sortOrder: Int = 0
)

@Serializable
data class AreaDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("nameEn") val nameEn: String = "",
    @SerialName("nameAr") val nameAr: String = ""
)

@Serializable
data class CommissionConfigDto(
    @SerialName("mode") val mode: String? = null,
    @SerialName("value") val value: Double = 0.0,
    @SerialName("payer") val payer: String? = null
)

@Serializable
data class SellerConfigDto(
    @SerialName("maxActiveListings") val maxActiveListings: Int = 0,
    @SerialName("feeMode") val feeMode: String? = null,
    @SerialName("feeValue") val feeValue: Double = 0.0,
    @SerialName("feeTiming") val feeTiming: String? = null,
    @SerialName("listingDurationDays") val listingDurationDays: Int = 0
)

@Serializable
data class PublicConfigDto(
    @SerialName("responseDeadlineHours") val responseDeadlineHours: Int = 48,
    @SerialName("offerValidityDefaultHours") val offerValidityDefaultHours: Int = 24,
    @SerialName("offerValidityMinHours") val offerValidityMinHours: Int = 1,
    @SerialName("offerValidityMaxHours") val offerValidityMaxHours: Int = 48,
    @SerialName("noShowGraceMinutes") val noShowGraceMinutes: Int = 30,
    @SerialName("commission") val commission: CommissionConfigDto = CommissionConfigDto(),
    @SerialName("seller") val seller: SellerConfigDto = SellerConfigDto(),
    @SerialName("listingCategories") val listingCategories: List<String> = emptyList(),
    @SerialName("listingConditions") val listingConditions: List<String> = emptyList()
)

@Serializable
data class FileRefDto(
    @SerialName("key") val key: String = "",
    @SerialName("contentType") val contentType: String = "",
    @SerialName("size") val size: Long = 0,
    @SerialName("public") val public: Boolean = false
)

@Serializable
data class PartDto(
    @SerialName("name") val name: String = "",
    @SerialName("quantity") val quantity: Int = 1,
    @SerialName("unitPrice") val unitPrice: Double = 0.0,
    @SerialName("total") val total: Double = 0.0
)

@Serializable
data class PricingDto(
    @SerialName("servicePrice") val servicePrice: Double = 0.0,
    @SerialName("laborCost") val laborCost: Double = 0.0,
    @SerialName("partsTotal") val partsTotal: Double = 0.0,
    @SerialName("discount") val discount: Double = 0.0,
    @SerialName("providerTotal") val providerTotal: Double = 0.0,
    @SerialName("commissionAmount") val commissionAmount: Double = 0.0,
    @SerialName("commissionPayer") val commissionPayer: String? = null,
    @SerialName("customerTotal") val customerTotal: Double = 0.0
)

/** Same shape in responses and in offer bodies (`provided` is always stated). */
@Serializable
data class WarrantyDto(
    @SerialName("provided") val provided: Boolean = false,
    @SerialName("durationDays") val durationDays: Int? = null,
    @SerialName("coverage") val coverage: String? = null,
    @SerialName("exclusions") val exclusions: String? = null,
    @SerialName("conditions") val conditions: String? = null
)

@Serializable
data class VehicleSnapshotDto(
    @SerialName("make") val make: String = "",
    @SerialName("model") val model: String = "",
    @SerialName("year") val year: Int? = null,
    @SerialName("label") val label: String = ""
)

@Serializable
data class RatingDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("stars") val stars: Int = 0,
    @SerialName("comment") val comment: String? = null,
    @SerialName("customerName") val customerName: String = "",
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("hidden") val hidden: Boolean = false
)

@Serializable
data class RequestSummaryDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("vehicleLabel") val vehicleLabel: String? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("itemCount") val itemCount: Int = 0,
    @SerialName("categories") val categories: List<String> = emptyList(),
    @SerialName("offerCount") val offerCount: Int = 0,
    @SerialName("acceptedCount") val acceptedCount: Int = 0,
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class OrderSummaryDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("requestId") val requestId: Long? = null,
    @SerialName("category") val category: CategoryDto? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("cashStatus") val cashStatus: String? = null,
    @SerialName("counterpartName") val counterpartName: String = "",
    @SerialName("customerTotal") val customerTotal: Double = 0.0,
    @SerialName("appointmentStart") val appointmentStart: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class LedgerEntryDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("amount") val amount: Double = 0.0,
    @SerialName("currency") val currency: String = "EGP",
    @SerialName("payerUserId") val payerUserId: Long? = null,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("requestId") val requestId: Long? = null,
    @SerialName("listingId") val listingId: Long? = null,
    @SerialName("ruleDescription") val ruleDescription: String? = null,
    @SerialName("configVersionId") val configVersionId: Long? = null,
    @SerialName("dueDate") val dueDate: String? = null,
    @SerialName("reportedAt") val reportedAt: String? = null,
    @SerialName("settledAt") val settledAt: String? = null,
    @SerialName("method") val method: String? = null,
    @SerialName("reference") val reference: String? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

/** Body of `POST /provider/ledger/{id}/report-paid` and `POST /me/ledger/{id}/report-paid`. */
@Serializable
data class ReportPaidBody(
    @SerialName("method") val method: String,
    @SerialName("reference") val reference: String? = null
)

@Serializable
data class DisputeEvidenceDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("byUserId") val byUserId: Long? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("fileKey") val fileKey: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class DisputeDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("requestId") val requestId: Long? = null,
    @SerialName("listingId") val listingId: Long? = null,
    @SerialName("warrantyClaimId") val warrantyClaimId: Long? = null,
    @SerialName("openedByUserId") val openedByUserId: Long? = null,
    @SerialName("openedByRole") val openedByRole: String? = null,
    @SerialName("description") val description: String = "",
    @SerialName("evidence") val evidence: List<DisputeEvidenceDto> = emptyList(),
    @SerialName("assignedAdminId") val assignedAdminId: Long? = null,
    @SerialName("outcome") val outcome: String? = null,
    @SerialName("resolutionNote") val resolutionNote: String? = null,
    @SerialName("finalAmount") val finalAmount: Double? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("resolvedAt") val resolvedAt: String? = null
)

@Serializable
data class WarrantyClaimDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("warrantyId") val warrantyId: Long = 0,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("description") val description: String = "",
    @SerialName("evidenceKeys") val evidenceKeys: List<String> = emptyList(),
    @SerialName("providerNote") val providerNote: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("respondedAt") val respondedAt: String? = null,
    @SerialName("disputeId") val disputeId: Long? = null
)

@Serializable
data class ProviderSubscriptionDto(
    @SerialName("status") val status: String? = null,
    @SerialName("monthlyPrice") val monthlyPrice: Double = 0.0,
    @SerialName("currentPeriodStart") val currentPeriodStart: String? = null,
    @SerialName("nextDueDate") val nextDueDate: String? = null,
    @SerialName("graceEndsOn") val graceEndsOn: String? = null,
    @SerialName("exemptUntil") val exemptUntil: String? = null,
    @SerialName("lastPaidAt") val lastPaidAt: String? = null
)

@Serializable
data class ProviderDocumentDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String? = null,
    @SerialName("fileKey") val fileKey: String = "",
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("uploadedAt") val uploadedAt: String? = null
)

@Serializable
data class ProviderApplicationDto(
    @SerialName("providerId") val providerId: Long = 0,
    @SerialName("businessName") val businessName: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("categories") val categories: List<CategoryDto> = emptyList(),
    @SerialName("documents") val documents: List<ProviderDocumentDto> = emptyList(),
    @SerialName("applicationStatus") val applicationStatus: String? = null,
    @SerialName("providerStatus") val providerStatus: String? = null,
    @SerialName("rejectionReason") val rejectionReason: String? = null,
    @SerialName("submittedAt") val submittedAt: String? = null,
    @SerialName("reviewedAt") val reviewedAt: String? = null,
    @SerialName("acceptingOrders") val acceptingOrders: Boolean = false
)

@Serializable
data class ListingDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("sellerId") val sellerId: Long = 0,
    @SerialName("sellerName") val sellerName: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("category") val category: String = "",
    @SerialName("condition") val condition: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("price") val price: Double = 0.0,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("locationText") val locationText: String? = null,
    @SerialName("contactMethod") val contactMethod: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("photoKeys") val photoKeys: List<String> = emptyList(),
    @SerialName("status") val status: String? = null,
    @SerialName("rejectionReason") val rejectionReason: String? = null,
    @SerialName("publishedAt") val publishedAt: String? = null,
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("mine") val mine: Boolean = false
)

/** `{ "count": 3 }` of `GET /notifications/unread-count`. */
@Serializable
data class CountDto(@SerialName("count") val count: Int = 0)

/** Bodies that carry only a reason / note / description. */
@Serializable data class ReasonBody(@SerialName("reason") val reason: String)
@Serializable data class OptionalReasonBody(@SerialName("reason") val reason: String? = null)
@Serializable data class NoteBody(@SerialName("note") val note: String)

/** Free-form JSON object (admin config payloads, summary maps). */
typealias JsonPayload = JsonObject
