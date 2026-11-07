package com.wadii.features.money.refunds

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.formatMoney
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.features.money.components.*
import com.wadii.features.money.disputes.DisputeDetailScreen
import com.wadii.features.money.order.RefundRow
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.features.orders.orderScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.koin.core.parameter.parametersOf

data class RefundDetailState(
    val refund: RequestState<Refund> = RequestState.Idle,
    val order: OrderRef? = null,
    val busy: Boolean = false
) {
    /** The accepted provider (who holds the money) or a FINANCE admin decides and completes refunds. */
    val canDecide: Boolean get() = order?.isAcceptedProvider == true || PermissionManager.can(Permission.MANAGE_REFUNDS)
}

sealed interface RefundDetailEvent {
    data object Refresh : RefundDetailEvent
    data class Decide(val approve: Boolean, val note: String?) : RefundDetailEvent
    data object Complete : RefundDetailEvent
}

class RefundDetailViewModel(private val refundId: Long, private val repo: PaymentsRepository) :
    BaseViewModel<RefundDetailState, RefundDetailEvent>() {
    override val initialState get() = RefundDetailState()
    override val state: StateFlow<RefundDetailState> = _state.asStateFlow()

    init { screenModelScope.launch { reload() } }

    override fun onEvent(event: RefundDetailEvent) {
        when (event) {
            RefundDetailEvent.Refresh -> screenModelScope.launch { reload() }
            is RefundDetailEvent.Decide -> mutate(if (event.approve) tr("Refund approved. Send the money, then mark it as sent.") else tr("Refund rejected")) {
                repo.decideRefund(refundId, event.approve, event.note)
            }
            RefundDetailEvent.Complete -> mutate(tr("Refund marked as sent")) { repo.completeRefund(refundId) }
        }
    }

    private suspend fun reload() {
        if (_state.value.refund !is RequestState.Success) _state.update { it.copy(refund = RequestState.Loading) }
        val r = repo.refund(refundId)
        _state.update { it.copy(refund = r) }
        val orderId = (r as? RequestState.Success)?.data?.orderId ?: return
        val o = if (PermissionManager.canOpenOrders()) (repo.orderRef(orderId) as? RequestState.Success)?.data else null
        _state.update { it.copy(order = o) }
    }

    private fun mutate(success: String, call: suspend () -> RequestState<Refund>) {
        if (_state.value.busy) return
        screenModelScope.launch {
            _state.update { it.copy(busy = true) }
            call().settle(success) { reload() }
            _state.update { it.copy(busy = false) }
        }
    }
}

class RefundDetailScreen(val refundId: Long) : Screen {
    override val key: ScreenKey = "RefundDetail-$refundId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<RefundDetailViewModel> { parametersOf(refundId) }
        val s by vm.state.collectAsState()
        PageHeader(tr("Refund #{0}", refundId), subtitle = tr("A refund is done only once it's marked as sent."),
            trailing = { GhostButton(tr("Back"), icon = Icons.ARROW_LEFT) { navigator.pop() } })
        StateView(s.refund, onRetry = { vm.onEvent(RefundDetailEvent.Refresh) }) { r ->
            Div(attrs = { classes("space-y-4", "max-w-3xl") }) {
                if (r.status == RefundStatus.REQUESTED && !s.canDecide) {
                    Alert(AlertVariant.Brand, tr("Your refund request was sent. The provider approves or rejects it; then the money is sent back."), heading = tr("Requested"))
                }
                RefundRow(r, s.canDecide, s.busy,
                    onDecide = { approve, note -> vm.onEvent(RefundDetailEvent.Decide(approve, note)) },
                    onComplete = { vm.onEvent(RefundDetailEvent.Complete) }, onOpen = null)
                Card("p-4") {
                    KeyValue(tr("Amount"), formatMoney(r.amount, r.currency), strong = true)
                    KeyValue(tr("Source"), r.source.label)
                    KeyValue(tr("Requested"), dateOrNull(r.createdAt) ?: "-")
                    r.approvedAt?.let { KeyValue(tr("Decided"), dateOrNull(it).orEmpty()) }
                    r.processedAt?.let { KeyValue(tr("Sent"), dateOrNull(it).orEmpty()) }
                }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    SecondaryButton(tr("Open order #{0}", r.orderId), icon = Icons.PACKAGE) { navigator.push(orderScreen(r.orderId)) }
                    r.paymentId?.let { id -> GhostButton(tr("Payment #{0}", id), icon = Icons.WALLET) { navigator.push(PaymentDetailScreen(id)) } }
                    r.disputeId?.let { id -> GhostButton(tr("Dispute #{0}", id), icon = Icons.SCALE) { navigator.push(DisputeDetailScreen(id)) } }
                }
            }
        }
    }
}
