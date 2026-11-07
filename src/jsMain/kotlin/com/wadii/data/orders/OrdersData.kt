package com.wadii.data.orders

import com.wadii.core.i18n.tr
import com.wadii.core.UploadFile
import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.orders.*
import com.wadii.domain.shared.NamedRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.ProviderSummary
import com.wadii.domain.shared.TargetStatus
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── DTOs: backend order/dto/OrderDtos, response/dto/ResponseDtos, appointment/AppointmentService records ──

@Serializable
data class RefDto(@SerialName("id") val id: Long, @SerialName("name") val name: String = "")

@Serializable
data class CounterpartDto(
    @SerialName("userId") val userId: Long? = null,
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("image") val image: String? = null,
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class OrderViewDto(
    @SerialName("id") val id: Long,
    @SerialName("status") val status: String? = null,
    @SerialName("carTypeId") val carTypeId: Long? = null,
    @SerialName("carTypeName") val carTypeName: String? = null,
    @SerialName("carDescription") val carDescription: String? = null,
    @SerialName("requestedDate") val requestedDate: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("services") val services: List<RefDto> = emptyList(),
    @SerialName("spareParts") val spareParts: List<RefDto> = emptyList(),
    @SerialName("selectedProviderId") val selectedProviderId: Long? = null,
    @SerialName("acceptedProviderId") val acceptedProviderId: Long? = null,
    @SerialName("acceptedResponseId") val acceptedResponseId: Long? = null,
    @SerialName("currency") val currency: String? = null,
    @SerialName("responseDeadline") val responseDeadline: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("acceptedAt") val acceptedAt: String? = null,
    @SerialName("startedAt") val startedAt: String? = null,
    @SerialName("providerCompletedAt") val providerCompletedAt: String? = null,
    @SerialName("completedAt") val completedAt: String? = null,
    @SerialName("canceledAt") val canceledAt: String? = null,
    @SerialName("expiredAt") val expiredAt: String? = null,
    @SerialName("customer") val customer: CounterpartDto? = null,
    @SerialName("relation") val relation: String? = null,
    @SerialName("myTargetStatus") val myTargetStatus: String? = null,
    @SerialName("myDistanceKm") val myDistanceKm: Double? = null
)

@Serializable
data class CreateOrderRequestDto(
    @SerialName("carTypeId") val carTypeId: Long? = null,
    @SerialName("carDescription") val carDescription: String,
    @SerialName("requestedDate") val requestedDate: String,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("comment") val comment: String? = null,
    @SerialName("serviceIds") val serviceIds: List<Long>,
    @SerialName("spareParts") val spareParts: List<String>? = null,
    @SerialName("providerId") val providerId: Long? = null
)

@Serializable
data class UpdateOrderRequestDto(
    @SerialName("carDescription") val carDescription: String? = null,
    @SerialName("requestedDate") val requestedDate: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("comment") val comment: String? = null
)

@Serializable
data class CancelRequestDto(@SerialName("reasonId") val reasonId: Long? = null, @SerialName("reason") val reason: String? = null)

@Serializable
data class CancelResultDto(@SerialName("order") val order: OrderViewDto? = null, @SerialName("refundIds") val refundIds: List<Long> = emptyList())

@Serializable
data class CancellationViewDto(
    @SerialName("actorRole") val actorRole: String? = null,
    @SerialName("canceledBy") val canceledBy: Long? = null,
    @SerialName("reasonId") val reasonId: Long? = null,
    @SerialName("reasonText") val reasonText: String? = null,
    @SerialName("orderStatusAtCancel") val orderStatusAtCancel: String? = null,
    @SerialName("at") val at: String? = null
)

@Serializable
data class TimelineViewDto(
    @SerialName("event") val event: String? = null,
    @SerialName("actorRole") val actorRole: String? = null,
    @SerialName("actorUserId") val actorUserId: Long? = null,
    @SerialName("details") val details: String? = null,
    @SerialName("at") val at: String? = null
)

@Serializable
data class AttachmentViewDto(
    @SerialName("id") val id: Long,
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("sizeBytes") val sizeBytes: Long = 0,
    @SerialName("uploadedBy") val uploadedBy: Long? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class OfferProviderDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String = "",
    @SerialName("image") val image: String? = null,
    @SerialName("ratingAvg") val ratingAvg: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int = 0,
    @SerialName("verified") val verified: Boolean = false
)

@Serializable
data class BranchSummaryDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String = "",
    @SerialName("address") val address: String? = null,
    @SerialName("distanceKm") val distanceKm: Double? = null
)

@Serializable
data class PartPriceViewDto(@SerialName("sparePartId") val sparePartId: Long? = null, @SerialName("name") val name: String? = null, @SerialName("price") val price: Double = 0.0)

@Serializable
data class ResponseViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("provider") val provider: OfferProviderDto? = null,
    @SerialName("branch") val branch: BranchSummaryDto? = null,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("partsCost") val partsCost: Double? = null,
    @SerialName("discount") val discount: Double? = null,
    @SerialName("price") val price: Double = 0.0,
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

@Serializable
data class AcceptResultDto(
    @SerialName("accepted") val accepted: ResponseViewDto? = null,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("paymentId") val paymentId: Long? = null,
    @SerialName("conversationId") val conversationId: Long? = null
)

@Serializable
data class ChangeViewDto(
    @SerialName("oldStart") val oldStart: String? = null,
    @SerialName("newStart") val newStart: String? = null,
    @SerialName("oldStatus") val oldStatus: String? = null,
    @SerialName("newStatus") val newStatus: String? = null,
    @SerialName("changedBy") val changedBy: Long? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("at") val at: String? = null
)

@Serializable
data class AppointmentViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("branchId") val branchId: Long? = null,
    @SerialName("branchName") val branchName: String? = null,
    @SerialName("scheduledStart") val scheduledStart: String? = null,
    @SerialName("scheduledEnd") val scheduledEnd: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("noShowReportedBy") val noShowReportedBy: Long? = null,
    @SerialName("noShowReportedAt") val noShowReportedAt: String? = null,
    @SerialName("history") val history: List<ChangeViewDto> = emptyList()
)

@Serializable
data class ScheduleRequestDto(@SerialName("branchId") val branchId: Long? = null, @SerialName("startAt") val startAt: String, @SerialName("reason") val reason: String? = null)

@Serializable
data class NoShowRequestDto(@SerialName("reason") val reason: String? = null)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────

fun OrderViewDto.toDomain() = Order(
    id = id,
    status = OrderStatus.of(status),
    carTypeId = carTypeId,
    carTypeName = carTypeName,
    carDescription = carDescription.orEmpty(),
    requestedDate = requestedDate,
    address = address?.takeIf { it.isNotBlank() },
    latitude = latitude,
    longitude = longitude,
    comment = comment?.takeIf { it.isNotBlank() },
    services = services.map { NamedRef(it.id, it.name) },
    spareParts = spareParts.map { NamedRef(it.id, it.name) },
    selectedProviderId = selectedProviderId,
    acceptedProviderId = acceptedProviderId,
    acceptedResponseId = acceptedResponseId,
    currency = currency ?: "EGP",
    responseDeadline = responseDeadline,
    createdAt = createdAt,
    acceptedAt = acceptedAt,
    startedAt = startedAt,
    providerCompletedAt = providerCompletedAt,
    completedAt = completedAt,
    canceledAt = canceledAt,
    expiredAt = expiredAt,
    customer = customer?.let { OrderCustomer(it.userId, it.firstName.orEmpty(), it.lastName.orEmpty(), it.image, it.phone) },
    relation = OrderRelation.of(relation),
    myTargetStatus = myTargetStatus?.let { TargetStatus.of(it) },
    myDistanceKm = myDistanceKm
)

private fun CancellationViewDto.toDomain() =
    Cancellation(ActorRole.of(actorRole), canceledBy, reasonId, reasonText, OrderStatus.of(orderStatusAtCancel), at)

private fun TimelineViewDto.toDomain() =
    TimelineEntry(TimelineEventType.of(event), event.orEmpty(), ActorRole.of(actorRole), actorUserId, details?.takeIf { it.isNotBlank() }, at)

private fun AttachmentViewDto.toDomain(orderId: Long) = OrderAttachment(id, orderId, contentType, sizeBytes, uploadedBy, createdAt)

fun ResponseViewDto.toDomain() = Offer(
    id = id,
    orderId = orderId,
    provider = provider?.let { ProviderSummary(it.id, it.name, it.image, it.ratingAvg ?: 0.0, it.ratingCount, it.verified) }
        ?: ProviderSummary(0, tr("Provider")),
    branch = branch?.let { OfferBranch(it.id, it.name, it.address, it.distanceKm) },
    laborCost = laborCost,
    partsCost = partsCost,
    discount = discount,
    price = price,
    currency = currency ?: "EGP",
    description = description.orEmpty(),
    estimatedDurationMinutes = estimatedDurationMinutes,
    proposedAppointmentAt = proposedAppointmentAt,
    expiresAt = expiresAt,
    status = OfferStatus.of(status),
    statusChangedAt = statusChangedAt,
    partPrices = partPrices.map { OfferPartPrice(it.sparePartId, it.name.orEmpty(), it.price) },
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun AppointmentViewDto.toDomain() = Appointment(
    id, orderId, branchId, branchName, scheduledStart, scheduledEnd, AppointmentStatus.of(status), noShowReportedBy, noShowReportedAt,
    history.map { AppointmentChange(it.oldStart, it.newStart, it.oldStatus?.let(AppointmentStatus::of), AppointmentStatus.of(it.newStatus), it.changedBy, it.reason, it.at) }
)

private fun OrderDraft.toDto() = CreateOrderRequestDto(
    carTypeId, carDescription.trim(), requestedDate, address?.trim()?.takeIf { it.isNotBlank() }, latitude, longitude,
    comment?.trim()?.takeIf { it.isNotBlank() }, serviceIds, spareParts.map { it.trim() }.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }, providerId
)

// ── Repository ─────────────────────────────────────────────────────────────────────────────────────

/** `/orders`, `/admin/orders`, `/responses` (customer side) and `/orders/{id}/appointment` (§6, §7, §8). */
class OrdersRepositoryImpl(private val api: ApiClient) : OrdersRepository {

    override suspend fun create(draft: OrderDraft): RequestState<Order> =
        api.post<CreateOrderRequestDto, OrderViewDto>("/orders", draft.toDto()).map { it.toDomain() }

    override suspend fun mine(statuses: Set<OrderStatus>, page: Int, size: Int): RequestState<Page<Order>> =
        api.get<PageDto<OrderViewDto>>("/orders/mine", mapOf("status" to statuses.map { it.name }, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun adminList(statuses: Set<OrderStatus>, page: Int, size: Int): RequestState<Page<Order>> =
        api.get<PageDto<OrderViewDto>>("/admin/orders", mapOf("status" to statuses.map { it.name }, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun order(id: Long): RequestState<Order> = api.get<OrderViewDto>("/orders/$id").map { it.toDomain() }

    override suspend fun update(id: Long, edit: OrderEdit): RequestState<Order> =
        api.patch<UpdateOrderRequestDto, OrderViewDto>("/orders/$id", UpdateOrderRequestDto(edit.carDescription, edit.requestedDate, edit.address, edit.comment))
            .map { it.toDomain() }

    override suspend fun cancel(id: Long, reasonId: Long?, reason: String?): RequestState<CancelResult> =
        api.post<CancelRequestDto, CancelResultDto>("/orders/$id/cancel", CancelRequestDto(reasonId, reason?.trim()?.takeIf { it.isNotBlank() }))
            .map { CancelResult(it.order?.toDomain(), it.refundIds) }

    override suspend fun cancellation(id: Long): RequestState<Cancellation> =
        api.get<CancellationViewDto>("/orders/$id/cancellation").map { it.toDomain() }

    override suspend fun start(id: Long): RequestState<Order> = api.post<OrderViewDto>("/orders/$id/start").map { it.toDomain() }
    override suspend fun markDone(id: Long): RequestState<Order> = api.post<OrderViewDto>("/orders/$id/mark-done").map { it.toDomain() }
    override suspend fun confirmCompletion(id: Long): RequestState<Order> = api.post<OrderViewDto>("/orders/$id/confirm-completion").map { it.toDomain() }

    override suspend fun timeline(id: Long, page: Int, size: Int): RequestState<Page<TimelineEntry>> =
        api.get<PageDto<TimelineViewDto>>("/orders/$id/timeline", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun attachments(id: Long): RequestState<List<OrderAttachment>> =
        api.get<List<AttachmentViewDto>>("/orders/$id/attachments").map { l -> l.map { it.toDomain(id) } }

    override suspend fun addAttachment(id: Long, file: UploadFile): RequestState<OrderAttachment> =
        api.upload<AttachmentViewDto>("/orders/$id/attachments", file).map { it.toDomain(id) }

    override suspend fun offers(orderId: Long, sort: OfferSort, page: Int, size: Int): RequestState<Page<Offer>> =
        api.get<PageDto<ResponseViewDto>>("/orders/$orderId/responses", mapOf("sort" to sort.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun receivedOffers(page: Int, size: Int): RequestState<Page<Offer>> =
        api.get<PageDto<ResponseViewDto>>("/responses/mine", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun offer(id: Long): RequestState<Offer> = api.get<ResponseViewDto>("/responses/$id").map { it.toDomain() }

    override suspend fun accept(responseId: Long): RequestState<AcceptResult> =
        api.post<AcceptResultDto>("/responses/$responseId/accept").map { AcceptResult(it.accepted?.toDomain(), it.orderId, it.paymentId, it.conversationId) }

    override suspend fun decline(responseId: Long): RequestState<Offer> =
        api.post<ResponseViewDto>("/responses/$responseId/decline").map { it.toDomain() }

    override suspend fun appointment(orderId: Long): RequestState<Appointment> =
        api.get<AppointmentViewDto>("/orders/$orderId/appointment").map { it.toDomain() }

    override suspend fun schedule(orderId: Long, branchId: Long?, startAt: String, reason: String?): RequestState<Appointment> =
        api.put<ScheduleRequestDto, AppointmentViewDto>("/orders/$orderId/appointment", ScheduleRequestDto(branchId, startAt, reason?.trim()?.takeIf { it.isNotBlank() }))
            .map { it.toDomain() }

    override suspend fun reportNoShow(orderId: Long, reason: String?): RequestState<Appointment> =
        api.post<NoShowRequestDto, AppointmentViewDto>("/orders/$orderId/appointment/no-show", NoShowRequestDto(reason?.trim()?.takeIf { it.isNotBlank() }))
            .map { it.toDomain() }
}
