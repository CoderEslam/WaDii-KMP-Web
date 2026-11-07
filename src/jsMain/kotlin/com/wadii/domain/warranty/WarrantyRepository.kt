package com.wadii.domain.warranty

import com.wadii.core.network.Page
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.shared.WarrantyCoverage
import com.wadii.utils.RequestState

/** One warranty activated by a completed order (API_V1 §9 `WarrantyView`). */
data class WarrantyView(
    val id: Long,
    val orderId: Long?,
    /** Resolved from the category code through the catalog; null when unknown. */
    val category: Category?,
    val categoryCode: String,
    val providerName: String,
    val coverage: WarrantyCoverage?,
    val durationDays: Int?,
    val exclusions: String?,
    val conditions: String?,
    val startsAt: String?,
    val endsAt: String?,
    val active: Boolean
)

interface WarrantyRepository {
    /** `GET /warranties?as=` — a plain list in the contract (not paged). */
    suspend fun list(asProvider: Boolean): RequestState<List<WarrantyView>>
    suspend fun claims(asProvider: Boolean, page: Int): RequestState<Page<WarrantyClaim>>
    suspend fun createClaim(warrantyId: Long, description: String, evidenceKeys: List<String>): RequestState<WarrantyClaim>
    suspend fun respond(claimId: Long, accept: Boolean, note: String): RequestState<WarrantyClaim>
    suspend fun resolve(claimId: Long): RequestState<Unit>
    /** 201 `Dispute` (WARRANTY). */
    suspend fun escalate(claimId: Long, description: String): RequestState<Dispute>
}
