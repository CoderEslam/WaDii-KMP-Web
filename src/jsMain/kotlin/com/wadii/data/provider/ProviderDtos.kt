package com.wadii.data.provider

import com.wadii.core.wireEnum
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.PartDto
import com.wadii.data.shared.PricingDto
import com.wadii.data.shared.ProviderSubscriptionDto
import com.wadii.data.shared.VehicleSnapshotDto
import com.wadii.data.shared.WarrantyDto
import com.wadii.data.shared.toDomain
import com.wadii.data.shared.toDto
import com.wadii.domain.provider.ApplicationInput
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.BranchInput
import com.wadii.domain.provider.DashboardFinance
import com.wadii.domain.provider.DashboardOperations
import com.wadii.domain.provider.DashboardQuality
import com.wadii.domain.provider.OfferInput
import com.wadii.domain.provider.OfferLine
import com.wadii.domain.provider.OfferLineStatus
import com.wadii.domain.provider.OfferStatus
import com.wadii.domain.provider.PolicyInput
import com.wadii.domain.provider.ProviderDashboard
import com.wadii.domain.provider.ProviderOffer
import com.wadii.domain.provider.ProviderPolicy
import com.wadii.domain.provider.ProviderRequestItem
import com.wadii.domain.provider.ProviderRequestSummary
import com.wadii.domain.provider.ProviderRequestView
import com.wadii.domain.provider.ServiceItemStatus
import com.wadii.domain.provider.TargetStatus
import com.wadii.domain.provider.VehicleSupport
import com.wadii.domain.provider.VehicleSupportInput
import com.wadii.domain.provider.WorkingHours
import com.wadii.domain.shared.RequestStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* Wire shapes of API_V1 §5, §7, §13 (field names exactly as the contract). */

// ── Application & profile ──────────────────────────────────────────────────────────────────────────
@Serializable
data class ApplicationBody(
    @SerialName("businessName") val businessName: String,
    @SerialName("description") val description: String? = null,
    @SerialName("phone") val phone: String,
    @SerialName("areaId") val areaId: Long,
    @SerialName("address") val address: String,
    @SerialName("categoryIds") val categoryIds: List<Long>
)

@Serializable
data class DocumentBody(@SerialName("type") val type: String, @SerialName("fileKey") val fileKey: String)

@Serializable
data class ProfilePatchBody(
    @SerialName("description") val description: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("acceptingOrders") val acceptingOrders: Boolean? = null
)

@Serializable
data class ServicesBody(@SerialName("categoryIds") val categoryIds: List<Long>)

@Serializable
data class VehicleSupportDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("make") val make: String = "",
    @SerialName("model") val model: String? = null,
    @SerialName("yearFrom") val yearFrom: Int? = null,
    @SerialName("yearTo") val yearTo: Int? = null
)

@Serializable
data class VehicleSupportItemBody(
    @SerialName("make") val make: String,
    @SerialName("model") val model: String? = null,
    @SerialName("yearFrom") val yearFrom: Int? = null,
    @SerialName("yearTo") val yearTo: Int? = null
)

@Serializable
data class VehicleSupportBody(@SerialName("items") val items: List<VehicleSupportItemBody>)

@Serializable
data class ProviderPolicyDto(
    @SerialName("version") val version: Int = 0,
    @SerialName("cancellationTerms") val cancellationTerms: String = "",
    @SerialName("noShowTerms") val noShowTerms: String = "",
    @SerialName("serviceConditions") val serviceConditions: String = "",
    @SerialName("returnTerms") val returnTerms: String = "",
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class PolicyBody(
    @SerialName("cancellationTerms") val cancellationTerms: String,
    @SerialName("noShowTerms") val noShowTerms: String,
    @SerialName("serviceConditions") val serviceConditions: String,
    @SerialName("returnTerms") val returnTerms: String
)

// ── Branches ───────────────────────────────────────────────────────────────────────────────────────
@Serializable
data class WorkingHoursDto(
    @SerialName("dayOfWeek") val dayOfWeek: Int = 1,
    @SerialName("opensAt") val opensAt: String = "",
    @SerialName("closesAt") val closesAt: String = ""
)

@Serializable
data class HoursBody(@SerialName("hours") val hours: List<WorkingHoursDto>)

@Serializable
data class BranchBody(
    @SerialName("name") val name: String,
    @SerialName("areaId") val areaId: Long,
    @SerialName("address") val address: String,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String,
    @SerialName("serviceRadiusKm") val serviceRadiusKm: Int? = null,
    @SerialName("slotMinutes") val slotMinutes: Int,
    @SerialName("maxBookingsPerSlot") val maxBookingsPerSlot: Int,
    @SerialName("active") val active: Boolean
)

@Serializable
data class BranchDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("address") val address: String = "",
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String = "",
    @SerialName("serviceRadiusKm") val serviceRadiusKm: Int? = null,
    @SerialName("slotMinutes") val slotMinutes: Int = 60,
    @SerialName("maxBookingsPerSlot") val maxBookingsPerSlot: Int = 1,
    @SerialName("active") val active: Boolean = true,
    @SerialName("hours") val hours: List<WorkingHoursDto> = emptyList()
)

// ── Inbox & offers ─────────────────────────────────────────────────────────────────────────────────
@Serializable
data class ProviderRequestSummaryDto(
    @SerialName("requestId") val requestId: Long = 0,
    @SerialName("targetStatus") val targetStatus: String? = null,
    @SerialName("requestStatus") val requestStatus: String? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("vehicleLabel") val vehicleLabel: String? = null,
    @SerialName("matchingCategories") val matchingCategories: List<String> = emptyList(),
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("distanceKm") val distanceKm: Double? = null,
    @SerialName("invitedAt") val invitedAt: String? = null,
    @SerialName("myOfferId") val myOfferId: Long? = null
)

@Serializable
data class ProviderRequestItemDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("category") val category: CategoryDto? = null,
    @SerialName("description") val description: String = "",
    @SerialName("status") val status: String? = null
)

@Serializable
data class ProviderRequestViewDto(
    @SerialName("requestId") val requestId: Long = 0,
    @SerialName("requestStatus") val requestStatus: String? = null,
    @SerialName("targetStatus") val targetStatus: String? = null,
    @SerialName("vehicle") val vehicle: VehicleSnapshotDto? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("preferredDate") val preferredDate: String? = null,
    @SerialName("preferredTimeFrom") val preferredTimeFrom: String? = null,
    @SerialName("preferredTimeTo") val preferredTimeTo: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("photoKeys") val photoKeys: List<String> = emptyList(),
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("items") val items: List<ProviderRequestItemDto> = emptyList(),
    @SerialName("myOffer") val myOffer: ProviderOfferDto? = null
)

@Serializable
data class OfferLineDto(
    @SerialName("lineId") val lineId: Long = 0,
    @SerialName("serviceItemId") val serviceItemId: Long = 0,
    @SerialName("categoryCode") val categoryCode: String = "",
    @SerialName("status") val status: String? = null,
    @SerialName("available") val available: Boolean = true,
    @SerialName("pricing") val pricing: PricingDto = PricingDto(),
    @SerialName("parts") val parts: List<PartDto> = emptyList(),
    @SerialName("estimatedMinutes") val estimatedMinutes: Int? = null,
    @SerialName("proposedStart") val proposedStart: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("warranty") val warranty: WarrantyDto = WarrantyDto(),
    @SerialName("orderId") val orderId: Long? = null
)

@Serializable
data class ProviderOfferDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("requestId") val requestId: Long = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("branchId") val branchId: Long? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("lines") val lines: List<OfferLineDto> = emptyList()
)

@Serializable
data class PartBody(
    @SerialName("name") val name: String,
    @SerialName("quantity") val quantity: Int,
    @SerialName("unitPrice") val unitPrice: Double
)

@Serializable
data class OfferLineBody(
    @SerialName("serviceItemId") val serviceItemId: Long,
    @SerialName("available") val available: Boolean,
    @SerialName("servicePrice") val servicePrice: Double? = null,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("discount") val discount: Double? = null,
    @SerialName("parts") val parts: List<PartBody>? = null,
    @SerialName("estimatedMinutes") val estimatedMinutes: Int? = null,
    @SerialName("proposedStart") val proposedStart: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("warranty") val warranty: WarrantyDto? = null
)

@Serializable
data class OfferBody(
    @SerialName("branchId") val branchId: Long,
    @SerialName("validHours") val validHours: Int? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("lines") val lines: List<OfferLineBody>
)

// ── Dashboard ──────────────────────────────────────────────────────────────────────────────────────
@Serializable
data class DashboardOperationsDto(
    @SerialName("invited") val invited: Double = 0.0,
    @SerialName("viewed") val viewed: Double = 0.0,
    @SerialName("offersSubmitted") val offersSubmitted: Double = 0.0,
    @SerialName("responseRate") val responseRate: Double? = null,
    @SerialName("avgResponseMinutes") val avgResponseMinutes: Double? = null,
    @SerialName("offersAccepted") val offersAccepted: Double = 0.0,
    @SerialName("completedOrders") val completedOrders: Double = 0.0,
    @SerialName("providerCancellations") val providerCancellations: Double = 0.0,
    @SerialName("customerCancellations") val customerCancellations: Double = 0.0,
    @SerialName("noShows") val noShows: Double = 0.0,
    @SerialName("activeOrders") val activeOrders: Double = 0.0
)

@Serializable
data class DashboardQualityDto(
    @SerialName("ratingAverage") val ratingAverage: Double? = null,
    @SerialName("ratingCount") val ratingCount: Double = 0.0,
    @SerialName("recentRatingAverage") val recentRatingAverage: Double? = null,
    @SerialName("disputes") val disputes: Double = 0.0,
    @SerialName("disputeRate") val disputeRate: Double? = null,
    @SerialName("warrantyClaims") val warrantyClaims: Double = 0.0,
    @SerialName("completionRate") val completionRate: Double? = null
)

@Serializable
data class DashboardFinanceDto(
    @SerialName("grossAccepted") val grossAccepted: Double = 0.0,
    @SerialName("grossCompleted") val grossCompleted: Double = 0.0,
    @SerialName("cashReportedCollected") val cashReportedCollected: Double = 0.0,
    @SerialName("cashConfirmed") val cashConfirmed: Double = 0.0,
    @SerialName("cashDisputed") val cashDisputed: Double = 0.0,
    @SerialName("commissionAccrued") val commissionAccrued: Double = 0.0,
    @SerialName("commissionSettled") val commissionSettled: Double = 0.0,
    @SerialName("outstandingBalance") val outstandingBalance: Double = 0.0
)

@Serializable
data class ProviderDashboardDto(
    @SerialName("windowDays") val windowDays: Int = 30,
    @SerialName("operations") val operations: DashboardOperationsDto = DashboardOperationsDto(),
    @SerialName("quality") val quality: DashboardQualityDto = DashboardQualityDto(),
    @SerialName("finance") val finance: DashboardFinanceDto = DashboardFinanceDto(),
    @SerialName("subscription") val subscription: ProviderSubscriptionDto? = null
)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────
fun ApplicationInput.toBody() = ApplicationBody(businessName, description, phone, areaId, address, categoryIds)

fun VehicleSupportDto.toDomain() = VehicleSupport(id, make, model, yearFrom, yearTo)
fun VehicleSupportInput.toBody() = VehicleSupportItemBody(make, model, yearFrom, yearTo)

fun ProviderPolicyDto.toDomain() = ProviderPolicy(version, cancellationTerms, noShowTerms, serviceConditions, returnTerms, createdAt)
fun PolicyInput.toBody() = PolicyBody(cancellationTerms, noShowTerms, serviceConditions, returnTerms)

fun WorkingHoursDto.toDomain() = WorkingHours(dayOfWeek, opensAt.take(5), closesAt.take(5))
fun WorkingHours.toDto() = WorkingHoursDto(dayOfWeek, opensAt, closesAt)

fun BranchInput.toBody() = BranchBody(name, areaId, address, latitude, longitude, phone, serviceRadiusKm, slotMinutes, maxBookingsPerSlot, active)
fun BranchDto.toDomain() = Branch(
    id, name, areaId, address, latitude, longitude, phone, serviceRadiusKm, slotMinutes, maxBookingsPerSlot, active,
    hours.map { it.toDomain() }.sortedBy { it.dayOfWeek }
)

fun ProviderRequestSummaryDto.toDomain() = ProviderRequestSummary(
    requestId, wireEnum(targetStatus, TargetStatus.UNKNOWN), wireEnum(requestStatus, RequestStatus.UNKNOWN), areaId, vehicleLabel,
    matchingCategories, responseDeadline, distanceKm, invitedAt, myOfferId
)

fun ProviderRequestItemDto.toDomain() = ProviderRequestItem(id, category?.toDomain(), description, wireEnum(status, ServiceItemStatus.UNKNOWN))

fun ProviderRequestViewDto.toDomain() = ProviderRequestView(
    requestId, wireEnum(requestStatus, RequestStatus.UNKNOWN), wireEnum(targetStatus, TargetStatus.UNKNOWN), vehicle?.toDomain(),
    areaId, address, latitude, longitude, preferredDate, preferredTimeFrom, preferredTimeTo, notes, photoKeys, responseDeadline,
    items.map { it.toDomain() }, myOffer?.toDomain()
)

fun OfferLineDto.toDomain() = OfferLine(
    lineId, serviceItemId, categoryCode, wireEnum(status, OfferLineStatus.UNKNOWN), available, pricing.toDomain(),
    parts.map { it.toDomain() }, estimatedMinutes, proposedStart, notes, warranty.toDomain(), orderId
)

fun ProviderOfferDto.toDomain() = ProviderOffer(
    id, requestId, wireEnum(status, OfferStatus.UNKNOWN), branchId, notes, expiresAt, createdAt, lines.map { it.toDomain() }
)

/** Unavailable lines carry no prices, parts or timing ("not currently serviceable"); warranty is stated as not provided. */
fun OfferInput.toBody() = OfferBody(
    branchId, validHours, notes?.takeIf { it.isNotBlank() },
    lines.map { l ->
        if (!l.available) OfferLineBody(l.serviceItemId, false, notes = l.notes?.takeIf { it.isNotBlank() }, warranty = WarrantyDto(provided = false))
        else OfferLineBody(
            l.serviceItemId, true, l.servicePrice, l.laborCost, l.discount,
            l.parts.map { PartBody(it.name, it.quantity, it.unitPrice) }, l.estimatedMinutes, l.proposedStart,
            l.notes?.takeIf { it.isNotBlank() }, l.warranty.toDto()
        )
    }
)

fun ProviderDashboardDto.toDomain() = ProviderDashboard(
    windowDays,
    with(operations) {
        DashboardOperations(invited, viewed, offersSubmitted, responseRate, avgResponseMinutes, offersAccepted, completedOrders,
            providerCancellations, customerCancellations, noShows, activeOrders)
    },
    with(quality) { DashboardQuality(ratingAverage, ratingCount, recentRatingAverage, disputes, disputeRate, warrantyClaims, completionRate) },
    with(finance) {
        DashboardFinance(grossAccepted, grossCompleted, cashReportedCollected, cashConfirmed, cashDisputed, commissionAccrued,
            commissionSettled, outstandingBalance)
    },
    subscription?.toDomain()
)
