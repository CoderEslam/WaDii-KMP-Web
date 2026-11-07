package com.wadii.data.catalog

import com.wadii.core.network.ApiClient
import com.wadii.domain.catalog.CancellationReason
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.catalog.ReasonAppliesTo
import com.wadii.domain.shared.NamedRef
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── DTOs (backend CatalogController records) ───────────────────────────────────────────────────────
@Serializable
data class ItemDto(@SerialName("id") val id: Long, @SerialName("name") val name: String)

@Serializable
data class ServiceItemDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String,
    @SerialName("description") val description: String? = null,
    @SerialName("active") val active: Boolean = true
)

@Serializable
data class ReasonItemDto(@SerialName("id") val id: Long, @SerialName("text") val text: String, @SerialName("appliesTo") val appliesTo: String? = null)

@Serializable
data class NameRequestDto(@SerialName("name") val name: String, @SerialName("parentId") val parentId: Long? = null)

@Serializable
data class ServiceRequestDto(@SerialName("name") val name: String, @SerialName("description") val description: String? = null, @SerialName("active") val active: Boolean? = null)

@Serializable
data class ReasonRequestDto(@SerialName("text") val text: String, @SerialName("appliesTo") val appliesTo: String, @SerialName("active") val active: Boolean? = null)

private fun ItemDto.toDomain() = NamedRef(id, name)
private fun ServiceItemDto.toDomain() = CatalogService(id, name, description.orEmpty(), active)
private fun ReasonItemDto.toDomain() = CancellationReason(id, text, ReasonAppliesTo.of(appliesTo))



/**
 * `/api/v1/catalog` (§4). Reads are public and cached for the session (reference data, brief §49);
 * writes need CONTENT_ADMIN and clear the matching cache.
 */
class CatalogRepositoryImpl(private val api: ApiClient) : CatalogRepository {
    private var services: List<CatalogService>? = null
    private var carTypes: List<NamedRef>? = null
    private var countries: List<NamedRef>? = null
    private var spareParts: List<NamedRef>? = null
    private var reasons: List<CancellationReason>? = null
    private val provinces = mutableMapOf<Long, List<NamedRef>>()
    private val cities = mutableMapOf<Long, List<NamedRef>>()

    override suspend fun services(includeInactive: Boolean): RequestState<List<CatalogService>> {
        if (!includeInactive) services?.let { return RequestState.Success(it) }
        val r = api.get<List<ServiceItemDto>>("/catalog/services", mapOf("includeInactive" to includeInactive)).map { l -> l.map { it.toDomain() } }
        if (!includeInactive && r is RequestState.Success) services = r.data
        return r
    }

    override suspend fun carTypes(): RequestState<List<NamedRef>> {
        carTypes?.let { return RequestState.Success(it) }
        return api.get<List<ItemDto>>("/catalog/car-types").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) carTypes = it.data }
    }

    override suspend fun spareParts(): RequestState<List<NamedRef>> {
        spareParts?.let { return RequestState.Success(it) }
        return api.get<List<ItemDto>>("/catalog/spare-parts").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) spareParts = it.data }
    }

    override suspend fun countries(): RequestState<List<NamedRef>> {
        countries?.let { return RequestState.Success(it) }
        return api.get<List<ItemDto>>("/catalog/countries").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) countries = it.data }
    }

    override suspend fun provinces(countryId: Long): RequestState<List<NamedRef>> {
        provinces[countryId]?.let { return RequestState.Success(it) }
        return api.get<List<ItemDto>>("/catalog/countries/$countryId/provinces").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) provinces[countryId] = it.data }
    }

    override suspend fun cities(provinceId: Long): RequestState<List<NamedRef>> {
        cities[provinceId]?.let { return RequestState.Success(it) }
        return api.get<List<ItemDto>>("/catalog/provinces/$provinceId/cities").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) cities[provinceId] = it.data }
    }

    override suspend fun cancellationReasons(): RequestState<List<CancellationReason>> {
        reasons?.let { return RequestState.Success(it) }
        return api.get<List<ReasonItemDto>>("/catalog/cancellation-reasons").map { l -> l.map { it.toDomain() } }.also { if (it is RequestState.Success) reasons = it.data }
    }

    // ── CONTENT_ADMIN writes ────────────────────────────────────────────────────────────────────────
    override suspend fun addCountry(name: String): RequestState<NamedRef> =
        api.post<NameRequestDto, ItemDto>("/catalog/countries", NameRequestDto(name)).map { it.toDomain() }.also { countries = null }

    override suspend fun addProvince(name: String, countryId: Long): RequestState<NamedRef> =
        api.post<NameRequestDto, ItemDto>("/catalog/provinces", NameRequestDto(name, countryId)).map { it.toDomain() }.also { provinces.remove(countryId) }

    override suspend fun addCity(name: String, provinceId: Long): RequestState<NamedRef> =
        api.post<NameRequestDto, ItemDto>("/catalog/cities", NameRequestDto(name, provinceId)).map { it.toDomain() }.also { cities.remove(provinceId) }

    override suspend fun addCarType(name: String): RequestState<NamedRef> =
        api.post<NameRequestDto, ItemDto>("/catalog/car-types", NameRequestDto(name)).map { it.toDomain() }.also { carTypes = null }

    override suspend fun addSparePart(name: String): RequestState<NamedRef> =
        api.post<NameRequestDto, ItemDto>("/catalog/spare-parts", NameRequestDto(name)).map { it.toDomain() }.also { spareParts = null }

    override suspend fun addService(name: String, description: String?, active: Boolean): RequestState<CatalogService> =
        api.post<ServiceRequestDto, ServiceItemDto>("/catalog/services", ServiceRequestDto(name, description, active)).map { it.toDomain() }.also { services = null }

    override suspend fun updateService(id: Long, name: String, description: String?, active: Boolean): RequestState<CatalogService> =
        api.put<ServiceRequestDto, ServiceItemDto>("/catalog/services/$id", ServiceRequestDto(name, description, active)).map { it.toDomain() }.also { services = null }

    override suspend fun addCancellationReason(text: String, appliesTo: ReasonAppliesTo, active: Boolean): RequestState<CancellationReason> =
        api.post<ReasonRequestDto, ReasonItemDto>("/catalog/cancellation-reasons", ReasonRequestDto(text, appliesTo.name, active)).map { it.toDomain() }.also { reasons = null }
}
