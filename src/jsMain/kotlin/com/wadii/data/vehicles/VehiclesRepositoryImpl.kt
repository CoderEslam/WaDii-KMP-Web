package com.wadii.data.vehicles

import com.wadii.core.network.ApiClient
import com.wadii.domain.vehicles.Vehicle
import com.wadii.domain.vehicles.VehiclesRepository
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VehicleDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("make") val make: String = "",
    @SerialName("model") val model: String = "",
    @SerialName("year") val year: Int = 0,
    @SerialName("label") val label: String = "",
    @SerialName("lastUsedAt") val lastUsedAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class VehicleBody(
    @SerialName("make") val make: String,
    @SerialName("model") val model: String,
    @SerialName("year") val year: Int
)

fun VehicleDto.toDomain() = Vehicle(id, make, model, year, label.ifBlank { "$make $model $year" }, lastUsedAt, createdAt)

class VehiclesRepositoryImpl(private val api: ApiClient) : VehiclesRepository {
    override suspend fun list(): RequestState<List<Vehicle>> =
        api.get<List<VehicleDto>>("/vehicles").map { list -> list.map { it.toDomain() } }

    override suspend fun create(make: String, model: String, year: Int): RequestState<Vehicle> =
        api.post<VehicleBody, VehicleDto>("/vehicles", VehicleBody(make, model, year)).map { it.toDomain() }

    override suspend fun update(id: Long, make: String, model: String, year: Int): RequestState<Vehicle> =
        api.put<VehicleBody, VehicleDto>("/vehicles/$id", VehicleBody(make, model, year)).map { it.toDomain() }

    override suspend fun delete(id: Long): RequestState<Unit> = api.delete("/vehicles/$id")
}
