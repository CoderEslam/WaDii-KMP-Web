package com.wadii.features.provider.offer

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.*
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.provider.*
import com.wadii.domain.shared.OrderRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.TargetStatus
import com.wadii.features.provider.FormError
import com.wadii.features.provider.trimNumber
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.compose.koinInject

/**
 * Codes after which the panel reloads the order and the offer, because the server state moved on
 * (on top of [ErrorCodes.staleState]).
 */
private val reloadCodes = ErrorCodes.staleState + setOf("RESPONSE_ALREADY_EXISTS", "RESPONSE_NOT_TARGETED", "RESPONSE_NOT_FOUND", ErrorCodes.CONFLICT)

/** State holder of the panel. The panel lives inside the orders feature's screen, so it is not a Voyager ScreenModel. */
private class OfferPanelModel(
    private val orderId: Long,
    private val offers: ProviderOffersRepository,
    private val workspace: ProviderWorkspaceRepository,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit
) {
    var order by mutableStateOf<RequestState<InvitedOrder>>(RequestState.Loading)
    var offer by mutableStateOf<RequestState<MyOffer?>>(RequestState.Loading)
    var branches by mutableStateOf<List<Branch>>(emptyList())
    var busy by mutableStateOf(false)
    var error by mutableStateOf<RequestState.Error?>(null)

    fun load() = scope.launch {
        val o = async { offers.order(orderId) }
        val m = async { offers.myOffer(orderId) }
        val p = async { workspace.me() }
        order = o.await()
        offer = m.await()
        p.await().getSuccessDataOrNull()?.let { branches = it.activeBranches }
    }

    private fun run(success: String, call: suspend () -> RequestState<*>, onOk: () -> Unit = {}) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            val r = call()
            busy = false
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(success)
                    onOk()
                    load(); onChanged()
                }
                is RequestState.Error -> {
                    error = r
                    AppState.toast(r.message, true)
                    if (r.apiCode in reloadCodes) { load(); onChanged() }
                }
                else -> {}
            }
        }
    }

    fun submit(draft: OfferDraft, onOk: () -> Unit) = run(tr("Offer sent to the customer."), { offers.submit(orderId, draft) }, onOk)
    fun update(id: Long, draft: OfferDraft, onOk: () -> Unit) = run(tr("Offer updated."), { offers.update(id, draft) }, onOk)
    fun withdraw(id: Long, onOk: () -> Unit) = run(tr("Offer withdrawn."), { offers.withdraw(id) }, onOk)
    fun decline(onOk: () -> Unit) = run(tr("Invitation declined."), { offers.declineInvitation(orderId) }, onOk)
}

/**
 * For TARGETED_PROVIDER / ACCEPTED_PROVIDER: the provider's own offer on this order (submit, edit, withdraw)
 * and declining the invitation (owner: provider feature, API_REFERENCE §7).
 */
@Composable
fun ProviderOfferPanel(order: OrderRef, onChanged: () -> Unit) {
    if (order.relation != OrderRelation.TARGETED_PROVIDER && order.relation != OrderRelation.ACCEPTED_PROVIDER) return
    val offersRepo = koinInject<ProviderOffersRepository>()
    val workspaceRepo = koinInject<ProviderWorkspaceRepository>()
    val scope = rememberCoroutineScope()
    val latestOnChanged by rememberUpdatedState(onChanged)
    val model = remember(order.id) { OfferPanelModel(order.id, offersRepo, workspaceRepo, scope) { latestOnChanged() } }
    // Re-read when the parent order changes status (accepted elsewhere, expired, ...).
    LaunchedEffect(order.id, order.status, order.acceptedResponseId) { model.load() }

    var editing by remember { mutableStateOf(false) }
    var confirmWithdraw by remember { mutableStateOf(false) }
    var confirmDecline by remember { mutableStateOf(false) }
    val now = rememberNow(30_000)

    Card(classes = "p-5") {
        SectionTitle(tr("Your offer"), Icons.RECEIPT)
        val o = model.order
        val m = model.offer
        when {
            o is RequestState.Error -> ErrorPanel(o) { model.load() }
            m is RequestState.Error -> ErrorPanel(m) { model.load() }
            o !is RequestState.Success || m !is RequestState.Success -> LoadingSkeletons(2, "h-20")
            else -> {
                val inv = o.data
                val mine = m.data
                when {
                    mine != null && editing && mine.isPending -> OfferForm(inv, model.branches, mine, model.busy, model.error,
                        onCancel = { editing = false; model.error = null },
                        onSubmit = { draft -> model.update(mine.id, draft) { editing = false } })
                    mine != null -> {
                        OfferSummary(mine, inv, now)
                        if (mine.isPending && inv.takesOffers && !isPast(inv.responseDeadline, now) && !isPast(mine.expiresAt, now)) {
                            Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
                                SecondaryButton(tr("Edit offer"), icon = Icons.PENCIL) { model.error = null; editing = true }
                                GhostButton(tr("Withdraw"), icon = Icons.UNDO) { confirmWithdraw = true }
                            }
                        }
                        FormError(model.error)
                    }
                    !inv.takesOffers || inv.relation != OrderRelation.TARGETED_PROVIDER -> P(attrs = { classes("text-sm", "text-body-subtle") }) {
                        Text(tr("This order isn't taking offers ({0}). You didn't send one.", inv.status.label.lowercase()))
                    }
                    inv.myTargetStatus == TargetStatus.DECLINED -> P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("You declined this invitation.")) }
                    inv.myTargetStatus == TargetStatus.EXPIRED -> P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Your invitation to this order has ended.")) }
                    isPast(inv.responseDeadline, now) -> P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("The deadline for offers on this order has passed.")) }
                    else -> {
                        inv.responseDeadline?.let {
                            P(attrs = { classes("text-sm", "text-fg-warning", "mb-3", "inline-flex", "items-center", "gap-1") }) {
                                Icon(Icons.TIMER, 14); Text(expiryLabel(it, now, verb = "Offers close in {0}"))
                            }
                        }
                        OfferForm(inv, model.branches, null, model.busy, model.error, onCancel = null,
                            onSubmit = { draft -> model.submit(draft) {} })
                    }
                }
                if (mine == null && inv.canDeclineInvitation) {
                    Div(attrs = { classes("mt-4", "pt-4", "border-t", "border-default", "flex", "flex-wrap", "items-center", "justify-between", "gap-2") }) {
                        P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Can't take this job? Let the customer's request go to others.")) }
                        GhostButton(tr("Decline invitation"), icon = Icons.X) { confirmDecline = true }
                    }
                }
            }
        }
    }

    ConfirmDialog(
        open = confirmWithdraw,
        title = tr("Withdraw your offer?"),
        body = tr("The customer can no longer accept it. Withdrawn offers stay in the order history, and you can't send another one on this order."),
        confirmLabel = tr("Withdraw offer"),
        danger = true,
        busy = model.busy,
        onConfirm = { (model.offer.getSuccessDataOrNull())?.let { model.withdraw(it.id) { confirmWithdraw = false } } ?: run { confirmWithdraw = false } },
        onDismiss = { confirmWithdraw = false }
    )
    ConfirmDialog(
        open = confirmDecline,
        title = tr("Decline this invitation?"),
        body = tr("You won't be able to send an offer on this order afterwards."),
        confirmLabel = tr("Decline"),
        danger = true,
        busy = model.busy,
        onConfirm = { model.decline { confirmDecline = false } },
        onDismiss = { confirmDecline = false }
    )
}

@Composable
private fun OfferSummary(offer: MyOffer, order: InvitedOrder, now: Double) {
    Div(attrs = { classes("flex", "flex-wrap", "items-center", "justify-between", "gap-2") }) {
        StatusPill(offer.status.label, offer.status.tone)
        if (offer.isPending && offer.expiresAt != null) {
            val past = isPast(offer.expiresAt, now)
            Span(attrs = { classes(*classNames("text-sm inline-flex items-center gap-1", if (past) "text-fg-danger" else "text-body-subtle")) }) {
                Icon(Icons.HOURGLASS, 14); Text(expiryLabel(offer.expiresAt, now))
            }
        }
    }
    Div(attrs = { classes("mt-3") }) {
        KeyValue(tr("Labor"), formatMoney(offer.laborCost, offer.currency))
        if (offer.partPrices.isNotEmpty()) {
            offer.partPrices.forEach { KeyValue(tr("Part: {0}", it.name.ifBlank { "#${it.sparePartId}" }), formatMoney(it.price, offer.currency)) }
        } else if (offer.partsCost > 0) KeyValue(tr("Parts"), formatMoney(offer.partsCost, offer.currency))
        if (offer.discount > 0) KeyValue(tr("Discount"), "-" + formatMoney(offer.discount, offer.currency), tone = Tone.Success)
        Div(attrs = { classes("border-t", "border-default", "mt-1", "pt-1") }) { KeyValue(tr("Price"), formatMoney(offer.price, offer.currency), strong = true) }
    }
    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3", "mt-3") }) {
        offer.branch?.let { b ->
            InfoRow(tr("Branch"), b.distanceKm?.let { tr("{0} · {1} km from the customer", b.name, trimNumber(it)) } ?: b.name, Icons.BUILDING)
        }
        offer.proposedAppointmentAt?.let { InfoRow(tr("Proposed appointment"), formatDateTime(it), Icons.CALENDAR) }
        offer.estimatedDurationMinutes?.let { InfoRow(tr("Estimated duration"), formatDuration(it * 60_000.0), Icons.CLOCK) }
        InfoRow(if (offer.updatedAt != null && offer.updatedAt != offer.createdAt) tr("Last updated") else tr("Sent"), formatDateTime(offer.updatedAt ?: offer.createdAt), Icons.SEND)
    }
    if (offer.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-3", "whitespace-pre-line") }) { Text(offer.description) }
    if (!offer.isPending && offer.status != ResponseStatus.ACCEPTED) P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
        Text(tr("Order status: {0}. Offers are kept as history and can't be sent again on the same order.", order.status.label))
    }
}

/** Submit (initial == null) or edit form. The price preview is an estimate; the server computes the real price. */
@Composable
private fun OfferForm(
    order: InvitedOrder,
    branches: List<Branch>,
    initial: MyOffer?,
    busy: Boolean,
    error: RequestState.Error?,
    onCancel: (() -> Unit)?,
    onSubmit: (OfferDraft) -> Unit
) {
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var labor by remember { mutableStateOf(initial?.laborCost?.let { trimNumber(it) }.orEmpty()) }
    val hasParts = order.spareParts.isNotEmpty()
    var perPart by remember { mutableStateOf(hasParts && (initial == null || initial.partPrices.isNotEmpty())) }
    var partsLump by remember { mutableStateOf(initial?.takeIf { it.partPrices.isEmpty() && it.partsCost > 0 }?.partsCost?.let { trimNumber(it) }.orEmpty()) }
    var partPrices by remember {
        mutableStateOf(order.spareParts.associate { p -> p.id to (initial?.partPrices?.firstOrNull { it.sparePartId == p.id }?.price?.let { trimNumber(it) } ?: "") })
    }
    var discount by remember { mutableStateOf(initial?.discount?.takeIf { it > 0 }?.let { trimNumber(it) }.orEmpty()) }
    var duration by remember { mutableStateOf(initial?.estimatedDurationMinutes?.toString().orEmpty()) }
    var branchId by remember { mutableStateOf(initial?.branch?.id) }
    var appointment by remember { mutableStateOf(instantToLocalInput(initial?.proposedAppointmentAt)) }
    var expiry by remember { mutableStateOf("") }
    val now = rememberNow(60_000)

    fun num(s: String): Double? = s.trim().replace(",", "").takeIf { it.isNotEmpty() }?.let { it.toDoubleOrNull() ?: Double.NaN }
    fun moneyError(v: Double?): String? = when {
        v != null && (v.isNaN() || v < 0) -> tr("Enter an amount of 0 or more.")
        v != null && hasMoreThanTwoDecimals(v) -> tr("Use at most 2 decimal places.")
        else -> null
    }

    val laborV = num(labor)
    val discountV = num(discount)
    val lumpV = num(partsLump)
    val perPartValues = partPrices.mapValues { num(it.value) }
    val partsV = if (perPart) perPartValues.values.filterNotNull().filter { !it.isNaN() }.sum() else lumpV
    val estimate = OfferEstimate.of(laborV?.takeIf { !it.isNaN() }, partsV?.takeIf { !it.isNaN() }, discountV?.takeIf { !it.isNaN() })
    val durationV = duration.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    val durationError = if (duration.isNotBlank() && (durationV == null || durationV < 5 || durationV > 20_160)) tr("Between 5 minutes and 14 days (20160).") else null
    val expiryMs = localInputToInstant(expiry)?.let { epochOf(it) }
    val expiryError = OfferEstimate.expiryProblem(expiryMs, now)
    val appointmentMs = localInputToInstant(appointment)?.let { epochOf(it) }
    val appointmentError = if (appointmentMs != null && appointmentMs <= now) tr("Pick a time in the future.") else null
    val descriptionError = when { description.isBlank() -> tr("Describe the work you'll do."); description.length > 4000 -> tr("At most 4000 characters."); else -> null }
    val priceError = when {
        (discountV ?: 0.0) > (laborV ?: 0.0) + (partsV ?: 0.0) -> tr("The discount can't be more than labor plus parts.")
        estimate <= 0 -> tr("The price must be more than zero.")
        else -> null
    }
    val fieldsInvalid = listOf(moneyError(laborV), moneyError(discountV), if (!perPart) moneyError(lumpV) else null).any { it != null } ||
        (perPart && perPartValues.values.any { moneyError(it) != null })
    val valid = descriptionError == null && priceError == null && !fieldsInvalid && durationError == null && expiryError == null && appointmentError == null

    Div(attrs = { classes("flex", "flex-col", "gap-4") }) {
        TextArea(tr("What you'll do"), description, rows = 4, required = true, error = if (description.isNotEmpty()) descriptionError else null,
            hint = tr("Work included, part brands, warranty you give...")) { description = it }

        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
            InputField(tr("Labor ({0})", order.currency), labor, type = "number", error = moneyError(laborV)) { labor = it }
            InputField(tr("Discount ({0})", order.currency), discount, type = "number", error = moneyError(discountV)) { discount = it }
        }

        if (hasParts) {
            Toggle("price-per-part", perPart, { perPart = it }, label = tr("Price each requested part"))
        }
        if (perPart) {
            Div(attrs = { classes("flex", "flex-col", "gap-2") }) {
                P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Leave blank for parts you won't supply.")) }
                order.spareParts.forEach { part ->
                    InputField("${part.name} (${order.currency})", partPrices[part.id].orEmpty(), type = "number", error = moneyError(perPartValues[part.id])) { v ->
                        partPrices = partPrices + (part.id to v)
                    }
                }
            }
        } else {
            InputField(tr("Parts ({0})", order.currency), partsLump, type = "number", error = moneyError(lumpV),
                hint = if (hasParts) null else tr("Optional: parts you supply, as one amount.")) { partsLump = it }
        }

        Div(attrs = { classes("rounded-neu-default", "bg-surface-secondary", "p-3") }) {
            KeyValue(tr("Estimated price"), formatMoney(estimate, order.currency), strong = true, tone = if (priceError != null) Tone.Danger else Tone.Neutral)
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Labor + parts - discount. WaDii calculates the final price when you send the offer.")) }
            priceError?.let { P(attrs = { classes("field-error", "mt-1") }) { Text(it) } }
        }

        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
            InputField(tr("Estimated duration (minutes)"), duration, type = "number", error = durationError) { duration = it }
            if (branches.isNotEmpty()) {
                val options: List<Branch?> = listOf(null) + branches
                SelectField(tr("Branch"), options, branches.firstOrNull { it.id == branchId },
                    { it?.name ?: if (initial == null) tr("The branch you were matched with") else tr("Keep current branch") }) { branchId = it?.id }
            }
        }
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
            InputField(tr("Proposed appointment (optional)"), appointment, type = "datetime-local", error = appointmentError,
                hint = tr("Must fall inside the branch's opening hours.")) { appointment = it }
            InputField(if (initial == null) tr("Offer valid until (optional)") else tr("New expiry (optional)"), expiry, type = "datetime-local", error = expiryError,
                hint = order.responseDeadline?.let { d ->
                    if (initial == null) tr("Default 48 hours. 1 hour to 7 days from now; never later than the offer deadline ({0}).", formatDateTime(d))
                    else tr("Blank keeps the current expiry. 1 hour to 7 days from now; never later than the offer deadline ({0}).", formatDateTime(d))
                } ?: if (initial == null) tr("Default 48 hours. 1 hour to 7 days from now.")
                    else tr("Blank keeps the current expiry. 1 hour to 7 days from now.")) { expiry = it }
        }

        FormError(error)
        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
            PrimaryButton(if (initial == null) tr("Send offer") else tr("Save changes"), loading = busy, disabled = !valid, icon = Icons.SEND) {
                onSubmit(OfferDraft(
                    description = description,
                    laborCost = laborV ?: 0.0,
                    partsCost = if (perPart) null else lumpV,
                    discount = discountV,
                    partPrices = if (perPart) perPartValues.mapNotNull { (id, v) -> v?.let { id to it } } else null,
                    estimatedDurationMinutes = durationV,
                    expiresAt = localInputToInstant(expiry),
                    branchId = branchId,
                    proposedAppointmentAt = localInputToInstant(appointment)
                ))
            }
            if (onCancel != null) SecondaryButton(tr("Cancel"), disabled = busy, onClick = onCancel)
        }
    }
}
