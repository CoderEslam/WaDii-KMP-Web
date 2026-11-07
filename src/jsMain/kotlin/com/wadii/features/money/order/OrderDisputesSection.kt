package com.wadii.features.money.order

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.features.money.components.*
import com.wadii.features.money.disputes.DisputeDetailScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.compose.koinInject

/**
 * Disputes of one order. The backend has no per-order list, so this reads the caller's list (`/disputes/mine`, or
 * `/admin/disputes` with every status for admins) and keeps this order's rows.
 */
class OrderDisputesModel(
    private val orderId: Long,
    private val side: MoneySide,
    private val disputes: DisputesRepository,
    private val payments: PaymentsRepository,
    scope: CoroutineScope,
    onChanged: () -> Unit
) : SectionModel(scope, onChanged) {
    var list by mutableStateOf<RequestState<List<Dispute>>>(RequestState.Idle)
        private set
    var orderPayments by mutableStateOf<List<Payment>>(emptyList())
        private set

    fun load() { scope.launch { reload() } }

    override suspend fun reload() {
        if (list !is RequestState.Success) list = RequestState.Loading
        val page = if (side == MoneySide.ADMIN) disputes.adminList(DisputeStatus.filters.toSet(), 0, 100) else disputes.mine(0, 100)
        list = page.map { p -> p.items.filter { it.orderId == orderId }.sortedByDescending { it.createdAt.orEmpty() } }
        if (side == MoneySide.CUSTOMER || side == MoneySide.PROVIDER) {
            (payments.financials(orderId) as? RequestState.Success)?.let { orderPayments = it.data.payments }
        }
    }

    fun open(draft: DisputeDraft, done: (Boolean) -> Unit) =
        mutate(tr("Dispute opened. WaDii support will review it."), { disputes.open(orderId, draft) }, done)
}

/** Disputes of one order: list, open new (owner: money feature). */
@Composable
fun OrderDisputesSection(order: OrderRef, onOrderChanged: () -> Unit) {
    val side = MoneySide.of(order)
    if (side == MoneySide.NONE) return
    // Disputes need an assigned provider (server: ORDER_INVALID_STATE otherwise).
    if (order.acceptedProviderId == null && order.acceptedResponseId == null) return
    val navigator = LocalNavigator.currentOrThrow
    val disputes = koinInject<DisputesRepository>()
    val payments = koinInject<PaymentsRepository>()
    val scope = rememberCoroutineScope()
    val changed by rememberUpdatedState(onOrderChanged)
    val model = remember(order.id) { OrderDisputesModel(order.id, side, disputes, payments, scope) { changed() } }
    LaunchedEffect(order.id, order.status) { model.load() }
    var formOpen by remember { mutableStateOf(false) }
    val party = side == MoneySide.CUSTOMER || side == MoneySide.PROVIDER

    MoneyBlock(tr("Disputes"), Icons.SCALE, trailing = if (party) {
        { SecondaryButton(tr("Open a dispute"), icon = Icons.FLAG, disabled = model.busy) { formOpen = true } }
    } else null) {
        StateView(model.list, onRetry = { model.load() }, skeleton = { LoadingSkeletons(1, "h-16") }) { list ->
            if (list.isEmpty()) {
                Hint(if (party) tr("No disputes. If something went wrong and you can't solve it in the chat, open one and WaDii support steps in.")
                else tr("No disputes on this order."))
            } else Div(attrs = { classes("space-y-2") }) {
                list.forEach { d ->
                    ListRow(
                        title = tr("{0} dispute · {1}", d.type.label, d.reason),
                        meta = listOf("#${d.id}", dateOrNull(d.createdAt), d.outcome?.label),
                        pillLabel = d.status.label, pillTone = d.status.tone
                    ) { navigator.push(DisputeDetailScreen(d.id)) }
                }
            }
        }
    }
    OpenDisputeDialog(
        open = formOpen, payments = model.orderPayments, busy = model.busy,
        onSubmit = { draft -> model.open(draft) { ok -> if (ok) formOpen = false } },
        onDismiss = { formOpen = false }
    )
}
