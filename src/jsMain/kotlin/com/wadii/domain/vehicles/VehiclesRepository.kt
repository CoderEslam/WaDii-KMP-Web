package com.wadii.domain.vehicles

import com.wadii.utils.RequestState

/** A saved customer vehicle (API_V1 §3). The list comes sorted last-used first; the first is the default. */
data class Vehicle(
    val id: Long,
    val make: String,
    val model: String,
    val year: Int,
    val label: String,
    val lastUsedAt: String?,
    val createdAt: String?
)

interface VehiclesRepository {
    suspend fun list(): RequestState<List<Vehicle>>
    suspend fun create(make: String, model: String, year: Int): RequestState<Vehicle>
    suspend fun update(id: Long, make: String, model: String, year: Int): RequestState<Vehicle>
    /** Archives the vehicle; past requests keep their snapshot. */
    suspend fun delete(id: Long): RequestState<Unit>
}
