package com.wadii.features.customer.vehicles

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.vehicles.Vehicle
import com.wadii.domain.vehicles.VehiclesRepository
import com.wadii.state.AppState
import com.wadii.ui.parseIntOrNull
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.js.Date

/** The add/edit form; [editingId] null = new vehicle. */
data class VehicleForm(
    val editingId: Long? = null,
    val make: String = "",
    val model: String = "",
    val year: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class VehiclesState(
    val vehicles: RequestState<List<Vehicle>> = RequestState.Idle,
    val form: VehicleForm? = null,
    val deleting: Vehicle? = null,
    val deleteBusy: Boolean = false
)

sealed interface VehiclesEvent {
    data object Refresh : VehiclesEvent
    data object Add : VehiclesEvent
    data class Edit(val vehicle: Vehicle) : VehiclesEvent
    data class FormChanged(val form: VehicleForm) : VehiclesEvent
    data object Save : VehiclesEvent
    data object CloseForm : VehiclesEvent
    data class AskDelete(val vehicle: Vehicle?) : VehiclesEvent
    data object ConfirmDelete : VehiclesEvent
}

class VehiclesViewModel(private val repo: VehiclesRepository) : BaseViewModel<VehiclesState, VehiclesEvent>() {
    override val initialState: VehiclesState get() = VehiclesState()
    override val state: StateFlow<VehiclesState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: VehiclesEvent) {
        when (event) {
            VehiclesEvent.Refresh -> load()
            VehiclesEvent.Add -> updateState { it.copy(form = VehicleForm()) }
            is VehiclesEvent.Edit -> updateState { it.copy(form = VehicleForm(event.vehicle.id, event.vehicle.make, event.vehicle.model, event.vehicle.year.toString())) }
            is VehiclesEvent.FormChanged -> updateState { it.copy(form = event.form) }
            VehiclesEvent.Save -> save()
            VehiclesEvent.CloseForm -> updateState { it.copy(form = null) }
            is VehiclesEvent.AskDelete -> updateState { it.copy(deleting = event.vehicle) }
            VehiclesEvent.ConfirmDelete -> delete()
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(vehicles = RequestState.Loading) }
        val r = repo.list()
        updateState { it.copy(vehicles = r) }
    }

    private fun save() {
        val form = _state.value.form ?: return
        val errors = validateVehicle(form.make, form.model, form.year)
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(form = form.copy(saving = true)) }
            val year = form.year.trim().toInt()
            val r = if (form.editingId == null) repo.create(form.make.trim(), form.model.trim(), year)
            else repo.update(form.editingId, form.make.trim(), form.model.trim(), year)
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(if (form.editingId == null) tr("Vehicle added") else tr("Vehicle updated"))
                    updateState { it.copy(form = null) }
                    load()
                }
                is RequestState.Error -> updateState { it.copy(form = form.copy(saving = false, errors = r.details.ifEmpty { mapOf("form" to r.message) })) }
                else -> {}
            }
        }
    }

    private fun delete() {
        val vehicle = _state.value.deleting ?: return
        screenModelScope.launch {
            updateState { it.copy(deleteBusy = true) }
            when (val r = repo.delete(vehicle.id)) {
                is RequestState.Success -> AppState.toast(tr("Vehicle removed"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(deleting = null, deleteBusy = false) }
            load()
        }
    }
}

/** API_V1 §3: make/model 1..60 chars, year 1950..current+1. */
fun validateVehicle(make: String, model: String, year: String): Map<String, String> = buildMap {
    val maxYear = Date().getFullYear() + 1
    if (make.trim().length !in 1..60) put("make", tr("Enter the make, e.g. Hyundai."))
    if (model.trim().length !in 1..60) put("model", tr("Enter the model, e.g. Elantra."))
    val y = parseIntOrNull(year)
    if (y == null || y !in 1950..maxYear) put("year", tr("Enter a year between 1950 and {0}.", maxYear))
}
