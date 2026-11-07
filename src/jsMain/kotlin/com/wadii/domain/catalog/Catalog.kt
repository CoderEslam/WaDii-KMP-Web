package com.wadii.domain.catalog

import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.domain.shared.NamedRef
import com.wadii.utils.RequestState

/** A kind of work (§4). Inactive services are hidden from customers but kept for history. */
data class CatalogService(val id: Long, val name: String, val description: String, val active: Boolean)

enum class ReasonAppliesTo(private val en: String) { CUSTOMER("Customers"), PROVIDER("Providers"), ANY("Anyone"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class CancellationReason(val id: Long, val text: String, val appliesTo: ReasonAppliesTo) {
    fun usableBy(customer: Boolean): Boolean =
        appliesTo == ReasonAppliesTo.ANY || appliesTo == (if (customer) ReasonAppliesTo.CUSTOMER else ReasonAppliesTo.PROVIDER)
}

/** Reference data. Every feature reads it from here (cached); only CONTENT_ADMIN writes. */
interface CatalogRepository {
    suspend fun services(includeInactive: Boolean = false): RequestState<List<CatalogService>>
    suspend fun carTypes(): RequestState<List<NamedRef>>
    suspend fun spareParts(): RequestState<List<NamedRef>>
    suspend fun countries(): RequestState<List<NamedRef>>
    suspend fun provinces(countryId: Long): RequestState<List<NamedRef>>
    suspend fun cities(provinceId: Long): RequestState<List<NamedRef>>
    suspend fun cancellationReasons(): RequestState<List<CancellationReason>>

    suspend fun addCountry(name: String): RequestState<NamedRef>
    suspend fun addProvince(name: String, countryId: Long): RequestState<NamedRef>
    suspend fun addCity(name: String, provinceId: Long): RequestState<NamedRef>
    suspend fun addCarType(name: String): RequestState<NamedRef>
    suspend fun addSparePart(name: String): RequestState<NamedRef>
    suspend fun addService(name: String, description: String?, active: Boolean): RequestState<CatalogService>
    suspend fun updateService(id: Long, name: String, description: String?, active: Boolean): RequestState<CatalogService>
    suspend fun addCancellationReason(text: String, appliesTo: ReasonAppliesTo, active: Boolean): RequestState<CancellationReason>
}
