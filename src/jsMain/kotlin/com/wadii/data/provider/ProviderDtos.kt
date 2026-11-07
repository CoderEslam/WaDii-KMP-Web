package com.wadii.data.provider

import com.wadii.core.roundMoney
import com.wadii.domain.provider.*
import com.wadii.domain.shared.NamedRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.TargetStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── DTOs: backend provider/dto/ProviderDtos, response/dto/ResponseDtos, order/dto/OrderDtos.OrderView ─────────

@Serializable
data class RefDto(@SerialName("id") val id: Long, @SerialName("name") val name: String? = null)

@Serializable
data class WorkingHoursDto(
    @SerialName("dayOfWeek") val dayOfWeek: Int,
    @SerialName("opensAt") val opensAt: String,
    @SerialName("closesAt") val closesAt: String
)

@Serializable
data class BranchViewDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("active") val active: Boolean = true,
    @SerialName("workingHours") val workingHours: List<WorkingHoursDto> = emptyList()
)

@Serializable
data class ProviderOwnViewDto(
    @SerialName("id") val id: Long,
    @SerialName("userId") val userId: Long? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("verificationStatus") val verificationStatus: String? = null,
    @SerialName("statusReason") val statusReason: String? = null,
    @SerialName("acceptingOrders") val acceptingOrders: Boolean = false,
    @SerialName("eligibleForOrders") val eligibleForOrders: Boolean = false,
    @SerialName("serviceRadiusKm") val serviceRadiusKm: Double? = null,
    @SerialName("ratingAvg") val ratingAvg: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int = 0,
    @SerialName("followersCount") val followersCount: Int = 0,
    @SerialName("verifiedAt") val verifiedAt: String? = null,
    @SerialName("services") val services: List<RefDto> = emptyList(),
    @SerialName("branches") val branches: List<BranchViewDto> = emptyList(),
    @SerialName("links") val links: List<String> = emptyList(),
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class UpdateProviderRequestDto(
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("serviceRadiusKm") val serviceRadiusKm: Double? = null
)

@Serializable
data class ServicesRequestDto(@SerialName("serviceIds") val serviceIds: List<Long>)

@Serializable
data class AvailabilityRequestDto(@SerialName("acceptingOrders") val acceptingOrders: Boolean)

@Serializable
data class LinksRequestDto(@SerialName("links") val links: List<String>)

@Serializable
data class BranchRequestDto(
    @SerialName("name") val name: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("active") val active: Boolean? = null,
    @SerialName("workingHours") val workingHours: List<WorkingHoursDto>? = null
)

@Serializable
data class PaymentAccountRequestDto(
    @SerialName("accountName") val accountName: String,
    @SerialName("accountIdentifier") val accountIdentifier: String,
    @SerialName("instructions") val instructions: String? = null
)

@Serializable
data class PaymentAccountViewDto(
    @SerialName("id") val id: Long,
    @SerialName("method") val method: String? = null,
    @SerialName("accountName") val accountName: String? = null,
    @SerialName("accountIdentifier") val accountIdentifier: String? = null,
    @SerialName("instructions") val instructions: String? = null,
    @SerialName("active") val active: Boolean = false
)

@Serializable
data class DocumentViewDto(
    @SerialName("id") val id: Long,
    @SerialName("type") val type: String? = null,
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("uploadedAt") val uploadedAt: String? = null,
    @SerialName("reviewedAt") val reviewedAt: String? = null
)

@Serializable
data class StatsViewDto(
    @SerialName("targetedCount") val targetedCount: Int = 0,
    @SerialName("respondedCount") val respondedCount: Int = 0,
    @SerialName("acceptedCount") val acceptedCount: Int = 0,
    @SerialName("completedCount") val completedCount: Int = 0,
    @SerialName("providerCancelCount") val providerCancelCount: Int = 0,
    @SerialName("noShowCount") val noShowCount: Int = 0,
    @SerialName("disputeCount") val disputeCount: Int = 0,
    @SerialName("avgResponseMinutes") val avgResponseMinutes: Double? = null,
    @SerialName("responseRate") val responseRate: Double? = null,
    @SerialName("acceptanceRate") val acceptanceRate: Double? = null,
    @SerialName("completionRate") val completionRate: Double? = null,
    @SerialName("cancellationRate") val cancellationRate: Double? = null,
    @SerialName("noShowRate") val noShowRate: Double? = null,
    @SerialName("disputeRate") val disputeRate: Double? = null,
    @SerialName("reliabilityScore") val reliabilityScore: Double? = null,
    @SerialName("updatedAt") val updatedAt: String? = null
)

@Serializable
data class OfferRequestDto(
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("serviceIds") val serviceIds: List<Long>? = null
)

@Serializable
data class OfferViewDto(
    @SerialName("id") val id: Long,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("providerName") val providerName: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("services") val services: List<RefDto> = emptyList()
)

@Serializable
data class VerificationDecisionDto(@SerialName("decision") val decision: String, @SerialName("reason") val reason: String? = null)

@Serializable
data class StatusDecisionDto(@SerialName("status") val status: String, @SerialName("reason") val reason: String? = null)

@Serializable
data class StatusChangeResultDto(
    @SerialName("provider") val provider: ProviderOwnViewDto,
    @SerialName("withdrawnOffers") val withdrawnOffers: Int = 0,
    @SerialName("assignedOrdersNeedingAction") val assignedOrdersNeedingAction: Long = 0
)

/** The part of `OrderView` the provider workspace reads (lists, offer panel's per-part pricing). */
@Serializable
data class ProviderOrderViewDto(
    @SerialName("id") val id: Long,
    @SerialName("status") val status: String? = null,
    @SerialName("carTypeName") val carTypeName: String? = null,
    @SerialName("carDescription") val carDescription: String? = null,
    @SerialName("requestedDate") val requestedDate: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("services") val services: List<RefDto> = emptyList(),
    @SerialName("spareParts") val spareParts: List<RefDto> = emptyList(),
    @SerialName("currency") val currency: String? = null,
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("customer") val customer: CounterpartDto? = null,
    @SerialName("relation") val relation: String? = null,
    @SerialName("myTargetStatus") val myTargetStatus: String? = null,
    @SerialName("myDistanceKm") val myDistanceKm: Double? = null
)

@Serializable
data class CounterpartDto(
    @SerialName("userId") val userId: Long? = null,
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("lastName") val lastName: String? = null
)

@Serializable
data class PartPriceRequestDto(@SerialName("sparePartId") val sparePartId: Long, @SerialName("price") val price: Double)

@Serializable
data class SubmitResponseRequestDto(
    @SerialName("orderId") val orderId: Long,
    @SerialName("description") val description: String,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("partsCost") val partsCost: Double? = null,
    @SerialName("discount") val discount: Double? = null,
    @SerialName("partPrices") val partPrices: List<PartPriceRequestDto>? = null,
    @SerialName("estimatedDurationMinutes") val estimatedDurationMinutes: Int? = null,
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("branchId") val branchId: Long? = null,
    @SerialName("proposedAppointmentAt") val proposedAppointmentAt: String? = null
)

@Serializable
data class UpdateResponseRequestDto(
    @SerialName("description") val description: String? = null,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("partsCost") val partsCost: Double? = null,
    @SerialName("discount") val discount: Double? = null,
    @SerialName("partPrices") val partPrices: List<PartPriceRequestDto>? = null,
    @SerialName("estimatedDurationMinutes") val estimatedDurationMinutes: Int? = null,
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("branchId") val branchId: Long? = null,
    @SerialName("proposedAppointmentAt") val proposedAppointmentAt: String? = null
)

@Serializable
data class PartPriceViewDto(
    @SerialName("sparePartId") val sparePartId: Long,
    @SerialName("name") val name: String? = null,
    @SerialName("price") val price: Double = 0.0
)

@Serializable
data class BranchSummaryDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("distanceKm") val distanceKm: Double? = null
)

@Serializable
data class ResponseViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("branch") val branch: BranchSummaryDto? = null,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("partsCost") val partsCost: Double? = null,
    @SerialName("discount") val discount: Double? = null,
    @SerialName("price") val price: Double? = null,
    @SerialName("currency") val currency: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("estimatedDurationMinutes") val estimatedDurationMinutes: Int? = null,
    @SerialName("proposedAppointmentAt") val proposedAppointmentAt: String? = null,
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("statusChangedAt") val statusChangedAt: String? = null,
    @SerialName("partPrices") val partPrices: List<PartPriceViewDto> = emptyList(),
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("updatedAt") val updatedAt: String? = null
)

// ── Mappers ─────────────────────────────────────────────────────────────────────────────────────────
internal fun RefDto.toDomain() = NamedRef(id, name.orEmpty())

/** `LocalTime` arrives as `09:00:00` or `09:00`; the UI works in `HH:mm`. */
internal fun hhmm(t: String): String = t.take(5)

internal fun WorkingHoursDto.toDomain() = WorkingHours(dayOfWeek, hhmm(opensAt), hhmm(closesAt))
internal fun WorkingHours.toDto() = WorkingHoursDto(dayOfWeek, opensAt, closesAt)

internal fun BranchViewDto.toDomain() = Branch(
    id, name.orEmpty(), address.orEmpty(), latitude, longitude, phone.orEmpty(), active,
    workingHours.map { it.toDomain() }.sortedBy { it.dayOfWeek }
)

internal fun BranchDraft.toDto() = BranchRequestDto(
    name = name.trim(),
    address = address?.trim(),
    latitude = latitude,
    longitude = longitude,
    phone = phone?.trim(),
    active = active,
    workingHours = workingHours.map { it.toDto() }
)

internal fun ProviderOwnViewDto.toDomain() = ProviderProfile(
    id = id, userId = userId, name = name.orEmpty(), description = description.orEmpty(),
    status = ProviderStatus.of(status), verificationStatus = VerificationStatus.of(verificationStatus),
    statusReason = statusReason?.takeIf { it.isNotBlank() }, acceptingOrders = acceptingOrders,
    eligibleForOrders = eligibleForOrders, serviceRadiusKm = serviceRadiusKm, ratingAvg = ratingAvg ?: 0.0,
    ratingCount = ratingCount, followersCount = followersCount, verifiedAt = verifiedAt,
    services = services.map { it.toDomain() }, branches = branches.map { it.toDomain() }, links = links, createdAt = createdAt
)

internal fun PaymentAccountViewDto.toDomain() = PaymentAccount(
    id, ReceivingMethod.of(method), accountName.orEmpty(), accountIdentifier.orEmpty(), instructions.orEmpty(), active
)

internal fun DocumentViewDto.toDomain() = ProviderDocument(
    id, DocumentType.of(type), contentType, DocumentStatus.of(status), uploadedAt, reviewedAt
)

internal fun StatsViewDto.toDomain() = ProviderStats(
    targetedCount, respondedCount, acceptedCount, completedCount, providerCancelCount, noShowCount, disputeCount,
    avgResponseMinutes, responseRate, acceptanceRate, completionRate, cancellationRate, noShowRate, disputeRate,
    reliabilityScore, updatedAt
)

internal fun OfferViewDto.toDomain() = Promotion(
    id, providerId, providerName, title.orEmpty(), description.orEmpty(), endDate, services.map { it.toDomain() }
)

internal fun PromotionDraft.toDto() = OfferRequestDto(title.trim(), description.trim(), endDate, serviceIds)

internal fun ProviderOrderViewDto.toDomain() = InvitedOrder(
    id = id,
    status = OrderStatus.of(status),
    relation = OrderRelation.of(relation),
    myTargetStatus = TargetStatus.of(myTargetStatus),
    myDistanceKm = myDistanceKm,
    carTypeName = carTypeName,
    carDescription = carDescription.orEmpty(),
    requestedDate = requestedDate,
    address = address,
    comment = comment,
    services = services.map { it.toDomain() },
    spareParts = spareParts.map { it.toDomain() },
    currency = currency ?: "EGP",
    responseDeadline = responseDeadline,
    createdAt = createdAt,
    customerName = customer?.let { "${it.firstName.orEmpty()} ${it.lastName.orEmpty()}".trim() }?.takeIf { it.isNotBlank() }
)

internal fun ResponseViewDto.toDomain() = MyOffer(
    id = id, orderId = orderId,
    branch = branch?.let { OfferBranch(it.id, it.name.orEmpty(), it.address, it.distanceKm) },
    laborCost = laborCost ?: 0.0, partsCost = partsCost ?: 0.0, discount = discount ?: 0.0, price = price ?: 0.0,
    currency = currency ?: "EGP", description = description.orEmpty(), estimatedDurationMinutes = estimatedDurationMinutes,
    proposedAppointmentAt = proposedAppointmentAt, expiresAt = expiresAt, status = ResponseStatus.of(status),
    statusChangedAt = statusChangedAt, partPrices = partPrices.map { PartPrice(it.sparePartId, it.name.orEmpty(), it.price) },
    createdAt = createdAt, updatedAt = updatedAt
)

internal fun OfferDraft.partPricesDto(): List<PartPriceRequestDto>? = partPrices?.map { (id, price) -> PartPriceRequestDto(id, roundMoney(price)) }
