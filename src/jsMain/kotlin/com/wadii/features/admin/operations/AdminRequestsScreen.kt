package com.wadii.features.admin.operations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.customer.requests.RequestDetailScreen
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td

data class AdminRequestsState(
    val status: RequestStatus? = null,
    val requests: Paged<RequestSummary> = Paged()
)

sealed interface AdminRequestsEvent {
    data class StatusChanged(val status: RequestStatus?) : AdminRequestsEvent
    data object Refresh : AdminRequestsEvent
    data object More : AdminRequestsEvent
}

class AdminRequestsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminRequestsState, AdminRequestsEvent>() {
    override val initialState: AdminRequestsState get() = AdminRequestsState()
    override val state: StateFlow<AdminRequestsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminRequestsEvent) {
        when (event) {
            is AdminRequestsEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminRequestsEvent.Refresh -> load(reset = true)
            AdminRequestsEvent.More -> load(reset = false)
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.requests.loading || s.requests.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.requests
        _state.value = s.copy(requests = current.startLoading())
        val r = repo.requests(s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(requests = current.after(r))
    }
}

/** Every service request (API_V1 §14 Requests); a row opens the request detail, read-only for admins. Support role. */
class AdminRequestsScreen : Screen {
    override val key: ScreenKey get() = "AdminRequestsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Requests"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminRequestsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Requests"), subtitle = tr("Service requests from customers, newest first.")) {
            FilterBar {
                SelectField(tr("Status"), state.status?.name.orEmpty(), RequestStatus.entries.filter { it != RequestStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminRequestsEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, RequestStatus.UNKNOWN) })) },
                    emptyLabel = tr("Any status"))
            }
            PagedView(state.requests, onRetry = { vm.onEvent(AdminRequestsEvent.Refresh) }, onMore = { vm.onEvent(AdminRequestsEvent.More) },
                empty = { NoRows(tr("No requests here"), tr("Nothing matches this status."), onClear = { vm.onEvent(AdminRequestsEvent.StatusChanged(null)) }) }
            ) { rows ->
                Muted(tr("{0} requests", state.requests.totalItems))
                AdminTable(listOf(Col(tr("Request")), Col(tr("Status")), Col(tr("Vehicle")), Col(tr("Area")), Col(tr("Services")),
                    Col(tr("Items"), numeric = true), Col(tr("Offers"), numeric = true), Col(tr("Accepted"), numeric = true), Col(tr("Deadline")), Col(tr("Created"))), tr("Requests")) {
                    rows.forEach { r ->
                        val open = { navigator.push(RequestDetailScreen(r.id)) }
                        ClickRow(open) {
                            OpenCell("#${r.id}", tr("Open request {0}", r.id), open)
                            Td { Tag(r.status.label, r.status.tone) }
                            TextCell(r.vehicleLabel)
                            TextCell(Catalog.areaName(r.areaId))
                            TextCell(r.categories.joinToString(", ") { Catalog.categoryName(it) })
                            NumCell(r.itemCount.toString())
                            NumCell(r.offerCount.toString())
                            NumCell(r.acceptedCount.toString())
                            TextCell(formatDateTime(r.responseDeadline), muted = true)
                            TextCell(formatDateTime(r.createdAt), muted = true)
                        }
                    }
                }
            }
        }
    }
}
