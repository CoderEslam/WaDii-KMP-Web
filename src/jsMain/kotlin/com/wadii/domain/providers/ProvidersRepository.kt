package com.wadii.domain.providers

import com.wadii.core.network.Page
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Rating
import com.wadii.utils.RequestState

data class PublicBranch(
    val id: Long,
    val name: String,
    val areaId: Long?,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String?
)

/** Public provider card (API_V1 §5 `GET /providers/{id}`). */
data class PublicProvider(
    val id: Long,
    val businessName: String,
    val description: String?,
    val areaId: Long?,
    val categories: List<Category>,
    val ratingAverage: Double?,
    val ratingCount: Int,
    val completedOrders: Int,
    val branches: List<PublicBranch>,
    val memberSince: String?
)

interface ProvidersRepository {
    suspend fun get(id: Long): RequestState<PublicProvider>
    /** Visible ratings, newest first. */
    suspend fun ratings(id: Long, page: Int): RequestState<Page<Rating>>
}
