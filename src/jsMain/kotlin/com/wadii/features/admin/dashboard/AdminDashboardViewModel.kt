package com.wadii.features.admin.dashboard

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.core.session.PermissionManager
import com.wadii.domain.admin.DashboardAccess
import com.wadii.domain.admin.DashboardSnapshot
import com.wadii.domain.admin.LoadAdminDashboard
import com.wadii.features.admin.common.AdminViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminDashboardState(
    val access: DashboardAccess = DashboardAccess.of(PermissionManager.current),
    /** The last loaded snapshot; kept on screen while a refresh runs. */
    val snapshot: DashboardSnapshot? = null,
    val loading: Boolean = false,
    /** Bumped per load so charts replay their entrance with fresh data. */
    val generation: Int = 0
)

sealed interface AdminDashboardEvent {
    data object Refresh : AdminDashboardEvent
}

/** Operations summary for the signed-in admin: only the sections their permissions allow are requested. */
class AdminDashboardViewModel(private val loadDashboard: LoadAdminDashboard) : AdminViewModel<AdminDashboardState, AdminDashboardEvent>() {
    override val initialState get() = AdminDashboardState()
    override val state: StateFlow<AdminDashboardState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    override fun onEvent(event: AdminDashboardEvent) {
        when (event) {
            AdminDashboardEvent.Refresh -> load()
        }
    }

    private fun load() {
        job?.cancel()
        job = screenModelScope.launch {
            val access = DashboardAccess.of(PermissionManager.current)
            set { it.copy(access = access, loading = true) }
            val snapshot = loadDashboard(access)
            set { it.copy(snapshot = snapshot, loading = false, generation = it.generation + 1) }
        }
    }
}
