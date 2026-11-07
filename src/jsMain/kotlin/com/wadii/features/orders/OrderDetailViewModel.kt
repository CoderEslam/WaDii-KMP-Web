package com.wadii.features.orders

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.core.instantToLocalInput
import com.wadii.core.localInputToInstant
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.orders.Charge
import com.wadii.domain.orders.OrderAction
import com.wadii.domain.orders.OrderDetail
import com.wadii.domain.orders.OrderEvent
import com.wadii.domain.orders.OrdersRepository
import com.wadii.domain.shared.Dispute
import com.wadii.state.AppState
import com.wadii.ui.moneyInput
import com.wadii.ui.parseMoney
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The open action dialog. One shape for every action; the screen shows only the fields [action] needs.
 * [text] = reason / description / note / work done / comment; [text2] = reschedule reason; [amount] = cash amount,
 * charge amount or proposed amount; [whenLocal] = `datetime-local` value. [errors] are keyed by API field name.
 */
data class ActionForm(
    val action: OrderAction,
    val text: String = "",
    val text2: String = "",
    val amount: String = "",
    val labor: String = "",
    val parts: String = "",
    val whenLocal: String = "",
    val stars: Int = 0,
    val keys: List<String> = emptyList(),
    val errors: Map<String, String> = emptyMap()
)

data class ChargeDecision(val charge: Charge, val approve: Boolean)

data class OrderDetailState(
    val order: RequestState<OrderDetail> = RequestState.Idle,
    val events: RequestState<List<OrderEvent>> = RequestState.Idle,
    val form: ActionForm? = null,
    val decision: ChargeDecision? = null,
    val busy: Boolean = false,
    /** Set after an action opened a dispute; the screen navigates to it and clears it. */
    val openDispute: Long? = null
)

sealed interface OrderDetailEvent {
    data object Refresh : OrderDetailEvent
    data class Open(val action: OrderAction) : OrderDetailEvent
    data class FormChanged(val form: ActionForm) : OrderDetailEvent
    data object Submit : OrderDetailEvent
    data object CloseForm : OrderDetailEvent
    data class AskCharge(val decision: ChargeDecision?) : OrderDetailEvent
    data object ConfirmCharge : OrderDetailEvent
    data object DisputeShown : OrderDetailEvent
}

/** `GET /orders/{id}` + `/events` and every order action of API_V1 §8. Actions come only from `OrderDetail.actions`. */
class OrderDetailViewModel(private val orderId: Long, private val repo: OrdersRepository) : BaseViewModel<OrderDetailState, OrderDetailEvent>() {
    override val initialState: OrderDetailState get() = OrderDetailState()
    override val state: StateFlow<OrderDetailState> = _state.asStateFlow()

    init { load(silent = false) }

    override fun onEvent(event: OrderDetailEvent) {
        when (event) {
            OrderDetailEvent.Refresh -> load(silent = false)
            is OrderDetailEvent.Open -> open(event.action)
            is OrderDetailEvent.FormChanged -> updateState { it.copy(form = event.form) }
            OrderDetailEvent.Submit -> submit()
            OrderDetailEvent.CloseForm -> updateState { it.copy(form = null) }
            is OrderDetailEvent.AskCharge -> updateState { it.copy(decision = event.decision) }
            OrderDetailEvent.ConfirmCharge -> decideCharge()
            OrderDetailEvent.DisputeShown -> updateState { it.copy(openDispute = null) }
        }
    }

    /** [silent] keeps the current content on screen while re-fetching after an action. */
    private fun load(silent: Boolean) = screenModelScope.launch {
        if (!silent) updateState { it.copy(order = RequestState.Loading, events = RequestState.Loading) }
        val order = repo.detail(orderId)
        val events = repo.events(orderId)
        updateState { s ->
            s.copy(
                order = if (silent && order is RequestState.Error && s.order is RequestState.Success) s.order else order,
                events = events
            )
        }
    }

    private fun open(action: OrderAction) {
        val order = _state.value.order.getSuccessDataOrNull() ?: return
        if (!order.can(action)) return
        val form = when (action) {
            OrderAction.REPORT_CASH -> ActionForm(action, amount = moneyInput(order.amountDue))
            OrderAction.RESCHEDULE -> ActionForm(action, whenLocal = instantToLocalInput(order.appointmentStart))
            else -> ActionForm(action)
        }
        updateState { it.copy(form = form) }
    }

    private fun submit() {
        val form = _state.value.form ?: return
        if (_state.value.busy) return
        val errors = validateAction(form)
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            val r: RequestState<Any> = perform(form)
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(form.action.doneMessage)
                    val dispute = r.data as? Dispute
                    updateState { it.copy(form = null, busy = false, openDispute = dispute?.id) }
                    load(silent = true)
                }
                is RequestState.Error -> fail(r, form)
                else -> updateState { it.copy(busy = false) }
            }
        }
    }

    private suspend fun perform(f: ActionForm): RequestState<Any> {
        val text = f.text.trim()
        return when (f.action) {
            OrderAction.START -> repo.start(orderId)
            OrderAction.MARK_COMPLETED -> repo.markCompleted(orderId, text.ifBlank { null })
            OrderAction.CONFIRM_COMPLETION -> repo.confirmCompletion(orderId)
            OrderAction.COMPLAIN -> repo.complain(orderId, text, f.keys)
            OrderAction.CANCEL -> repo.cancel(orderId, text)
            OrderAction.RESCHEDULE -> repo.reschedule(orderId, localInputToInstant(f.whenLocal)!!, f.text2.trim().ifBlank { null })
            OrderAction.REPORT_NO_SHOW -> repo.reportNoShow(orderId)
            OrderAction.REQUEST_INTERRUPTION -> repo.requestInterruption(orderId, text)
            OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> repo.submitInterruptionStatement(
                orderId, text, parseMoney(f.labor)!!, parseMoney(f.parts)!!, parseMoney(f.amount)!!, f.keys
            )
            OrderAction.ACCEPT_INTERRUPTION -> repo.acceptInterruption(orderId)
            OrderAction.DISPUTE_INTERRUPTION -> repo.disputeInterruption(orderId, text, f.keys)
            OrderAction.REPORT_CASH -> repo.reportCash(orderId, parseMoney(f.amount)!!)
            OrderAction.CONFIRM_CASH -> repo.confirmCash(orderId)
            OrderAction.DISPUTE_CASH -> repo.disputeCash(orderId, text)
            OrderAction.PROPOSE_CHARGE -> repo.proposeCharge(orderId, text, parseMoney(f.amount)!!)
            OrderAction.RATE -> repo.rate(orderId, f.stars, text.ifBlank { null })
            OrderAction.UNKNOWN -> RequestState.Error(tr("This action isn't available."))
        }
    }

    private fun fail(r: RequestState.Error, form: ActionForm) {
        when {
            r.apiCode in ErrorCodes.staleState || r.apiCode == "NO_SHOW_TOO_EARLY" || r.apiCode == "RATING_NOT_ALLOWED" -> {
                AppState.toast(r.message, isError = true)
                updateState { it.copy(form = null, busy = false) }
                load(silent = true)
            }
            r.apiCode in rescheduleCodes ->
                updateState { it.copy(busy = false, form = form.copy(errors = mapOf("appointmentStart" to r.message))) }
            r.details.isNotEmpty() -> updateState { it.copy(busy = false, form = form.copy(errors = r.details)) }
            else -> updateState { it.copy(busy = false, form = form.copy(errors = mapOf("form" to r.message))) }
        }
    }

    private fun decideCharge() {
        val d = _state.value.decision ?: return
        if (_state.value.busy) return
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            when (val r = repo.decideCharge(orderId, d.charge.id, d.approve)) {
                is RequestState.Success -> AppState.toast(if (d.approve) tr("Charge approved") else tr("Charge rejected"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(decision = null, busy = false) }
            load(silent = true)
        }
    }

    private companion object {
        val rescheduleCodes = setOf(ErrorCodes.SLOT_FULL, ErrorCodes.OUTSIDE_WORKING_HOURS, "APPOINTMENT_IN_PAST")
    }
}

/** Client-side checks that mirror the server's (`@NotBlank`, `@Size`, `@DecimalMin`, 2 decimals). */
internal fun validateAction(f: ActionForm): Map<String, String> = buildMap {
    val text = f.text.trim()
    fun money(key: String, value: String, min: Double) {
        val v = parseMoney(value)
        when {
            v == null -> put(key, tr("Enter an amount."))
            v < min -> put(key, if (min > 0) tr("Enter an amount above zero.") else tr("The amount can't be negative."))
            hasMoreThanTwoDecimals(v) -> put(key, tr("Use at most two decimals."))
        }
    }
    when (f.action) {
        OrderAction.MARK_COMPLETED -> if (text.length > 1000) put("note", tr("Keep it under {0} characters.", 1000))
        OrderAction.CANCEL, OrderAction.REQUEST_INTERRUPTION -> when {
            text.isEmpty() -> put("reason", tr("Tell the other side why."))
            text.length > 500 -> put("reason", tr("Keep it under {0} characters.", 500))
        }
        OrderAction.COMPLAIN, OrderAction.DISPUTE_INTERRUPTION, OrderAction.DISPUTE_CASH -> when {
            text.isEmpty() -> put("description", tr("Describe what happened."))
            text.length > 4000 -> put("description", tr("Keep it under {0} characters.", 4000))
        }
        OrderAction.RESCHEDULE -> {
            if (localInputToInstant(f.whenLocal) == null) put("appointmentStart", tr("Pick the new date and time."))
            if (f.text2.trim().length > 500) put("reason", tr("Keep it under {0} characters.", 500))
        }
        OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> {
            when {
                text.isEmpty() -> put("workDone", tr("Describe the work you did."))
                text.length > 4000 -> put("workDone", tr("Keep it under {0} characters.", 4000))
            }
            money("laborCost", f.labor, 0.0)
            money("partsCost", f.parts, 0.0)
            money("proposedAmount", f.amount, 0.0)
        }
        OrderAction.REPORT_CASH -> money("amount", f.amount, 0.01)
        OrderAction.PROPOSE_CHARGE -> {
            when {
                text.isEmpty() -> put("description", tr("Say what the charge is for."))
                text.length > 500 -> put("description", tr("Keep it under {0} characters.", 500))
            }
            money("amount", f.amount, 0.01)
        }
        OrderAction.RATE -> {
            if (f.stars !in 1..5) put("stars", tr("Pick from 1 to 5 stars."))
            if (text.length > 2000) put("comment", tr("Keep it under {0} characters.", 2000))
        }
        else -> {}
    }
}
