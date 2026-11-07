package com.wadii.domain.requests

import com.wadii.core.i18n.tr
import com.wadii.core.network.Page
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Part
import com.wadii.domain.shared.Pricing
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.domain.shared.VehicleSnapshot
import com.wadii.domain.shared.Warranty
import com.wadii.ui.Tone
import com.wadii.utils.RequestState

/** Status of one service item inside a request (API_V1 §6). */
enum class ItemStatus(private val en: String, val tone: Tone) {
    MATCHING("Finding providers", Tone.INFO),
    OFFERS_AVAILABLE("Offers available", Tone.WARN),
    ACCEPTED("Accepted", Tone.OK),
    CANCELED("Canceled", Tone.MUTED),
    EXPIRED("Expired", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)

    /** The customer can still accept, decline or cancel on this item. */
    val open: Boolean get() = this == MATCHING || this == OFFERS_AVAILABLE
}

/** Status of one offer line as the customer sees it. */
enum class OfferLineStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for you", Tone.WARN),
    ACCEPTED("Accepted", Tone.OK),
    DECLINED("Declined", Tone.MUTED),
    WITHDRAWN("Withdrawn", Tone.MUTED),
    EXPIRED("Expired", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class OfferProvider(
    val id: Long,
    val businessName: String,
    val ratingAverage: Double?,
    val ratingCount: Int,
    val completedOrders: Int
)

data class OfferBranch(
    val id: Long,
    val name: String,
    val address: String,
    val areaId: Long?,
    val latitude: Double?,
    val longitude: Double?,
    val distanceKm: Double?
)

data class OfferLineForCustomer(
    val lineId: Long,
    val offerId: Long,
    val status: OfferLineStatus,
    val provider: OfferProvider,
    val branch: OfferBranch?,
    val pricing: Pricing,
    val parts: List<Part>,
    val estimatedMinutes: Int?,
    val proposedStart: String?,
    val notes: String?,
    val warranty: Warranty,
    val expiresAt: String?,
    val submittedAt: String?
)

data class ServiceItem(
    val id: Long,
    val category: Category,
    val description: String,
    val status: ItemStatus,
    val orderId: Long?,
    /** PENDING lines first, as the server sends them. */
    val offers: List<OfferLineForCustomer>
)

data class RequestDetail(
    val id: Long,
    val status: RequestStatus,
    val vehicle: VehicleSnapshot?,
    val areaId: Long?,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val preferredDate: String?,
    val preferredTimeFrom: String?,
    val preferredTimeTo: String?,
    val notes: String?,
    val photoKeys: List<String>,
    val responseDeadline: String?,
    val editable: Boolean,
    val invitedProviders: Int,
    val createdAt: String?,
    val items: List<ServiceItem>
)

/** The `vehicle` of a create / edit body: a saved vehicle, an ad-hoc one (optionally saved), or none. */
sealed interface VehicleChoice {
    data object None : VehicleChoice
    data class Saved(val vehicleId: Long) : VehicleChoice
    data class Other(val make: String, val model: String, val year: Int, val save: Boolean) : VehicleChoice
}

data class RequestItemInput(val categoryId: Long, val description: String)

/** Body of `POST /requests` and `PUT /requests/{id}` ([providerId] is ignored on edit). */
data class RequestInput(
    val vehicle: VehicleChoice,
    val items: List<RequestItemInput>,
    val areaId: Long,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val preferredDate: String?,
    val preferredTimeFrom: String?,
    val preferredTimeTo: String?,
    val notes: String?,
    val photoKeys: List<String>,
    val providerId: Long?
)

interface RequestsRepository {
    suspend fun list(status: RequestStatus?, page: Int): RequestState<Page<RequestSummary>>
    suspend fun get(id: Long): RequestState<RequestDetail>
    suspend fun create(input: RequestInput): RequestState<RequestDetail>
    suspend fun update(id: Long, input: RequestInput): RequestState<RequestDetail>
    suspend fun cancel(id: Long, reason: String?): RequestState<RequestDetail>
    suspend fun cancelItem(id: Long, itemId: Long): RequestState<RequestDetail>
    /** Accepts one offer line; returns the id of the created service order. */
    suspend fun accept(id: Long, itemId: Long, lineId: Long, appointmentStart: String?): RequestState<Long>
    suspend fun decline(id: Long, lineId: Long): RequestState<RequestDetail>
}
