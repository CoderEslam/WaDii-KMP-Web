package com.wadii.features.admin.finance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.PaymentMethod
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.ref
import com.wadii.features.admin.common.settle
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.ui.parseIntOrNull
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

data class SettleForm(
    val entry: LedgerEntry,
    val method: PaymentMethod,
    val reference: String = "",
    val note: String = "",
    val error: String? = null,
    val saving: Boolean = false
)

data class AdjustmentForm(
    val payerUserId: String = "",
    val providerId: String = "",
    val amount: String = "",
    val note: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class AdminLedgerState(
    val type: LedgerType? = null,
    val status: LedgerStatus? = null,
    val providerId: String = "",
    val entries: Paged<LedgerEntry> = Paged(),
    val settle: SettleForm? = null,
    val waive: Prompt<Unit>? = null,
    val adjustment: AdjustmentForm? = null
)

sealed interface AdminLedgerEvent {
    data class TypeChanged(val type: LedgerType?) : AdminLedgerEvent
    data class StatusChanged(val status: LedgerStatus?) : AdminLedgerEvent
    data class ProviderChanged(val value: String) : AdminLedgerEvent
    data object Search : AdminLedgerEvent
    data object ClearFilters : AdminLedgerEvent
    data object Refresh : AdminLedgerEvent
    data object More : AdminLedgerEvent
    data class OpenSettle(val entry: LedgerEntry) : AdminLedgerEvent
    data class SettleChanged(val form: SettleForm) : AdminLedgerEvent
    data object SaveSettle : AdminLedgerEvent
    data class OpenWaive(val entry: LedgerEntry) : AdminLedgerEvent
    data class WaiveText(val text: String) : AdminLedgerEvent
    data object SaveWaive : AdminLedgerEvent
    data object OpenAdjustment : AdminLedgerEvent
    data class AdjustmentChanged(val form: AdjustmentForm) : AdminLedgerEvent
    data object SaveAdjustment : AdminLedgerEvent
    data object Close : AdminLedgerEvent
}

class AdminLedgerViewModel(private val repo: AdminRepository) : BaseViewModel<AdminLedgerState, AdminLedgerEvent>() {
    override val initialState: AdminLedgerState get() = AdminLedgerState()
    override val state: StateFlow<AdminLedgerState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminLedgerEvent) {
        when (event) {
            is AdminLedgerEvent.TypeChanged -> { _state.value = _state.value.copy(type = event.type); load(reset = true) }
            is AdminLedgerEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            is AdminLedgerEvent.ProviderChanged -> updateState { it.copy(providerId = event.value) }
            AdminLedgerEvent.Search, AdminLedgerEvent.Refresh -> load(reset = true)
            AdminLedgerEvent.ClearFilters -> { _state.value = _state.value.copy(type = null, status = null, providerId = ""); load(reset = true) }
            AdminLedgerEvent.More -> load(reset = false)
            is AdminLedgerEvent.OpenSettle -> updateState { it.copy(settle = SettleForm(event.entry, event.entry.method?.takeIf { m -> m != PaymentMethod.UNKNOWN } ?: PaymentMethod.CASH, event.entry.reference.orEmpty())) }
            is AdminLedgerEvent.SettleChanged -> updateState { it.copy(settle = event.form) }
            AdminLedgerEvent.SaveSettle -> saveSettle()
            is AdminLedgerEvent.OpenWaive -> updateState { it.copy(waive = Prompt(Unit, event.entry.id, ref(event.entry.id))) }
            is AdminLedgerEvent.WaiveText -> updateState { s -> s.copy(waive = s.waive?.copy(text = event.text, error = null)) }
            AdminLedgerEvent.SaveWaive -> saveWaive()
            AdminLedgerEvent.OpenAdjustment -> updateState { it.copy(adjustment = AdjustmentForm()) }
            is AdminLedgerEvent.AdjustmentChanged -> updateState { it.copy(adjustment = event.form) }
            AdminLedgerEvent.SaveAdjustment -> saveAdjustment()
            AdminLedgerEvent.Close -> updateState { it.copy(settle = null, waive = null, adjustment = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.entries.loading || s.entries.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.entries
        _state.value = s.copy(entries = current.startLoading())
        val r = repo.ledger(s.type?.name, s.status?.name, parseIntOrNull(s.providerId)?.toLong(), current.nextPage)
        if (g == generation) _state.value = _state.value.copy(entries = current.after(r))
    }

    private fun saveSettle() {
        val f = _state.value.settle ?: return
        screenModelScope.launch {
            _state.value = _state.value.copy(settle = f.copy(saving = true, error = null))
            val err = repo.settle(f.entry.id, f.method, f.reference.trim(), f.note.trim()).settle(tr("Entry settled"))
            if (err == null) { _state.value = _state.value.copy(settle = null); load(reset = true) }
            else _state.value = _state.value.copy(settle = f.copy(saving = false, error = dialogMessage(err)))
        }
    }

    private fun saveWaive() {
        val p = _state.value.waive ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(waive = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(waive = p.copy(busy = true))
            val err = repo.waive(p.id, p.text.trim()).settle(tr("Entry waived"))
            if (err == null) { _state.value = _state.value.copy(waive = null); load(reset = true) }
            else _state.value = _state.value.copy(waive = p.copy(busy = false, error = dialogMessage(err)))
        }
    }

    private fun saveAdjustment() {
        val f = _state.value.adjustment ?: return
        val payer = parseIntOrNull(f.payerUserId)?.toLong()
        val provider = parseIntOrNull(f.providerId)?.toLong()
        val amount = f.amount.trim().replace(",", "").toDoubleOrNull()
        val errors = buildMap {
            if (payer == null || payer <= 0) put("payerUserId", tr("Enter the payer's user ID."))
            if (f.providerId.isNotBlank() && (provider == null || provider <= 0)) put("providerId", tr("Enter a provider ID or leave it empty."))
            if (amount == null || amount == 0.0 || hasMoreThanTwoDecimals(amount)) put("amount", tr("Enter a non-zero amount with at most 2 decimals."))
            reasonError(f.note)?.let { put("note", it) }
        }
        if (errors.isNotEmpty()) { updateState { it.copy(adjustment = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(adjustment = f.copy(saving = true, errors = emptyMap()))
            val err = repo.adjust(payer!!, provider, amount!!, f.note.trim()).settle(tr("Adjustment added"))
            if (err == null) { _state.value = _state.value.copy(adjustment = null); load(reset = true) }
            else _state.value = _state.value.copy(adjustment = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }
}

/** The fees ledger (API_V1 §14 Ledger): settle, waive and adjust. Finance role. */
class AdminLedgerScreen : Screen {
    override val key: ScreenKey get() = "AdminLedgerScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.FINANCE_ADMIN)) { NeedRole(tr("Ledger"), AdminRole.FINANCE_ADMIN); return }
        val vm = koinScreenModel<AdminLedgerViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Ledger"), subtitle = tr("Fees owed to WaDii. \"Reported paid\" is what the payer told us; settle an entry only once the money arrived."),
            actions = { PrimaryButton(tr("New adjustment"), icon = Icons.PLUS) { vm.onEvent(AdminLedgerEvent.OpenAdjustment) } }) {
            FilterBar(onSubmit = { vm.onEvent(AdminLedgerEvent.Search) }) {
                SelectField(tr("Type"), state.type?.name.orEmpty(), LedgerType.entries.filter { it != LedgerType.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminLedgerEvent.TypeChanged(it.ifBlank { null }?.let { v -> wireEnum(v, LedgerType.UNKNOWN) })) }, emptyLabel = tr("Any type"))
                SelectField(tr("Status"), state.status?.name.orEmpty(), LedgerStatus.entries.filter { it != LedgerStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminLedgerEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, LedgerStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
                NumberField(tr("Provider ID"), state.providerId, { vm.onEvent(AdminLedgerEvent.ProviderChanged(it)) }, integer = true)
                SearchButton()
            }
            PagedView(state.entries, onRetry = { vm.onEvent(AdminLedgerEvent.Refresh) }, onMore = { vm.onEvent(AdminLedgerEvent.More) },
                empty = { NoRows(tr("No ledger entries match"), tr("Change or clear the filters."), onClear = { vm.onEvent(AdminLedgerEvent.ClearFilters) }) }
            ) { rows ->
                Muted(tr("{0} entries", state.entries.totalItems))
                AdminTable(listOf(Col(tr("Entry")), Col(tr("Type")), Col(tr("Status")), Col(tr("Amount"), numeric = true), Col(tr("Payer")), Col(tr("Provider")),
                    Col(tr("For")), Col(tr("Rule")), Col(tr("Due")), Col(tr("Payment")), Col(tr("Created")), Col(tr("Actions"))), tr("Ledger")) {
                    rows.forEach { e -> LedgerRow(e, vm::onEvent) }
                }
            }
        }

        state.settle?.let { f ->
            Dialog(tr("Settle entry {0}", ref(f.entry.id)), onClose = { vm.onEvent(AdminLedgerEvent.Close) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminLedgerEvent.Close) }
                Btn(tr("Settle entry"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminLedgerEvent.SaveSettle) }
            }) {
                KeyValues(listOf(tr("Amount") to formatMoney(f.entry.amount, f.entry.currency), tr("Type") to f.entry.type.label, tr("Rule") to f.entry.ruleDescription))
                Muted(tr("Settle only after WaDii received the money. This can't be undone."))
                f.error?.let { AlertBox(it, Tone.BAD) }
                SelectField(tr("Method"), f.method.name, PaymentMethod.selectable.map { it.name to it.label },
                    { vm.onEvent(AdminLedgerEvent.SettleChanged(f.copy(method = wireEnum(it, PaymentMethod.CASH)))) }, required = true)
                TextField(tr("Reference"), f.reference, { vm.onEvent(AdminLedgerEvent.SettleChanged(f.copy(reference = it))) }, maxLength = 120,
                    hint = tr("Optional. Transfer number, receipt number or wallet transaction."))
                TextAreaField(tr("Note"), f.note, { vm.onEvent(AdminLedgerEvent.SettleChanged(f.copy(note = it))) }, rows = 2, maxLength = 1000)
            }
        }

        state.waive?.let { p ->
            ReasonDialog(tr("Waive entry {0}?", p.subject), tr("The payer no longer owes this amount. This can't be undone."),
                tr("Note"), tr("Waive entry"), p.text, p.error, p.busy, danger = true,
                onText = { vm.onEvent(AdminLedgerEvent.WaiveText(it)) }, onConfirm = { vm.onEvent(AdminLedgerEvent.SaveWaive) },
                onCancel = { vm.onEvent(AdminLedgerEvent.Close) })
        }

        state.adjustment?.let { f ->
            Dialog(tr("New adjustment"), onClose = { vm.onEvent(AdminLedgerEvent.Close) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminLedgerEvent.Close) }
                Btn(tr("Add adjustment"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminLedgerEvent.SaveAdjustment) }
            }) {
                f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
                Div(attrs = { cls("grid-2") }) {
                    NumberField(tr("Payer user ID"), f.payerUserId, { vm.onEvent(AdminLedgerEvent.AdjustmentChanged(f.copy(payerUserId = it, errors = f.errors - "payerUserId"))) },
                        error = f.errors["payerUserId"], integer = true, required = true)
                    NumberField(tr("Provider ID"), f.providerId, { vm.onEvent(AdminLedgerEvent.AdjustmentChanged(f.copy(providerId = it, errors = f.errors - "providerId"))) },
                        error = f.errors["providerId"], integer = true, hint = tr("Optional. Set it when the adjustment belongs to a provider's balance."))
                }
                TextField(tr("Amount (EGP)"), f.amount, { v -> vm.onEvent(AdminLedgerEvent.AdjustmentChanged(f.copy(amount = v.filter { it.isDigit() || it == '.' || it == '-' }, errors = f.errors - "amount"))) },
                    error = f.errors["amount"], required = true, inputMode = "decimal",
                    hint = tr("Positive adds to what the payer owes. Negative (for example -50) is a credit that reduces it."))
                TextAreaField(tr("Note"), f.note, { vm.onEvent(AdminLedgerEvent.AdjustmentChanged(f.copy(note = it, errors = f.errors - "note"))) },
                    error = f.errors["note"], required = true, rows = 3, maxLength = 1000)
            }
        }
    }
}

@Composable
private fun LedgerRow(e: LedgerEntry, onEvent: (AdminLedgerEvent) -> Unit) {
    Tr {
        TextCell(ref(e.id), muted = true)
        TextCell(e.type.label)
        Td { Tag(e.status.label, e.status.tone) }
        NumCell(formatMoney(e.amount, e.currency))
        TextCell(ref(e.payerUserId))
        TextCell(e.providerId?.let { ref(it) })
        TextCell(listOfNotNull(
            e.orderId?.let { tr("Order {0}", ref(it)) },
            e.requestId?.takeIf { e.orderId == null }?.let { tr("Request {0}", ref(it)) },
            e.listingId?.let { tr("Listing {0}", ref(it)) }
        ).joinToString(", "))
        TextCell(e.ruleDescription ?: e.note)
        TextCell(formatDate(e.dueDate))
        Td {
            val paid = listOfNotNull(e.method?.label, e.reference).joinToString(", ")
            if (paid.isBlank()) Text("—") else Text(paid)
            e.reportedAt?.let { Div(attrs = { cls("tiny", "muted") }) { Text(tr("Reported {0}", formatDateTime(it))) } }
            e.settledAt?.let { Div(attrs = { cls("tiny", "muted") }) { Text(tr("Settled {0}", formatDateTime(it))) } }
        }
        TextCell(formatDate(e.createdAt), muted = true)
        ActionsCell {
            if (e.status == LedgerStatus.DUE || e.status == LedgerStatus.REPORTED_PAID) {
                Btn(tr("Settle"), BtnKind.SECONDARY, small = true) { onEvent(AdminLedgerEvent.OpenSettle(e)) }
                Btn(tr("Waive"), BtnKind.QUIET, small = true) { onEvent(AdminLedgerEvent.OpenWaive(e)) }
            } else Muted("—")
        }
    }
}
