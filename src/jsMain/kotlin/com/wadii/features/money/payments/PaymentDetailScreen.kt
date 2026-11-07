package com.wadii.features.money.payments

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Role
import com.wadii.core.session.Session
import com.wadii.domain.money.*
import com.wadii.features.money.components.*
import com.wadii.features.orders.orderScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.koin.core.parameter.parametersOf

data class PaymentDetailState(
    val payment: RequestState<Payment> = RequestState.Idle,
    /** The viewer's side, from the order's `relation`. */
    val side: MoneySide = MoneySide.NONE,
    /** From `OrderFinancials`: may a rejected / expired payment be paid again. */
    val canOpenNew: Boolean = false,
    /** All payments of the order (for a payment dispute form). */
    val orderPayments: List<Payment> = emptyList(),
    val busy: Boolean = false,
    val uploadStatus: UploadStatus = UploadStatus.Idle,
    /** Set when the method change opened a new payment: the screen moves to it. */
    val movedTo: Long? = null
)

sealed interface PaymentDetailEvent {
    data object Refresh : PaymentDetailEvent
    data class Act(val action: PaymentAction) : PaymentDetailEvent
    data class OpenDispute(val draft: DisputeDraft, val done: (Boolean) -> Unit) : PaymentDetailEvent
}

class PaymentDetailViewModel(
    private val paymentId: Long,
    private val repo: PaymentsRepository,
    private val disputes: DisputesRepository
) : BaseViewModel<PaymentDetailState, PaymentDetailEvent>() {
    override val initialState get() = PaymentDetailState()
    override val state: StateFlow<PaymentDetailState> = _state.asStateFlow()

    init { screenModelScope.launch { reload() } }

    override fun onEvent(event: PaymentDetailEvent) {
        when (event) {
            PaymentDetailEvent.Refresh -> screenModelScope.launch { reload() }
            is PaymentDetailEvent.Act -> act(event.action)
            is PaymentDetailEvent.OpenDispute -> mutate(tr("Dispute opened. WaDii support will review it."), { disputes.open(orderIdOrZero(), event.draft) }, event.done)
        }
    }

    private fun orderIdOrZero(): Long = (_state.value.payment as? RequestState.Success)?.data?.orderId ?: 0L

    private suspend fun reload() {
        if (_state.value.payment !is RequestState.Success) _state.update { it.copy(payment = RequestState.Loading) }
        val r = repo.payment(paymentId)
        _state.update { it.copy(payment = r) }
        val p = (r as? RequestState.Success)?.data ?: return
        val ref = if (PermissionManager.canOpenOrders()) repo.orderRef(p.orderId) else null
        val side = when (ref) {
            is RequestState.Success -> MoneySide.of(ref.data)
            else -> if (Session.role == Role.ADMIN) MoneySide.ADMIN else MoneySide.NONE
        }
        val f = (repo.financials(p.orderId) as? RequestState.Success)?.data
        _state.update {
            it.copy(
                side = side,
                canOpenNew = f != null && f.activePayment == null && f.outstanding > 0,
                orderPayments = f?.payments.orEmpty()
            )
        }
    }

    private fun act(action: PaymentAction) {
        if (action is PaymentAction.UploadProof) _state.update { it.copy(uploadStatus = UploadStatus.Uploading) }
        mutate(action.successMessage(), { repo.perform(paymentId, action) }) { ok ->
            if (action is PaymentAction.UploadProof) _state.update { it.copy(uploadStatus = if (ok) UploadStatus.Done else UploadStatus.Failed(tr("Upload failed. Try again."))) }
        }
    }

    /** Runs a mutation; a method change after a proof (or "pay again") returns a different payment: follow it. */
    private fun <T> mutate(success: String, call: suspend () -> RequestState<T>, done: (Boolean) -> Unit = {}) {
        if (_state.value.busy) return
        screenModelScope.launch {
            _state.update { it.copy(busy = true) }
            val r = call()
            val ok = r.settle(success) { reload() }
            val newId = ((r as? RequestState.Success)?.data as? Payment)?.id?.takeIf { it != paymentId }
            _state.update { it.copy(busy = false, movedTo = newId) }
            done(ok)
        }
    }

    fun consumedMove() = _state.update { it.copy(movedTo = null) }
}

class PaymentDetailScreen(val paymentId: Long) : Screen {
    override val key: ScreenKey = "PaymentDetail-$paymentId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<PaymentDetailViewModel> { parametersOf(paymentId) }
        val s by vm.state.collectAsState()
        var disputeOpen by remember { mutableStateOf(false) }

        LaunchedEffect(s.movedTo) {
            s.movedTo?.let { vm.consumedMove(); navigator.replace(PaymentDetailScreen(it)) }
        }

        PageHeader(tr("Payment #{0}", paymentId), subtitle = tr("A proof is evidence only. A payment counts once the provider confirms the money arrived."),
            trailing = { GhostButton(tr("Back"), icon = Icons.ARROW_LEFT) { navigator.pop() } })
        StateView(s.payment, onRetry = { vm.onEvent(PaymentDetailEvent.Refresh) }) { p ->
            Div(attrs = { classes("space-y-4", "max-w-3xl") }) {
                PaymentPanel(
                    payment = p, side = s.side, busy = s.busy, uploadStatus = s.uploadStatus, canOpenNew = s.canOpenNew,
                    onAction = { vm.onEvent(PaymentDetailEvent.Act(it)) },
                    onDispute = { disputeOpen = true }
                )
                SecondaryButton(tr("Open order #{0}", p.orderId), icon = Icons.PACKAGE) { navigator.push(orderScreen(p.orderId)) }
            }
            OpenDisputeDialog(
                open = disputeOpen, payments = s.orderPayments.ifEmpty { listOf(p) }, presetType = DisputeType.PAYMENT_DISPUTE,
                presetPaymentId = p.id, busy = s.busy,
                onSubmit = { draft -> vm.onEvent(PaymentDetailEvent.OpenDispute(draft) { ok -> if (ok) disputeOpen = false }) },
                onDismiss = { disputeOpen = false }
            )
        }
    }
}
