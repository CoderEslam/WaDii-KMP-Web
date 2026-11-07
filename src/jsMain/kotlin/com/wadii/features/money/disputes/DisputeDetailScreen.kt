package com.wadii.features.money.disputes

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Session
import com.wadii.domain.money.*
import com.wadii.features.money.components.*
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.core.network.map
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.ChatRepository
import com.wadii.features.orders.orderScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

data class DisputeDetailState(
    val dispute: RequestState<Dispute> = RequestState.Idle,
    /** Payment proofs of the order, to reference as evidence. */
    val proofs: List<PaymentProof> = emptyList(),
    /** The order's chat, to reference a message as evidence. Stays null for those who can't read chats. */
    val messages: RequestState<List<ChatMessage>>? = null,
    val busy: Boolean = false
)

sealed interface DisputeDetailEvent {
    data object Refresh : DisputeDetailEvent
    data object LoadMessages : DisputeDetailEvent
    data class AddEvidence(val draft: EvidenceDraft, val done: (Boolean) -> Unit) : DisputeDetailEvent
    data object Cancel : DisputeDetailEvent
    data class SetStatus(val status: DisputeStatus, val note: String?, val done: (Boolean) -> Unit) : DisputeDetailEvent
    data class Resolve(val outcome: DisputeOutcome, val resolution: String, val refundAmount: Double?, val done: (Boolean) -> Unit) : DisputeDetailEvent
    data class Reject(val resolution: String) : DisputeDetailEvent
}

private const val MESSAGE_CHOICES = 100

class DisputeDetailViewModel(
    private val disputeId: Long,
    private val repo: DisputesRepository,
    private val payments: PaymentsRepository,
    private val chat: ChatRepository
) : BaseViewModel<DisputeDetailState, DisputeDetailEvent>() {
    override val initialState get() = DisputeDetailState()
    override val state: StateFlow<DisputeDetailState> = _state.asStateFlow()

    init { screenModelScope.launch { reload() } }

    override fun onEvent(event: DisputeDetailEvent) {
        when (event) {
            DisputeDetailEvent.Refresh -> screenModelScope.launch { reload() }
            DisputeDetailEvent.LoadMessages -> loadMessages()
            is DisputeDetailEvent.AddEvidence -> mutate(tr("Evidence added"), event.done) { repo.addEvidence(disputeId, event.draft) }
            DisputeDetailEvent.Cancel -> mutate(tr("Dispute canceled")) { repo.cancel(disputeId) }
            is DisputeDetailEvent.SetStatus -> mutate(tr("Dispute updated"), event.done) { repo.adminSetStatus(disputeId, event.status, event.note) }
            is DisputeDetailEvent.Resolve -> mutate(tr("Dispute resolved"), event.done) { repo.adminResolve(disputeId, event.outcome, event.resolution, event.refundAmount) }
            is DisputeDetailEvent.Reject -> mutate(tr("Dispute rejected")) { repo.adminReject(disputeId, event.resolution) }
        }
    }

    private fun loadMessages() {
        // The same rule decides both: finance-only admins can't open the order or read its chat.
        if (!PermissionManager.canOpenOrders() || _state.value.messages is RequestState.Success) return
        val orderId = (_state.value.dispute as? RequestState.Success)?.data?.orderId ?: return
        _state.update { it.copy(messages = RequestState.Loading) }
        screenModelScope.launch {
            val r: RequestState<List<ChatMessage>> = when (val c = chat.forOrder(orderId)) {
                is RequestState.Success -> chat.messages(c.data.id, 0, MESSAGE_CHOICES).map { p -> p.items }
                is RequestState.Error -> c
                else -> RequestState.Idle
            }
            _state.update { it.copy(messages = r) }
        }
    }

    private suspend fun reload() {
        if (_state.value.dispute !is RequestState.Success) _state.update { it.copy(dispute = RequestState.Loading) }
        val r = repo.dispute(disputeId)
        _state.update { it.copy(dispute = r) }
        val orderId = (r as? RequestState.Success)?.data?.orderId ?: return
        if (_state.value.proofs.isEmpty()) {
            val proofs = (payments.financials(orderId) as? RequestState.Success)?.data?.payments.orEmpty().flatMap { it.proofs }
            _state.update { it.copy(proofs = proofs) }
        }
    }

    private fun mutate(success: String, done: (Boolean) -> Unit = {}, call: suspend () -> RequestState<*>) {
        if (_state.value.busy) return
        screenModelScope.launch {
            _state.update { it.copy(busy = true) }
            val ok = call().settle(success) { reload() }
            _state.update { it.copy(busy = false) }
            done(ok)
        }
    }
}

class DisputeDetailScreen(val disputeId: Long) : Screen {
    override val key: ScreenKey = "DisputeDetail-$disputeId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<DisputeDetailViewModel> { parametersOf(disputeId) }
        val s by vm.state.collectAsState()
        var evidenceOpen by remember { mutableStateOf(false) }
        var cancelOpen by remember { mutableStateOf(false) }

        PageHeader(tr("Dispute #{0}", disputeId), trailing = { GhostButton(tr("Back"), icon = Icons.ARROW_LEFT) { navigator.pop() } })
        StateView(s.dispute, onRetry = { vm.onEvent(DisputeDetailEvent.Refresh) }) { d ->
            val me = Session.user?.id
            val canHandle = PermissionManager.can(if (d.type.isFinance) Permission.HANDLE_FINANCE_DISPUTES else Permission.HANDLE_SUPPORT_DISPUTES)
            Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-4") }) {
                Div(attrs = { classes("lg:col-span-2", "space-y-4") }) {
                    Card("p-4 md:p-5") {
                        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3", "mb-3") }) {
                            Div(attrs = { classes("min-w-0") }) {
                                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(tr("{0} dispute", d.type.label)) }
                                H2(attrs = { classes("text-lg", "text-heading", "break-words") }) { Text(d.reason) }
                            }
                            StatusPill(d.status.label, d.status.tone)
                        }
                        d.description?.takeIf { it.isNotBlank() }?.let { P(attrs = { classes("text-sm", "text-body", "whitespace-pre-line") }) { Text(it) } }
                        if (d.status.isOpen) Div(attrs = { classes("mt-3") }) {
                            Hint(if (d.type.isFinance) tr("The WaDii finance team handles this dispute.") else tr("WaDii support handles this dispute."))
                        }
                    }

                    if (d.outcome != null || d.resolution != null) {
                        Card("p-4 md:p-5") {
                            SectionTitle(tr("Decision"), Icons.SCALE)
                            d.outcome?.let { KeyValue(tr("Outcome"), it.label, strong = true) }
                            d.resolution?.let { P(attrs = { classes("text-sm", "text-body", "mt-2", "whitespace-pre-line") }) { Text(it) } }
                        }
                    }

                    Card("p-4 md:p-5") {
                        SectionTitle(tr("Evidence"), Icons.FILE, trailing = if (d.status.isOpen) {
                            { SecondaryButton(tr("Add evidence"), icon = Icons.PLUS, disabled = s.busy) { evidenceOpen = true; vm.onEvent(DisputeDetailEvent.LoadMessages) } }
                        } else null)
                        if (d.evidence.isEmpty()) Hint(if (d.status.isOpen) tr("No evidence yet. Screenshots, photos, documents or a written statement help support decide.") else tr("No evidence was added."))
                        else Div(attrs = { classes("space-y-3") }) {
                            d.evidence.forEach { e -> EvidenceItem(e, d, me) }
                        }
                    }

                    if (canHandle && d.status.isOpen) AdminActions(d, s.busy, vm)
                }

                Div(attrs = { classes("space-y-4") }) {
                    Card("p-4") {
                        SectionTitle(tr("Details"), Icons.INFO)
                        KeyValue(tr("Order"), "#${d.orderId}")
                        d.paymentId?.let { KeyValue(tr("Payment"), "#$it") }
                        KeyValue(tr("Opened"), dateOrNull(d.createdAt) ?: "-")
                        d.updatedAt?.let { KeyValue(tr("Last update"), dateOrNull(it).orEmpty()) }
                        d.resolvedAt?.let { KeyValue(tr("Closed"), dateOrNull(it).orEmpty()) }
                        KeyValue(tr("Opened by"), if (d.openedBy == me) tr("You") else if (d.openedBy == d.customerId) tr("Customer") else tr("Provider"))
                        Div(attrs = { classes("mt-3", "flex", "flex-col", "gap-2") }) {
                            SecondaryButton(tr("Open order"), icon = Icons.PACKAGE, fullWidth = true) { navigator.push(orderScreen(d.orderId)) }
                            d.paymentId?.let { id -> GhostButton(tr("Open payment"), icon = Icons.WALLET, fullWidth = true) { navigator.push(PaymentDetailScreen(id)) } }
                            if (d.status == DisputeStatus.OPEN && me != null && d.openedBy == me) {
                                DangerButton(tr("Cancel dispute"), fullWidth = true, disabled = s.busy) { cancelOpen = true }
                            }
                        }
                    }
                }
            }

            AddEvidenceDialog(
                open = evidenceOpen, proofs = s.proofs, messages = s.messages, busy = s.busy,
                onSubmit = { draft -> vm.onEvent(DisputeDetailEvent.AddEvidence(draft) { ok -> if (ok) evidenceOpen = false }) },
                onDismiss = { evidenceOpen = false }
            )
            ConfirmDialog(
                open = cancelOpen, title = tr("Cancel this dispute?"),
                body = if (d.paymentId != null) tr("Support stops reviewing it and the payment goes back to its previous status.") else tr("Support stops reviewing it."),
                confirmLabel = tr("Cancel dispute"), danger = true,
                onConfirm = { cancelOpen = false; vm.onEvent(DisputeDetailEvent.Cancel) }, onDismiss = { cancelOpen = false }
            )
        }
    }
}

@Composable
private fun EvidenceItem(e: DisputeEvidence, d: Dispute, me: Long?) {
    Div(attrs = { classes("border", "border-default", "rounded-neu-base", "p-3", "space-y-2") }) {
        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2") }) {
            Span(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(e.kind.label) }
            Span(attrs = { classes("text-xs", "text-body-subtle") }) {
                val who = when (e.submittedBy) { me -> tr("You"); d.customerId -> tr("Customer"); else -> tr("Provider or WaDii") }
                Text("$who · ${dateOrNull(e.createdAt).orEmpty()}")
            }
        }
        if (e.hasFile) PrivateFile(e.filePath, e.contentType, tr("Evidence #{0}", e.id), "w-full max-h-72 object-contain rounded-neu-default")
        e.paymentProofId?.let { id ->
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Payment proof #{0}", id)) }
            PrivateFile("/payment-proofs/$id/file", null, tr("Payment proof #{0}", id), "w-full h-40 object-cover rounded-neu-default")
        }
        e.messageId?.let { P(attrs = { classes("text-sm", "text-body") }) { Text(tr("Chat message #{0} from this order's conversation", it)) } }
        e.note?.let { P(attrs = { classes("text-sm", "text-body", "whitespace-pre-line") }) { Text(it) } }
    }
}

@Composable
private fun AdminActions(d: Dispute, busy: Boolean, vm: DisputeDetailViewModel) {
    var statusOpen by remember { mutableStateOf(false) }
    var resolveOpen by remember { mutableStateOf(false) }
    var rejectOpen by remember { mutableStateOf(false) }
    Card("p-4 md:p-5") {
        SectionTitle(tr("Handle this dispute"), Icons.SHIELD)
        Hint(tr("The server re-checks your team and permissions on every action."))
        Div(attrs = { classes("mt-3", "flex", "flex-wrap", "gap-2") }) {
            SecondaryButton(tr("Change status"), icon = Icons.REFRESH, disabled = busy) { statusOpen = true }
            PrimaryButton(tr("Resolve"), icon = Icons.CHECK, loading = busy) { resolveOpen = true }
            DangerButton(tr("Reject"), disabled = busy) { rejectOpen = true }
        }
    }
    if (statusOpen) {
        var status by remember { mutableStateOf(DisputeStatus.adminSettable.firstOrNull { it != d.status } ?: DisputeStatus.UNDER_REVIEW) }
        var note by remember { mutableStateOf("") }
        Modal(open = true, title = tr("Change status"), variant = ModalVariant.Form, onDismiss = { if (!busy) statusOpen = false }, footer = {
            SecondaryButton(tr("Back"), disabled = busy) { statusOpen = false }
            PrimaryButton(tr("Save"), loading = busy) { vm.onEvent(DisputeDetailEvent.SetStatus(status, note) { ok -> if (ok) statusOpen = false }) }
        }) {
            SelectField(tr("Status"), DisputeStatus.adminSettable, status, { it.label }) { status = it }
            TextArea(tr("Note to both parties"), note, tr("Optional"), rows = 3) { note = it }
        }
    }
    if (resolveOpen) ResolveDialog(d, busy, vm) { resolveOpen = false }
    ReasonDialog(
        open = rejectOpen, title = tr("Reject this dispute?"),
        body = if (d.paymentId != null) tr("The claim is dismissed and the disputed payment goes back to rejected.") else tr("The claim is dismissed with no action."),
        fieldLabel = tr("Resolution (shown to both parties)"), confirmLabel = tr("Reject dispute"), required = true, danger = true,
        onConfirm = { rejectOpen = false; vm.onEvent(DisputeDetailEvent.Reject(it)) }, onDismiss = { rejectOpen = false }
    )
}

@Composable
private fun ResolveDialog(d: Dispute, busy: Boolean, vm: DisputeDetailViewModel, close: () -> Unit) {
    val finance = PermissionManager.can(Permission.HANDLE_FINANCE_DISPUTES)
    val outcomes = DisputeOutcome.choosable.filter { o ->
        (!o.isFinancial || finance) && (!o.needsPayment || d.paymentId != null)
    }
    var outcome by remember { mutableStateOf(outcomes.first()) }
    var resolution by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    Modal(open = true, title = tr("Resolve dispute"), variant = ModalVariant.Form, onDismiss = { if (!busy) close() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = close)
        PrimaryButton(tr("Resolve"), loading = busy) {
            val a = if (outcome == DisputeOutcome.REFUND_CUSTOMER) parseAmount(amount) else null
            errors = buildMap {
                if (resolution.isBlank()) put("resolution", tr("Explain the decision to both parties."))
                if (outcome == DisputeOutcome.REFUND_CUSTOMER && a == null) put("amount", tr("Enter the refund amount."))
            }
            if (errors.isEmpty()) vm.onEvent(DisputeDetailEvent.Resolve(outcome, resolution, a) { ok -> if (ok) close() })
        }
    }) {
        SelectField(tr("Outcome"), outcomes, outcome, { it.label }) { outcome = it; errors = errors - "amount" }
        when (outcome) {
            DisputeOutcome.PAYMENT_CONFIRMED -> Alert(AlertVariant.Warning, tr("The disputed payment becomes confirmed as if the provider confirmed it. Only choose this if the transfer is proven."))
            DisputeOutcome.PAYMENT_REJECTED -> Hint(tr("The disputed payment becomes rejected; the customer can pay again."))
            DisputeOutcome.REFUND_CUSTOMER -> {
                Hint(tr("Creates an approved refund on the order's confirmed payment. The provider or finance then marks it as sent."))
                InputField(tr("Refund amount"), amount, "0.00", type = "number", required = true, error = errors["amount"]) { amount = it; errors = errors - "amount" }
            }
            else -> {}
        }
        if (!finance) Hint(tr("Payment and refund outcomes need a finance admin."))
        TextArea(tr("Resolution"), resolution, tr("Shown to both parties"), rows = 4, required = true, error = errors["resolution"]) { resolution = it; errors = errors - "resolution" }
    }
}
