package com.wadii.features.provider.orders

import com.wadii.core.i18n.trCount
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
import com.wadii.core.Paged
import com.wadii.core.expiryLabel
import com.wadii.core.formatDate
import com.wadii.core.isPast
import com.wadii.core.rememberNow
import com.wadii.domain.provider.InvitedOrder
import com.wadii.domain.provider.InvitedScope
import com.wadii.domain.provider.ProviderWorkspaceRepository
import com.wadii.domain.shared.OrderRelation
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.features.provider.trimNumber
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class ProviderOrdersState(val scope: InvitedScope = InvitedScope.OPEN, val orders: Paged<InvitedOrder> = Paged())

sealed interface ProviderOrdersEvent {
    data class SelectScope(val scope: InvitedScope) : ProviderOrdersEvent
    data object LoadMore : ProviderOrdersEvent
    data object Refresh : ProviderOrdersEvent
}

class ProviderOrdersViewModel(private val repo: ProviderWorkspaceRepository) : BaseViewModel<ProviderOrdersState, ProviderOrdersEvent>() {
    override val initialState get() = ProviderOrdersState()
    override val state = _state.asStateFlow()
    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: ProviderOrdersEvent) {
        when (event) {
            is ProviderOrdersEvent.SelectScope -> if (event.scope != _state.value.scope) {
                _state.update { ProviderOrdersState(scope = event.scope) }
                load(reset = true)
            }
            ProviderOrdersEvent.LoadMore -> if (!_state.value.orders.loading && !_state.value.orders.endReached) load(reset = false)
            ProviderOrdersEvent.Refresh -> load(reset = true)
        }
    }

    private fun load(reset: Boolean) {
        val gen = ++generation
        val scope = _state.value.scope
        val page = if (reset) 0 else _state.value.orders.nextPage
        _state.update { it.copy(orders = it.orders.startLoading()) }
        screenModelScope.launch {
            val r = repo.invitedOrders(scope, page)
            if (gen != generation) return@launch // a newer tab / refresh superseded this one
            _state.update {
                when (r) {
                    is RequestState.Success -> it.copy(orders = it.orders.loaded(r.data, reset))
                    is RequestState.Error -> it.copy(orders = it.orders.failed(r))
                    else -> it
                }
            }
        }
    }
}

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** Orders the provider was invited to, by scope (§5.3 `GET /providers/me/orders`). Rows open the order screen. */
class ProviderOrdersScreen : Screen {
    override val key: ScreenKey = "provider-orders"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderOrdersViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val now = rememberNow()
        val scopes = InvitedScope.entries

        PageHeader(
            title = tr("Invited orders"),
            subtitle = tr("Customers' requests matched to you. Open one to send or manage your offer."),
            trailing = { GhostButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(ProviderOrdersEvent.Refresh) } }
        )
        Div(attrs = { classes("mb-4", "overflow-x-auto") }) {
            Tabs(scopes.map { it.label }, scopes.indexOf(state.scope), { vm.onEvent(ProviderOrdersEvent.SelectScope(scopes[it])) }, TabVariant.Pills)
        }
        PagedList(
            paged = state.orders,
            emptyIcon = Icons.INBOX,
            emptyTitle = tr("Nothing here yet"),
            emptyHint = state.scope.empty,
            onRetry = { vm.onEvent(ProviderOrdersEvent.Refresh) },
            onLoadMore = { vm.onEvent(ProviderOrdersEvent.LoadMore) },
            key = { it.id }
        ) { order ->
            InvitedOrderRow(order, now) { navigator.push(OrderDetailScreen(order.id)) }
        }
    }
}

@Composable
private fun InvitedOrderRow(order: InvitedOrder, now: Double, onOpen: () -> Unit) {
    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-4", "cursor-pointer", "hover:shadow-neu-md", "transition-all")
        attr("role", "button"); attr("tabindex", "0")
        onClick { onOpen() }
        onKeyDown { if (it.key == "Enter" || it.key == " ") { it.preventDefault(); onOpen() } }
    }) {
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-2") }) {
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("text-xs", "text-body-subtle", "tnum") }) { Text(tr("Order #{0}", order.id)) }
                P(attrs = { classes("font-semibold", "text-heading", "break-words") }) {
                    Text(listOfNotNull(order.carTypeName, order.carDescription.ifBlank { null }).joinToString(" · ").ifBlank { tr("Car service") })
                }
            }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                StatusPill(order.status.label, order.status.tone)
                if (order.relation == OrderRelation.ACCEPTED_PROVIDER) StatusPill(tr("You won this order"), Tone.Success, icon = Icons.TROPHY)
                else StatusPill(order.myTargetStatus.label, order.myTargetStatus.tone)
            }
        }
        if (order.services.isNotEmpty()) P(attrs = { classes("text-sm", "text-body", "mt-2") }) {
            Text(order.services.joinToString(", ") { it.name })
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-x-4", "gap-y-1", "mt-2", "text-xs", "text-body-subtle") }) {
            order.myDistanceKm?.let { Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.MAP_PIN, 12); Text(tr("{0} km away", trimNumber(it))) } }
            order.requestedDate?.let { Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text(tr("Wanted {0}", formatDate(it))) } }
            if (order.spareParts.isNotEmpty()) Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) {
                Icon(Icons.PACKAGE, 12); Text(trCount(order.spareParts.size, "{0} part", "{0} parts"))
            }
            if (order.takesOffers && order.responseDeadline != null) {
                val past = isPast(order.responseDeadline, now)
                Span(attrs = { classes(*classNames("inline-flex items-center gap-1", if (past) "text-fg-danger" else "text-fg-warning")) }) {
                    Icon(Icons.TIMER, 12); Text(if (past) tr("Offers closed") else expiryLabel(order.responseDeadline, now, verb = "Offers close in {0}"))
                }
            }
        }
    }
}
