package com.wadii.data.requests

import com.wadii.core.network.apiJson
import com.wadii.core.wireEnum
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.PartDto
import com.wadii.data.shared.PricingDto
import com.wadii.data.shared.VehicleSnapshotDto
import com.wadii.data.shared.WarrantyDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.requests.ItemStatus
import com.wadii.domain.requests.OfferBranch
import com.wadii.domain.requests.OfferLineForCustomer
import com.wadii.domain.requests.OfferLineStatus
import com.wadii.domain.requests.OfferProvider
import com.wadii.domain.requests.RequestDetail
import com.wadii.domain.requests.RequestInput
import com.wadii.domain.requests.ServiceItem
import com.wadii.domain.requests.VehicleChoice
import com.wadii.domain.shared.RequestStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

// ── Responses (API_V1 §6) ──────────────────────────────────────────────────────────────────────────

@Serializable
data class OfferProviderDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("businessName") val businessName: String = "",
    @SerialName("ratingAverage") val ratingAverage: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int = 0,
    @SerialName("completedOrders") val completedOrders: Int = 0
)

@Serializable
data class OfferBranchDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("address") val address: String = "",
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("distanceKm") val distanceKm: Double? = null
)

@Serializable
data class OfferLineForCustomerDto(
    @SerialName("lineId") val lineId: Long = 0,
    @SerialName("offerId") val offerId: Long = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("provider") val provider: OfferProviderDto = OfferProviderDto(),
    @SerialName("branch") val branch: OfferBranchDto? = null,
    @SerialName("pricing") val pricing: PricingDto = PricingDto(),
    @SerialName("parts") val parts: List<PartDto> = emptyList(),
    @SerialName("estimatedMinutes") val estimatedMinutes: Int? = null,
    @SerialName("proposedStart") val proposedStart: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("warranty") val warranty: WarrantyDto = WarrantyDto(),
    @SerialName("expiresAt") val expiresAt: String? = null,
    @SerialName("submittedAt") val submittedAt: String? = null
)

@Serializable
data class ServiceItemDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("category") val category: CategoryDto = CategoryDto(),
    @SerialName("description") val description: String = "",
    @SerialName("status") val status: String? = null,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("offers") val offers: List<OfferLineForCustomerDto> = emptyList()
)

@Serializable
data class RequestDetailDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("vehicle") val vehicle: VehicleSnapshotDto? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("address") val address: String = "",
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("preferredDate") val preferredDate: String? = null,
    @SerialName("preferredTimeFrom") val preferredTimeFrom: String? = null,
    @SerialName("preferredTimeTo") val preferredTimeTo: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("photoKeys") val photoKeys: List<String> = emptyList(),
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("editable") val editable: Boolean = false,
    @SerialName("invitedProviders") val invitedProviders: Int = 0,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("items") val items: List<ServiceItemDto> = emptyList()
)

/** `POST /requests/{id}/items/{itemId}/accept` answers with the full OrderDetail; only its id is needed here. */
@Serializable
data class AcceptedOrderDto(@SerialName("id") val id: Long = 0)

// ── Bodies ─────────────────────────────────────────────────────────────────────────────────────────

/**
 * One member of the `vehicle` union: `{"vehicleId":3}` or `{"make","model","year","save"}`. Unused members are
 * null and therefore omitted (`explicitNulls = false` in [apiJson]).
 */
@Serializable
data class RequestVehicleBody(
    @SerialName("vehicleId") val vehicleId: Long? = null,
    @SerialName("make") val make: String? = null,
    @SerialName("model") val model: String? = null,
    @SerialName("year") val year: Int? = null,
    @SerialName("save") val save: Boolean? = null
)

@Serializable
data class RequestItemBody(
    @SerialName("categoryId") val categoryId: Long,
    @SerialName("description") val description: String
)

/**
 * Create / edit body. [vehicle] is a [JsonElement] so "no vehicle" is sent as an explicit JSON `null` (a nullable
 * property would be dropped by `explicitNulls = false`, which on a PUT could read as "unchanged").
 */
@Serializable
data class RequestBody(
    @SerialName("vehicle") val vehicle: JsonElement = JsonNull,
    @SerialName("items") val items: List<RequestItemBody>,
    @SerialName("areaId") val areaId: Long,
    @SerialName("address") val address: String,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("preferredDate") val preferredDate: String? = null,
    @SerialName("preferredTimeFrom") val preferredTimeFrom: String? = null,
    @SerialName("preferredTimeTo") val preferredTimeTo: String? = null,
    @SerialName("notes") val notes: String? = null,
    @SerialName("photoKeys") val photoKeys: List<String>? = null,
    @SerialName("providerId") val providerId: Long? = null
)

@Serializable
data class AcceptBody(
    @SerialName("lineId") val lineId: Long,
    @SerialName("appointmentStart") val appointmentStart: String? = null
)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────

fun OfferProviderDto.toDomain() = OfferProvider(id, businessName, ratingAverage, ratingCount, completedOrders)

fun OfferBranchDto.toDomain() = OfferBranch(id, name, address, areaId, latitude, longitude, distanceKm)

fun OfferLineForCustomerDto.toDomain() = OfferLineForCustomer(
    lineId, offerId, wireEnum(status, OfferLineStatus.UNKNOWN), provider.toDomain(), branch?.toDomain(), pricing.toDomain(),
    parts.map { it.toDomain() }, estimatedMinutes, proposedStart, notes, warranty.toDomain(), expiresAt, submittedAt
)

fun ServiceItemDto.toDomain() = ServiceItem(
    id, category.toDomain(), description, wireEnum(status, ItemStatus.UNKNOWN), orderId, offers.map { it.toDomain() }
)

fun RequestDetailDto.toDomain() = RequestDetail(
    id, wireEnum(status, RequestStatus.UNKNOWN), vehicle?.toDomain(), areaId, address, latitude, longitude,
    preferredDate, preferredTimeFrom, preferredTimeTo, notes, photoKeys, responseDeadline, editable, invitedProviders,
    createdAt, items.map { it.toDomain() }
)

fun VehicleChoice.toJson(): JsonElement = when (this) {
    VehicleChoice.None -> JsonNull
    is VehicleChoice.Saved -> apiJson.encodeToJsonElement(RequestVehicleBody.serializer(), RequestVehicleBody(vehicleId = vehicleId))
    is VehicleChoice.Other -> apiJson.encodeToJsonElement(RequestVehicleBody.serializer(), RequestVehicleBody(make = make, model = model, year = year, save = save))
}

/** [forEdit] drops `providerId` (PUT takes the create body minus `providerId`). */
fun RequestInput.toBody(forEdit: Boolean) = RequestBody(
    vehicle = vehicle.toJson(),
    items = items.map { RequestItemBody(it.categoryId, it.description) },
    areaId = areaId,
    address = address,
    latitude = latitude,
    longitude = longitude,
    preferredDate = preferredDate,
    preferredTimeFrom = preferredTimeFrom,
    preferredTimeTo = preferredTimeTo,
    notes = notes,
    photoKeys = photoKeys,
    providerId = if (forEdit) null else providerId
)
