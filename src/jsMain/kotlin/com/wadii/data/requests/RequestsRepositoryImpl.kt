package com.wadii.data.requests

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.OptionalReasonBody
import com.wadii.data.shared.RequestSummaryDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.requests.RequestDetail
import com.wadii.domain.requests.RequestInput
import com.wadii.domain.requests.RequestsRepository
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.utils.RequestState

/** Customer service requests (API_V1 §6). */
class RequestsRepositoryImpl(private val api: ApiClient) : RequestsRepository {
    override suspend fun list(status: RequestStatus?, page: Int): RequestState<Page<RequestSummary>> =
        api.get<PageDto<RequestSummaryDto>>("/requests", mapOf("status" to status?.name, "page" to page, "size" to 20))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun get(id: Long): RequestState<RequestDetail> =
        api.get<RequestDetailDto>("/requests/$id").map { it.toDomain() }

    override suspend fun create(input: RequestInput): RequestState<RequestDetail> =
        api.post<RequestBody, RequestDetailDto>("/requests", input.toBody(forEdit = false)).map { it.toDomain() }

    override suspend fun update(id: Long, input: RequestInput): RequestState<RequestDetail> =
        api.put<RequestBody, RequestDetailDto>("/requests/$id", input.toBody(forEdit = true)).map { it.toDomain() }

    override suspend fun cancel(id: Long, reason: String?): RequestState<RequestDetail> =
        api.post<OptionalReasonBody, RequestDetailDto>("/requests/$id/cancel", OptionalReasonBody(reason?.trim()?.ifBlank { null }))
            .map { it.toDomain() }

    override suspend fun cancelItem(id: Long, itemId: Long): RequestState<RequestDetail> =
        api.post<RequestDetailDto>("/requests/$id/items/$itemId/cancel").map { it.toDomain() }

    override suspend fun accept(id: Long, itemId: Long, lineId: Long, appointmentStart: String?): RequestState<Long> =
        api.post<AcceptBody, AcceptedOrderDto>("/requests/$id/items/$itemId/accept", AcceptBody(lineId, appointmentStart)).map { it.id }

    override suspend fun decline(id: Long, lineId: Long): RequestState<RequestDetail> =
        api.post<RequestDetailDto>("/requests/$id/lines/$lineId/decline").map { it.toDomain() }
}
