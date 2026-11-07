package com.wadii.domain.orders

import com.wadii.core.i18n.tr
import com.wadii.core.UploadFile
import com.wadii.core.network.Page
import com.wadii.core.wireEnum
import com.wadii.domain.shared.NamedRef
import com.wadii.domain.shared.OrderRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.ProviderSummary
import com.wadii.domain.shared.TargetStatus
import com.wadii.ui.Tone
import com.wadii.utils.RequestState

// ── Orders (API_REFERENCE §6, backend order/dto/OrderDtos) ─────────────────────────────────────────

/** Customer identity; only sent to the customer, the accepted provider and admins (never to invited providers). */
data class OrderCustomer(val userId: Long?, val firstName: String, val lastName: String, val image: String?, val phone: String?) {
    val fullName: String get() = "$firstName $lastName".trim()
}

/** `OrderView`. Every status / timestamp comes from the server; the UI never infers them. */
data class Order(
    val id: Long,
    val status: OrderStatus,
    val carTypeId: Long?,
    val carTypeName: String?,
    val carDescription: String,
    /** `yyyy-MM-dd` calendar day. */
    val requestedDate: String?,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val comment: String?,
    val services: List<NamedRef>,
    val spareParts: List<NamedRef>,
    val selectedProviderId: Long?,
    val acceptedProviderId: Long?,
    val acceptedResponseId: Long?,
    val currency: String,
    val responseDeadline: String?,
    val createdAt: String?,
    val acceptedAt: String?,
    val startedAt: String?,
    val providerCompletedAt: String?,
    val completedAt: String?,
    val canceledAt: String?,
    val expiredAt: String?,
    val customer: OrderCustomer?,
    val relation: OrderRelation,
    val myTargetStatus: TargetStatus?,
    val myDistanceKm: Double?
) {
    /** Car line for lists: "Sedan · Toyota Corolla 2018". */
    val carLabel: String get() = listOfNotNull(carTypeName?.takeIf { it.isNotBlank() }, carDescription.takeIf { it.isNotBlank() }).joinToString(" · ")
    val providerMarkedDone: Boolean get() = providerCompletedAt != null
    /** The last server timestamp that moved the order. */
    val lastChangeAt: String?
        get() = listOfNotNull(expiredAt, canceledAt, completedAt, providerCompletedAt, startedAt, acceptedAt, createdAt).firstOrNull()

    fun toRef(): OrderRef = OrderRef(
        id = id, status = status, relation = relation, currency = currency, acceptedResponseId = acceptedResponseId,
        acceptedProviderId = acceptedProviderId, completedAt = completedAt, providerMarkedDone = providerMarkedDone
    )
}

/** Body of `POST /orders`. The customer is the JWT caller; there is no user id. */
data class OrderDraft(
    val carTypeId: Long?,
    val carDescription: String,
    val requestedDate: String,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val comment: String?,
    val serviceIds: List<Long>,
    val spareParts: List<String>,
    val providerId: Long?
)

/** Body of `PATCH /orders/{id}`; only before any offer. Null fields are left unchanged. */
data class OrderEdit(val carDescription: String?, val requestedDate: String?, val address: String?, val comment: String?)

data class CancelResult(val order: Order?, val refundIds: List<Long>)

enum class ActorRole(private val en: String) {
    CUSTOMER("Customer"), PROVIDER("Provider"), ADMIN("Support"), SYSTEM("System"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** `CancellationView`: who canceled, why and from which status. */
data class Cancellation(
    val actorRole: ActorRole,
    val canceledBy: Long?,
    val reasonId: Long?,
    val reasonText: String?,
    val orderStatusAtCancel: OrderStatus,
    val at: String?
)

/** Timeline events (backend `TimelineEvent`). Unknown future events still render with their wire name. */
enum class TimelineEventType(private val en: String, val tone: Tone) {
    ORDER_CREATED("Order created", Tone.Neutral),
    PROVIDERS_NOTIFIED("Providers invited", Tone.Info),
    NO_PROVIDER_MATCHED("No matching provider yet", Tone.Warning),
    PROVIDER_VIEWED("A provider viewed the order", Tone.Neutral),
    OFFER_SUBMITTED("Offer received", Tone.Brand),
    OFFER_UPDATED("Offer updated", Tone.Info),
    OFFER_WITHDRAWN("Offer withdrawn", Tone.Neutral),
    OFFER_DECLINED("Offer declined", Tone.Neutral),
    OFFER_EXPIRED("Offer expired", Tone.Neutral),
    OFFER_ACCEPTED("Offer accepted", Tone.Success),
    POLICY_SNAPSHOT_CREATED("Policies locked for this order", Tone.Neutral),
    APPOINTMENT_SCHEDULED("Appointment scheduled", Tone.Info),
    APPOINTMENT_RESCHEDULED("Appointment rescheduled", Tone.Warning),
    NO_SHOW_REPORTED("No-show reported", Tone.Danger),
    PAYMENT_CREATED("Payment opened", Tone.Neutral),
    PAYMENT_METHOD_SELECTED("Payment method chosen", Tone.Neutral),
    PAYMENT_PROOF_UPLOADED("Payment proof uploaded", Tone.Info),
    PAYMENT_CONFIRMED("Payment confirmed", Tone.Success),
    PAYMENT_REJECTED("Payment rejected", Tone.Danger),
    PAYMENT_DISPUTED("Payment disputed", Tone.Danger),
    PAYMENT_EXPIRED("Payment expired", Tone.Neutral),
    ADDITIONAL_CHARGE_REQUESTED("Extra charge requested", Tone.Warning),
    ADDITIONAL_CHARGE_APPROVED("Extra charge approved", Tone.Success),
    ADDITIONAL_CHARGE_REJECTED("Extra charge rejected", Tone.Neutral),
    REFUND_REQUESTED("Refund requested", Tone.Warning),
    REFUND_APPROVED("Refund approved", Tone.Success),
    REFUND_REJECTED("Refund rejected", Tone.Danger),
    REFUND_COMPLETED("Refund completed", Tone.Success),
    SERVICE_STARTED("Work started", Tone.Info),
    SERVICE_MARKED_DONE("Provider marked the work done", Tone.Info),
    SERVICE_COMPLETED("Order completed", Tone.Success),
    ORDER_CANCELED("Order canceled", Tone.Danger),
    ORDER_EXPIRED("Order expired", Tone.Neutral),
    DISPUTE_OPENED("Dispute opened", Tone.Danger),
    DISPUTE_RESOLVED("Dispute resolved", Tone.Success),
    WARRANTY_ISSUED("Warranty issued", Tone.Success),
    WARRANTY_CLAIMED("Warranty claim made", Tone.Warning),
    RETURN_REQUESTED("Return requested", Tone.Warning),
    INVOICE_ISSUED("Invoice issued", Tone.Neutral),
    RATED("Provider rated", Tone.Brand),
    UNKNOWN("Update", Tone.Neutral);
    val label: String get() = tr(en)
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** `TimelineView`. [wireEvent] keeps the raw name for events this client doesn't know yet. */
data class TimelineEntry(val event: TimelineEventType, val wireEvent: String, val actorRole: ActorRole, val actorUserId: Long?, val details: String?, val at: String?)

/** `AttachmentView`; the file itself is private (fetch with [filePath] through `PrivateFile`). */
data class OrderAttachment(val id: Long, val orderId: Long, val contentType: String?, val sizeBytes: Long, val uploadedBy: Long?, val createdAt: String?) {
    val filePath: String get() = "/orders/$orderId/attachments/$id/file"
    val isImage: Boolean get() = contentType?.startsWith("image/") == true
}

// ── Offers (§7, backend response/dto/ResponseDtos) ─────────────────────────────────────────────────

enum class OfferStatus(private val en: String, val tone: Tone) {
    PENDING("Pending", Tone.Brand),
    ACCEPTED("Accepted", Tone.Success),
    DECLINED("Declined", Tone.Neutral),
    EXPIRED("Expired", Tone.Neutral),
    CANCELED("Withdrawn", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);
    val label: String get() = tr(en)
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** `sort=` of `GET /orders/{id}/responses`. */
enum class OfferSort(private val en: String) {
    RECOMMENDED("Recommended"), LOWEST_PRICE("Lowest price"), HIGHEST_RATED("Highest rated"), NEAREST("Nearest"), FASTEST_RESPONSE("Fastest reply");
    val label: String get() = tr(en)
}

data class OfferBranch(val id: Long, val name: String, val address: String?, val distanceKm: Double?)

data class OfferPartPrice(val sparePartId: Long?, val name: String, val price: Double)

/** `ResponseView`. Prices are the server's (price = labor + parts - discount computed there). */
data class Offer(
    val id: Long,
    val orderId: Long?,
    val provider: ProviderSummary,
    val branch: OfferBranch?,
    val laborCost: Double?,
    val partsCost: Double?,
    val discount: Double?,
    val price: Double,
    val currency: String,
    val description: String,
    val estimatedDurationMinutes: Int?,
    val proposedAppointmentAt: String?,
    val expiresAt: String?,
    val status: OfferStatus,
    val statusChangedAt: String?,
    val partPrices: List<OfferPartPrice>,
    val createdAt: String?,
    val updatedAt: String?
)

/** `AcceptResult`: the accepted offer plus the payment and conversation the server opened. */
data class AcceptResult(val accepted: Offer?, val orderId: Long?, val paymentId: Long?, val conversationId: Long?)

// ── Appointments (§8) ──────────────────────────────────────────────────────────────────────────────

enum class AppointmentStatus(private val en: String, val tone: Tone) {
    SCHEDULED("Scheduled", Tone.Info),
    RESCHEDULED("Rescheduled", Tone.Warning),
    COMPLETED("Completed", Tone.Success),
    CANCELED("Canceled", Tone.Neutral),
    CUSTOMER_NO_SHOW("Customer didn't show", Tone.Danger),
    PROVIDER_NO_SHOW("Provider didn't show", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);
    val label: String get() = tr(en)
    val isOpen: Boolean get() = this == SCHEDULED || this == RESCHEDULED
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class AppointmentChange(
    val oldStart: String?,
    val newStart: String?,
    val oldStatus: AppointmentStatus?,
    val newStatus: AppointmentStatus,
    val changedBy: Long?,
    val reason: String?,
    val at: String?
)

data class Appointment(
    val id: Long,
    val orderId: Long?,
    val branchId: Long?,
    val branchName: String?,
    val scheduledStart: String?,
    val scheduledEnd: String?,
    val status: AppointmentStatus,
    val noShowReportedBy: Long?,
    val noShowReportedAt: String?,
    val history: List<AppointmentChange>
)

// ── Repository ─────────────────────────────────────────────────────────────────────────────────────

interface OrdersRepository {
    suspend fun create(draft: OrderDraft): RequestState<Order>
    suspend fun mine(statuses: Set<OrderStatus>, page: Int, size: Int = 20): RequestState<Page<Order>>
    /** SUPPORT_ADMIN. */
    suspend fun adminList(statuses: Set<OrderStatus>, page: Int, size: Int = 20): RequestState<Page<Order>>
    suspend fun order(id: Long): RequestState<Order>
    suspend fun update(id: Long, edit: OrderEdit): RequestState<Order>
    suspend fun cancel(id: Long, reasonId: Long?, reason: String?): RequestState<CancelResult>
    /** 404 when the order wasn't canceled. */
    suspend fun cancellation(id: Long): RequestState<Cancellation>
    suspend fun start(id: Long): RequestState<Order>
    suspend fun markDone(id: Long): RequestState<Order>
    suspend fun confirmCompletion(id: Long): RequestState<Order>
    suspend fun timeline(id: Long, page: Int, size: Int = 20): RequestState<Page<TimelineEntry>>
    suspend fun attachments(id: Long): RequestState<List<OrderAttachment>>
    suspend fun addAttachment(id: Long, file: UploadFile): RequestState<OrderAttachment>

    // offers, customer side
    /** Offers received across the customer's orders. Only meaningful without a provider profile. */
    suspend fun receivedOffers(page: Int, size: Int = 20): RequestState<Page<Offer>>
    suspend fun offers(orderId: Long, sort: OfferSort, page: Int, size: Int = 20): RequestState<Page<Offer>>
    suspend fun offer(id: Long): RequestState<Offer>
    suspend fun accept(responseId: Long): RequestState<AcceptResult>
    suspend fun decline(responseId: Long): RequestState<Offer>

    // appointment
    /** 404 APPOINTMENT_NOT_FOUND when none was set yet. */
    suspend fun appointment(orderId: Long): RequestState<Appointment>
    suspend fun schedule(orderId: Long, branchId: Long?, startAt: String, reason: String?): RequestState<Appointment>
    suspend fun reportNoShow(orderId: Long, reason: String?): RequestState<Appointment>
}
