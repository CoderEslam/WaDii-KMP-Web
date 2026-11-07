package com.wadii.features.admin.providers

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.ProviderApplication
import com.wadii.features.admin.common.after
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminApplicationsState(
    val status: ApplicationStatus = ApplicationStatus.SUBMITTED,
    val applications: Paged<ProviderApplication> = Paged()
)

sealed interface AdminApplicationsEvent {
    data class StatusChanged(val status: ApplicationStatus) : AdminApplicationsEvent
    data object Refresh : AdminApplicationsEvent
    data object More : AdminApplicationsEvent
    /** The screen is shown again (back from a detail): re-fetch, since a review may have moved the row. */
    data object Shown : AdminApplicationsEvent
}

class AdminApplicationsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminApplicationsState, AdminApplicationsEvent>() {
    override val initialState: AdminApplicationsState get() = AdminApplicationsState()
    override val state: StateFlow<AdminApplicationsState> = _state.asStateFlow()

    private var generation = 0
    private var shownOnce = false

    init { load(reset = true) }

    override fun onEvent(event: AdminApplicationsEvent) {
        when (event) {
            is AdminApplicationsEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminApplicationsEvent.Refresh -> load(reset = true)
            AdminApplicationsEvent.More -> load(reset = false)
            AdminApplicationsEvent.Shown -> if (shownOnce) load(reset = true) else shownOnce = true
        }
    }


    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.applications.loading || s.applications.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.applications
        _state.value = s.copy(applications = current.startLoading())
        val r = repo.applications(s.status.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(applications = current.after(r))
    }
}
