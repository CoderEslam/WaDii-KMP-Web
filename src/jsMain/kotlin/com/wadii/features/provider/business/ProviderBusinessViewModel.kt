package com.wadii.features.provider.business

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.provider.PolicyInput
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.provider.ProviderPolicy
import com.wadii.domain.provider.VehicleSupport
import com.wadii.domain.provider.VehicleSupportInput
import com.wadii.domain.shared.ProviderApplication
import com.wadii.state.AppState
import com.wadii.ui.parseIntOrNull
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.js.Date

data class SupportRow(val make: String = "", val model: String = "", val yearFrom: String = "", val yearTo: String = "")

data class PolicyForm(
    val cancellationTerms: String = "",
    val noShowTerms: String = "",
    val serviceConditions: String = "",
    val returnTerms: String = "",
    val errors: Map<String, String> = emptyMap()
)

data class ProviderBusinessState(
    val profile: RequestState<ProviderApplication> = RequestState.Idle,
    val description: String = "",
    val phone: String = "",
    val profileErrors: Map<String, String> = emptyMap(),
    val savingProfile: Boolean = false,
    val togglingAccepting: Boolean = false,
    val services: Set<Long> = emptySet(),
    val servicesError: String? = null,
    val savingServices: Boolean = false,
    val support: RequestState<List<VehicleSupport>> = RequestState.Idle,
    val supportRows: List<SupportRow> = emptyList(),
    val supportError: String? = null,
    val savingSupport: Boolean = false,
    val policy: RequestState<ProviderPolicy?> = RequestState.Idle,
    val policyForm: PolicyForm = PolicyForm(),
    val savingPolicy: Boolean = false
)

sealed interface ProviderBusinessEvent {
    data object Refresh : ProviderBusinessEvent
    data class Description(val value: String) : ProviderBusinessEvent
    data class Phone(val value: String) : ProviderBusinessEvent
    data object SaveProfile : ProviderBusinessEvent
    data class AcceptingOrders(val on: Boolean) : ProviderBusinessEvent
    data class ToggleService(val id: Long, val on: Boolean) : ProviderBusinessEvent
    data object SaveServices : ProviderBusinessEvent
    data class SupportRows(val rows: List<SupportRow>) : ProviderBusinessEvent
    data object SaveSupport : ProviderBusinessEvent
    data class PolicyChanged(val form: PolicyForm) : ProviderBusinessEvent
    data object SavePolicy : ProviderBusinessEvent
}

class ProviderBusinessViewModel(private val repo: ProviderBusinessRepository) : BaseViewModel<ProviderBusinessState, ProviderBusinessEvent>() {
    override val initialState: ProviderBusinessState get() = ProviderBusinessState()
    override val state: StateFlow<ProviderBusinessState> = _state.asStateFlow()

    init { loadAll() }

    override fun onEvent(event: ProviderBusinessEvent) {
        when (event) {
            ProviderBusinessEvent.Refresh -> loadAll()
            is ProviderBusinessEvent.Description -> updateState { it.copy(description = event.value, profileErrors = it.profileErrors - "description") }
            is ProviderBusinessEvent.Phone -> updateState { it.copy(phone = event.value, profileErrors = it.profileErrors - "phone") }
            ProviderBusinessEvent.SaveProfile -> saveProfile()
            is ProviderBusinessEvent.AcceptingOrders -> setAccepting(event.on)
            is ProviderBusinessEvent.ToggleService -> updateState { s ->
                s.copy(services = if (event.on) s.services + event.id else s.services - event.id, servicesError = null)
            }
            ProviderBusinessEvent.SaveServices -> saveServices()
            is ProviderBusinessEvent.SupportRows -> updateState { it.copy(supportRows = event.rows, supportError = null) }
            ProviderBusinessEvent.SaveSupport -> saveSupport()
            is ProviderBusinessEvent.PolicyChanged -> updateState { it.copy(policyForm = event.form) }
            ProviderBusinessEvent.SavePolicy -> savePolicy()
        }
    }

    private fun loadAll() {
        loadProfile()
        loadSupport()
        loadPolicy()
    }

    private fun loadProfile() = screenModelScope.launch {
        if (_state.value.profile !is RequestState.Success) updateState { it.copy(profile = RequestState.Loading) }
        val r = repo.profile()
        updateState { s ->
            val p = r.getSuccessDataOrNull()
            if (p == null) s.copy(profile = r)
            else s.copy(profile = r, description = p.description.orEmpty(), phone = p.phone.orEmpty(), services = p.categories.map { it.id }.toSet())
        }
    }

    private fun loadSupport() = screenModelScope.launch {
        updateState { it.copy(support = RequestState.Loading) }
        val r = repo.vehicleSupport()
        updateState { s ->
            s.copy(support = r, supportRows = r.getSuccessDataOrNull()?.map {
                SupportRow(it.make, it.model.orEmpty(), it.yearFrom?.toString().orEmpty(), it.yearTo?.toString().orEmpty())
            } ?: s.supportRows)
        }
    }

    private fun loadPolicy() = screenModelScope.launch {
        updateState { it.copy(policy = RequestState.Loading) }
        val r = repo.policy()
        updateState { s ->
            val p = r.getSuccessDataOrNull()
            s.copy(policy = r, policyForm = if (p != null) PolicyForm(p.cancellationTerms, p.noShowTerms, p.serviceConditions, p.returnTerms) else s.policyForm)
        }
    }

    private fun saveProfile() {
        val s = _state.value
        val errors = buildMap {
            if (s.phone.trim().length < 7) put("phone", tr("Enter a phone number customers and WaDii can reach."))
            if (s.description.length > 2000) put("description", tr("Keep the description under 2000 characters."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(profileErrors = errors) }; return }
        screenModelScope.launch {
            updateState { it.copy(savingProfile = true) }
            when (val r = repo.updateProfile(s.description.trim(), s.phone.trim(), null)) {
                is RequestState.Success -> { AppState.toast(tr("Profile saved")); updateState { it.copy(savingProfile = false) }; loadProfile() }
                is RequestState.Error -> updateState { it.copy(savingProfile = false, profileErrors = r.details.ifEmpty { mapOf("form" to r.message) }) }
                else -> updateState { it.copy(savingProfile = false) }
            }
        }
    }

    private fun setAccepting(on: Boolean) = screenModelScope.launch {
        updateState { it.copy(togglingAccepting = true) }
        when (val r = repo.updateProfile(null, null, on)) {
            is RequestState.Success -> AppState.toast(if (on) tr("You're accepting new orders") else tr("New orders paused"))
            is RequestState.Error -> AppState.toast(r.message, isError = true)
            else -> {}
        }
        updateState { it.copy(togglingAccepting = false) }
        loadProfile()
    }

    private fun saveServices() {
        val ids = _state.value.services
        if (ids.isEmpty()) { updateState { it.copy(servicesError = tr("Keep at least one service.")) }; return }
        screenModelScope.launch {
            updateState { it.copy(savingServices = true) }
            when (val r = repo.updateServices(ids.toList())) {
                is RequestState.Success -> { AppState.toast(tr("Services saved")); loadProfile() }
                is RequestState.Error -> { AppState.toast(r.message, isError = true); updateState { it.copy(servicesError = r.message) } }
                else -> {}
            }
            updateState { it.copy(savingServices = false) }
        }
    }

    private fun saveSupport() {
        val rows = _state.value.supportRows.filterNot { it.make.isBlank() && it.model.isBlank() && it.yearFrom.isBlank() && it.yearTo.isBlank() }
        val maxYear = Date().getFullYear() + 1
        val items = mutableListOf<VehicleSupportInput>()
        for ((i, row) in rows.withIndex()) {
            val n = i + 1
            val from = if (row.yearFrom.isBlank()) null else parseIntOrNull(row.yearFrom)
            val to = if (row.yearTo.isBlank()) null else parseIntOrNull(row.yearTo)
            val problem = when {
                row.make.isBlank() -> tr("Row {0}: enter the make.", n)
                (row.yearFrom.isNotBlank() && (from == null || from !in 1950..maxYear)) || (row.yearTo.isNotBlank() && (to == null || to !in 1950..maxYear)) ->
                    tr("Row {0}: years must be between 1950 and {1}.", n, maxYear)
                from != null && to != null && from > to -> tr("Row {0}: \"from\" year is after \"to\" year.", n)
                else -> null
            }
            if (problem != null) { updateState { it.copy(supportError = problem) }; return }
            items += VehicleSupportInput(row.make.trim(), row.model.trim().ifBlank { null }, from, to)
        }
        screenModelScope.launch {
            updateState { it.copy(savingSupport = true) }
            when (val r = repo.saveVehicleSupport(items)) {
                is RequestState.Success -> { AppState.toast(tr("Vehicle support saved")); loadSupport() }
                is RequestState.Error -> { AppState.toast(r.message, isError = true); updateState { it.copy(supportError = r.message) } }
                else -> {}
            }
            updateState { it.copy(savingSupport = false) }
        }
    }

    private fun savePolicy() {
        val f = _state.value.policyForm
        val errors = buildMap {
            if (f.cancellationTerms.isBlank()) put("cancellationTerms", tr("Describe your cancellation terms."))
            if (f.noShowTerms.isBlank()) put("noShowTerms", tr("Describe what happens on a no-show."))
            if (f.serviceConditions.isBlank()) put("serviceConditions", tr("Describe your service conditions."))
            if (f.returnTerms.isBlank()) put("returnTerms", tr("Describe your return terms."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(policyForm = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(savingPolicy = true) }
            val input = PolicyInput(f.cancellationTerms.trim(), f.noShowTerms.trim(), f.serviceConditions.trim(), f.returnTerms.trim())
            when (val r = repo.savePolicy(input)) {
                is RequestState.Success -> { AppState.toast(tr("Policy saved as version {0}", r.data.version)); loadPolicy() }
                is RequestState.Error -> {
                    AppState.toast(r.message, isError = true)
                    updateState { it.copy(policyForm = f.copy(errors = r.details)) }
                    if (r.apiCode in ErrorCodes.staleState) loadPolicy()
                }
                else -> {}
            }
            updateState { it.copy(savingPolicy = false) }
        }
    }
}
