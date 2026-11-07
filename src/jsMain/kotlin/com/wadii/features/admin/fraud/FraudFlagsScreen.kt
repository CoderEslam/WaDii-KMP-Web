package com.wadii.features.admin.fraud

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.network.ApiConfig
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.timeAgo
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.FraudFlag
import com.wadii.domain.admin.FraudFlagStatus
import com.wadii.domain.admin.entityTypeLabel
import com.wadii.domain.admin.label
import com.wadii.domain.admin.tone
import com.wadii.features.admin.audit.AuditLogScreen
import com.wadii.features.admin.common.AdminViewModel
import com.wadii.features.admin.common.Fact
import com.wadii.features.admin.common.NoAccess
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

data class FraudFlagsState(
    val status: FraudFlagStatus = FraudFlagStatus.OPEN,
    val flags: Paged<FraudFlag> = Paged(),
    /** Flag + the decision waiting for confirmation. */
    val review: Pair<FraudFlag, FraudFlagStatus>? = null,
    val busy: Boolean = false,
    val failure: String? = null,
    /** The flagged account, when opened (support admins only). */
    val subject: RequestState<AdminUser>? = null
)

sealed interface FraudFlagsEvent {
    data class SetStatus(val status: FraudFlagStatus) : FraudFlagsEvent
    data object Retry : FraudFlagsEvent
    data object LoadMore : FraudFlagsEvent
    data class AskReview(val flag: FraudFlag, val decision: FraudFlagStatus) : FraudFlagsEvent
    data object CancelReview : FraudFlagsEvent
    data object ConfirmReview : FraudFlagsEvent
    data class OpenSubject(val userId: Long) : FraudFlagsEvent
    data object CloseSubject : FraudFlagsEvent
}

/** `GET /admin/fraud-flags` and `POST /admin/fraud-flags/{id}/review` (§22). SUPPORT or FINANCE. */
class FraudFlagsViewModel(private val repo: AdminRepository) : AdminViewModel<FraudFlagsState, FraudFlagsEvent>() {
    override val initialState get() = FraudFlagsState()
    override val state: StateFlow<FraudFlagsState> = _state.asStateFlow()
    private var job: Job? = null

    init { load(true) }

    override fun onEvent(event: FraudFlagsEvent) {
        when (event) {
            is FraudFlagsEvent.SetStatus -> { set { it.copy(status = event.status) }; load(true) }
            FraudFlagsEvent.Retry -> load(current.flags.items.isEmpty())
            FraudFlagsEvent.LoadMore -> if (!current.flags.loading && !current.flags.endReached) load(false)
            is FraudFlagsEvent.AskReview -> set { it.copy(review = event.flag to event.decision, failure = null) }
            FraudFlagsEvent.CancelReview -> if (!current.busy) set { it.copy(review = null, failure = null) }
            FraudFlagsEvent.ConfirmReview -> review()
            is FraudFlagsEvent.OpenSubject -> screenModelScope.launch {
                set { it.copy(subject = RequestState.Loading) }
                val r = repo.user(event.userId)
                set { it.copy(subject = r) }
            }
            FraudFlagsEvent.CloseSubject -> set { it.copy(subject = null) }
        }
    }

    private fun load(reset: Boolean) {
        job?.cancel()
        job = screenModelScope.launch {
            val s = current
            set { it.copy(flags = (if (reset) Paged() else it.flags).startLoading()) }
            when (val r = repo.fraudFlags(s.status, if (reset) 0 else s.flags.nextPage)) {
                is RequestState.Success -> set { it.copy(flags = it.flags.loaded(r.data, reset)) }
                is RequestState.Error -> set { it.copy(flags = it.flags.failed(r)) }
                else -> {}
            }
        }
    }

    private fun review() = screenModelScope.launch {
        val (flag, decision) = current.review ?: return@launch
        if (current.busy) return@launch
        set { it.copy(busy = true, failure = null) }
        when (val r = repo.reviewFraudFlag(flag.id, decision)) {
            is RequestState.Success -> {
                set { it.copy(busy = false, review = null) }
                AppState.toast(if (decision == FraudFlagStatus.DISMISSED) tr("Flag dismissed.") else tr("Flag marked as reviewed."))
                load(true) // it leaves this list
            }
            is RequestState.Error -> {
                set { it.copy(busy = false, failure = r.message) }
                load(true)
            }
            else -> {}
        }
    }
}

/** Rule-based abuse signals waiting for a human. Flags never block anyone by themselves (V1). */
class FraudFlagsScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.REVIEW_FRAUD_FLAGS)) {
            PageHeader(tr("Fraud flags"))
            NoAccess(tr("fraud flags"), tr("Support, finance and super admins"))
            return
        }
        val vm = koinScreenModel<FraudFlagsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val tabs = FraudFlagStatus.listable

        PageHeader(tr("Fraud flags"), subtitle = tr("Signals raised automatically by the platform rules. They never block anyone on their own: you decide."))

        Reveal(classes = "space-y-5") {
            Div(attrs = { classes("overflow-x-auto") }) {
                Tabs(tabs.map { it.label }, tabs.indexOf(state.status).coerceAtLeast(0), { vm.onEvent(FraudFlagsEvent.SetStatus(tabs[it])) })
            }
            PagedList(
                paged = state.flags,
                emptyIcon = if (state.status == FraudFlagStatus.OPEN) Icons.SHIELD_CHECK else Icons.FLAG,
                emptyTitle = when (state.status) {
                    FraudFlagStatus.OPEN -> tr("No open flags")
                    FraudFlagStatus.REVIEWED -> tr("No reviewed flags")
                    FraudFlagStatus.DISMISSED -> tr("No dismissed flags")
                    FraudFlagStatus.UNKNOWN -> tr("No flags")
                },
                emptyHint = if (state.status == FraudFlagStatus.OPEN) tr("New signals appear here as soon as a rule fires.") else null,
                onRetry = { vm.onEvent(FraudFlagsEvent.Retry) },
                onLoadMore = { vm.onEvent(FraudFlagsEvent.LoadMore) },
                containerClasses = "grid grid-cols-1 xl:grid-cols-2 gap-3",
                key = { it.id }
            ) { f ->
                FlagCard(
                    f,
                    onReview = { vm.onEvent(FraudFlagsEvent.AskReview(f, it)) },
                    onSubject = { vm.onEvent(FraudFlagsEvent.OpenSubject(it)) },
                    onHistory = { id -> navigator.push(AuditLogScreen(actorUserId = id)) }
                )
            }
        }

        state.review?.let { (flag, decision) ->
            ConfirmDialog(
                open = true,
                title = if (decision == FraudFlagStatus.DISMISSED) tr("Dismiss this flag?") else tr("Mark this flag as reviewed?"),
                body = if (decision == FraudFlagStatus.DISMISSED)
                    tr("Use this for a false alarm. {0} #{1} leaves the open list.", flag.type.label, flag.id)
                else tr("Use this once you've checked it and taken any action needed. {0} #{1} leaves the open list.", flag.type.label, flag.id),
                confirmLabel = if (decision == FraudFlagStatus.DISMISSED) tr("Dismiss flag") else tr("Mark reviewed"),
                busy = state.busy,
                onConfirm = { vm.onEvent(FraudFlagsEvent.ConfirmReview) },
                onDismiss = { vm.onEvent(FraudFlagsEvent.CancelReview) },
                extra = state.failure?.let { msg -> { Alert(AlertVariant.Danger, msg) } }
            )
        }

        state.subject?.let { subject ->
            Modal(open = true, title = tr("Flagged account"), onDismiss = { vm.onEvent(FraudFlagsEvent.CloseSubject) }) {
                StateView(subject, skeleton = { LoadingSkeletons(1, "h-24") }) { u ->
                    Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                        Avatar(ApiConfig.publicFile(u.image), u.initials, AvatarSize.LG)
                        Div(attrs = { classes("min-w-0") }) {
                            P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(u.fullName) }
                            P(attrs = { classes("text-sm", "text-body-subtle", "break-all") }) { Text(u.email) }
                        }
                    }
                    Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
                        StatusPill(u.role.label, u.role.tone)
                        StatusPill(u.status.label, u.status.tone)
                    }
                    P(attrs = { classes("text-sm", "text-body-subtle") }) {
                        Text(tr("To suspend or ban, open Users and search for {0}.", u.email))
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagCard(f: FraudFlag, onReview: (FraudFlagStatus) -> Unit, onSubject: (Long) -> Unit, onHistory: (Long) -> Unit) {
    Card(classes = "p-4 md:p-5 flex flex-col gap-3") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading") }) { Text(f.type.label) }
                P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(f.type.explains) }
            }
            StatusPill(f.status.label, f.status.tone)
        }
        f.details?.let { P(attrs = { classes("text-sm", "text-body", "bg-surface-secondary", "rounded-neu-default", "p-3", "break-words") }) { Text(it) } }
        Div(attrs = { classes("grid", "grid-cols-2", "sm:grid-cols-3", "gap-3") }) {
            Fact(tr("Account"), f.subjectUserId?.let { "#$it" } ?: tr("Not linked"))
            Fact(tr("Record"), listOfNotNull(f.entityType?.let { entityTypeLabel(it) }, f.entityId?.let { "#$it" }).joinToString(" ").ifBlank { tr("None") })
            Fact(tr("Raised"), "${formatDateTime(f.createdAt)} (${timeAgo(f.createdAt)})")
            if (f.reviewedAt != null) Fact(tr("Decided"), f.reviewedBy?.let { tr("{0} by admin #{1}", formatDateTime(f.reviewedAt), it) } ?: formatDateTime(f.reviewedAt))
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "pt-1") }) {
            if (f.status == FraudFlagStatus.OPEN) {
                SuccessButton(tr("Mark reviewed"), icon = Icons.CHECK) { onReview(FraudFlagStatus.REVIEWED) }
                SecondaryButton(tr("Dismiss flag"), icon = Icons.X) { onReview(FraudFlagStatus.DISMISSED) }
            }
            if (f.subjectUserId != null && PermissionManager.can(Permission.MANAGE_USERS)) {
                GhostButton(tr("View account"), icon = Icons.USER) { onSubject(f.subjectUserId) }
            }
            if (f.subjectUserId != null && PermissionManager.can(Permission.VIEW_AUDIT_LOGS)) {
                GhostButton(tr("Their activity"), icon = Icons.HISTORY) { onHistory(f.subjectUserId) }
            }
        }
    }
}
