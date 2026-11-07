package com.wadii.features.customer.requests

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.instantToLocalInput
import com.wadii.core.localInputToInstant
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.requests.OfferLineForCustomer
import com.wadii.domain.requests.RequestDetail
import com.wadii.domain.requests.RequestsRepository
import com.wadii.domain.requests.ServiceItem
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The accept dialog. [appointment] is a `datetime-local` value; [initial] is the provider's proposed start. */
data class AcceptDraft(
    val item: ServiceItem,
    val line: OfferLineForCustomer,
    val appointment: String,
    val initial: String,
    val error: String? = null,
    val busy: Boolean = false
)

data class RequestDetailState(
    val detail: RequestState<RequestDetail> = RequestState.Idle,
    val accepting: AcceptDraft? = null,
    val declining: OfferLineForCustomer? = null,
    val cancelingItem: ServiceItem? = null,
    val cancelingRequest: Boolean = false,
    val cancelReason: String = "",
    /** Busy flag of the decline / cancel confirmations. */
    val busy: Boolean = false,
    /** Set after an accept; the screen opens the order and sends [RequestDetailEvent.NavigationHandled]. */
    val openOrderId: Long? = null
)

sealed interface RequestDetailEvent {
    data object Refresh : RequestDetailEvent
    data object Appeared : RequestDetailEvent
    data class AskAccept(val item: ServiceItem, val line: OfferLineForCustomer) : RequestDetailEvent
    data class Appointment(val value: String) : RequestDetailEvent
    data object ConfirmAccept : RequestDetailEvent
    data class AskDecline(val line: OfferLineForCustomer) : RequestDetailEvent
    data object ConfirmDecline : RequestDetailEvent
    data class AskCancelItem(val item: ServiceItem) : RequestDetailEvent
    data object ConfirmCancelItem : RequestDetailEvent
    data object AskCancelRequest : RequestDetailEvent
    data class CancelReason(val value: String) : RequestDetailEvent
    data object ConfirmCancelRequest : RequestDetailEvent
    data object CloseDialogs : RequestDetailEvent
    data object NavigationHandled : RequestDetailEvent
}

class RequestDetailViewModel(private val requestId: Long, private val repo: RequestsRepository) :
    BaseViewModel<RequestDetailState, RequestDetailEvent>() {
    override val initialState: RequestDetailState get() = RequestDetailState()
    override val state: StateFlow<RequestDetailState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: RequestDetailEvent) {
        when (event) {
            RequestDetailEvent.Refresh -> load()
            RequestDetailEvent.Appeared -> if (_state.value.detail is RequestState.Success) load(quiet = true)
            is RequestDetailEvent.AskAccept -> {
                val initial = instantToLocalInput(event.line.proposedStart)
                updateState { it.copy(accepting = AcceptDraft(event.item, event.line, initial, initial)) }
            }
            is RequestDetailEvent.Appointment -> updateState { s -> s.copy(accepting = s.accepting?.copy(appointment = event.value, error = null)) }
            RequestDetailEvent.ConfirmAccept -> accept()
            is RequestDetailEvent.AskDecline -> updateState { it.copy(declining = event.line) }
            RequestDetailEvent.ConfirmDecline -> decline()
            is RequestDetailEvent.AskCancelItem -> updateState { it.copy(cancelingItem = event.item) }
            RequestDetailEvent.ConfirmCancelItem -> cancelItem()
            RequestDetailEvent.AskCancelRequest -> updateState { it.copy(cancelingRequest = true, cancelReason = "") }
            is RequestDetailEvent.CancelReason -> updateState { it.copy(cancelReason = event.value) }
            RequestDetailEvent.ConfirmCancelRequest -> cancelRequest()
            RequestDetailEvent.CloseDialogs -> if (!_state.value.busy && _state.value.accepting?.busy != true) {
                updateState { it.copy(accepting = null, declining = null, cancelingItem = null, cancelingRequest = false) }
            }
            RequestDetailEvent.NavigationHandled -> updateState { it.copy(openOrderId = null) }
        }
    }

    /** [quiet] keeps the current content on screen while re-reading (no skeleton flash). */
    private fun load(quiet: Boolean = false) = screenModelScope.launch {
        if (!quiet) updateState { it.copy(detail = RequestState.Loading) }
        val r = repo.get(requestId)
        if (quiet && r is RequestState.Error) return@launch
        updateState { it.copy(detail = r) }
    }

    private fun accept() {
        val draft = _state.value.accepting ?: return
        if (draft.busy) return
        val changed = draft.appointment.isNotBlank() && draft.appointment != draft.initial
        val appointmentStart = if (changed) localInputToInstant(draft.appointment) else null
        if (changed && appointmentStart == null) {
            updateState { it.copy(accepting = draft.copy(error = tr("Enter a valid date and time."))) }
            return
        }
        screenModelScope.launch {
            updateState { it.copy(accepting = draft.copy(busy = true, error = null)) }
            when (val r = repo.accept(requestId, draft.item.id, draft.line.lineId, appointmentStart)) {
                is RequestState.Success -> {
                    AppState.toast(tr("Offer accepted"))
                    updateState { it.copy(accepting = null, openOrderId = r.data) }
                    load(quiet = true)
                }
                is RequestState.Error -> when (r.apiCode) {
                    // The customer can fix these by picking another time; keep the dialog open.
                    ErrorCodes.SLOT_FULL, ErrorCodes.OUTSIDE_WORKING_HOURS, "APPOINTMENT_IN_PAST" ->
                        updateState { it.copy(accepting = draft.copy(busy = false, error = r.message)) }
                    else -> {
                        AppState.toast(r.message, isError = true)
                        updateState { it.copy(accepting = null) }
                        if (r.apiCode in ErrorCodes.staleState) load(quiet = true)
                    }
                }
                else -> updateState { it.copy(accepting = draft.copy(busy = false)) }
            }
        }
    }

    private fun decline() {
        val line = _state.value.declining ?: return
        mutate(tr("Offer declined")) { repo.decline(requestId, line.lineId) }
    }

    private fun cancelItem() {
        val item = _state.value.cancelingItem ?: return
        mutate(tr("Service canceled")) { repo.cancelItem(requestId, item.id) }
    }

    private fun cancelRequest() {
        val reason = _state.value.cancelReason
        mutate(tr("Request canceled")) { repo.cancel(requestId, reason) }
    }

    /** Runs a mutation that answers with the fresh [RequestDetail]; closes the dialogs and shows the result. */
    private fun mutate(success: String, call: suspend () -> RequestState<RequestDetail>) {
        if (_state.value.busy) return
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            when (val r = call()) {
                is RequestState.Success -> {
                    AppState.toast(success)
                    updateState { it.copy(detail = r, busy = false, declining = null, cancelingItem = null, cancelingRequest = false) }
                }
                is RequestState.Error -> {
                    AppState.toast(r.message, isError = true)
                    updateState { it.copy(busy = false, declining = null, cancelingItem = null, cancelingRequest = false) }
                    if (r.apiCode in ErrorCodes.staleState) load(quiet = true)
                }
                else -> updateState { it.copy(busy = false) }
            }
        }
    }
}
