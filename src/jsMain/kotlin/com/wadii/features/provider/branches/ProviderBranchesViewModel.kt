package com.wadii.features.provider.branches

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.BranchInput
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.provider.WorkingHours
import com.wadii.state.AppState
import com.wadii.ui.parseIntOrNull
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Add / edit form (`BranchInput`); [editingId] null = new branch. */
data class BranchForm(
    val editingId: Long? = null,
    val name: String = "",
    val areaId: String = "",
    val address: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val phone: String = "",
    val serviceRadiusKm: String = "",
    val slotMinutes: String = "60",
    val maxBookingsPerSlot: String = "2",
    val active: Boolean = true,
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class DayRow(val dayOfWeek: Int, val open: Boolean, val opensAt: String, val closesAt: String)

data class HoursForm(
    val branchId: Long,
    val branchName: String,
    val days: List<DayRow>,
    val errors: Map<Int, String> = emptyMap(),
    val saving: Boolean = false
)

data class ProviderBranchesState(
    val branches: RequestState<List<Branch>> = RequestState.Idle,
    val form: BranchForm? = null,
    val hours: HoursForm? = null
)

sealed interface ProviderBranchesEvent {
    data object Refresh : ProviderBranchesEvent
    data object Add : ProviderBranchesEvent
    data class Edit(val branch: Branch) : ProviderBranchesEvent
    data class FormChanged(val form: BranchForm) : ProviderBranchesEvent
    data object Save : ProviderBranchesEvent
    data object CloseForm : ProviderBranchesEvent
    data class EditHours(val branch: Branch) : ProviderBranchesEvent
    data class HoursChanged(val form: HoursForm) : ProviderBranchesEvent
    data object SaveHours : ProviderBranchesEvent
    data object CloseHours : ProviderBranchesEvent
}

class ProviderBranchesViewModel(private val repo: ProviderBusinessRepository) : BaseViewModel<ProviderBranchesState, ProviderBranchesEvent>() {
    override val initialState: ProviderBranchesState get() = ProviderBranchesState()
    override val state: StateFlow<ProviderBranchesState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ProviderBranchesEvent) {
        when (event) {
            ProviderBranchesEvent.Refresh -> load()
            ProviderBranchesEvent.Add -> updateState { it.copy(form = BranchForm()) }
            is ProviderBranchesEvent.Edit -> updateState { it.copy(form = formOf(event.branch)) }
            is ProviderBranchesEvent.FormChanged -> updateState { it.copy(form = event.form) }
            ProviderBranchesEvent.Save -> save()
            ProviderBranchesEvent.CloseForm -> updateState { it.copy(form = null) }
            is ProviderBranchesEvent.EditHours -> updateState { it.copy(hours = hoursOf(event.branch)) }
            is ProviderBranchesEvent.HoursChanged -> updateState { it.copy(hours = event.form) }
            ProviderBranchesEvent.SaveHours -> saveHours()
            ProviderBranchesEvent.CloseHours -> updateState { it.copy(hours = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        if (_state.value.branches !is RequestState.Success) updateState { it.copy(branches = RequestState.Loading) }
        val r = repo.branches()
        updateState { it.copy(branches = r) }
    }

    private fun formOf(b: Branch) = BranchForm(
        editingId = b.id, name = b.name, areaId = b.areaId?.toString().orEmpty(), address = b.address,
        latitude = b.latitude?.toString().orEmpty(), longitude = b.longitude?.toString().orEmpty(), phone = b.phone,
        serviceRadiusKm = b.serviceRadiusKm?.toString().orEmpty(), slotMinutes = b.slotMinutes.toString(),
        maxBookingsPerSlot = b.maxBookingsPerSlot.toString(), active = b.active
    )

    private fun hoursOf(b: Branch): HoursForm {
        val byDay = b.hours.associateBy { it.dayOfWeek }
        return HoursForm(b.id, b.name, (1..7).map { d ->
            val h = byDay[d]
            if (h == null) DayRow(d, open = false, opensAt = "09:00", closesAt = "18:00") else DayRow(d, true, h.opensAt, h.closesAt)
        })
    }

    private fun save() {
        val form = _state.value.form ?: return
        val (errors, input) = validateBranch(form)
        if (input == null) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(form = form.copy(saving = true)) }
            val r = if (form.editingId == null) repo.createBranch(input) else repo.updateBranch(form.editingId, input)
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(if (form.editingId == null) tr("Branch added") else tr("Branch updated"))
                    // A new branch has no hours yet: go straight to them.
                    updateState { it.copy(form = null, hours = if (form.editingId == null) hoursOf(r.data) else null) }
                    load()
                }
                is RequestState.Error -> updateState { it.copy(form = form.copy(saving = false, errors = r.details.ifEmpty { mapOf("form" to r.message) })) }
                else -> {}
            }
        }
    }

    private fun saveHours() {
        val form = _state.value.hours ?: return
        val errors = mutableMapOf<Int, String>()
        val time = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
        form.days.filter { it.open }.forEach { d ->
            when {
                !time.matches(d.opensAt) || !time.matches(d.closesAt) -> errors[d.dayOfWeek] = tr("Enter both times.")
                d.closesAt <= d.opensAt -> errors[d.dayOfWeek] = tr("Closing time must be after opening time.")
            }
        }
        if (errors.isNotEmpty()) { updateState { it.copy(hours = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(hours = form.copy(saving = true, errors = emptyMap())) }
            val hours = form.days.filter { it.open }.map { WorkingHours(it.dayOfWeek, it.opensAt, it.closesAt) }
            when (val r = repo.saveHours(form.branchId, hours)) {
                is RequestState.Success -> { AppState.toast(tr("Working hours saved")); updateState { it.copy(hours = null) }; load() }
                is RequestState.Error -> { AppState.toast(r.message, isError = true); updateState { it.copy(hours = form.copy(saving = false)) } }
                else -> {}
            }
        }
    }
}

/** API_V1 §5 BranchInput rules. Returns the parsed input when valid. */
fun validateBranch(f: BranchForm): Pair<Map<String, String>, BranchInput?> {
    val e = mutableMapOf<String, String>()
    if (f.name.isBlank()) e["name"] = tr("Name the branch, e.g. Nasr City workshop.")
    val area = f.areaId.toLongOrNull()
    if (area == null) e["areaId"] = tr("Pick the governorate.")
    if (f.address.isBlank()) e["address"] = tr("Enter the branch address.")
    if (f.phone.trim().length < 7) e["phone"] = tr("Enter the branch phone number.")
    val lat = f.latitude.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val lng = f.longitude.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    if (f.latitude.isNotBlank() && (lat == null || lat !in -90.0..90.0)) e["latitude"] = tr("Latitude is a number between -90 and 90.")
    if (f.longitude.isNotBlank() && (lng == null || lng !in -180.0..180.0)) e["longitude"] = tr("Longitude is a number between -180 and 180.")
    if (f.latitude.isBlank() != f.longitude.isBlank()) e["longitude"] = tr("Enter both latitude and longitude, or neither.")
    val radius = if (f.serviceRadiusKm.isBlank()) null else parseIntOrNull(f.serviceRadiusKm)
    if (f.serviceRadiusKm.isNotBlank() && (radius == null || radius !in 1..200)) e["serviceRadiusKm"] = tr("Enter 1 to 200 km, or leave it empty.")
    val slot = parseIntOrNull(f.slotMinutes)
    if (slot == null || slot !in 15..480) e["slotMinutes"] = tr("Enter 15 to 480 minutes.")
    val max = parseIntOrNull(f.maxBookingsPerSlot)
    if (max == null || max !in 1..50) e["maxBookingsPerSlot"] = tr("Enter 1 to 50.")
    if (e.isNotEmpty()) return e to null
    return e to BranchInput(f.name.trim(), area!!, f.address.trim(), lat, lng, f.phone.trim(), radius, slot!!, max!!, f.active)
}
