package com.wadii.features.orders.detail

import com.wadii.core.i18n.trCount
import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.UploadFile
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.catalog.CancellationReason
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.core.network.map
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.orders.*
import com.wadii.domain.provider.ProviderWorkspaceRepository
import com.wadii.domain.shared.NamedRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.PoliciesRepository
import com.wadii.domain.shared.Policy
import com.wadii.domain.shared.Rating
import com.wadii.domain.shared.RatingsRepository
import com.wadii.features.orders.create.OrderLimits
import com.wadii.state.AppState
import com.wadii.ui.UploadStatus
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The dialog currently open on the order screen. One at a time; closed by the ViewModel on success. */
sealed interface OrderDialog {
    data object Edit : OrderDialog
    data object Cancel : OrderDialog
    data class Accept(val offer: Offer) : OrderDialog
    data class Decline(val offer: Offer) : OrderDialog
    data object Start : OrderDialog
    data object MarkDone : OrderDialog
    data object ConfirmCompletion : OrderDialog
    data object DeleteRating : OrderDialog
    data object Schedule : OrderDialog
    data object NoShow : OrderDialog
    data object Rate : OrderDialog
}

data class OrderDetailState(
    val order: RequestState<Order> = RequestState.Loading,
    val offerSort: OfferSort = OfferSort.RECOMMENDED,
    val offers: Paged<Offer> = Paged(),
    /** The accepted offer (price, branch) once there is one. */
    val acceptedOffer: RequestState<Offer> = RequestState.Idle,
    /** Active branches of the accepted provider, for the schedule dialog. */
    val branches: RequestState<List<NamedRef>> = RequestState.Idle,
    val timeline: Paged<TimelineEntry> = Paged(),
    val policies: RequestState<List<Policy>> = RequestState.Idle,
    val attachments: RequestState<List<OrderAttachment>> = RequestState.Idle,
    /** Error with apiCode APPOINTMENT_NOT_FOUND = none yet. */
    val appointment: RequestState<Appointment> = RequestState.Idle,
    /** 404 = not rated yet. */
    val rating: RequestState<Rating> = RequestState.Idle,
    val cancellation: RequestState<Cancellation> = RequestState.Idle,
    val reasons: RequestState<List<CancellationReason>> = RequestState.Idle,
    val dialog: OrderDialog? = null,
    /** Error shown inside the open dialog (keeps the dialog's input). */
    val dialogError: RequestState.Error? = null,
    val busy: Boolean = false,
    val upload: UploadStatus = UploadStatus.Idle
)

sealed interface OrderDetailEvent {
    data object Refresh : OrderDetailEvent
    data class SortOffers(val sort: OfferSort) : OrderDetailEvent
    data object MoreOffers : OrderDetailEvent
    data object MoreTimeline : OrderDetailEvent
    data object RetryTimeline : OrderDetailEvent
    data object RetryPolicies : OrderDetailEvent
    data object RetryAttachments : OrderDetailEvent
    data object RetryAppointment : OrderDetailEvent
    data class Open(val dialog: OrderDialog) : OrderDetailEvent
    data object CloseDialog : OrderDetailEvent
    data class SaveEdit(val edit: OrderEdit) : OrderDetailEvent
    data class Cancel(val reasonId: Long?, val reason: String?) : OrderDetailEvent
    data class Accept(val offerId: Long) : OrderDetailEvent
    data class Decline(val offerId: Long) : OrderDetailEvent
    data object Start : OrderDetailEvent
    data object MarkDone : OrderDetailEvent
    data object ConfirmCompletion : OrderDetailEvent
    data object DeleteRating : OrderDetailEvent
    data class Schedule(val startAt: String, val reason: String?, val branchId: Long?) : OrderDetailEvent
    data class NoShow(val reason: String?) : OrderDetailEvent
    data class Rate(val score: Int, val comment: String?) : OrderDetailEvent
    data class Upload(val file: UploadFile) : OrderDetailEvent
}

/**
 * The order hub (§6–§8, §13, §16). Everything shown comes from the server: after any mutation the order and the
 * parts it affects are re-fetched; a stale-state error ([ErrorCodes.staleState]) toasts and re-fetches instead of
 * pretending success.
 */
class OrderDetailViewModel(
    private val orderId: Long,
    private val repo: OrdersRepository,
    private val policiesRepo: PoliciesRepository,
    private val ratings: RatingsRepository,
    private val catalog: CatalogRepository,
    private val marketplace: MarketplaceRepository,
    private val workspace: ProviderWorkspaceRepository
) : BaseViewModel<OrderDetailState, OrderDetailEvent>() {
    override val initialState get() = OrderDetailState()
    override val state: StateFlow<OrderDetailState> = _state.asStateFlow()

    private var offersJob: Job? = null
    private var timelineJob: Job? = null

    private fun set(reducer: (OrderDetailState) -> OrderDetailState) { _state.value = reducer(_state.value) }
    private val currentOrder: Order? get() = (_state.value.order as? RequestState.Success)?.data

    init { refresh(initial = true) }

    override fun onEvent(event: OrderDetailEvent) {
        when (event) {
            OrderDetailEvent.Refresh -> refresh(initial = false)
            is OrderDetailEvent.SortOffers -> if (event.sort != _state.value.offerSort) {
                set { it.copy(offerSort = event.sort, offers = Paged()) }
                loadOffers(reset = true)
            }
            OrderDetailEvent.MoreOffers -> if (!_state.value.offers.loading) loadOffers(reset = false)
            OrderDetailEvent.MoreTimeline -> if (!_state.value.timeline.loading) loadTimeline(reset = false)
            OrderDetailEvent.RetryTimeline -> loadTimeline(reset = true)
            OrderDetailEvent.RetryPolicies -> currentOrder?.let { loadPolicies(it) }
            OrderDetailEvent.RetryAttachments -> loadAttachments()
            OrderDetailEvent.RetryAppointment -> currentOrder?.let { loadAppointment(it) }
            is OrderDetailEvent.Open -> {
                set { it.copy(dialog = event.dialog, dialogError = null) }
                if (event.dialog == OrderDialog.Schedule) loadBranches()
                if (event.dialog == OrderDialog.Cancel && _state.value.reasons !is RequestState.Success) loadReasons()
            }
            OrderDetailEvent.CloseDialog -> if (!_state.value.busy) set { it.copy(dialog = null, dialogError = null) }
            is OrderDetailEvent.SaveEdit -> act({ repo.update(orderId, event.edit) }, tr("Order updated."))
            is OrderDetailEvent.Cancel -> act({ repo.cancel(orderId, event.reasonId, event.reason) }) { r ->
                if (r.refundIds.isNotEmpty()) trCount(r.refundIds.size, "Order canceled. {0} refund was created; see Payments.", "Order canceled. {0} refunds were created; see Payments.") else tr("Order canceled.")
            }
            is OrderDetailEvent.Accept -> act({ repo.accept(event.offerId) }, tr("Offer accepted. Payment is now open on this order."))
            is OrderDetailEvent.Decline -> act({ repo.decline(event.offerId) }, tr("Offer declined. It stays in the list as history."))
            OrderDetailEvent.Start -> act({ repo.start(orderId) }, tr("Work started. The customer was notified."))
            OrderDetailEvent.MarkDone -> act({ repo.markDone(orderId) }, tr("Marked as done. Waiting for the customer to confirm."))
            OrderDetailEvent.ConfirmCompletion -> act({ repo.confirmCompletion(orderId) }, tr("Order completed. Thanks! You can rate the provider now."))
            is OrderDetailEvent.Schedule -> {
                val accepted = (_state.value.acceptedOffer as? RequestState.Success)?.data
                val existing = (_state.value.appointment as? RequestState.Success)?.data
                // Without a choice (branches didn't load), a first scheduling uses the accepted offer's branch and a reschedule keeps the current one.
                val branchId = event.branchId ?: if (existing == null) accepted?.branch?.id else null
                act({ repo.schedule(orderId, branchId, event.startAt, event.reason) }, if (existing == null) tr("Appointment saved.") else tr("Appointment moved. The other party was notified."))
            }
            is OrderDetailEvent.NoShow -> act({ repo.reportNoShow(orderId, event.reason) }, tr("No-show reported. The other party can dispute it."))
            is OrderDetailEvent.Rate -> {
                val existing = (_state.value.rating as? RequestState.Success)?.data
                if (existing != null) act({ ratings.update(existing.id, event.score, event.comment) }, tr("Rating updated."))
                else act({ ratings.rateOrder(orderId, event.score, event.comment) }, tr("Thanks for rating the provider."))
            }
            OrderDetailEvent.DeleteRating -> {
                val existing = (_state.value.rating as? RequestState.Success)?.data ?: return
                act({ ratings.delete(existing.id) }, tr("Rating deleted."))
            }
            is OrderDetailEvent.Upload -> upload(event.file)
        }
    }

    // ── Loading ──────────────────────────────────────────────────────────────────────────────────

    private fun refresh(initial: Boolean) = screenModelScope.launch {
        if (initial || _state.value.order !is RequestState.Success) set { it.copy(order = RequestState.Loading) }
        val r = repo.order(orderId)
        // Keep showing the last good order if a background refresh fails; a first load shows the error.
        if (r is RequestState.Error && _state.value.order is RequestState.Success && !initial) {
            AppState.toast(r.message, isError = true)
            return@launch
        }
        set { it.copy(order = r) }
        val order = (r as? RequestState.Success)?.data ?: return@launch
        loadParts(order)
    }

    private fun loadParts(order: Order) {
        val rel = order.relation
        val seesOffers = rel == OrderRelation.CUSTOMER || rel == OrderRelation.ADMIN
        if (seesOffers) loadOffers(reset = true)
        if (rel != OrderRelation.TARGETED_PROVIDER) loadTimeline(reset = true)
        loadAttachments()
        loadPolicies(order)
        loadAppointment(order)
        loadAcceptedOffer(order)
        screenModelScope.launch {
            set { it.copy(rating = if (order.status == OrderStatus.COMPLETED) RequestState.Loading else RequestState.Idle) }
            if (order.status == OrderStatus.COMPLETED) {
                val r = ratings.orderRating(orderId)
                set { it.copy(rating = r) }
            }
        }
        screenModelScope.launch {
            if (order.status == OrderStatus.CANCELED) {
                set { it.copy(cancellation = RequestState.Loading) }
                val r = repo.cancellation(orderId)
                set { it.copy(cancellation = r) }
            } else set { it.copy(cancellation = RequestState.Idle) }
        }
    }

    private fun loadOffers(reset: Boolean) {
        offersJob?.cancel()
        val s = _state.value
        if (!reset && s.offers.endReached) return
        val page = if (reset) 0 else s.offers.nextPage
        set { it.copy(offers = it.offers.startLoading()) }
        offersJob = screenModelScope.launch {
            val r = repo.offers(orderId, s.offerSort, page)
            set { cur ->
                cur.copy(offers = when (r) {
                    is RequestState.Success -> cur.offers.loaded(r.data, reset)
                    is RequestState.Error -> cur.offers.failed(r)
                    else -> cur.offers
                })
            }
        }
    }

    private fun loadTimeline(reset: Boolean) {
        timelineJob?.cancel()
        val s = _state.value
        if (!reset && s.timeline.endReached) return
        val page = if (reset) 0 else s.timeline.nextPage
        set { it.copy(timeline = it.timeline.startLoading()) }
        timelineJob = screenModelScope.launch {
            val r = repo.timeline(orderId, page)
            set { cur ->
                cur.copy(timeline = when (r) {
                    is RequestState.Success -> cur.timeline.loaded(r.data, reset)
                    is RequestState.Error -> cur.timeline.failed(r)
                    else -> cur.timeline
                })
            }
        }
    }

    private fun loadAttachments() = screenModelScope.launch {
        if (_state.value.attachments !is RequestState.Success) set { it.copy(attachments = RequestState.Loading) }
        val r = repo.attachments(orderId)
        set { it.copy(attachments = r) }
    }

    /** Snapshots exist only once an offer was accepted. */
    private fun loadPolicies(order: Order) = screenModelScope.launch {
        if (order.acceptedResponseId == null && order.acceptedAt == null) { set { it.copy(policies = RequestState.Success(emptyList())) }; return@launch }
        if (_state.value.policies !is RequestState.Success) set { it.copy(policies = RequestState.Loading) }
        val r = policiesRepo.orderSnapshots(orderId)
        set { it.copy(policies = r) }
    }

    /** Only the parties and support can read appointments, and only accepted orders have one. */
    private fun loadAppointment(order: Order) = screenModelScope.launch {
        if (order.relation == OrderRelation.TARGETED_PROVIDER || order.acceptedResponseId == null) {
            set { it.copy(appointment = RequestState.Idle) }; return@launch
        }
        if (_state.value.appointment !is RequestState.Success) set { it.copy(appointment = RequestState.Loading) }
        val r = repo.appointment(orderId)
        set { it.copy(appointment = r) }
    }

    private fun loadAcceptedOffer(order: Order) = screenModelScope.launch {
        // GET /responses/{id} is for the author, the customer and support; an invited provider that lost gets a 403.
        val id = order.acceptedResponseId?.takeIf { order.relation != OrderRelation.TARGETED_PROVIDER }
        if (id == null) { set { it.copy(acceptedOffer = RequestState.Idle) }; return@launch }
        val r = repo.offer(id)
        set { it.copy(acceptedOffer = r) }
    }

    private fun loadBranches() {
        if (_state.value.branches is RequestState.Success) return
        val order = (_state.value.order as? RequestState.Success)?.data ?: return
        set { it.copy(branches = RequestState.Loading) }
        screenModelScope.launch {
            val r: RequestState<List<NamedRef>> = if (order.relation == OrderRelation.ACCEPTED_PROVIDER) {
                workspace.me().map { p -> p.branches.filter { it.active }.map { NamedRef(it.id, it.name) } }
            } else {
                val id = order.acceptedProviderId ?: return@launch
                marketplace.provider(id).map { p -> p.branches.filter { it.active }.map { NamedRef(it.id, it.name) } }
            }
            set { it.copy(branches = r) }
        }
    }

    private fun loadReasons() = screenModelScope.launch {
        set { it.copy(reasons = RequestState.Loading) }
        val r = catalog.cancellationReasons()
        set { it.copy(reasons = r) }
    }

    // ── Mutations ────────────────────────────────────────────────────────────────────────────────

    private fun <T> act(call: suspend () -> RequestState<T>, successMessage: String) = act(call) { successMessage }

    /**
     * Runs one mutation. Success: close the dialog, toast, re-fetch everything from the server. Stale state: toast the
     * reason, close and re-fetch. Other errors stay inside the open dialog with the user's input.
     */
    private fun <T> act(call: suspend () -> RequestState<T>, message: (T) -> String) {
        if (_state.value.busy) return
        set { it.copy(busy = true, dialogError = null) }
        screenModelScope.launch {
            when (val r = call()) {
                is RequestState.Success -> {
                    set { it.copy(busy = false, dialog = null, dialogError = null) }
                    AppState.toast(message(r.data))
                    refresh(initial = false)
                }
                is RequestState.Error -> {
                    if (r.apiCode in ErrorCodes.staleState || r.apiCode == "RATING_ALREADY_EXISTS") {
                        set { it.copy(busy = false, dialog = null, dialogError = null) }
                        AppState.toast(r.message, isError = true)
                        refresh(initial = false)
                    } else if (_state.value.dialog != null) {
                        set { it.copy(busy = false, dialogError = r) }
                    } else {
                        set { it.copy(busy = false) }
                        AppState.toast(r.message, isError = true)
                    }
                }
                else -> set { it.copy(busy = false) }
            }
        }
    }

    private fun upload(file: UploadFile) {
        val problem = OrderLimits.attachmentProblem(file)
        if (problem != null) { set { it.copy(upload = UploadStatus.Failed(problem)) }; return }
        val count = (_state.value.attachments as? RequestState.Success)?.data?.size ?: 0
        if (count >= OrderLimits.ATTACHMENTS) { set { it.copy(upload = UploadStatus.Failed(tr("This order already has {0} files.", OrderLimits.ATTACHMENTS))) }; return }
        set { it.copy(upload = UploadStatus.Uploading) }
        screenModelScope.launch {
            when (val r = repo.addAttachment(orderId, file)) {
                is RequestState.Success -> { set { it.copy(upload = UploadStatus.Done) }; loadAttachments() }
                is RequestState.Error -> {
                    set { it.copy(upload = UploadStatus.Failed(r.message)) }
                    if (r.apiCode in ErrorCodes.staleState) refresh(initial = false)
                }
                else -> set { it.copy(upload = UploadStatus.Idle) }
            }
        }
    }
}
