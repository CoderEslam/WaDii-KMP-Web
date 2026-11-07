package com.wadii.features.warranty

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.warranty.WarrantyRepository
import com.wadii.domain.warranty.WarrantyView
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class WarrantyTab { WARRANTIES, CLAIMS }

/** Customer: new claim on [warranty]. */
data class ClaimForm(val warranty: WarrantyView, val description: String = "", val keys: List<String> = emptyList(), val errors: Map<String, String> = emptyMap())

/** Provider: answer an OPEN claim. [accept] null = not chosen yet. */
data class RespondForm(val claim: WarrantyClaim, val accept: Boolean? = null, val note: String = "", val errors: Map<String, String> = emptyMap())

/** Customer: escalate a REJECTED / ACCEPTED claim to WaDii. */
data class EscalateForm(val claim: WarrantyClaim, val description: String = "", val errors: Map<String, String> = emptyMap())

data class WarrantiesState(
    val tab: WarrantyTab = WarrantyTab.WARRANTIES,
    val warranties: RequestState<List<WarrantyView>> = RequestState.Idle,
    val claims: Paged<WarrantyClaim> = Paged(),
    val claimForm: ClaimForm? = null,
    val respondForm: RespondForm? = null,
    val escalateForm: EscalateForm? = null,
    val resolving: WarrantyClaim? = null,
    val busy: Boolean = false,
    /** Set after an escalation; the screen opens the dispute and clears it. */
    val openDispute: Long? = null
)

sealed interface WarrantiesEvent {
    data object Refresh : WarrantiesEvent
    data object MoreClaims : WarrantiesEvent
    data class SelectTab(val tab: WarrantyTab) : WarrantiesEvent
    data class StartClaim(val warranty: WarrantyView) : WarrantiesEvent
    data class ClaimChanged(val form: ClaimForm) : WarrantiesEvent
    data class StartRespond(val claim: WarrantyClaim) : WarrantiesEvent
    data class RespondChanged(val form: RespondForm) : WarrantiesEvent
    data class StartEscalate(val claim: WarrantyClaim) : WarrantiesEvent
    data class EscalateChanged(val form: EscalateForm) : WarrantiesEvent
    data class AskResolve(val claim: WarrantyClaim?) : WarrantiesEvent
    data object Submit : WarrantiesEvent
    data object CloseForms : WarrantiesEvent
    data object DisputeShown : WarrantiesEvent
}

/** API_V1 §9: warranties (plain list) + claims (paged), for the customer or the provider side. */
class WarrantiesViewModel(private val asProvider: Boolean, private val repo: WarrantyRepository) : BaseViewModel<WarrantiesState, WarrantiesEvent>() {
    override val initialState: WarrantiesState get() = WarrantiesState()
    override val state: StateFlow<WarrantiesState> = _state.asStateFlow()

    init {
        loadWarranties()
        loadClaims(0)
    }

    override fun onEvent(event: WarrantiesEvent) {
        when (event) {
            WarrantiesEvent.Refresh -> { loadWarranties(); loadClaims(0) }
            WarrantiesEvent.MoreClaims -> _state.value.claims.let { if (!it.loading && !it.endReached) loadClaims(it.nextPage) }
            is WarrantiesEvent.SelectTab -> updateState { it.copy(tab = event.tab) }
            is WarrantiesEvent.StartClaim -> updateState { it.copy(claimForm = ClaimForm(event.warranty)) }
            is WarrantiesEvent.ClaimChanged -> updateState { it.copy(claimForm = event.form) }
            is WarrantiesEvent.StartRespond -> updateState { it.copy(respondForm = RespondForm(event.claim)) }
            is WarrantiesEvent.RespondChanged -> updateState { it.copy(respondForm = event.form) }
            is WarrantiesEvent.StartEscalate -> updateState { it.copy(escalateForm = EscalateForm(event.claim)) }
            is WarrantiesEvent.EscalateChanged -> updateState { it.copy(escalateForm = event.form) }
            is WarrantiesEvent.AskResolve -> updateState { it.copy(resolving = event.claim) }
            WarrantiesEvent.Submit -> submit()
            WarrantiesEvent.CloseForms -> updateState { it.copy(claimForm = null, respondForm = null, escalateForm = null, resolving = null) }
            WarrantiesEvent.DisputeShown -> updateState { it.copy(openDispute = null) }
        }
    }

    private fun loadWarranties() = screenModelScope.launch {
        updateState { it.copy(warranties = RequestState.Loading) }
        val r = repo.list(asProvider)
        updateState { it.copy(warranties = r) }
    }

    private fun loadClaims(page: Int) = screenModelScope.launch {
        updateState { it.copy(claims = it.claims.startLoading()) }
        when (val r = repo.claims(asProvider, page)) {
            is RequestState.Success -> updateState { it.copy(claims = it.claims.loaded(r.data, reset = page == 0)) }
            is RequestState.Error -> updateState { it.copy(claims = it.claims.failed(r)) }
            else -> {}
        }
    }

    private fun submit() {
        val s = _state.value
        if (s.busy) return
        when {
            s.claimForm != null -> {
                val f = s.claimForm
                val d = f.description.trim()
                val err = descriptionError(d, 4000, tr("Describe the problem the warranty should cover."))
                if (err != null) { updateState { it.copy(claimForm = f.copy(errors = mapOf("description" to err))) }; return }
                mutate(tr("Claim sent to the provider"), onFieldErrors = { e -> updateState { it.copy(claimForm = f.copy(errors = e)) } }) {
                    repo.createClaim(f.warranty.id, d, f.keys)
                }
            }
            s.respondForm != null -> {
                val f = s.respondForm
                val note = f.note.trim()
                val errors = buildMap {
                    if (f.accept == null) put("accept", tr("Choose whether you accept the claim."))
                    descriptionError(note, 2000, tr("Add a note for the customer."))?.let { put("note", it) }
                }
                if (errors.isNotEmpty()) { updateState { it.copy(respondForm = f.copy(errors = errors)) }; return }
                mutate(if (f.accept == true) tr("Claim accepted") else tr("Claim rejected"), onFieldErrors = { e -> updateState { it.copy(respondForm = f.copy(errors = e)) } }) {
                    repo.respond(f.claim.id, f.accept == true, note)
                }
            }
            s.escalateForm != null -> {
                val f = s.escalateForm
                val d = f.description.trim()
                val err = descriptionError(d, 4000, tr("Tell WaDii what's wrong."))
                if (err != null) { updateState { it.copy(escalateForm = f.copy(errors = mapOf("description" to err))) }; return }
                mutate(tr("Claim escalated to WaDii"), onFieldErrors = { e -> updateState { it.copy(escalateForm = f.copy(errors = e)) } }) {
                    repo.escalate(f.claim.id, d)
                }
            }
            s.resolving != null -> mutate(tr("Claim marked as resolved"), onFieldErrors = {}) { repo.resolve(s.resolving.id) }
        }
    }

    private fun mutate(done: String, onFieldErrors: (Map<String, String>) -> Unit, call: suspend () -> RequestState<Any>) {
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            when (val r = call()) {
                is RequestState.Success -> {
                    AppState.toast(done)
                    val disputeId = (r.data as? com.wadii.domain.shared.Dispute)?.id
                    updateState { it.copy(busy = false, claimForm = null, respondForm = null, escalateForm = null, resolving = null, openDispute = disputeId, tab = WarrantyTab.CLAIMS) }
                    loadWarranties(); loadClaims(0)
                }
                is RequestState.Error -> {
                    if (r.apiCode in ErrorCodes.staleState || r.details.isEmpty()) {
                        AppState.toast(r.message, isError = true)
                        if (r.apiCode in ErrorCodes.staleState) {
                            updateState { it.copy(busy = false, claimForm = null, respondForm = null, escalateForm = null, resolving = null) }
                            loadWarranties(); loadClaims(0)
                        } else updateState { it.copy(busy = false) }
                    } else {
                        updateState { it.copy(busy = false) }
                        onFieldErrors(r.details)
                    }
                }
                else -> updateState { it.copy(busy = false) }
            }
        }
    }

    private fun descriptionError(text: String, max: Int, emptyMessage: String): String? = when {
        text.isEmpty() -> emptyMessage
        text.length > max -> tr("Keep it under {0} characters.", max)
        else -> null
    }
}
