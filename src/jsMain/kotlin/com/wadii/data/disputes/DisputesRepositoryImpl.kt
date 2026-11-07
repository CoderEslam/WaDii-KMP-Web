package com.wadii.data.disputes

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.DisputeDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.disputes.DisputesRepository
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeType
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenDisputeBody(
    @SerialName("type") val type: String,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("listingId") val listingId: Long? = null,
    @SerialName("description") val description: String,
    @SerialName("evidenceKeys") val evidenceKeys: List<String>? = null
)

@Serializable
data class EvidenceBody(
    @SerialName("note") val note: String? = null,
    @SerialName("fileKey") val fileKey: String? = null
)

/** API_V1 §10. */
class DisputesRepositoryImpl(private val api: ApiClient) : DisputesRepository {
    override suspend fun list(page: Int): RequestState<Page<Dispute>> =
        api.get<PageDto<DisputeDto>>("/disputes", mapOf("page" to page, "size" to 20)).map { p -> p.map { it.toDomain() } }

    override suspend fun detail(id: Long): RequestState<Dispute> = api.get<DisputeDto>("/disputes/$id").map { it.toDomain() }

    override suspend fun open(type: DisputeType, orderId: Long?, listingId: Long?, description: String, evidenceKeys: List<String>): RequestState<Dispute> =
        api.post<OpenDisputeBody, DisputeDto>("/disputes", OpenDisputeBody(type.name, orderId, listingId, description, evidenceKeys.ifEmpty { null }))
            .map { it.toDomain() }

    override suspend fun addEvidence(id: Long, note: String?, fileKey: String?): RequestState<Dispute> =
        api.post<EvidenceBody, DisputeDto>("/disputes/$id/evidence", EvidenceBody(note, fileKey)).map { it.toDomain() }
}
