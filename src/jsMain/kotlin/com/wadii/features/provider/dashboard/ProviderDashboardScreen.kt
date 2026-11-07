package com.wadii.features.provider.dashboard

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
import com.wadii.core.formatDate
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.provider.ProviderDashboard
import com.wadii.domain.provider.ProviderFinanceRepository
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.domain.shared.SubscriptionStatus
import com.wadii.features.orders.OrdersScreen
import com.wadii.features.provider.components.countText
import com.wadii.features.provider.components.oneDecimal
import com.wadii.features.provider.components.percentText
import com.wadii.features.provider.finance.ProviderFinanceScreen
import com.wadii.features.provider.inbox.ProviderInboxScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.ErrorBox
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Metrics
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Segmented
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.Tag
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div

data class ProviderDashboardState(
    val days: Int = 30,
    val dashboard: RequestState<ProviderDashboard> = RequestState.Idle
)

sealed interface ProviderDashboardEvent {
    data object Refresh : ProviderDashboardEvent
    data class Window(val days: Int) : ProviderDashboardEvent
}

class ProviderDashboardViewModel(private val repo: ProviderFinanceRepository) : BaseViewModel<ProviderDashboardState, ProviderDashboardEvent>() {
    override val initialState: ProviderDashboardState get() = ProviderDashboardState()
    override val state: StateFlow<ProviderDashboardState> = _state.asStateFlow()

    init { load(30) }

    override fun onEvent(event: ProviderDashboardEvent) {
        when (event) {
            ProviderDashboardEvent.Refresh -> load(_state.value.days)
            is ProviderDashboardEvent.Window -> if (event.days != _state.value.days) load(event.days)
        }
    }

    private fun load(days: Int) = screenModelScope.launch {
        updateState { it.copy(days = days, dashboard = RequestState.Loading) }
        val r = repo.dashboard(days)
        updateState { it.copy(dashboard = r) }
    }
}

/** Provider home (API_V1 §13 `GET /provider/dashboard`): operations, quality, finance and subscription at a glance. */
class ProviderDashboardScreen : Screen {
    override val key: ScreenKey get() = "ProviderDashboardScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderDashboardViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Dashboard"), subtitle = tr("How your workshop is doing on WaDii."), actions = {
            Segmented(tr("Period"), listOf("30" to tr("30 days"), "90" to tr("90 days")), state.days.toString()) {
                vm.onEvent(ProviderDashboardEvent.Window(it.toInt()))
            }
        }) {
            Div(attrs = { cls("row-tight") }) {
                SecondaryButton(tr("Request inbox"), icon = Icons.INBOX, small = true) { navigator.push(ProviderInboxScreen()) }
                SecondaryButton(tr("Orders"), icon = Icons.WRENCH, small = true) { navigator.push(OrdersScreen(asProvider = true)) }
                QuietButton(tr("Subscription and dues"), icon = Icons.RECEIPT, small = true) { navigator.push(ProviderFinanceScreen()) }
            }
            when (val d = state.dashboard) {
                is RequestState.Idle, is RequestState.Loading -> Skeleton(rows = 6)
                is RequestState.Error -> if (d.apiCode == "PROVIDER_NOT_ACTIVE") {
                    AlertBox(d.message, Tone.WARN, title = tr("Provider tools are paused"))
                } else ErrorBox(d.message) { vm.onEvent(ProviderDashboardEvent.Refresh) }
                is RequestState.Success -> DashboardBody(d.data)
            }
        }
    }
}

@Composable
private fun DashboardBody(d: ProviderDashboard) {
    d.subscription?.let { SubscriptionBlock(it) }
    val o = d.operations
    Sheet(tr("Operations, last {0} days", d.windowDays)) {
        Metrics(listOf(
            tr("Requests received") to countText(o.invited),
            tr("Requests viewed") to countText(o.viewed),
            tr("Offers sent") to countText(o.offersSubmitted),
            tr("Response rate") to percentText(o.responseRate),
            tr("Average response") to (o.avgResponseMinutes?.let { tr("{0} min", countText(it)) } ?: "—"),
            tr("Offers accepted") to countText(o.offersAccepted),
            tr("Orders completed") to countText(o.completedOrders),
            tr("Active orders") to countText(o.activeOrders),
            tr("Canceled by you") to countText(o.providerCancellations),
            tr("Canceled by customers") to countText(o.customerCancellations),
            tr("No-shows") to countText(o.noShows)
        ))
    }
    val q = d.quality
    Sheet(tr("Quality")) {
        Metrics(listOf(
            tr("Rating") to (if (q.ratingCount > 0) "★ ${oneDecimal(q.ratingAverage)}" else "—"),
            tr("Ratings") to countText(q.ratingCount),
            tr("Recent rating") to (q.recentRatingAverage?.let { "★ ${oneDecimal(it)}" } ?: "—"),
            tr("Completion rate") to percentText(q.completionRate),
            tr("Disputes") to countText(q.disputes),
            tr("Dispute rate") to percentText(q.disputeRate),
            tr("Warranty claims") to countText(q.warrantyClaims)
        ))
    }
    val f = d.finance
    Sheet(tr("Money")) {
        Div(attrs = { cls("stack") }) {
            Metrics(listOf(
                tr("Accepted work") to formatMoney(f.grossAccepted),
                tr("Completed work") to formatMoney(f.grossCompleted),
                tr("Cash you reported as collected") to formatMoney(f.cashReportedCollected),
                tr("Customer confirmed the cash") to formatMoney(f.cashConfirmed),
                tr("Cash disputed") to formatMoney(f.cashDisputed)
            ))
            Muted(tr("Self-reported, not verified by WaDii: the cash you reported as collected. Customers confirm or dispute it."))
            Metrics(listOf(
                tr("Commission accrued") to formatMoney(f.commissionAccrued),
                tr("Commission settled") to formatMoney(f.commissionSettled),
                tr("Outstanding balance") to formatMoney(f.outstandingBalance)
            ))
        }
    }
}

@Composable
private fun SubscriptionBlock(s: ProviderSubscription) {
    if (s.status == SubscriptionStatus.FREE_OR_DISABLED) return
    val tone = s.status.tone
    Sheet(tr("Subscription"), actions = { Tag(s.status.label, tone) }) {
        Div(attrs = { cls("stack-sm") }) {
            when (s.status) {
                SubscriptionStatus.REMINDER_DUE -> AlertBox(tr("Your monthly subscription is due soon."), Tone.WARN)
                SubscriptionStatus.PAYMENT_OVERDUE -> AlertBox(tr("Your subscription is overdue. Pay before the grace period ends to keep receiving requests."), Tone.BAD)
                SubscriptionStatus.RESTRICTED -> AlertBox(tr("New requests are paused until the subscription is paid."), Tone.BAD)
                else -> {}
            }
            KeyValues(listOf(
                tr("Monthly price") to formatMoney(s.monthlyPrice),
                tr("Next due date") to s.nextDueDate?.let { formatDate(it) },
                tr("Grace ends") to s.graceEndsOn?.let { formatDate(it) },
                tr("Exempt until") to s.exemptUntil?.let { formatDate(it) }
            ))
        }
    }
}

