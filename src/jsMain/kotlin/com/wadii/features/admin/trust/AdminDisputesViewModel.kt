package com.wadii.features.admin.trust

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeStatus
import com.wadii.domain.shared.DisputeType
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import com.wadii.ui.parseMoney
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ResolveForm(
    val outcome: String = "",
    val note: String = "",
    val finalAmount: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class AdminDisputesState(
    val status: DisputeStatus? = DisputeStatus.OPEN,
    val type: DisputeType? = null,
    val disputes: Paged<Dispute> = Paged(),
    /** The dispute open in the detail dialog. */
    val openId: Long? = null,
    val detail: RequestState<Dispute> = RequestState.Idle,
    val assigning: Boolean = false,
    val resolve: ResolveForm? = null,
    val reject: Prompt<Unit>? = null
)

sealed interface AdminDisputesEvent {
    data class StatusChanged(val status: DisputeStatus?) : AdminDisputesEvent
    data class TypeChanged(val type: DisputeType?) : AdminDisputesEvent
    data object ClearFilters : AdminDisputesEvent
    data object Refresh : AdminDisputesEvent
    data object More : AdminDisputesEvent
    data class Open(val id: Long) : AdminDisputesEvent
    data object RetryDetail : AdminDisputesEvent
    data object CloseDetail : AdminDisputesEvent
    data object Assign : AdminDisputesEvent
    data object StartResolve : AdminDisputesEvent
    data class ResolveChanged(val form: ResolveForm) : AdminDisputesEvent
    /** [withAmount]: the admin may send a final amount (finance). */
    data class SubmitResolve(val withAmount: Boolean) : AdminDisputesEvent
    data object StartReject : AdminDisputesEvent
    data class RejectText(val text: String) : AdminDisputesEvent
    data object SubmitReject : AdminDisputesEvent
    data object CloseForm : AdminDisputesEvent
}

class AdminDisputesViewModel(private val repo: AdminRepository) : BaseViewModel<AdminDisputesState, AdminDisputesEvent>() {
    override val initialState: AdminDisputesState get() = AdminDisputesState()
    override val state: StateFlow<AdminDisputesState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminDisputesEvent) {
        when (event) {
            is AdminDisputesEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            is AdminDisputesEvent.TypeChanged -> { _state.value = _state.value.copy(type = event.type); load(reset = true) }
            AdminDisputesEvent.ClearFilters -> { _state.value = _state.value.copy(status = null, type = null); load(reset = true) }
            AdminDisputesEvent.Refresh -> load(reset = true)
            AdminDisputesEvent.More -> load(reset = false)
            is AdminDisputesEvent.Open -> { _state.value = _state.value.copy(openId = event.id); loadDetail() }
            AdminDisputesEvent.RetryDetail -> loadDetail()
            AdminDisputesEvent.CloseDetail -> updateState { it.copy(openId = null, detail = RequestState.Idle, resolve = null, reject = null) }
            AdminDisputesEvent.Assign -> assign()
            AdminDisputesEvent.StartResolve -> updateState { it.copy(resolve = ResolveForm()) }
            is AdminDisputesEvent.ResolveChanged -> updateState { it.copy(resolve = event.form) }
            is AdminDisputesEvent.SubmitResolve -> resolve(event.withAmount)
            AdminDisputesEvent.StartReject -> updateState { s -> s.copy(reject = s.openId?.let { Prompt(Unit, it, "#$it") }) }
            is AdminDisputesEvent.RejectText -> updateState { s -> s.copy(reject = s.reject?.copy(text = event.text, error = null)) }
            AdminDisputesEvent.SubmitReject -> reject()
            AdminDisputesEvent.CloseForm -> updateState { it.copy(resolve = null, reject = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.disputes.loading || s.disputes.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.disputes
        _state.value = s.copy(disputes = current.startLoading())
        val r = repo.disputes(s.status?.name, s.type?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(disputes = current.after(r))
    }

    private fun loadDetail() {
        val id = _state.value.openId ?: return
        screenModelScope.launch {
            _state.value = _state.value.copy(detail = RequestState.Loading)
            val r = repo.dispute(id)
            if (_state.value.openId == id) _state.value = _state.value.copy(detail = r)
        }
    }

    /** After an action: the detail and the list both changed on the server. */
    private fun refreshAll() { loadDetail(); load(reset = true) }

    private fun assign() {
        val id = _state.value.openId ?: return
        screenModelScope.launch {
            _state.value = _state.value.copy(assigning = true)
            val err = repo.assignDispute(id).settle(tr("Dispute assigned to you"))
            if (err != null) com.wadii.state.AppState.toast(err.message, isError = true)
            _state.value = _state.value.copy(assigning = false)
            refreshAll()
        }
    }

    private fun resolve(withAmount: Boolean) {
        val id = _state.value.openId ?: return
        val f = _state.value.resolve ?: return
        val amount = if (withAmount) parseMoney(f.finalAmount) else null
        val errors = buildMap {
            if (f.outcome.isBlank()) put("outcome", tr("Write or pick the outcome."))
            reasonError(f.note)?.let { put("note", it) }
            if (withAmount && f.finalAmount.isNotBlank() && (amount == null || amount < 0 || hasMoreThanTwoDecimals(amount)))
                put("finalAmount", tr("Enter an amount of 0 or more with at most 2 decimals."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(resolve = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(resolve = f.copy(saving = true, errors = emptyMap()))
            val err = repo.resolveDispute(id, f.outcome.trim(), f.note.trim(), amount).settle(tr("Dispute resolved"))
            if (err == null) { _state.value = _state.value.copy(resolve = null); refreshAll() }
            else _state.value = _state.value.copy(resolve = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }

    private fun reject() {
        val p = _state.value.reject ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(reject = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(reject = p.copy(busy = true))
            val err = repo.rejectDispute(p.id, p.text.trim()).settle(tr("Dispute rejected"))
            if (err == null) { _state.value = _state.value.copy(reject = null); refreshAll() }
            else _state.value = _state.value.copy(reject = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}
