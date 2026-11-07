package com.wadii.data.warranty

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.apiJson
import com.wadii.core.network.map
import com.wadii.core.wireEnum
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.DisputeDto
import com.wadii.data.shared.WarrantyClaimDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.shared.WarrantyCoverage
import com.wadii.domain.warranty.WarrantyRepository
import com.wadii.domain.warranty.WarrantyView
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class WarrantyViewDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("orderId") val orderId: Long? = null,
    /** The contract writes `category` without a shape; the backend sends the category code. A Category object also decodes. */
    @SerialName("category") val category: JsonElement? = null,
    @SerialName("providerName") val providerName: String = "",
    @SerialName("coverage") val coverage: String? = null,
    @SerialName("durationDays") val durationDays: Int? = null,
    @SerialName("exclusions") val exclusions: String? = null,
    @SerialName("conditions") val conditions: String? = null,
    @SerialName("startsAt") val startsAt: String? = null,
    @SerialName("endsAt") val endsAt: String? = null,
    @SerialName("active") val active: Boolean = false
)

@Serializable data class ClaimBody(@SerialName("description") val description: String, @SerialName("evidenceKeys") val evidenceKeys: List<String>? = null)
@Serializable data class RespondClaimBody(@SerialName("accept") val accept: Boolean, @SerialName("note") val note: String)
@Serializable data class EscalateBody(@SerialName("description") val description: String)

fun WarrantyViewDto.toDomain(): WarrantyView {
    val fromObject: Category? = (category as? JsonObject)?.let { runCatching { apiJson.decodeFromJsonElement(CategoryDto.serializer(), it).toDomain() }.getOrNull() }
    val code = fromObject?.code ?: (category as? JsonPrimitive)?.content.orEmpty()
    return WarrantyView(
        id, orderId, fromObject ?: Catalog.category(code), code, providerName,
        coverage?.let { wireEnum(it, WarrantyCoverage.UNKNOWN) }, durationDays, exclusions, conditions, startsAt, endsAt, active
    )
}

/** API_V1 §9. */
class WarrantyRepositoryImpl(private val api: ApiClient) : WarrantyRepository {
    private fun party(asProvider: Boolean) = if (asProvider) "provider" else "customer"

    override suspend fun list(asProvider: Boolean): RequestState<List<WarrantyView>> =
        api.get<List<WarrantyViewDto>>("/warranties", mapOf("as" to party(asProvider))).map { list -> list.map { it.toDomain() } }

    override suspend fun claims(asProvider: Boolean, page: Int): RequestState<Page<WarrantyClaim>> =
        api.get<PageDto<WarrantyClaimDto>>("/warranty-claims", mapOf("as" to party(asProvider), "page" to page, "size" to 20))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun createClaim(warrantyId: Long, description: String, evidenceKeys: List<String>): RequestState<WarrantyClaim> =
        api.post<ClaimBody, WarrantyClaimDto>("/warranties/$warrantyId/claims", ClaimBody(description, evidenceKeys.ifEmpty { null })).map { it.toDomain() }

    override suspend fun respond(claimId: Long, accept: Boolean, note: String): RequestState<WarrantyClaim> =
        api.post<RespondClaimBody, WarrantyClaimDto>("/warranty-claims/$claimId/respond", RespondClaimBody(accept, note)).map { it.toDomain() }

    override suspend fun resolve(claimId: Long): RequestState<Unit> = api.post("/warranty-claims/$claimId/resolve")

    override suspend fun escalate(claimId: Long, description: String): RequestState<Dispute> =
        api.post<EscalateBody, DisputeDto>("/warranty-claims/$claimId/escalate", EscalateBody(description)).map { it.toDomain() }
}
