package com.wadii.features.admin.audit

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.timeAgo
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AuditAction
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.AuditFilter
import com.wadii.domain.admin.entityTypeLabel
import com.wadii.features.admin.common.AdminViewModel
import com.wadii.features.admin.common.NoAccess
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

data class AuditLogState(
    /** What the filter form shows. */
    val draft: AuditFilter = AuditFilter(),
    /** What the list was loaded with. */
    val applied: AuditFilter = AuditFilter(),
    val entries: Paged<AuditEntry> = Paged()
)

sealed interface AuditLogEvent {
    /** Applied to the latest draft, so quick edits to different fields can't overwrite each other. */
    data class Edit(val change: (AuditFilter) -> AuditFilter) : AuditLogEvent
    data object Apply : AuditLogEvent
    data object Clear : AuditLogEvent
    /** Apply one filter straight from a row (actor or entity). */
    data class Narrow(val filter: AuditFilter) : AuditLogEvent
    data object Retry : AuditLogEvent
    data object LoadMore : AuditLogEvent
}

/** `GET /admin/audit-logs` (§22), newest first. SUPER / SUPPORT / FINANCE. */
class AuditLogViewModel(private val repo: AdminRepository, initial: AuditFilter) : AdminViewModel<AuditLogState, AuditLogEvent>() {
    override val initialState get() = AuditLogState()
    override val state: StateFlow<AuditLogState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        // Constructor values are not ready when the base class reads initialState, so apply them here.
        set { it.copy(draft = initial, applied = initial) }
        load(true)
    }

    override fun onEvent(event: AuditLogEvent) {
        when (event) {
            is AuditLogEvent.Edit -> set { it.copy(draft = event.change(it.draft)) }
            AuditLogEvent.Apply -> { set { it.copy(applied = it.draft) }; load(true) }
            AuditLogEvent.Clear -> { set { it.copy(draft = AuditFilter(), applied = AuditFilter()) }; load(true) }
            is AuditLogEvent.Narrow -> { set { it.copy(draft = event.filter, applied = event.filter) }; load(true) }
            AuditLogEvent.Retry -> load(current.entries.items.isEmpty())
            AuditLogEvent.LoadMore -> if (!current.entries.loading && !current.entries.endReached) load(false)
        }
    }

    private fun load(reset: Boolean) {
        job?.cancel()
        job = screenModelScope.launch {
            val s = current
            set { it.copy(entries = (if (reset) Paged() else it.entries).startLoading()) }
            when (val r = repo.auditLogs(s.applied, if (reset) 0 else s.entries.nextPage)) {
                is RequestState.Success -> set { it.copy(entries = it.entries.loaded(r.data, reset)) }
                is RequestState.Error -> set { it.copy(entries = it.entries.failed(r)) }
                else -> {}
            }
        }
    }
}

/** Entity types the backend writes (`auditService.record(..., "<TYPE>", id, ...)`). */
private val entityTypes = listOf("", "USER", "PROVIDER", "PROVIDER_POLICY", "ORDER", "RESPONSE", "APPOINTMENT", "PAYMENT",
    "ADDITIONAL_CHARGE", "REFUND", "DISPUTE", "INVOICE")

private fun typeLabel(t: String) = if (t.isBlank()) tr("Any") else entityTypeLabel(t)

/** Every recorded action: who did what to which record, from where and when. */
class AuditLogScreen(
    private val actorUserId: Long? = null,
    private val entityType: String? = null,
    private val entityId: Long? = null
) : Screen {
    override val key: ScreenKey = "admin-audit-$actorUserId-$entityType-$entityId"

    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.VIEW_AUDIT_LOGS)) {
            PageHeader(tr("Audit log"))
            NoAccess(tr("the audit log"), tr("Super, support and finance admins"))
            return
        }
        val vm = koinScreenModel<AuditLogViewModel> {
            parametersOf(AuditFilter(entityType = entityType.orEmpty(), entityId = entityId?.toString().orEmpty(), actorUserId = actorUserId?.toString().orEmpty()))
        }
        val state by vm.state.collectAsState()
        val d = state.draft

        PageHeader(tr("Audit log"), subtitle = tr("Every sign-in, decision and money movement, newest first. Rows can't be edited or deleted."))

        Reveal(classes = "space-y-5") {
            Card(classes = "p-4 md:p-5") {
                Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "lg:grid-cols-4", "gap-3") }) {
                    SelectField(tr("Action"), listOf<AuditAction?>(null) + AuditAction.filterable, d.action, { it?.label ?: tr("Any action") }) {
                        vm.onEvent(AuditLogEvent.Edit { f -> f.copy(action = it) })
                    }
                    SelectField(tr("Record type"), entityTypes, d.entityType.uppercase().takeIf { it in entityTypes } ?: "", ::typeLabel) {
                        vm.onEvent(AuditLogEvent.Edit { f -> f.copy(entityType = it) })
                    }
                    InputField(tr("Record id"), d.entityId, placeholder = tr("e.g. {0}", 42), type = "number") { vm.onEvent(AuditLogEvent.Edit { f -> f.copy(entityId = it) }) }
                    InputField(tr("Actor account id"), d.actorUserId, placeholder = tr("e.g. {0}", 7), type = "number") { vm.onEvent(AuditLogEvent.Edit { f -> f.copy(actorUserId = it) }) }
                }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
                    PrimaryButton(tr("Apply filters"), icon = Icons.FILTER, disabled = d == state.applied) { vm.onEvent(AuditLogEvent.Apply) }
                    if (!state.applied.isEmpty || !d.isEmpty) GhostButton(tr("Clear"), icon = Icons.X) { vm.onEvent(AuditLogEvent.Clear) }
                }
            }

            Div {
                if (state.entries.loadedOnce) P(attrs = { classes("text-sm", "text-body-subtle", "mb-3") }) {
                    Text(trCount(state.entries.totalItems, "{0} entry", "{0} entries"))
                }
                // Column headings for the wide layout; on a phone each row stacks into a card.
                if (state.entries.items.isNotEmpty()) Div(attrs = {
                    classes(*classNames("hidden lg:grid gap-4 px-4 pb-2 text-xs font-medium text-body-subtle", COLS))
                }) {
                    listOf(tr("Time"), tr("Actor"), tr("Action"), tr("Record"), tr("Details"), tr("IP")).forEach { Span { Text(it) } }
                }
                PagedList(
                    paged = state.entries,
                    emptyIcon = Icons.HISTORY,
                    emptyTitle = if (state.applied.isEmpty) tr("Nothing recorded yet") else tr("No entries match these filters"),
                    emptyHint = if (state.applied.isEmpty) tr("Sign-ins, decisions and payments are recorded here as they happen.") else tr("Clear a filter to see more."),
                    onRetry = { vm.onEvent(AuditLogEvent.Retry) },
                    onLoadMore = { vm.onEvent(AuditLogEvent.LoadMore) },
                    containerClasses = "space-y-2",
                    key = { it.id }
                ) { e -> AuditRow(e) { vm.onEvent(AuditLogEvent.Narrow(it)) } }
            }
        }
    }
}

/** Wide-screen columns: time, actor, action, record, details, IP (a Tailwind arbitrary value, so no spaces). */
private const val COLS = "lg:grid-cols-[9.5rem_9rem_12rem_9rem_minmax(0,1fr)_7rem]"

@Composable
private fun AuditRow(e: AuditEntry, onNarrow: (AuditFilter) -> Unit) {
    Div(attrs = {
        classes(*classNames("bg-surface border border-default rounded-neu-base p-4 grid grid-cols-1 gap-2 lg:gap-4 lg:items-start text-sm", COLS))
    }) {
        // Time
        Div(attrs = { classes("flex", "lg:block", "justify-between", "gap-2") }) {
            Span(attrs = { classes("text-heading", "tnum"); attr("title", formatDateTime(e.createdAt)) }) { Text(formatDateTime(e.createdAt)) }
            Span(attrs = { classes("text-xs", "text-body-subtle", "lg:block") }) { Text(timeAgo(e.createdAt)) }
        }
        // Actor
        Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-1.5") }) {
            StatusPill(e.actorRole.label, e.actorRole.tone)
            e.actorUserId?.let { id ->
                LinkButton("#$id", tr("Show everything account #{0} did", id)) { onNarrow(AuditFilter(actorUserId = id.toString())) }
            }
        }
        // Action
        Div { StatusPill(e.actionLabel, e.action.tone) }
        // Record
        Div {
            val label = e.entityLabel
            if (label == null) Span(attrs = { classes("text-body-subtle") }) { Text(tr("None")) }
            else if (e.entityType != null && e.entityId != null) {
                LinkButton(label, tr("Show the history of {0}", label)) { onNarrow(AuditFilter(entityType = e.entityType, entityId = e.entityId.toString())) }
            } else Text(label)
        }
        // Details
        P(attrs = { classes("text-body", "break-words", "min-w-0") }) { Text(e.details ?: "") }
        // IP
        P(attrs = { classes("text-xs", "text-body-subtle", "tnum", "break-all") }) { Text(e.ipAddress?.let { tr("IP {0}", it) } ?: "") }
    }
}

@Composable
private fun LinkButton(text: String, label: String, onClick: () -> Unit) {
    Button(attrs = {
        classes("text-fg-brand", "font-medium", "hover:underline", "text-sm")
        attr("type", "button"); attr("title", label); attr("aria-label", label)
        style { property("background", "none"); property("border", "none"); property("padding", "0"); property("cursor", "pointer") }
        onClick { onClick() }
    }) { Text(text) }
}
