package com.wadii.features.admin.audit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AuditEntry
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.JsonBlock
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.ref
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.TextField
import com.wadii.ui.cls
import com.wadii.ui.parseIntOrNull
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

data class AdminAuditState(
    val entityType: String = "",
    val entityId: String = "",
    val entries: Paged<AuditEntry> = Paged(),
    val expanded: Set<Long> = emptySet()
)

sealed interface AdminAuditEvent {
    data class EntityTypeChanged(val value: String) : AdminAuditEvent
    data class EntityIdChanged(val value: String) : AdminAuditEvent
    data object Search : AdminAuditEvent
    data object ClearFilters : AdminAuditEvent
    data object Refresh : AdminAuditEvent
    data object More : AdminAuditEvent
    data class Toggle(val id: Long) : AdminAuditEvent
}

class AdminAuditViewModel(private val repo: AdminRepository) : BaseViewModel<AdminAuditState, AdminAuditEvent>() {
    override val initialState: AdminAuditState get() = AdminAuditState()
    override val state: StateFlow<AdminAuditState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminAuditEvent) {
        when (event) {
            is AdminAuditEvent.EntityTypeChanged -> updateState { it.copy(entityType = event.value) }
            is AdminAuditEvent.EntityIdChanged -> updateState { it.copy(entityId = event.value) }
            AdminAuditEvent.Search, AdminAuditEvent.Refresh -> load(reset = true)
            AdminAuditEvent.ClearFilters -> { _state.value = _state.value.copy(entityType = "", entityId = ""); load(reset = true) }
            AdminAuditEvent.More -> load(reset = false)
            is AdminAuditEvent.Toggle -> updateState { s -> s.copy(expanded = if (event.id in s.expanded) s.expanded - event.id else s.expanded + event.id) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.entries.loading || s.entries.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.entries
        _state.value = s.copy(entries = current.startLoading(), expanded = if (reset) emptySet() else s.expanded)
        val r = repo.audit(s.entityType, parseIntOrNull(s.entityId)?.toLong(), current.nextPage)
        if (g == generation) _state.value = _state.value.copy(entries = current.after(r))
    }
}

/** Who did what (API_V1 §14 Audit). Read-only. Super admin only. */
class AdminAuditScreen : Screen {
    override val key: ScreenKey get() = "AdminAuditScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPER_ADMIN)) { NeedRole(tr("Audit log"), AdminRole.SUPER_ADMIN); return }
        val vm = koinScreenModel<AdminAuditViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Audit log"), subtitle = tr("Every admin action and sensitive change, newest first. Entries can't be edited or deleted.")) {
            FilterBar(onSubmit = { vm.onEvent(AdminAuditEvent.Search) }) {
                TextField(tr("Record type"), state.entityType, { vm.onEvent(AdminAuditEvent.EntityTypeChanged(it)) }, placeholder = "ORDER", hint = tr("For example ORDER, PROVIDER, USER, CONFIG."))
                NumberField(tr("Record ID"), state.entityId, { vm.onEvent(AdminAuditEvent.EntityIdChanged(it)) }, integer = true)
                SearchButton()
            }
            PagedView(state.entries, onRetry = { vm.onEvent(AdminAuditEvent.Refresh) }, onMore = { vm.onEvent(AdminAuditEvent.More) },
                empty = { NoRows(tr("No audit entries match"), tr("Check the record type and ID, or clear the filters."), onClear = { vm.onEvent(AdminAuditEvent.ClearFilters) }) }
            ) { rows ->
                Muted(tr("{0} entries", state.entries.totalItems))
                AdminTable(listOf(Col(tr("When")), Col(tr("Who")), Col(tr("Action")), Col(tr("Record")), Col(tr("From")), Col(tr("Details"))), tr("Audit log")) {
                    rows.forEach { e ->
                        val open = e.id in state.expanded
                        Tr {
                            TextCell(formatDateTime(e.createdAt), muted = true)
                            TextCell(e.actorUserId?.let { tr("User {0}", ref(it)) } ?: tr("System"))
                            TextCell(e.action)
                            TextCell(listOfNotNull(e.entityType, e.entityId?.let { ref(it) }).joinToString(" "))
                            TextCell(e.ip, muted = true)
                            Td {
                                if (e.details == null) Text("—")
                                else Button(attrs = {
                                    cls("btn", "btn-quiet", "btn-small"); attr("type", "button"); attr("aria-expanded", open.toString())
                                    onClick { vm.onEvent(AdminAuditEvent.Toggle(e.id)) }
                                }) { Text(if (open) tr("Hide details") else tr("Show details")) }
                            }
                        }
                        val details = e.details
                        if (open && details != null) Tr { Td(attrs = { attr("colspan", "6") }) { JsonBlock(details) } }
                    }
                }
            }
        }
    }
}
