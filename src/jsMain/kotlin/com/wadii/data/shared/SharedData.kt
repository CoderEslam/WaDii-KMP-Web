package com.wadii.data.shared

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.shared.*
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Advertisements ─────────────────────────────────────────────────────────────────────────────────
@Serializable
data class AdViewDto(
    @SerialName("id") val id: Long,
    @SerialName("title") val title: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("imageUrl") val imageUrl: String? = null,
    @SerialName("targetUrl") val targetUrl: String? = null,
    @SerialName("advertiserName") val advertiserName: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("priority") val priority: Int = 0,
    @SerialName("impressions") val impressions: Long = 0,
    @SerialName("clicks") val clicks: Long = 0,
    @SerialName("startAt") val startAt: String? = null,
    @SerialName("endAt") val endAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class AdRequestDto(
    @SerialName("title") val title: String,
    @SerialName("description") val description: String? = null,
    @SerialName("imageUrl") val imageUrl: String? = null,
    @SerialName("targetUrl") val targetUrl: String? = null,
    @SerialName("advertiserName") val advertiserName: String? = null,
    @SerialName("priority") val priority: Int? = null,
    @SerialName("startAt") val startAt: String? = null,
    @SerialName("endAt") val endAt: String? = null
)

@Serializable
data class DailyStatDto(@SerialName("day") val day: String, @SerialName("impressions") val impressions: Long = 0, @SerialName("clicks") val clicks: Long = 0)

private fun AdViewDto.toDomain() = Advertisement(
    id, title, description.orEmpty(), imageUrl?.takeIf { it.isNotBlank() }, targetUrl?.takeIf { it.isNotBlank() },
    advertiserName, AdStatus.of(status), priority, impressions, clicks, startAt, endAt, createdAt
)

private fun AdDraft.toDto() = AdRequestDto(title, description, imageUrl, targetUrl, advertiserName, priority, startAt, endAt)

class AdsRepositoryImpl(private val api: ApiClient) : AdsRepository {
    override suspend fun live(page: Int, size: Int): RequestState<Page<Advertisement>> =
        api.get<PageDto<AdViewDto>>("/advertisements/live", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun trackImpression(id: Long): RequestState<Unit> = api.post("/advertisements/$id/impression")
    override suspend fun trackClick(id: Long): RequestState<Unit> = api.post("/advertisements/$id/click")

    override suspend fun adminList(status: AdStatus?, page: Int, size: Int): RequestState<Page<Advertisement>> =
        api.get<PageDto<AdViewDto>>("/admin/advertisements", mapOf("status" to status?.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun create(draft: AdDraft): RequestState<Advertisement> =
        api.post<AdRequestDto, AdViewDto>("/admin/advertisements", draft.toDto()).map { it.toDomain() }

    override suspend fun update(id: Long, draft: AdDraft): RequestState<Advertisement> =
        api.put<AdRequestDto, AdViewDto>("/admin/advertisements/$id", draft.toDto()).map { it.toDomain() }

    override suspend fun setStatus(id: Long, status: AdStatus): RequestState<Advertisement> =
        api.put<AdViewDto>("/admin/advertisements/$id/status/${status.name}").map { it.toDomain() }

    override suspend fun delete(id: Long): RequestState<Unit> = api.delete("/admin/advertisements/$id")

    override suspend fun stats(id: Long, days: Int): RequestState<List<AdDailyStat>> =
        api.get<List<DailyStatDto>>("/admin/advertisements/$id/stats", mapOf("days" to days))
            .map { l -> l.map { AdDailyStat(it.day, it.impressions, it.clicks) } }
}

// ── Ratings ────────────────────────────────────────────────────────────────────────────────────────
@Serializable
data class RatingViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("customerId") val customerId: Long? = null,
    @SerialName("score") val score: Int = 0,
    @SerialName("comment") val comment: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("updatedAt") val updatedAt: String? = null
)

@Serializable
data class RatingRequestDto(@SerialName("score") val score: Int, @SerialName("comment") val comment: String? = null)

private fun RatingViewDto.toDomain() = Rating(id, orderId, providerId, customerId, score, comment.orEmpty(), createdAt, updatedAt)

class RatingsRepositoryImpl(private val api: ApiClient) : RatingsRepository {
    override suspend fun rateOrder(orderId: Long, score: Int, comment: String?): RequestState<Rating> =
        api.post<RatingRequestDto, RatingViewDto>("/orders/$orderId/rating", RatingRequestDto(score, comment?.takeIf { it.isNotBlank() })).map { it.toDomain() }

    override suspend fun orderRating(orderId: Long): RequestState<Rating> =
        api.get<RatingViewDto>("/orders/$orderId/rating").map { it.toDomain() }

    override suspend fun update(id: Long, score: Int, comment: String?): RequestState<Rating> =
        api.patch<RatingRequestDto, RatingViewDto>("/ratings/$id", RatingRequestDto(score, comment?.takeIf { it.isNotBlank() })).map { it.toDomain() }

    override suspend fun delete(id: Long): RequestState<Unit> = api.delete("/ratings/$id")

    override suspend fun providerRatings(providerId: Long, page: Int, size: Int): RequestState<Page<Rating>> =
        api.get<PageDto<RatingViewDto>>("/providers/$providerId/ratings", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }
}

// ── Policies ───────────────────────────────────────────────────────────────────────────────────────
/** `PolicyTerms` and `SnapshotView` share these fields (`versionId` is `providerPolicyVersionId` on snapshots). */
@Serializable
data class PolicyTermsDto(
    @SerialName("type") val type: String? = null,
    @SerialName("source") val source: String? = null,
    @SerialName("versionId") val versionId: Long? = null,
    @SerialName("providerPolicyVersionId") val providerPolicyVersionId: Long? = null,
    @SerialName("versionNo") val versionNo: Int? = null,
    @SerialName("terms") val terms: String? = null,
    @SerialName("periodDays") val periodDays: Int? = null,
    @SerialName("feePercent") val feePercent: Double? = null,
    @SerialName("freeCancellationHours") val freeCancellationHours: Int? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class PolicyVersionRequestDto(
    @SerialName("terms") val terms: String,
    @SerialName("periodDays") val periodDays: Int? = null,
    @SerialName("feePercent") val feePercent: Double? = null,
    @SerialName("freeCancellationHours") val freeCancellationHours: Int? = null
)

private fun PolicyTermsDto.toDomain() = Policy(
    PolicyType.of(type), PolicySource.of(source), versionId ?: providerPolicyVersionId, versionNo, terms.orEmpty(),
    periodDays, feePercent, freeCancellationHours, createdAt
)

class PoliciesRepositoryImpl(private val api: ApiClient) : PoliciesRepository {
    private fun RequestState<List<PolicyTermsDto>>.domain() = map { l -> l.map { it.toDomain() } }

    override suspend fun platform() = api.get<List<PolicyTermsDto>>("/policies/platform").domain()
    override suspend fun providerPolicies(providerId: Long) = api.get<List<PolicyTermsDto>>("/providers/$providerId/policies").domain()
    override suspend fun myPolicies() = api.get<List<PolicyTermsDto>>("/providers/me/policies").domain()
    override suspend fun myVersions(type: PolicyType) = api.get<List<PolicyTermsDto>>("/providers/me/policies/${type.name}/versions").domain()

    override suspend fun publish(type: PolicyType, draft: PolicyDraft): RequestState<Policy> =
        api.post<PolicyVersionRequestDto, PolicyTermsDto>(
            "/providers/me/policies/${type.name}/versions",
            PolicyVersionRequestDto(draft.terms, draft.periodDays, draft.feePercent, draft.freeCancellationHours)
        ).map { it.toDomain() }

    override suspend fun orderSnapshots(orderId: Long) = api.get<List<PolicyTermsDto>>("/orders/$orderId/policies").domain()
}
