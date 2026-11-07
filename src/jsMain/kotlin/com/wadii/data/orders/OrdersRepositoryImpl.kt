package com.wadii.data.orders

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.DisputeDto
import com.wadii.data.shared.OrderSummaryDto
import com.wadii.data.shared.ReasonBody
import com.wadii.data.shared.toDomain
import com.wadii.domain.orders.OrderDetail
import com.wadii.domain.orders.OrderEvent
import com.wadii.domain.orders.OrdersRepository
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.OrderSummary
import com.wadii.utils.RequestState

/**
 * API_V1 §8. Actions answer with `OrderDetail` / `Charge` / `Rating`, but the screen always re-fetches the order and
 * its events afterwards, so those bodies are not decoded (`Unit`). Actions that open a dispute return it.
 */
class OrdersRepositoryImpl(private val api: ApiClient) : OrdersRepository {

    override suspend fun list(asProvider: Boolean, status: OrderStatus?, page: Int): RequestState<Page<OrderSummary>> =
        api.get<PageDto<OrderSummaryDto>>(
            "/orders",
            mapOf("as" to if (asProvider) "provider" else "customer", "status" to status?.name, "page" to page, "size" to 20)
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun detail(id: Long): RequestState<OrderDetail> =
        api.get<OrderDetailDto>("/orders/$id").map { it.toDomain() }

    override suspend fun events(id: Long): RequestState<List<OrderEvent>> =
        api.get<List<OrderEventDto>>("/orders/$id/events").map { list -> list.map { it.toDomain() } }

    override suspend fun start(id: Long): RequestState<Unit> = api.post("/orders/$id/start")

    override suspend fun markCompleted(id: Long, note: String?): RequestState<Unit> =
        api.post<OptionalNoteBody, Unit>("/orders/$id/mark-completed", OptionalNoteBody(note))

    override suspend fun confirmCompletion(id: Long): RequestState<Unit> = api.post("/orders/$id/confirm-completion")

    override suspend fun complain(id: Long, description: String, evidenceKeys: List<String>): RequestState<Dispute> =
        api.post<DescriptionEvidenceBody, DisputeDto>("/orders/$id/complain", DescriptionEvidenceBody(description, evidenceKeys.ifEmpty { null }))
            .map { it.toDomain() }

    override suspend fun cancel(id: Long, reason: String): RequestState<Unit> =
        api.post<ReasonBody, Unit>("/orders/$id/cancel", ReasonBody(reason))

    override suspend fun reschedule(id: Long, appointmentStart: String, reason: String?): RequestState<Unit> =
        api.post<RescheduleBody, Unit>("/orders/$id/reschedule", RescheduleBody(appointmentStart, reason))

    override suspend fun reportNoShow(id: Long): RequestState<Unit> = api.post("/orders/$id/report-no-show")

    override suspend fun requestInterruption(id: Long, reason: String): RequestState<Unit> =
        api.post<ReasonBody, Unit>("/orders/$id/request-interruption", ReasonBody(reason))

    override suspend fun submitInterruptionStatement(
        id: Long, workDone: String, laborCost: Double, partsCost: Double, proposedAmount: Double, evidenceKeys: List<String>
    ): RequestState<Unit> = api.post<InterruptionStatementBody, Unit>(
        "/orders/$id/interruption-statement",
        InterruptionStatementBody(workDone, laborCost, partsCost, proposedAmount, evidenceKeys.ifEmpty { null })
    )

    override suspend fun acceptInterruption(id: Long): RequestState<Unit> = api.post("/orders/$id/accept-interruption")

    override suspend fun disputeInterruption(id: Long, description: String, evidenceKeys: List<String>): RequestState<Dispute> =
        api.post<DescriptionEvidenceBody, DisputeDto>("/orders/$id/dispute-interruption", DescriptionEvidenceBody(description, evidenceKeys.ifEmpty { null }))
            .map { it.toDomain() }

    override suspend fun reportCash(id: Long, amount: Double): RequestState<Unit> =
        api.post<AmountBody, Unit>("/orders/$id/cash/report", AmountBody(amount))

    override suspend fun confirmCash(id: Long): RequestState<Unit> = api.post("/orders/$id/cash/confirm")

    override suspend fun disputeCash(id: Long, description: String): RequestState<Dispute> =
        api.post<DescriptionBody, DisputeDto>("/orders/$id/cash/dispute", DescriptionBody(description)).map { it.toDomain() }

    override suspend fun proposeCharge(id: Long, description: String, amount: Double): RequestState<Unit> =
        api.post<ChargeBody, Unit>("/orders/$id/charges", ChargeBody(description, amount))

    override suspend fun decideCharge(id: Long, chargeId: Long, approve: Boolean): RequestState<Unit> =
        api.post("/orders/$id/charges/$chargeId/${if (approve) "approve" else "reject"}")

    override suspend fun rate(id: Long, stars: Int, comment: String?): RequestState<Unit> =
        api.post<RatingBody, Unit>("/orders/$id/rating", RatingBody(stars, comment))
}

