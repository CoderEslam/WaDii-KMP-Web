package com.wadii.domain.disputes

import com.wadii.core.network.Page
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeType
import com.wadii.utils.RequestState

/** Disputes (API_V1 §10). Models are shared (`domain/shared` Dispute / DisputeType / DisputeStatus). */
interface DisputesRepository {
    suspend fun list(page: Int): RequestState<Page<Dispute>>
    suspend fun detail(id: Long): RequestState<Dispute>
    /** [type] must be one of [DisputeType.openable]. */
    suspend fun open(type: DisputeType, orderId: Long?, listingId: Long?, description: String, evidenceKeys: List<String>): RequestState<Dispute>
    suspend fun addEvidence(id: Long, note: String?, fileKey: String?): RequestState<Dispute>
}
