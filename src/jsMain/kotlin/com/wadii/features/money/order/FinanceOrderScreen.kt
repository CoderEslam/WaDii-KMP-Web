package com.wadii.features.money.order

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
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.money.Charge
import com.wadii.domain.money.Invoice
import com.wadii.domain.money.OrderFinancials
import com.wadii.domain.money.PaymentsRepository
import com.wadii.domain.orders.Appointment
import com.wadii.domain.orders.OrdersRepository
import com.wadii.features.money.components.Hint
import com.wadii.features.money.components.ListRow
import com.wadii.features.money.components.MoneyBlock
import com.wadii.features.money.components.dateOrNull
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.features.money.payments.PaymentRow
import com.wadii.features.money.refunds.RefundDetailScreen
import com.wadii.ui.ErrorPanel
import com.wadii.ui.Icons
import com.wadii.ui.InfoRow
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.ui.StatusPill
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Each section keeps its own state, so one that fails to load leaves the others usable. */
data class FinanceOrderState(
    val financials: RequestState<OrderFinancials> = RequestState.Idle,
    val charges: RequestState<List<Charge>> = RequestState.Idle,
    val appointment: RequestState<Appointment> = RequestState.Idle,
    val invoice: RequestState<Invoice> = RequestState.Idle
)

sealed interface FinanceOrderEvent {
    data object Refresh : FinanceOrderEvent
}

/** The four order reads a finance admin is allowed: financials, charges, appointment and invoice. */
class FinanceOrderViewModel(
    private val orderId: Long,
    private val payments: PaymentsRepository,
    private val orders: OrdersRepository
) : BaseViewModel<FinanceOrderState, FinanceOrderEvent>() {
    override val initialState get() = FinanceOrderState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: FinanceOrderEvent) {
        when (event) {
            FinanceOrderEvent.Refresh -> load()
        }
    }

    private fun load() {
        updateState { FinanceOrderState(RequestState.Loading, RequestState.Loading, RequestState.Loading, RequestState.Loading) }
        screenModelScope.launch { payments.financials(orderId).let { r -> updateState { it.copy(financials = r) } } }
        screenModelScope.launch { payments.charges(orderId).let { r -> updateState { it.copy(charges = r) } } }
        screenModelScope.launch { orders.appointment(orderId).let { r -> updateState { it.copy(appointment = r) } } }
        screenModelScope.launch { payments.invoice(orderId).let { r -> updateState { it.copy(invoice = r) } } }
    }
}

/** Read-only money view of an order for finance admins, who can't open the order itself. */
class FinanceOrderScreen(val orderId: Long) : Screen {
    override val key: ScreenKey get() = "finance-order-$orderId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<FinanceOrderViewModel> { parametersOf(orderId) }
        val s by vm.state.collectAsState()
        val retry = { vm.onEvent(FinanceOrderEvent.Refresh) }

        PageHeader(tr("Order #{0}", orderId), subtitle = tr("Money on this order. Finance can read it here but can't change the order."))
        Div(attrs = { classes("space-y-4", "max-w-3xl") }) {
            Section(s.financials, retry) { f -> BreakdownBlock(f) }
            ChargesList(s.charges, retry)
            Section(s.financials, retry) { f -> PaymentsAndRefunds(f) }
            AppointmentBlock(s.appointment, retry)
            InvoiceSection(s.invoice, retry)
        }
    }
}

@Composable
private fun <T> Section(state: RequestState<T>, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        is RequestState.Success -> content(state.data)
        is RequestState.Error -> ErrorPanel(state, retry)
        else -> LoadingSkeletons(1, "h-24")
    }
}

@Composable
private fun ChargesList(charges: RequestState<List<Charge>>, retry: () -> Unit) {
    Section(charges, retry) { list ->
        MoneyBlock(tr("Additional charges"), Icons.PLUS) {
            if (list.isEmpty()) Hint(tr("No additional charges on this order."))
            list.sortedByDescending { it.createdAt.orEmpty() }.forEach { c ->
                Div(attrs = { classes("py-3", "flex", "items-start", "justify-between", "gap-3") }) {
                    P(attrs = { classes("text-sm", "text-heading", "break-words", "min-w-0") }) { Text(c.reason) }
                    Div(attrs = { classes("flex", "flex-col", "items-end", "gap-1", "shrink-0") }) {
                        P(attrs = { classes("tnum", "font-semibold", "text-heading") }) { Text(formatMoney(c.amount, c.currency)) }
                        StatusPill(c.status.label, c.status.tone)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentsAndRefunds(f: OrderFinancials) {
    val navigator = LocalNavigator.currentOrThrow
    MoneyBlock(tr("Payments"), Icons.WALLET) {
        if (f.payments.isEmpty()) Hint(tr("No payments on this order yet."))
        Div(attrs = { classes("space-y-2") }) {
            f.payments.forEach { p -> PaymentRow(p) { navigator.push(PaymentDetailScreen(p.id)) } }
        }
    }
    if (f.refunds.isNotEmpty()) MoneyBlock(tr("Refunds"), Icons.UNDO) {
        Div(attrs = { classes("space-y-2") }) {
            f.refunds.forEach { r ->
                ListRow(r.reason, listOf(tr("Refund #{0}", r.id), dateOrNull(r.createdAt)), r.status.label, r.status.tone, formatMoney(r.amount, r.currency)) {
                    navigator.push(RefundDetailScreen(r.id))
                }
            }
        }
    }
}

@Composable
private fun AppointmentBlock(appointment: RequestState<Appointment>, retry: () -> Unit) {
    MoneyBlock(tr("Appointment"), Icons.CALENDAR) {
        when (appointment) {
            is RequestState.Success -> Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
                val a = appointment.data
                InfoRow(tr("Starts"), a.scheduledStart?.let { formatDateTime(it) } ?: tr("Not set"), Icons.CALENDAR)
                a.branchName?.let { InfoRow(tr("Branch"), it, Icons.MAP_PIN) }
            }
            is RequestState.Error ->
                if (appointment.apiCode == "APPOINTMENT_NOT_FOUND") Hint(tr("No appointment was set on this order.")) else ErrorPanel(appointment, retry)
            else -> LoadingSkeletons(1, "h-16")
        }
    }
}

@Composable
private fun InvoiceSection(invoice: RequestState<Invoice>, retry: () -> Unit) {
    MoneyBlock(tr("Invoice"), Icons.RECEIPT) {
        when (invoice) {
            is RequestState.Success -> InvoiceView(invoice.data)
            is RequestState.Error ->
                if (invoice.apiCode == "INVOICE_NOT_FOUND") Hint(tr("Issued when the order completes.")) else ErrorPanel(invoice, retry)
            else -> LoadingSkeletons(1, "h-16")
        }
    }
}
