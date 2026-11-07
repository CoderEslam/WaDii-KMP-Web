package com.wadii.features.provider.workspace

import com.wadii.core.i18n.tr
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
import com.wadii.core.formatDateTime
import com.wadii.domain.provider.InvitedScope
import com.wadii.domain.provider.ProviderProfile
import com.wadii.domain.provider.ProviderStats
import com.wadii.domain.provider.ProviderWorkspaceRepository
import com.wadii.features.provider.percent
import com.wadii.features.provider.policies.ProviderPoliciesScreen
import com.wadii.features.provider.orders.ProviderOrdersScreen
import com.wadii.features.provider.profile.ProviderBusinessScreen
import com.wadii.features.provider.promotions.ProviderPromotionsScreen
import com.wadii.features.provider.trimNumber
import com.wadii.features.provider.verificationMessage
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class ProviderHomeState(
    val profile: RequestState<ProviderProfile> = RequestState.Idle,
    val stats: RequestState<ProviderStats> = RequestState.Idle,
    /** Totals of `GET /providers/me/orders?scope=OPEN|ASSIGNED`; null while unknown. */
    val openCount: Long? = null,
    val assignedCount: Long? = null,
    val savingAvailability: Boolean = false
)

sealed interface ProviderHomeEvent {
    data object Refresh : ProviderHomeEvent
    data class SetAvailability(val accepting: Boolean) : ProviderHomeEvent
}

class ProviderHomeViewModel(private val repo: ProviderWorkspaceRepository) : BaseViewModel<ProviderHomeState, ProviderHomeEvent>() {
    override val initialState get() = ProviderHomeState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ProviderHomeEvent) {
        when (event) {
            ProviderHomeEvent.Refresh -> load()
            is ProviderHomeEvent.SetAvailability -> setAvailability(event.accepting)
        }
    }

    private fun load() = screenModelScope.launch {
        _state.update { it.copy(profile = RequestState.Loading, stats = RequestState.Loading) }
        val profile = async { repo.me() }
        val stats = async { repo.stats() }
        val open = async { repo.invitedOrders(InvitedScope.OPEN, 0, 1) }
        val assigned = async { repo.invitedOrders(InvitedScope.ASSIGNED, 0, 1) }
        val p = profile.await()
        val s = stats.await()
        val o = open.await().getSuccessDataOrNull()?.totalItems
        val a = assigned.await().getSuccessDataOrNull()?.totalItems
        _state.update { it.copy(profile = p, stats = s, openCount = o, assignedCount = a) }
    }

    private fun setAvailability(accepting: Boolean) = screenModelScope.launch {
        _state.update { it.copy(savingAvailability = true) }
        when (val r = repo.setAvailability(accepting)) {
            is RequestState.Success -> {
                _state.update { it.copy(profile = r, savingAvailability = false) }
                AppState.toast(if (accepting) tr("You're accepting new orders.") else tr("New orders are paused."))
            }
            is RequestState.Error -> {
                _state.update { it.copy(savingAvailability = false) }
                AppState.toast(r.message, true)
            }
            else -> _state.update { it.copy(savingAvailability = false) }
        }
    }
}

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** Provider workspace home: verification, availability, reliability and quick links (§5.3). */
class ProviderHomeScreen : Screen {
    override val key: ScreenKey = "provider-home"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderHomeViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        PageHeader(
            title = tr("Workspace"),
            subtitle = tr("Your invitations, availability and reliability at a glance."),
            trailing = { GhostButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(ProviderHomeEvent.Refresh) } }
        )

        StateView(state.profile, onRetry = { vm.onEvent(ProviderHomeEvent.Refresh) }) { profile ->
            Reveal(classes = "space-y-6") {
                Div { StatusSection(profile, state.savingAvailability) { vm.onEvent(ProviderHomeEvent.SetAvailability(it)) } }

                Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
                    StatCard(tr("Open invitations"), state.openCount?.toString() ?: "-", Icons.INBOX, onClick = { navigator.push(ProviderOrdersScreen()) })
                    StatCard(tr("Won and in progress"), state.assignedCount?.toString() ?: "-", Icons.WRENCH, "bg-success-soft", onClick = { navigator.push(ProviderOrdersScreen()) })
                }

                Div { StatsSection(state.stats) { vm.onEvent(ProviderHomeEvent.Refresh) } }

                Div {
                    SectionTitle(tr("Manage"), Icons.GRID)
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "lg:grid-cols-4", "gap-3") }) {
                        QuickLink(Icons.INBOX, tr("Invited orders"), tr("Send offers and follow jobs")) { navigator.push(ProviderOrdersScreen()) }
                        QuickLink(Icons.STORE, tr("Business profile"), tr("Services, branches, payouts, documents")) { navigator.push(ProviderBusinessScreen()) }
                        QuickLink(Icons.SHIELD, tr("Policies"), tr("Cancellation, warranty, returns")) { navigator.push(ProviderPoliciesScreen()) }
                        QuickLink(Icons.TAG, tr("Promotions"), tr("Offers customers can save")) { navigator.push(ProviderPromotionsScreen()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusSection(profile: ProviderProfile, saving: Boolean, onAvailability: (Boolean) -> Unit) {
    Card(classes = "p-5") {
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-4") }) {
            Div(attrs = { classes("min-w-0") }) {
                H2(attrs = { classes("text-lg", "text-heading") }) { Text(profile.name) }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-2") }) {
                    StatusPill(profile.status.label, profile.status.tone)
                    StatusPill(profile.verificationStatus.label, profile.verificationStatus.tone, icon = Icons.BADGE_CHECK)
                    if (profile.eligibleForOrders) StatusPill(tr("Receiving orders"), Tone.Success, icon = Icons.CHECK)
                    else StatusPill(tr("Not receiving orders"), Tone.Neutral)
                }
            }
            Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                Toggle("accepting-orders", profile.acceptingOrders, onAvailability, disabled = saving, label = tr("Accepting new orders"))
            }
        }
        verificationMessage(profile)?.let { (variant, text) ->
            Div(attrs = { classes("mt-4") }) { Alert(variant, text) }
        }
        if (!profile.eligibleForOrders) {
            Div(attrs = { classes("mt-4") }) {
                Alert(
                    AlertVariant.Brand,
                    tr("You get new invitations only when your account is active, verified and accepting orders.") + " " +
                        profile.ineligibilityReasons.joinToString(" "),
                    heading = tr("Why you aren't receiving orders")
                )
            }
        }
    }
}

@Composable
private fun StatsSection(stats: RequestState<ProviderStats>, onRetry: () -> Unit) {
    SectionTitle(tr("Reliability"), Icons.ACTIVITY)
    StateView(stats, onRetry = onRetry, skeleton = { LoadingSkeletons(1, "h-32") }) { s ->
        Div(attrs = { classes("grid", "grid-cols-2", "lg:grid-cols-4", "gap-4") }) {
            StatCard(tr("Reliability score"), s.reliabilityScore?.let { kotlin.math.round(it).toInt().toString() } ?: "-", Icons.SHIELD_CHECK)
            StatCard(tr("Invitations"), s.targetedCount.toString(), Icons.INBOX, "bg-secondary-soft")
            StatCard(tr("Offers sent"), s.respondedCount.toString(), Icons.SEND, "bg-warning-soft")
            StatCard(tr("Completed jobs"), s.completedCount.toString(), Icons.CHECK_CIRCLE, "bg-success-soft")
        }
        Card(classes = "p-5 mt-4") {
            Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-x-8") }) {
                Div {
                    KeyValue(tr("Response rate"), percent(s.responseRate))
                    KeyValue(tr("Acceptance rate"), percent(s.acceptanceRate))
                    KeyValue(tr("Completion rate"), percent(s.completionRate))
                    KeyValue(tr("Average response time"), s.avgResponseMinutes?.let { tr("{0} min", trimNumber(kotlin.math.round(it))) } ?: "-")
                }
                Div {
                    KeyValue(tr("Cancellation rate"), percent(s.cancellationRate), tone = if ((s.cancellationRate ?: 0.0) > 0.1) Tone.Danger else Tone.Neutral)
                    KeyValue(tr("No-show rate"), percent(s.noShowRate), tone = if ((s.noShowRate ?: 0.0) > 0.1) Tone.Danger else Tone.Neutral)
                    KeyValue(tr("Dispute rate"), percent(s.disputeRate), tone = if ((s.disputeRate ?: 0.0) > 0.1) Tone.Danger else Tone.Neutral)
                    KeyValue(tr("Cancellations / no-shows / disputes"), "${s.providerCancelCount} / ${s.noShowCount} / ${s.disputeCount}")
                }
            }
            if (s.updatedAt != null) P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
                Text(tr("Updated {0}. Rates cover the last 30 days.", formatDateTime(s.updatedAt)))
            }
        }
    }
}

@Composable
private fun QuickLink(icon: String, title: String, hint: String, onClick: () -> Unit) {
    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-4", "flex", "items-center", "gap-3",
            "cursor-pointer", "hover:shadow-neu-md", "transition-all")
        attr("role", "button"); attr("tabindex", "0")
        onClick { onClick() }
        onKeyDown { if (it.key == "Enter" || it.key == " ") { it.preventDefault(); onClick() } }
    }) {
        Span(attrs = { classes("inline-flex", "text-fg-brand") }) { Icon(icon, 22) }
        Div(attrs = { classes("min-w-0", "flex-1") }) {
            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(title) }
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(hint) }
        }
        Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
    }
}
