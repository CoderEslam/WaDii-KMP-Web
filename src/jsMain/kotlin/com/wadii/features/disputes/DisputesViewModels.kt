package com.wadii.features.disputes

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.disputes.DisputesRepository
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeType
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ── List + open a dispute ──────────────────────────────────────────────────────────────────────────

/** The "Open a dispute" form; ids are typed as text and parsed on submit. */
data class OpenDisputeForm(
    val type: DisputeType = DisputeType.CANCELLATION,
    val orderId: String = "",
    val listingId: String = "",
    val description: String = "",
    val keys: List<String> = emptyList(),
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class DisputesState(
    val disputes: Paged<Dispute> = Paged(),
    val form: OpenDisputeForm? = null,
    /** Set after a dispute was opened; the screen navigates to it and clears it. */
    val opened: Long? = null
)

sealed interface DisputesEvent {
    data object Refresh : DisputesEvent
    data object More : DisputesEvent
    data object StartOpen : DisputesEvent
    data class FormChanged(val form: OpenDisputeForm) : DisputesEvent
    data object Submit : DisputesEvent
    data object CloseForm : DisputesEvent
    data object OpenedShown : DisputesEvent
}

/** `GET /disputes?page=` and `POST /disputes` (API_V1 §10). */
class DisputesViewModel(private val repo: DisputesRepository) : BaseViewModel<DisputesState, DisputesEvent>() {
    override val initialState: DisputesState get() = DisputesState()
    override val state: StateFlow<DisputesState> = _state.asStateFlow()

    init { load(0) }

    override fun onEvent(event: DisputesEvent) {
        when (event) {
            DisputesEvent.Refresh -> load(0)
            DisputesEvent.More -> _state.value.disputes.let { if (!it.loading && !it.endReached) load(it.nextPage) }
            DisputesEvent.StartOpen -> updateState { it.copy(form = OpenDisputeForm()) }
            is DisputesEvent.FormChanged -> updateState { it.copy(form = event.form) }
            DisputesEvent.Submit -> submit()
            DisputesEvent.CloseForm -> updateState { it.copy(form = null) }
            DisputesEvent.OpenedShown -> updateState { it.copy(opened = null) }
        }
    }

    private fun load(page: Int) = screenModelScope.launch {
        updateState { it.copy(disputes = it.disputes.startLoading()) }
        when (val r = repo.list(page)) {
            is RequestState.Success -> updateState { it.copy(disputes = it.disputes.loaded(r.data, reset = page == 0)) }
            is RequestState.Error -> updateState { it.copy(disputes = it.disputes.failed(r)) }
            else -> {}
        }
    }

    private fun submit() {
        val form = _state.value.form ?: return
        if (form.saving) return
        val orderId = form.orderId.trim().toLongOrNull()
        val listingId = form.listingId.trim().toLongOrNull()
        val description = form.description.trim()
        val errors = buildMap {
            if (form.type !in DisputeType.openable) put("type", tr("Choose what the dispute is about."))
            when (form.type) {
                DisputeType.CANCELLATION -> if (orderId == null || orderId <= 0) put("orderId", tr("Enter the order number."))
                DisputeType.LISTING -> if (listingId == null || listingId <= 0) put("listingId", tr("Enter the listing number."))
                else -> {
                    if (form.orderId.isNotBlank() && (orderId == null || orderId <= 0)) put("orderId", tr("Enter a valid order number or leave it empty."))
                    if (form.listingId.isNotBlank() && (listingId == null || listingId <= 0)) put("listingId", tr("Enter a valid listing number or leave it empty."))
                }
            }
            when {
                description.isEmpty() -> put("description", tr("Describe what happened."))
                description.length > 4000 -> put("description", tr("Keep it under {0} characters.", 4000))
            }
        }
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        // Only send the reference the type is about (OTHER may carry either, or none).
        val sendOrder = if (form.type == DisputeType.LISTING) null else orderId
        val sendListing = if (form.type == DisputeType.CANCELLATION) null else listingId
        screenModelScope.launch {
            updateState { it.copy(form = form.copy(saving = true)) }
            when (val r = repo.open(form.type, sendOrder, sendListing, description, form.keys)) {
                is RequestState.Success -> {
                    AppState.toast(tr("Dispute opened"))
                    updateState { it.copy(form = null, opened = r.data.id) }
                    load(0)
                }
                is RequestState.Error -> updateState { it.copy(form = form.copy(saving = false, errors = r.details.ifEmpty { mapOf("form" to r.message) })) }
                else -> {}
            }
        }
    }
}

// ── One dispute ────────────────────────────────────────────────────────────────────────────────────

data class EvidenceForm(
    val note: String = "",
    val fileKey: String? = null,
    val fileType: String? = null,
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class DisputeDetailState(
    val dispute: RequestState<Dispute> = RequestState.Idle,
    val form: EvidenceForm? = null
)

sealed interface DisputeDetailEvent {
    data object Refresh : DisputeDetailEvent
    data object AddEvidence : DisputeDetailEvent
    data class FormChanged(val form: EvidenceForm) : DisputeDetailEvent
    data object Submit : DisputeDetailEvent
    data object CloseForm : DisputeDetailEvent
}

/** `GET /disputes/{id}` and `POST /disputes/{id}/evidence` (API_V1 §10). */
class DisputeDetailViewModel(private val disputeId: Long, private val repo: DisputesRepository) : BaseViewModel<DisputeDetailState, DisputeDetailEvent>() {
    override val initialState: DisputeDetailState get() = DisputeDetailState()
    override val state: StateFlow<DisputeDetailState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: DisputeDetailEvent) {
        when (event) {
            DisputeDetailEvent.Refresh -> load()
            DisputeDetailEvent.AddEvidence -> updateState { it.copy(form = EvidenceForm()) }
            is DisputeDetailEvent.FormChanged -> updateState { it.copy(form = event.form) }
            DisputeDetailEvent.Submit -> submit()
            DisputeDetailEvent.CloseForm -> updateState { it.copy(form = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(dispute = RequestState.Loading) }
        val r = repo.detail(disputeId)
        updateState { it.copy(dispute = r) }
    }

    private fun submit() {
        val form = _state.value.form ?: return
        if (form.saving) return
        val note = form.note.trim()
        val errors = buildMap {
            if (note.isEmpty() && form.fileKey == null) put("note", tr("Write a note or attach a file."))
            if (note.length > 4000) put("note", tr("Keep it under {0} characters.", 4000))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(form = form.copy(saving = true)) }
            when (val r = repo.addEvidence(disputeId, note.ifEmpty { null }, form.fileKey)) {
                is RequestState.Success -> {
                    AppState.toast(tr("Evidence added"))
                    updateState { it.copy(form = null, dispute = r) }
                }
                is RequestState.Error -> {
                    if (r.apiCode in ErrorCodes.staleState) {
                        AppState.toast(r.message, isError = true)
                        updateState { it.copy(form = null) }
                        load()
                    } else updateState { it.copy(form = form.copy(saving = false, errors = r.details.ifEmpty { mapOf("form" to r.message) })) }
                }
                else -> {}
            }
        }
    }
}
