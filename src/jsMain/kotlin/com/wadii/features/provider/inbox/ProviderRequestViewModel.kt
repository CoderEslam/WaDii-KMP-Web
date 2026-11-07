package com.wadii.features.provider.inbox

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.epochOf
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.core.instantToLocalInput
import com.wadii.core.localInputToInstant
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.OfferInput
import com.wadii.domain.provider.OfferLineInput
import com.wadii.domain.provider.OfferLineStatus
import com.wadii.domain.provider.OfferStatus
import com.wadii.domain.provider.PartInput
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.provider.ProviderOffer
import com.wadii.domain.provider.ProviderRequestView
import com.wadii.domain.provider.ProviderWorkRepository
import com.wadii.domain.provider.TargetStatus
import com.wadii.domain.shared.Warranty
import com.wadii.domain.shared.WarrantyCoverage
import com.wadii.state.AppState
import com.wadii.ui.moneyInput
import com.wadii.ui.parseIntOrNull
import com.wadii.ui.parseMoney
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.js.Date

// ── Composer drafts (strings while typing; parsed on send) ─────────────────────────────────────────
data class PartRow(val name: String = "", val quantity: String = "1", val unitPrice: String = "")

data class LineDraft(
    val itemId: Long,
    val available: Boolean = true,
    val servicePrice: String = "",
    val laborCost: String = "",
    val discount: String = "",
    val parts: List<PartRow> = emptyList(),
    val estimatedMinutes: String = "",
    val proposedStart: String = "",
    val notes: String = "",
    val warrantyProvided: Boolean = false,
    val warrantyDays: String = "",
    val coverage: WarrantyCoverage = WarrantyCoverage.PARTS_AND_LABOR,
    val exclusions: String = "",
    val conditions: String = ""
) {
    /**
     * Client-side preview only (service + labour + parts − discount), shown as an estimate before WaDii fees.
     * Null while a number is missing or invalid. The saved offer always shows the server's Pricing.
     */
    val previewSubtotal: Double?
        get() {
            val s = parseMoney(servicePrice) ?: return null
            val l = parseMoney(laborCost.ifBlank { "0" }) ?: return null
            val d = parseMoney(discount.ifBlank { "0" }) ?: return null
            var p = 0.0
            for (row in parts) {
                val q = parseIntOrNull(row.quantity) ?: return null
                val u = parseMoney(row.unitPrice) ?: return null
                p += q * u
            }
            return s + l + p - d
        }
}

data class OfferDraft(
    /** Null = new offer (`POST /provider/requests/{id}/offer`), else `PUT /provider/offers/{id}`. */
    val editingOfferId: Long? = null,
    val branchId: String = "",
    val validHours: String = "",
    val notes: String = "",
    val lines: List<LineDraft> = emptyList(),
    val errors: Map<String, String> = emptyMap()
)

data class ProviderRequestState(
    val view: RequestState<ProviderRequestView> = RequestState.Idle,
    val branches: RequestState<List<Branch>> = RequestState.Idle,
    val draft: OfferDraft? = null,
    val sending: Boolean = false,
    val confirmDecline: Boolean = false,
    val declineBusy: Boolean = false,
    val confirmWithdraw: Boolean = false,
    val withdrawBusy: Boolean = false
)

sealed interface ProviderRequestEvent {
    data object Refresh : ProviderRequestEvent
    data object StartOffer : ProviderRequestEvent
    data object EditOffer : ProviderRequestEvent
    data object CloseComposer : ProviderRequestEvent
    data class DraftChanged(val draft: OfferDraft) : ProviderRequestEvent
    data class LineChanged(val line: LineDraft) : ProviderRequestEvent
    data object SendOffer : ProviderRequestEvent
    data class AskDecline(val show: Boolean) : ProviderRequestEvent
    data object Decline : ProviderRequestEvent
    data class AskWithdraw(val show: Boolean) : ProviderRequestEvent
    data object Withdraw : ProviderRequestEvent
}

class ProviderRequestViewModel(
    private val requestId: Long,
    private val repo: ProviderWorkRepository,
    private val business: ProviderBusinessRepository
) : BaseViewModel<ProviderRequestState, ProviderRequestEvent>() {
    override val initialState: ProviderRequestState get() = ProviderRequestState()
    override val state: StateFlow<ProviderRequestState> = _state.asStateFlow()

    init {
        load(openComposer = true)
        loadBranches()
    }

    override fun onEvent(event: ProviderRequestEvent) {
        when (event) {
            ProviderRequestEvent.Refresh -> { load(openComposer = false); loadBranches() }
            ProviderRequestEvent.StartOffer -> _state.value.view.getSuccessDataOrNull()?.let { v -> updateState { it.copy(draft = newDraft(v)) } }
            ProviderRequestEvent.EditOffer -> _state.value.view.getSuccessDataOrNull()?.let { v ->
                v.myOffer?.let { o -> updateState { it.copy(draft = draftOf(v, o)) } }
            }
            ProviderRequestEvent.CloseComposer -> updateState { it.copy(draft = null) }
            is ProviderRequestEvent.DraftChanged -> updateState { it.copy(draft = event.draft) }
            is ProviderRequestEvent.LineChanged -> updateState { s ->
                val d = s.draft ?: return@updateState s
                val prefix = "line.${event.line.itemId}."
                s.copy(draft = d.copy(lines = d.lines.map { if (it.itemId == event.line.itemId) event.line else it },
                    errors = d.errors.filterKeys { !it.startsWith(prefix) } - "lines"))
            }
            ProviderRequestEvent.SendOffer -> send()
            is ProviderRequestEvent.AskDecline -> updateState { it.copy(confirmDecline = event.show) }
            ProviderRequestEvent.Decline -> decline()
            is ProviderRequestEvent.AskWithdraw -> updateState { it.copy(confirmWithdraw = event.show) }
            ProviderRequestEvent.Withdraw -> withdraw()
        }
    }

    private fun load(openComposer: Boolean) = screenModelScope.launch {
        if (_state.value.view !is RequestState.Success) updateState { it.copy(view = RequestState.Loading) }
        val r = repo.request(requestId)
        updateState { s ->
            val v = r.getSuccessDataOrNull()
            // A fresh invitation opens the composer straight away: answering is the job of this screen.
            val autoDraft = if (openComposer && v != null && v.myOffer == null && canOffer(v)) newDraft(v) else s.draft
            s.copy(view = r, draft = if (v != null && !canOffer(v) && v.myOffer == null) null else autoDraft)
        }
    }

    private fun loadBranches() = screenModelScope.launch {
        val r = business.branches()
        updateState { s ->
            val active = r.map { list -> list.filter { it.active } }
            // Preselect the only active branch.
            val only = active.getSuccessDataOrNull()?.singleOrNull()
            s.copy(branches = active, draft = s.draft?.let { d -> if (d.branchId.isBlank() && only != null) d.copy(branchId = only.id.toString()) else d })
        }
    }

    private fun newDraft(v: ProviderRequestView): OfferDraft {
        val only = _state.value.branches.getSuccessDataOrNull()?.singleOrNull()
        return OfferDraft(
            branchId = only?.id?.toString().orEmpty(),
            validHours = Catalog.config.offerValidityDefaultHours.toString(),
            lines = v.items.filter { it.status.open }.map { LineDraft(it.id) }
        )
    }

    private fun draftOf(v: ProviderRequestView, o: ProviderOffer): OfferDraft {
        val byItem = o.lines.filter { it.status == OfferLineStatus.PENDING || it.status == OfferLineStatus.UNAVAILABLE }.associateBy { it.serviceItemId }
        val lines = v.items.filter { it.status.open }.map { item ->
            val l = byItem[item.id] ?: return@map LineDraft(item.id)
            if (!l.available) LineDraft(item.id, available = false, notes = l.notes.orEmpty())
            else LineDraft(
                itemId = item.id, available = true,
                servicePrice = moneyInput(l.pricing.servicePrice), laborCost = moneyInput(l.pricing.laborCost), discount = moneyInput(l.pricing.discount),
                parts = l.parts.map { PartRow(it.name, it.quantity.toString(), moneyInput(it.unitPrice)) },
                estimatedMinutes = l.estimatedMinutes?.toString().orEmpty(), proposedStart = instantToLocalInput(l.proposedStart),
                notes = l.notes.orEmpty(), warrantyProvided = l.warranty.provided, warrantyDays = l.warranty.durationDays?.toString().orEmpty(),
                coverage = l.warranty.coverage?.takeIf { it != WarrantyCoverage.UNKNOWN } ?: WarrantyCoverage.PARTS_AND_LABOR,
                exclusions = l.warranty.exclusions.orEmpty(), conditions = l.warranty.conditions.orEmpty()
            )
        }
        // Validity can't be read back from the offer; suggest what is left of it, within the allowed range.
        val leftHours = epochOf(o.expiresAt)?.let { ((it - Date.now()) / 3_600_000).toInt() }
        val cfg = Catalog.config
        val hours = (leftHours ?: cfg.offerValidityDefaultHours).coerceIn(cfg.offerValidityMinHours, cfg.offerValidityMaxHours)
        return OfferDraft(editingOfferId = o.id, branchId = o.branchId?.toString().orEmpty(), validHours = hours.toString(), notes = o.notes.orEmpty(), lines = lines)
    }

    private fun send() {
        val s = _state.value
        val draft = s.draft ?: return
        val view = s.view.getSuccessDataOrNull() ?: return
        val (errors, input) = validateOffer(draft, view.responseDeadline)
        if (errors.isNotEmpty() || input == null) { updateState { it.copy(draft = draft.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(sending = true) }
            val r = if (draft.editingOfferId == null) repo.createOffer(requestId, input) else repo.updateOffer(draft.editingOfferId, input)
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(if (draft.editingOfferId == null) tr("Offer sent") else tr("Offer updated"))
                    updateState { it.copy(sending = false, draft = null) }
                    load(openComposer = false)
                }
                is RequestState.Error -> {
                    val formError = mapOf("form" to r.message) + r.details
                    updateState { it.copy(sending = false, draft = it.draft?.copy(errors = formError)) }
                    if (r.apiCode in ErrorCodes.staleState || r.apiCode == "OFFER_ALREADY_EXISTS") {
                        AppState.toast(r.message, isError = true)
                        updateState { it.copy(draft = null) }
                        load(openComposer = false)
                    }
                }
                else -> updateState { it.copy(sending = false) }
            }
        }
    }

    private fun decline() = screenModelScope.launch {
        updateState { it.copy(declineBusy = true) }
        when (val r = repo.declineRequest(requestId)) {
            is RequestState.Success -> AppState.toast(tr("Request declined"))
            is RequestState.Error -> AppState.toast(r.message, isError = true)
            else -> {}
        }
        updateState { it.copy(declineBusy = false, confirmDecline = false, draft = null) }
        load(openComposer = false)
    }

    private fun withdraw() {
        val offer = _state.value.view.getSuccessDataOrNull()?.myOffer ?: return
        screenModelScope.launch {
            updateState { it.copy(withdrawBusy = true) }
            when (val r = repo.withdrawOffer(offer.id)) {
                is RequestState.Success -> AppState.toast(tr("Offer withdrawn"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(withdrawBusy = false, confirmWithdraw = false, draft = null) }
            load(openComposer = false)
        }
    }
}

/** The provider can still answer: invited/viewed, request still open, at least one item open, deadline not past. */
fun canOffer(v: ProviderRequestView): Boolean =
    v.targetStatus != TargetStatus.DECLINED && v.items.any { it.status.open } &&
        (epochOf(v.responseDeadline)?.let { it > Date.now() } ?: true) &&
        (v.myOffer == null || v.myOffer.status != OfferStatus.ACTIVE || !v.myOffer.locked)

/**
 * Mirrors the offer rules of API_V1 §7 so mistakes show under the fields before sending. The server stays the
 * authority (`INVALID_EXPIRY`, `CATEGORY_NOT_OFFERED`, …). Returns the parsed body when valid.
 */
fun validateOffer(d: OfferDraft, responseDeadline: String?): Pair<Map<String, String>, OfferInput?> {
    val errors = mutableMapOf<String, String>()
    val cfg = Catalog.config
    val branchId = d.branchId.toLongOrNull()
    if (branchId == null) errors["branchId"] = tr("Pick the branch that will do the work.")
    val hours = parseIntOrNull(d.validHours)
    if (hours == null || hours !in cfg.offerValidityMinHours..cfg.offerValidityMaxHours) {
        errors["validHours"] = tr("Enter between {0} and {1} hours.", cfg.offerValidityMinHours, cfg.offerValidityMaxHours)
    } else {
        val deadline = epochOf(responseDeadline)
        if (deadline != null && Date.now() + hours * 3_600_000.0 > deadline) {
            val left = ((deadline - Date.now()) / 3_600_000).toInt()
            errors["validHours"] = if (left < cfg.offerValidityMinHours) tr("The request's response deadline is too close for a new validity period.")
            else tr("The offer can't outlive the request's response deadline. Enter {0} hours or less.", left)
        }
    }
    if (d.lines.none { it.available }) errors["lines"] = tr("Mark at least one service as something you can do.")

    fun money(key: String, text: String, required: Boolean): Double? {
        if (text.isBlank()) { if (required) errors[key] = tr("Enter an amount (0 if free)."); return if (required) null else 0.0 }
        val v = parseMoney(text)
        when {
            v == null -> errors[key] = tr("Enter a number.")
            v < 0 -> errors[key] = tr("The amount can't be negative.")
            hasMoreThanTwoDecimals(v) -> errors[key] = tr("Use at most two decimals.")
            else -> return v
        }
        return null
    }

    val lines = d.lines.map { l ->
        val p = "line.${l.itemId}."
        if (!l.available) return@map OfferLineInput(l.itemId, false, 0.0, 0.0, 0.0, emptyList(), null, null, l.notes.trim().ifBlank { null }, Warranty(false, null, null, null, null))
        val service = money("${p}servicePrice", l.servicePrice, required = true)
        val labor = money("${p}laborCost", l.laborCost, required = false)
        val discount = money("${p}discount", l.discount, required = false)
        val parts = l.parts.mapIndexedNotNull { i, row ->
            val q = parseIntOrNull(row.quantity)
            val u = parseMoney(row.unitPrice)
            when {
                row.name.isBlank() -> { errors["${p}parts"] = tr("Part {0}: enter a name.", i + 1); null }
                q == null || q < 1 -> { errors["${p}parts"] = tr("Part {0}: quantity must be 1 or more.", i + 1); null }
                u == null || u < 0 || hasMoreThanTwoDecimals(u) -> { errors["${p}parts"] = tr("Part {0}: enter a unit price of 0 or more.", i + 1); null }
                else -> PartInput(row.name.trim(), q, u)
            }
        }
        if (service != null && labor != null && discount != null) {
            val gross = service + labor + parts.sumOf { it.quantity * it.unitPrice }
            if (discount > gross) errors["${p}discount"] = tr("The discount can't be more than the price before discount.")
        }
        val minutes = if (l.estimatedMinutes.isBlank()) null else parseIntOrNull(l.estimatedMinutes)
        if (l.estimatedMinutes.isNotBlank() && (minutes == null || minutes < 1)) errors["${p}estimatedMinutes"] = tr("Enter whole minutes, 1 or more.")
        val start = if (l.proposedStart.isBlank()) null else localInputToInstant(l.proposedStart)
        if (l.proposedStart.isNotBlank() && start == null) errors["${p}proposedStart"] = tr("Pick a valid date and time.")
        else if (start != null && (epochOf(start) ?: 0.0) <= Date.now()) errors["${p}proposedStart"] = tr("Pick a time in the future.")
        val warranty = if (!l.warrantyProvided) Warranty(false, null, null, null, null) else {
            val days = parseIntOrNull(l.warrantyDays)
            if (days == null || days !in 1..3650) errors["${p}warrantyDays"] = tr("Enter 1 to 3650 days.")
            Warranty(true, days, l.coverage, l.exclusions.trim().ifBlank { null }, l.conditions.trim().ifBlank { null })
        }
        OfferLineInput(l.itemId, true, service ?: 0.0, labor ?: 0.0, discount ?: 0.0, parts, minutes, start, l.notes.trim().ifBlank { null }, warranty)
    }
    if (errors.isNotEmpty()) return errors to null
    return errors to OfferInput(branchId!!, hours, d.notes.trim().ifBlank { null }, lines)
}
