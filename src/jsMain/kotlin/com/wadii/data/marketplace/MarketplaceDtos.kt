package com.wadii.data.marketplace

import com.wadii.domain.marketplace.Branch
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.domain.marketplace.WorkingHours
import com.wadii.domain.shared.NamedRef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Mirrors `provider/dto/ProviderDtos.java` of the backend. Nulls are omitted by the server (non_absent).

@Serializable
data class ServiceRefDto(@SerialName("id") val id: Long, @SerialName("name") val name: String? = null)

@Serializable
data class WorkingHoursViewDto(
    @SerialName("dayOfWeek") val dayOfWeek: Int = 0,
    @SerialName("opensAt") val opensAt: String? = null,
    @SerialName("closesAt") val closesAt: String? = null
)

@Serializable
data class BranchViewDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String? = null,
    @SerialName("address") val address: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("active") val active: Boolean = true,
    @SerialName("workingHours") val workingHours: List<WorkingHoursViewDto> = emptyList()
)

@Serializable
data class ProviderPublicViewDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("image") val image: String? = null,
    @SerialName("backgroundImage") val backgroundImage: String? = null,
    @SerialName("verified") val verified: Boolean = false,
    @SerialName("ratingAvg") val ratingAvg: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int = 0,
    @SerialName("followersCount") val followersCount: Int = 0,
    @SerialName("acceptingOrders") val acceptingOrders: Boolean = false,
    @SerialName("services") val services: List<ServiceRefDto> = emptyList(),
    @SerialName("branches") val branches: List<BranchViewDto> = emptyList(),
    @SerialName("links") val links: List<String> = emptyList()
)

@Serializable
data class OfferViewDto(
    @SerialName("id") val id: Long,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("providerName") val providerName: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("services") val services: List<ServiceRefDto> = emptyList(),
    @SerialName("saved") val saved: Boolean? = null
)

internal fun ServiceRefDto.toDomain() = NamedRef(id, name.orEmpty())

internal fun BranchViewDto.toDomain() = Branch(
    id = id,
    name = name.orEmpty(),
    address = address.orEmpty(),
    latitude = latitude,
    longitude = longitude,
    phone = phone?.takeIf { it.isNotBlank() },
    active = active,
    workingHours = workingHours.mapNotNull { h ->
        val open = h.opensAt ?: return@mapNotNull null
        val close = h.closesAt ?: return@mapNotNull null
        WorkingHours(h.dayOfWeek, open, close)
    }
)

internal fun ProviderPublicViewDto.toDomain() = PublicProvider(
    id = id,
    name = name.orEmpty(),
    description = description.orEmpty(),
    image = image?.takeIf { it.isNotBlank() },
    backgroundImage = backgroundImage?.takeIf { it.isNotBlank() },
    verified = verified,
    ratingAvg = ratingAvg ?: 0.0,
    ratingCount = ratingCount,
    followersCount = followersCount,
    acceptingOrders = acceptingOrders,
    services = services.map { it.toDomain() },
    branches = branches.filter { it.active }.map { it.toDomain() },
    links = links.filter { it.isNotBlank() }
)

internal fun OfferViewDto.toDomain() = PromoOffer(
    id = id,
    providerId = providerId,
    providerName = providerName.orEmpty(),
    title = title.orEmpty(),
    description = description.orEmpty(),
    endDate = endDate,
    services = services.map { it.toDomain() },
    saved = saved == true
)
