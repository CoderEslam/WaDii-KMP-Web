package com.wadii.features.provider.offers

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
import com.wadii.core.i18n.trCount
import com.wadii.domain.provider.OfferLineStatus
import com.wadii.domain.provider.OfferStatus
import com.wadii.domain.provider.ProviderOffer
import com.wadii.domain.provider.ProviderWorkRepository
import com.wadii.features.provider.components.OfferLinesTable
import com.wadii.features.provider.inbox.ProviderInboxScreen
import com.wadii.features.provider.inbox.ProviderRequestScreen
import com.wadii.state.AppState
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Countdown
import com.wadii.ui.DangerButton
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

data class ProviderOffersState(
    val tab: OfferStatus = OfferStatus.ACTIVE,
    val offers: Paged<ProviderOffer> = Paged(),
    val withdrawing: ProviderOffer? = null,
    val withdrawBusy: Boolean = false
)

sealed interface ProviderOffersEvent {
    data object Refresh : ProviderOffersEvent
    data object More : ProviderOffersEvent
    data class Tab(val status: OfferStatus) : ProviderOffersEvent
    data class AskWithdraw(val offer: ProviderOffer?) : ProviderOffersEvent
    data object ConfirmWithdraw : ProviderOffersEvent
}

class ProviderOffersViewModel(private val repo: ProviderWorkRepository) : BaseViewModel<ProviderOffersState, ProviderOffersEvent>() {
    override val initialState: ProviderOffersState get() = ProviderOffersState()
    override val state: StateFlow<ProviderOffersState> = _state.asStateFlow()

    init { load(OfferStatus.ACTIVE, reset = true) }

    override fun onEvent(event: ProviderOffersEvent) {
        when (event) {
            ProviderOffersEvent.Refresh -> load(_state.value.tab, reset = true)
            ProviderOffersEvent.More -> if (!_state.value.offers.loading) load(_state.value.tab, reset = false)
            is ProviderOffersEvent.Tab -> if (event.status != _state.value.tab) load(event.status, reset = true)
            is ProviderOffersEvent.AskWithdraw -> updateState { it.copy(withdrawing = event.offer) }
            ProviderOffersEvent.ConfirmWithdraw -> withdraw()
        }
    }

    private fun load(tab: OfferStatus, reset: Boolean) = screenModelScope.launch {
        val current = _state.value.offers
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(tab = tab, offers = if (reset) Paged<ProviderOffer>().startLoading() else current.startLoading())
        val r = repo.offers(tab, page)
        if (_state.value.tab != tab) return@launch
        updateState { s ->
            when (r) {
                is RequestState.Success -> s.copy(offers = s.offers.loaded(r.data, reset = page == 0))
                is RequestState.Error -> s.copy(offers = s.offers.failed(r))
                else -> s
            }
        }
    }

    private fun withdraw() {
        val offer = _state.value.withdrawing ?: return
        screenModelScope.launch {
            updateState { it.copy(withdrawBusy = true) }
            when (val r = repo.withdrawOffer(offer.id)) {
                is RequestState.Success -> AppState.toast(tr("Offer withdrawn"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(withdrawing = null, withdrawBusy = false) }
            load(_state.value.tab, reset = true)
        }
    }
}

/** Offers I sent (API_V1 §7 `GET /provider/offers`). Edit happens on the request screen. */
class ProviderOffersScreen : Screen {
    override val key: ScreenKey get() = "ProviderOffersScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderOffersViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("My offers"), subtitle = tr("Prices are per service line, as the customer sees them.")) {
            Tabs(OfferStatus.filters.map { it.name to it.label }, state.tab.name) { v ->
                OfferStatus.filters.firstOrNull { it.name == v }?.let { vm.onEvent(ProviderOffersEvent.Tab(it)) }
            }
            PagedView(state.offers, onRetry = { vm.onEvent(ProviderOffersEvent.Refresh) }, onMore = { vm.onEvent(ProviderOffersEvent.More) }, empty = {
                EmptyState(tr("No offers here"), tr("Offers you send from the request inbox show up here."), Icons.TAG) {
                    SecondaryButton(tr("Open request inbox"), icon = Icons.INBOX) { navigator.push(ProviderInboxScreen()) }
                }
            }) { offers ->
                TicketList {
                    offers.forEach { o ->
                        Ticket(o.status.tone) {
                            Div(attrs = { cls("stack-sm") }) {
                                Div(attrs = { cls("row-between") }) {
                                    Span(attrs = { cls("ticket-title") }) { Text(tr("Request #{0}", o.requestId)) }
                                    Tag(o.status.label, o.status.tone)
                                }
                                Div(attrs = { cls("ticket-meta") }) {
                                    Span { Text(trCount(o.lines.size, "{0} line", "{0} lines")) }
                                    Span { Text(tr("Sent {0}", formatDateTime(o.createdAt))) }
                                    if (o.status == OfferStatus.ACTIVE) Countdown(o.expiresAt)
                                }
                                OfferLinesTable(o)
                                if (o.lines.any { it.orderId != null }) Muted(tr("A line was accepted; the order is in Orders."))
                                Div(attrs = { cls("row-tight") }) {
                                    SecondaryButton(if (o.status == OfferStatus.ACTIVE && !o.locked) tr("Open and edit") else tr("Open request"), small = true) {
                                        navigator.push(ProviderRequestScreen(o.requestId))
                                    }
                                    if (o.status == OfferStatus.ACTIVE && o.lines.any { it.status == OfferLineStatus.PENDING }) {
                                        DangerButton(tr("Withdraw offer"), icon = Icons.UNDO, small = true) { vm.onEvent(ProviderOffersEvent.AskWithdraw(o)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        state.withdrawing?.let { o ->
            ConfirmDialog(tr("Withdraw your offer on request #{0}?", o.requestId), tr("Lines the customer hasn't accepted are withdrawn. Accepted lines and their orders stay."),
                tr("Withdraw offer"), danger = true, busy = state.withdrawBusy,
                onConfirm = { vm.onEvent(ProviderOffersEvent.ConfirmWithdraw) }, onCancel = { vm.onEvent(ProviderOffersEvent.AskWithdraw(null)) })
        }
    }
}
