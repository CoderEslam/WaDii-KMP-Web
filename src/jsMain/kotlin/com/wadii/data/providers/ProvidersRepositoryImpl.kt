package com.wadii.data.providers

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.RatingDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.providers.ProvidersRepository
import com.wadii.domain.providers.PublicBranch
import com.wadii.domain.providers.PublicProvider
import com.wadii.domain.shared.Rating
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PublicBranchDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("address") val address: String = "",
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class PublicProviderDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("businessName") val businessName: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("categories") val categories: List<CategoryDto> = emptyList(),
    @SerialName("ratingAverage") val ratingAverage: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int = 0,
    @SerialName("completedOrders") val completedOrders: Int = 0,
    @SerialName("branches") val branches: List<PublicBranchDto> = emptyList(),
    @SerialName("memberSince") val memberSince: String? = null
)

fun PublicBranchDto.toDomain() = PublicBranch(id, name, areaId, address, latitude, longitude, phone)

fun PublicProviderDto.toDomain() = PublicProvider(
    id, businessName, description, areaId, categories.map { it.toDomain() }, ratingAverage, ratingCount, completedOrders,
    branches.map { it.toDomain() }, memberSince
)

/** Public provider card and ratings (API_V1 §5). */
class ProvidersRepositoryImpl(private val api: ApiClient) : ProvidersRepository {
    override suspend fun get(id: Long): RequestState<PublicProvider> =
        api.get<PublicProviderDto>("/providers/$id").map { it.toDomain() }

    override suspend fun ratings(id: Long, page: Int): RequestState<Page<Rating>> =
        api.get<PageDto<RatingDto>>("/providers/$id/ratings", mapOf("page" to page, "size" to 20)).map { p -> p.map { it.toDomain() } }
}
