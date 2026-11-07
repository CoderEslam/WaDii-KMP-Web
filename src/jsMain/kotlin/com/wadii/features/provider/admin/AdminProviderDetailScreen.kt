package com.wadii.features.provider.admin

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.formatDate
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.provider.*
import com.wadii.features.provider.BranchHours
import com.wadii.features.provider.DocumentRow
import com.wadii.features.provider.trimNumber
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class AdminProviderDetailState(
    val provider: RequestState<ProviderProfile> = RequestState.Idle,
    val documents: RequestState<List<ProviderDocument>> = RequestState.Idle,
    val busy: Boolean = false,
    /** Result of the last status change, shown so support can follow up on won orders. */
    val lastChange: ProviderStatusChange? = null
)

/** An admin decision waiting for confirmation (with an optional reason). */
sealed interface AdminDecision {
    val title: String
    val confirm: String
    val danger: Boolean
    val body: String

    data class Verify(val decision: VerificationStatus) : AdminDecision {
        override val title get() = if (decision == VerificationStatus.VERIFIED) tr("Verify this provider?") else tr("Reject verification?")
        override val confirm get() = if (decision == VerificationStatus.VERIFIED) tr("Verify") else tr("Reject")
        override val danger get() = decision != VerificationStatus.VERIFIED
        override val body get() = if (decision == VerificationStatus.VERIFIED)
            tr("The provider becomes eligible for orders (if active and accepting orders) and is told by notification.")
        else tr("The provider is told why and can upload new documents. Explain what is missing.")
    }

    data class Status(val status: ProviderStatus) : AdminDecision {
        override val title get() = when (status) { ProviderStatus.ACTIVE -> tr("Reactivate provider?"); ProviderStatus.BANNED -> tr("Ban provider?"); else -> tr("Suspend provider?") }
        override val confirm get() = when (status) { ProviderStatus.ACTIVE -> tr("Reactivate"); ProviderStatus.BANNED -> tr("Ban"); else -> tr("Suspend") }
        override val danger get() = status != ProviderStatus.ACTIVE
        override val body get() = if (status == ProviderStatus.ACTIVE)
            tr("Restores the account; a suspended verification goes back to verified.")
        else tr("Pending offers are withdrawn and open invitations declined immediately. Orders the provider already won are NOT changed: you'll see how many need handling.")
    }
}

sealed interface AdminProviderDetailEvent {
    data object Refresh : AdminProviderDetailEvent
    data class Decide(val decision: AdminDecision, val reason: String, val onDone: () -> Unit) : AdminProviderDetailEvent
    data object DismissChange : AdminProviderDetailEvent
}

class AdminProviderDetailViewModel(private val id: Long, private val repo: AdminProvidersRepository) :
    BaseViewModel<AdminProviderDetailState, AdminProviderDetailEvent>() {
    override val initialState get() = AdminProviderDetailState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: AdminProviderDetailEvent) {
        when (event) {
            AdminProviderDetailEvent.Refresh -> load()
            is AdminProviderDetailEvent.Decide -> decide(event)
            AdminProviderDetailEvent.DismissChange -> _state.update { it.copy(lastChange = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        _state.update { it.copy(provider = RequestState.Loading, documents = RequestState.Loading) }
        val p = async { repo.get(id) }
        val d = async { repo.documents(id) }
        val provider = p.await(); val docs = d.await()
        _state.update { it.copy(provider = provider, documents = docs) }
    }

    private fun decide(e: AdminProviderDetailEvent.Decide) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        screenModelScope.launch {
            val reason = e.reason.ifBlank { null }
            val r: RequestState<*> = when (val d = e.decision) {
                is AdminDecision.Verify -> repo.verify(id, d.decision, reason)
                is AdminDecision.Status -> repo.changeStatus(id, d.status, reason)
            }
            when (r) {
                is RequestState.Success -> {
                    val change = r.data as? ProviderStatusChange
                    _state.update { it.copy(busy = false, lastChange = change ?: it.lastChange) }
                    AppState.toast(tr("{0}: done.", e.decision.confirm))
                    e.onDone()
                    load()
                }
                is RequestState.Error -> {
                    _state.update { it.copy(busy = false) }
                    AppState.toast(r.message, true)
                    if (r.apiCode in com.wadii.core.network.ErrorCodes.staleState) load()
                }
                else -> _state.update { it.copy(busy = false) }
            }
        }
    }
}

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** SUPPORT_ADMIN: one provider with documents, verification and account-status actions (§5.4). */
class AdminProviderDetailScreen(val providerId: Long) : Screen {
    override val key: ScreenKey = "admin-provider-$providerId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        if (!PermissionManager.can(Permission.MANAGE_PROVIDERS)) {
            EmptyState(Icons.LOCK, tr("Support admins only"), tr("Provider verification and suspensions are handled by support admins."))
            return
        }
        val vm = koinScreenModel<AdminProviderDetailViewModel> { parametersOf(providerId) }
        val state by vm.state.collectAsState()
        var pending by remember { mutableStateOf<AdminDecision?>(null) }
        var reason by remember { mutableStateOf("") }

        Div(attrs = { classes("mb-3") }) { BackButton(tr("Providers")) { navigator.pop() } }
        StateView(state.provider, onRetry = { vm.onEvent(AdminProviderDetailEvent.Refresh) }) { p ->
            PageHeader(title = p.name, subtitle = p.createdAt?.let { tr("Provider #{0} · joined {1}", p.id, formatDate(it)) } ?: tr("Provider #{0}", p.id))

            state.lastChange?.let { c ->
                Div(attrs = { classes("mb-4") }) {
                    Alert(
                        if (c.assignedOrdersNeedingAction > 0) AlertVariant.Warning else AlertVariant.Success,
                        tr("Account is now {0}. {1} pending offer(s) were withdrawn.", c.provider.status.label.lowercase(), c.withdrawnOffers) + " " +
                            if (c.assignedOrdersNeedingAction > 0) tr("{0} accepted or in-progress order(s) still need handling: cancel with refund or contact the customer from the orders admin.", c.assignedOrdersNeedingAction)
                            else tr("No won orders need action."),
                        heading = tr("Status changed"),
                        onDismiss = { vm.onEvent(AdminProviderDetailEvent.DismissChange) }
                    )
                }
            }

            Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-4") }) {
                Div(attrs = { classes("lg:col-span-2", "space-y-4") }) {
                    Card(classes = "p-5") {
                        SectionTitle(tr("Profile"), Icons.STORE)
                        if (p.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mb-3", "whitespace-pre-line") }) { Text(p.description) }
                        KeyValue(tr("User id"), p.userId?.toString() ?: "-")
                        KeyValue(tr("Accepting orders"), if (p.acceptingOrders) tr("Yes") else tr("No"))
                        KeyValue(tr("Eligible for orders"), if (p.eligibleForOrders) tr("Yes") else tr("No"))
                        KeyValue(tr("Service radius"), p.serviceRadiusKm?.let { tr("{0} km", trimNumber(it)) } ?: "-")
                        KeyValue(tr("Rating"), if (p.ratingCount == 0) tr("No ratings") else "${trimNumber(p.ratingAvg)} (${p.ratingCount})")
                        KeyValue(tr("Followers"), p.followersCount.toString())
                        p.verifiedAt?.let { KeyValue(tr("Verified at"), formatDate(it)) }
                        if (p.services.isNotEmpty()) Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) { p.services.forEach { Badge(it.name, BadgeVariant.Gray) } }
                        if (p.links.isNotEmpty()) Div(attrs = { classes("mt-3", "space-y-1") }) {
                            p.links.forEach { url ->
                                A(href = url, attrs = { attr("target", "_blank"); attr("rel", "noopener noreferrer"); classes("text-sm", "text-fg-brand", "break-all", "block") }) { Text(url) }
                            }
                        }
                    }
                    Card(classes = "p-5") {
                        SectionTitle(tr("Documents"), Icons.FILE)
                        StateView(state.documents, onRetry = { vm.onEvent(AdminProviderDetailEvent.Refresh) }, skeleton = { LoadingSkeletons(2, "h-20") }) { docs ->
                            if (docs.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("No documents uploaded yet.")) }
                            else docs.sortedByDescending { it.uploadedAt }.forEach { DocumentRow(it) }
                        }
                    }
                    Card(classes = "p-5") {
                        SectionTitle(tr("Branches"), Icons.BUILDING)
                        if (p.branches.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("No branches.")) }
                        p.branches.forEach { b ->
                            Div(attrs = { classes("py-3", "border-b", "border-default") }) {
                                Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2") }) {
                                    P(attrs = { classes("font-semibold", "text-heading") }) { Text(b.name) }
                                    StatusPill(if (b.active) tr("Active") else tr("Inactive"), if (b.active) Tone.Success else Tone.Neutral)
                                }
                                P(attrs = { classes("text-sm", "text-body") }) { Text(listOf(b.address, b.phone).filter { it.isNotBlank() }.joinToString(" · ")) }
                                Div(attrs = { classes("mt-2") }) { BranchHours(b) }
                            }
                        }
                    }
                }
                Div(attrs = { classes("space-y-4") }) {
                    Card(classes = "p-5") {
                        SectionTitle(tr("Verification"), Icons.BADGE_CHECK)
                        StatusPill(p.verificationStatus.label, p.verificationStatus.tone)
                        p.statusReason?.let { P(attrs = { classes("text-sm", "text-body", "mt-2") }) { Text(tr("Last note: {0}", it)) } }
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
                            if (p.verificationStatus != VerificationStatus.VERIFIED && p.verificationStatus != VerificationStatus.SUSPENDED)
                                SuccessButton(tr("Verify"), icon = Icons.CHECK) { reason = ""; pending = AdminDecision.Verify(VerificationStatus.VERIFIED) }
                            if (p.verificationStatus != VerificationStatus.REJECTED)
                                SecondaryButton(tr("Reject"), icon = Icons.X) { reason = ""; pending = AdminDecision.Verify(VerificationStatus.REJECTED) }
                        }
                        if (p.verificationStatus == VerificationStatus.SUSPENDED) P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) {
                            Text(tr("Verification is suspended with the account. Reactivating the account restores it."))
                        }
                    }
                    Card(classes = "p-5") {
                        SectionTitle(tr("Account"), Icons.SHIELD)
                        StatusPill(p.status.label, p.status.tone)
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
                            if (p.status != ProviderStatus.ACTIVE) SuccessButton(tr("Reactivate"), icon = Icons.PLAY) { reason = ""; pending = AdminDecision.Status(ProviderStatus.ACTIVE) }
                            if (p.status != ProviderStatus.SUSPENDED) SecondaryButton(tr("Suspend"), icon = Icons.PAUSE) { reason = ""; pending = AdminDecision.Status(ProviderStatus.SUSPENDED) }
                            if (p.status != ProviderStatus.BANNED) DangerButton(tr("Ban"), icon = Icons.X_CIRCLE) { reason = ""; pending = AdminDecision.Status(ProviderStatus.BANNED) }
                        }
                    }
                }
            }
        }

        pending?.let { d ->
            ConfirmDialog(
                open = true,
                title = d.title,
                body = d.body,
                confirmLabel = d.confirm,
                danger = d.danger,
                busy = state.busy,
                onConfirm = { vm.onEvent(AdminProviderDetailEvent.Decide(d, reason) { pending = null }) },
                onDismiss = { pending = null },
                extra = {
                    TextArea(tr("Reason"), reason, rows = 3,
                        hint = tr("Shown to the provider and kept in the audit log. Up to 500 characters."),
                        error = if (reason.length > 500) tr("At most 500 characters.") else null) { reason = it.take(500) }
                }
            )
        }
    }
}
