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
import com.wadii.core.formatMoney
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.todayDate
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminSubscription
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.SubscriptionStatus
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.ref
import com.wadii.features.admin.common.settle
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Segmented
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.parseIntOrNull
import com.wadii.ui.parseMoney
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Tr

data class PaymentForm(
    val row: AdminSubscription,
    val amount: String,
    val paidOn: String = todayDate(),
    val method: PaymentMethod = PaymentMethod.CASH,
    val reference: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class ExemptionForm(
    val row: AdminSubscription,
    val byMonths: Boolean = true,
    val months: String = "1",
    val until: String = "",
    val reason: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class AdminSubscriptionsState(
    val status: SubscriptionStatus? = null,
    val rows: Paged<AdminSubscription> = Paged(),
    val payment: PaymentForm? = null,
    val exemption: ExemptionForm? = null
)

sealed interface AdminSubscriptionsEvent {
    data class StatusChanged(val status: SubscriptionStatus?) : AdminSubscriptionsEvent
    data object Refresh : AdminSubscriptionsEvent
    data object More : AdminSubscriptionsEvent
    data class OpenPayment(val row: AdminSubscription) : AdminSubscriptionsEvent
    data class PaymentChanged(val form: PaymentForm) : AdminSubscriptionsEvent
    data object SavePayment : AdminSubscriptionsEvent
    data class OpenExemption(val row: AdminSubscription) : AdminSubscriptionsEvent
    data class ExemptionChanged(val form: ExemptionForm) : AdminSubscriptionsEvent
    data object SaveExemption : AdminSubscriptionsEvent
    data object Close : AdminSubscriptionsEvent
}

class AdminSubscriptionsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminSubscriptionsState, AdminSubscriptionsEvent>() {
    override val initialState: AdminSubscriptionsState get() = AdminSubscriptionsState()
    override val state: StateFlow<AdminSubscriptionsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminSubscriptionsEvent) {
        when (event) {
            is AdminSubscriptionsEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminSubscriptionsEvent.Refresh -> load(reset = true)
            AdminSubscriptionsEvent.More -> load(reset = false)
            is AdminSubscriptionsEvent.OpenPayment -> updateState {
                it.copy(payment = PaymentForm(event.row, event.row.subscription.monthlyPrice.takeIf { p -> p > 0 }?.let { p -> com.wadii.ui.moneyInput(p) }.orEmpty()))
            }
            is AdminSubscriptionsEvent.PaymentChanged -> updateState { it.copy(payment = event.form) }
            AdminSubscriptionsEvent.SavePayment -> savePayment()
            is AdminSubscriptionsEvent.OpenExemption -> updateState { it.copy(exemption = ExemptionForm(event.row)) }
            is AdminSubscriptionsEvent.ExemptionChanged -> updateState { it.copy(exemption = event.form) }
            AdminSubscriptionsEvent.SaveExemption -> saveExemption()
            AdminSubscriptionsEvent.Close -> updateState { it.copy(payment = null, exemption = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.rows.loading || s.rows.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.rows
        _state.value = s.copy(rows = current.startLoading())
        val r = repo.subscriptions(s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(rows = current.after(r))
    }

    private fun savePayment() {
        val f = _state.value.payment ?: return
        val amount = parseMoney(f.amount)
        val errors = buildMap {
            if (amount == null || amount <= 0 || hasMoreThanTwoDecimals(amount)) put("amount", tr("Enter an amount above 0 with at most 2 decimals."))
            if (f.paidOn.isBlank()) put("paidOn", tr("Pick the day the payment was made."))
            else if (f.paidOn > todayDate()) put("paidOn", tr("The payment date can't be in the future."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(payment = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(payment = f.copy(saving = true, errors = emptyMap()))
            val err = repo.recordPayment(f.row.providerId, amount!!, f.paidOn, f.method, f.reference.trim()).settle(tr("Payment recorded"))
            if (err == null) { _state.value = _state.value.copy(payment = null); load(reset = true) }
            else _state.value = _state.value.copy(payment = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }

    private fun saveExemption() {
        val f = _state.value.exemption ?: return
        val months = if (f.byMonths) parseIntOrNull(f.months) else null
        val errors = buildMap {
            if (f.byMonths && (months == null || months !in 1..24)) put("months", tr("Enter 1 to 24 months."))
            if (!f.byMonths && (f.until.isBlank() || f.until <= todayDate())) put("until", tr("Pick a date after today."))
            reasonError(f.reason)?.let { put("reason", it) }
        }
        if (errors.isNotEmpty()) { updateState { it.copy(exemption = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(exemption = f.copy(saving = true, errors = emptyMap()))
            val err = repo.exempt(f.row.providerId, months, if (f.byMonths) null else f.until, f.reason.trim()).settle(tr("Exemption granted"))
            if (err == null) { _state.value = _state.value.copy(exemption = null); load(reset = true) }
            else _state.value = _state.value.copy(exemption = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }
}

/** Provider subscriptions (API_V1 §14 Subscriptions): record a payment received or grant an exemption. Finance role. */
class AdminSubscriptionsScreen : Screen {
    override val key: ScreenKey get() = "AdminSubscriptionsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.FINANCE_ADMIN)) { NeedRole(tr("Subscriptions"), AdminRole.FINANCE_ADMIN); return }
        val vm = koinScreenModel<AdminSubscriptionsViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Subscriptions"), subtitle = tr("Monthly provider subscriptions. Record a payment once you received it; exempt a provider for a period with a reason.")) {
            FilterBar {
                SelectField(tr("Status"), state.status?.name.orEmpty(), SubscriptionStatus.entries.filter { it != SubscriptionStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminSubscriptionsEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, SubscriptionStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
            }
            PagedView(state.rows, onRetry = { vm.onEvent(AdminSubscriptionsEvent.Refresh) }, onMore = { vm.onEvent(AdminSubscriptionsEvent.More) },
                empty = { NoRows(tr("No subscriptions here"), tr("Nothing matches this status."), onClear = { vm.onEvent(AdminSubscriptionsEvent.StatusChanged(null)) }) }
            ) { rows ->
                Muted(tr("{0} providers", state.rows.totalItems))
                AdminTable(listOf(Col(tr("Provider")), Col(tr("Business")), Col(tr("Status")), Col(tr("Monthly price"), numeric = true), Col(tr("Next due")),
                    Col(tr("Grace ends")), Col(tr("Exempt until")), Col(tr("Last paid")), Col(tr("Actions"))), tr("Subscriptions")) {
                    rows.forEach { r ->
                        val s = r.subscription
                        Tr {
                            TextCell(ref(r.providerId), muted = true)
                            TextCell(r.businessName)
                            Td { Tag(s.status.label, s.status.tone) }
                            NumCell(formatMoney(s.monthlyPrice))
                            TextCell(formatDate(s.nextDueDate))
                            TextCell(formatDate(s.graceEndsOn))
                            TextCell(formatDate(s.exemptUntil))
                            TextCell(formatDate(s.lastPaidAt), muted = true)
                            ActionsCell {
                                Btn(tr("Record payment"), BtnKind.SECONDARY, small = true) { vm.onEvent(AdminSubscriptionsEvent.OpenPayment(r)) }
                                Btn(tr("Exempt"), BtnKind.QUIET, small = true) { vm.onEvent(AdminSubscriptionsEvent.OpenExemption(r)) }
                            }
                        }
                    }
                }
            }
        }

        state.payment?.let { f -> PaymentDialog(f, vm::onEvent) }
        state.exemption?.let { f -> ExemptionDialog(f, vm::onEvent) }
    }
}

@Composable
private fun PaymentDialog(f: PaymentForm, onEvent: (AdminSubscriptionsEvent) -> Unit) {
    Dialog(tr("Record payment from {0}", f.row.businessName), onClose = { onEvent(AdminSubscriptionsEvent.Close) }, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving) { onEvent(AdminSubscriptionsEvent.Close) }
        Btn(tr("Record payment"), BtnKind.PRIMARY, loading = f.saving) { onEvent(AdminSubscriptionsEvent.SavePayment) }
    }) {
        Muted(tr("Only record money WaDii actually received. The subscription moves forward from the payment date."))
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        NumberField(tr("Amount (EGP)"), f.amount, { onEvent(AdminSubscriptionsEvent.PaymentChanged(f.copy(amount = it, errors = f.errors - "amount"))) }, error = f.errors["amount"], required = true)
        TextField(tr("Paid on"), f.paidOn, { onEvent(AdminSubscriptionsEvent.PaymentChanged(f.copy(paidOn = it, errors = f.errors - "paidOn"))) }, type = "date",
            error = f.errors["paidOn"], required = true, max = todayDate())
        SelectField(tr("Method"), f.method.name, PaymentMethod.selectable.map { it.name to it.label },
            { onEvent(AdminSubscriptionsEvent.PaymentChanged(f.copy(method = wireEnum(it, PaymentMethod.CASH)))) }, required = true)
        TextField(tr("Reference"), f.reference, { onEvent(AdminSubscriptionsEvent.PaymentChanged(f.copy(reference = it))) }, maxLength = 120,
            hint = tr("Optional. Transfer number, receipt number or wallet transaction."))
    }
}

@Composable
private fun ExemptionDialog(f: ExemptionForm, onEvent: (AdminSubscriptionsEvent) -> Unit) {
    Dialog(tr("Exempt {0}", f.row.businessName), onClose = { onEvent(AdminSubscriptionsEvent.Close) }, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving) { onEvent(AdminSubscriptionsEvent.Close) }
        Btn(tr("Grant exemption"), BtnKind.PRIMARY, loading = f.saving) { onEvent(AdminSubscriptionsEvent.SaveExemption) }
    }) {
        Muted(tr("The provider pays nothing during the exemption and is never restricted for non-payment."))
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        Segmented(tr("Exemption length"), listOf("months" to tr("For a number of months"), "until" to tr("Until a date")), if (f.byMonths) "months" else "until") {
            onEvent(AdminSubscriptionsEvent.ExemptionChanged(f.copy(byMonths = it == "months", errors = f.errors - "months" - "until")))
        }
        if (f.byMonths) NumberField(tr("Months"), f.months, { onEvent(AdminSubscriptionsEvent.ExemptionChanged(f.copy(months = it, errors = f.errors - "months"))) },
            error = f.errors["months"], integer = true, required = true)
        else TextField(tr("Exempt until"), f.until, { onEvent(AdminSubscriptionsEvent.ExemptionChanged(f.copy(until = it, errors = f.errors - "until"))) }, type = "date",
            error = f.errors["until"], required = true, min = todayDate())
        TextAreaField(tr("Reason"), f.reason, { onEvent(AdminSubscriptionsEvent.ExemptionChanged(f.copy(reason = it, errors = f.errors - "reason"))) },
            error = f.errors["reason"], required = true, rows = 3, maxLength = 1000)
    }
}
