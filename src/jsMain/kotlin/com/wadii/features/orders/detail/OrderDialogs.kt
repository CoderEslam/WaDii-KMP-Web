package com.wadii.features.orders.detail

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.instantToLocalInput
import com.wadii.core.localInputToInstant
import com.wadii.core.todayDate
import com.wadii.domain.catalog.CancellationReason
import com.wadii.domain.orders.Offer
import com.wadii.domain.orders.Order
import com.wadii.domain.orders.OrderEdit
import com.wadii.domain.shared.OrderRelation
import com.wadii.features.orders.components.FieldDetails
import com.wadii.features.orders.create.OrderLimits
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*
import kotlin.js.Date

/** Every dialog of the order screen; [OrderDetailState.dialog] says which one is open. */
@Composable
internal fun OrderDialogs(order: Order, s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit) {
    val close = { on(OrderDetailEvent.CloseDialog) }
    when (val d = s.dialog) {
        null -> {}
        OrderDialog.Edit -> EditDialog(order, s, on)
        OrderDialog.Cancel -> CancelDialog(order, s, on)
        is OrderDialog.Accept -> ConfirmDialog(
            open = true, title = tr("Accept this offer?"),
            body = tr(
                "You're choosing {0} for {1}. All other pending offers are declined, the order's policies are locked, chat opens with the provider and payment opens for this price.",
                d.offer.provider.name, formatMoney(d.offer.price, d.offer.currency)
            ),
            confirmLabel = tr("Accept offer"), busy = s.busy, onConfirm = { on(OrderDetailEvent.Accept(d.offer.id)) }, onDismiss = close,
            extra = { OfferSummary(d.offer); DialogError(s.dialogError) }
        )
        is OrderDialog.Decline -> ConfirmDialog(
            open = true, title = tr("Decline this offer?"),
            body = tr("{0} is told their offer was declined. It stays on the order as history and can't be accepted afterwards.", d.offer.provider.name),
            confirmLabel = tr("Decline offer"), danger = true, busy = s.busy, onConfirm = { on(OrderDetailEvent.Decline(d.offer.id)) }, onDismiss = close,
            extra = { DialogError(s.dialogError) }
        )
        OrderDialog.Start -> ConfirmDialog(
            open = true, title = tr("Start the work?"),
            body = tr("The order moves to In progress and the customer is notified. You can start only when everything due on the order is paid."),
            confirmLabel = tr("Start work"), busy = s.busy, onConfirm = { on(OrderDetailEvent.Start) }, onDismiss = close,
            extra = {
                val e = s.dialogError
                if (e?.apiCode == "ORDER_NOT_FULLY_PAID") Alert(
                    AlertVariant.Warning,
                    tr("The customer hasn't paid everything due yet. WaDii requires payment before service starts; check the Payments tab and start once it shows fully paid."),
                    heading = tr("Not fully paid")
                ) else DialogError(e)
            }
        )
        OrderDialog.MarkDone -> ConfirmDialog(
            open = true, title = tr("Mark the work as done?"),
            body = tr("The customer is asked to confirm completion. If they don't respond, the order may complete automatically after the waiting period when nothing is outstanding."),
            confirmLabel = tr("Mark as done"), busy = s.busy, onConfirm = { on(OrderDetailEvent.MarkDone) }, onDismiss = close,
            extra = { DialogError(s.dialogError) }
        )
        OrderDialog.ConfirmCompletion -> ConfirmDialog(
            open = true, title = tr("Confirm the work is complete?"),
            body = tr("The order is completed, the invoice and any warranty are issued, and you can rate the provider. If something is wrong, go back and open a dispute instead."),
            confirmLabel = tr("Confirm completion"), busy = s.busy, onConfirm = { on(OrderDetailEvent.ConfirmCompletion) }, onDismiss = close,
            extra = {
                val e = s.dialogError
                if (e?.apiCode == "ORDER_NOT_FULLY_PAID") Alert(AlertVariant.Warning, tr("Something is still due on this order (for example an approved extra charge). Pay it from the Payments tab first."))
                else DialogError(e)
            }
        )
        OrderDialog.DeleteRating -> ConfirmDialog(
            open = true,
            title = tr("Delete this rating?"),
            body = tr("It's removed from the provider's reviews and their average is recalculated."),
            confirmLabel = tr("Delete rating"), danger = true, busy = s.busy,
            onConfirm = { on(OrderDetailEvent.DeleteRating) }, onDismiss = { on(OrderDetailEvent.CloseDialog) },
            extra = { DialogError(s.dialogError) }
        )
        OrderDialog.Schedule -> ScheduleDialog(s, now, on)
        OrderDialog.NoShow -> NoShowDialog(order, s, on)
        OrderDialog.Rate -> RateDialog(s, on)
    }
}

@Composable
private fun DialogError(e: RequestState.Error?, shownFields: Set<String> = emptySet()) {
    if (e == null) return
    Div(attrs = { classes("mt-3", "flex", "flex-col", "gap-2") }) {
        Alert(AlertVariant.Danger, e.message)
        FieldDetails(e.details, shownFields)
    }
}

@Composable
private fun OfferSummary(offer: Offer) {
    Div(attrs = { classes("rounded-neu-default", "bg-surface-secondary", "p-3") }) {
        offer.laborCost?.let { KeyValue(tr("Labor"), formatMoney(it, offer.currency)) }
        offer.partsCost?.let { KeyValue(tr("Parts"), formatMoney(it, offer.currency)) }
        offer.discount?.takeIf { it > 0.0 }?.let { KeyValue(tr("Discount"), "-" + formatMoney(it, offer.currency), tone = Tone.Success) }
        KeyValue(tr("Total"), formatMoney(offer.price, offer.currency), strong = true)
        offer.proposedAppointmentAt?.let { KeyValue(tr("Proposed appointment"), formatDateTime(it)) }
    }
}

@Composable
private fun DialogFooter(busy: Boolean, confirmLabel: String, danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Div(attrs = { classes("flex", "justify-end", "gap-2") }) {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        if (danger) DangerButton(confirmLabel, loading = busy, onClick = onConfirm) else PrimaryButton(confirmLabel, loading = busy, onClick = onConfirm)
    }
}

@Composable
private fun EditDialog(order: Order, s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    var car by remember { mutableStateOf(order.carDescription) }
    var date by remember { mutableStateOf(order.requestedDate.orEmpty()) }
    var address by remember { mutableStateOf(order.address.orEmpty()) }
    var comment by remember { mutableStateOf(order.comment.orEmpty()) }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    val server = s.dialogError?.details.orEmpty()
    val close = { on(OrderDetailEvent.CloseDialog) }
    val save = {
        errors = buildMap {
            if (car.isBlank()) put("carDescription", tr("Describe the car."))
            else if (car.trim().length > OrderLimits.CAR_DESCRIPTION) put("carDescription", tr("Keep it under {0} characters.", OrderLimits.CAR_DESCRIPTION))
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date)) put("requestedDate", tr("Pick a day."))
            else if (date < todayDate()) put("requestedDate", tr("The date can't be in the past."))
            if (address.length > OrderLimits.ADDRESS) put("address", tr("Keep it under {0} characters.", OrderLimits.ADDRESS))
            if (comment.length > OrderLimits.COMMENT) put("comment", tr("Keep it under {0} characters.", OrderLimits.COMMENT))
        }
        if (errors.isEmpty()) {
            // Only changed fields are sent; null leaves a field as it is.
            on(OrderDetailEvent.SaveEdit(OrderEdit(
                carDescription = car.trim().takeIf { it != order.carDescription },
                requestedDate = date.takeIf { it != order.requestedDate },
                address = address.trim().takeIf { it != order.address.orEmpty() },
                comment = comment.takeIf { it != order.comment.orEmpty() }
            )))
        }
    }
    Modal(open = true, title = tr("Edit order"), onDismiss = { if (!s.busy) close() }, variant = ModalVariant.Form, footer = {
        DialogFooter(s.busy, tr("Save changes"), onDismiss = close, onConfirm = save)
    }) {
        P(attrs = { classes("text-sm", "text-body") }) { Text(tr("You can edit the order until the first offer arrives. Services can't change; cancel and create a new order for different work.")) }
        InputField(tr("Car description"), car, required = true, error = errors["carDescription"] ?: server["carDescription"]) { car = it }
        InputField(tr("Preferred day"), date, type = "date", required = true, error = errors["requestedDate"] ?: server["requestedDate"]) { date = it }
        InputField(tr("Address"), address, error = errors["address"] ?: server["address"]) { address = it }
        TextArea(tr("Notes"), comment, rows = 4, error = errors["comment"] ?: server["comment"]) { comment = it }
        DialogError(s.dialogError, setOf("carDescription", "requestedDate", "address", "comment"))
    }
}

@Composable
private fun CancelDialog(order: Order, s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    val customer = order.relation == OrderRelation.CUSTOMER
    val reasonRequired = !customer
    var reason by remember { mutableStateOf<CancellationReason?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val close = { on(OrderDetailEvent.CloseDialog) }
    val reasons = when (val r = s.reasons) {
        is RequestState.Success -> r.data.filter { order.relation == OrderRelation.ADMIN || it.usableBy(customer) }
        else -> emptyList()
    }
    val submit = {
        error = when {
            reasonRequired && reason == null && text.isBlank() -> tr("Pick a reason or write one.")
            text.length > 1000 -> tr("Keep the reason under {0} characters.", 1000)
            else -> null
        }
        if (error == null) on(OrderDetailEvent.Cancel(reason?.id, text.takeIf { it.isNotBlank() }))
    }
    Modal(open = true, title = tr("Cancel order #{0}?", order.id), onDismiss = { if (!s.busy) close() }, variant = ModalVariant.Form, footer = {
        DialogFooter(s.busy, tr("Cancel order"), danger = true, onDismiss = close, onConfirm = submit)
    }) {
        P(attrs = { classes("text-sm", "text-body") }) {
            Text(when (order.relation) {
                OrderRelation.ADMIN -> tr("Support cancellation: anything paid is refunded in full. Pending offers are canceled and the parties are notified. This can't be undone.")
                OrderRelation.ACCEPTED_PROVIDER -> tr("You'll no longer do this job. Pending payments are canceled and the customer is refunded in full. This can't be undone.")
                else -> if (order.isAccepted) tr("The provider is notified and the appointment is canceled. This can't be undone.")
                else tr("Pending offers are canceled and providers are notified. Nothing has been charged. This can't be undone.")
            })
        }
        cancellationRule(s, order)?.let { Alert(AlertVariant.Warning, it, heading = tr("Fees")) }
        when (val r = s.reasons) {
            is RequestState.Loading -> LoadingSkeletons(1, "h-11")
            is RequestState.Error -> P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Reasons didn't load; write your own below.")) }
            else -> if (reasons.isNotEmpty()) SelectField(
                label = tr("Reason"),
                options = listOf<CancellationReason?>(null) + reasons,
                selected = reason,
                optionLabel = { it?.text ?: if (reasonRequired) tr("Choose a reason") else tr("No reason / write my own") },
                required = reasonRequired
            ) { reason = it; error = null }
        }
        TextArea(
            label = if (reasons.isNotEmpty()) tr("Details") else tr("Reason"),
            value = text,
            rows = 3,
            required = reasonRequired && reason == null,
            error = error ?: s.dialogError?.details?.get("reason"),
            hint = if (reasonRequired) tr("Required. Shown to the other party and support.") else tr("Optional. Helps the provider and support.")
        ) { text = it; error = null }
        DialogError(s.dialogError, setOf("reason"))
    }
}

@Composable
private fun ScheduleDialog(s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit) {
    val existing = (s.appointment as? RequestState.Success)?.data
    val accepted = (s.acceptedOffer as? RequestState.Success)?.data
    var at by remember { mutableStateOf(instantToLocalInput(existing?.scheduledStart ?: accepted?.proposedAppointmentAt)) }
    var reason by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    var branchId by remember { mutableStateOf(existing?.branchId ?: accepted?.branch?.id) }
    val branches = (s.branches as? RequestState.Success)?.data.orEmpty()
    val close = { on(OrderDetailEvent.CloseDialog) }
    val save = {
        val instant = localInputToInstant(at)
        errors = buildMap {
            if (instant == null) put("startAt", tr("Pick a date and time."))
            else if (Date(instant).getTime() <= now) put("startAt", tr("Pick a time in the future."))
            if (existing != null && reason.isBlank()) put("reason", tr("Say why you're moving it; the other party sees this."))
            if (reason.length > 1000) put("reason", tr("Keep it under {0} characters.", 1000))
        }
        if (errors.isEmpty() && instant != null) on(OrderDetailEvent.Schedule(instant, reason.takeIf { it.isNotBlank() }, branchId))
    }
    val server = s.dialogError?.details.orEmpty()
    Modal(open = true, title = if (existing == null) tr("Set the appointment") else tr("Reschedule"), onDismiss = { if (!s.busy) close() }, variant = ModalVariant.Form, footer = {
        DialogFooter(s.busy, if (existing == null) tr("Save appointment") else tr("Move appointment"), onDismiss = close, onConfirm = save)
    }) {
        P(attrs = { classes("text-sm", "text-body") }) {
            Text(
                (existing?.branchName ?: accepted?.branch?.name)
                    ?.let { tr("At {0}. The time must be in the future and inside the branch's working hours on that day. The other party is notified.", it) }
                    ?: tr("The time must be in the future and inside the branch's working hours on that day. The other party is notified.")
            )
        }
        if (branches.isNotEmpty()) {
            SelectField(tr("Branch"), branches, branches.firstOrNull { it.id == branchId } ?: branches.first(), { it.name }) { branchId = it.id }
        }
        InputField(tr("Date and time"), at, type = "datetime-local", required = true, error = errors["startAt"] ?: server["startAt"]) { at = it }
        TextArea(
            if (existing == null) tr("Note (optional)") else tr("Reason for the change"), reason, rows = 3,
            required = existing != null, error = errors["reason"] ?: server["reason"]
        ) { reason = it }
        DialogError(s.dialogError, setOf("startAt", "reason"))
    }
}

@Composable
private fun NoShowDialog(order: Order, s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    var reason by remember { mutableStateOf("") }
    val customer = order.relation == OrderRelation.CUSTOMER
    ConfirmDialog(
        open = true,
        title = if (customer) tr("Report that the provider didn't show up?") else tr("Report that the customer didn't show up?"),
        body = if (customer) tr("The order may be canceled and you refunded in full. The provider can dispute this report.")
        else tr("The order may be canceled; the customer is refunded minus the no-show fee from this order's policy. The customer can dispute this report."),
        confirmLabel = tr("Report no-show"), danger = true, busy = s.busy,
        onConfirm = { on(OrderDetailEvent.NoShow(reason.takeIf { it.isNotBlank() })) },
        onDismiss = { on(OrderDetailEvent.CloseDialog) },
        extra = {
            TextArea(tr("What happened (optional)"), reason, rows = 3, hint = tr("Shown to the other party and support.")) { reason = it }
            DialogError(s.dialogError)
        }
    )
}

@Composable
private fun RateDialog(s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    val existing = (s.rating as? RequestState.Success)?.data
    var stars by remember { mutableStateOf(existing?.score ?: 0) }
    var comment by remember { mutableStateOf(existing?.comment.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val close = { on(OrderDetailEvent.CloseDialog) }
    val save = {
        error = when {
            stars !in 1..5 -> tr("Pick 1 to 5 stars.")
            comment.length > 2000 -> tr("Keep the comment under {0} characters.", 2000)
            else -> null
        }
        if (error == null) on(OrderDetailEvent.Rate(stars, comment.takeIf { it.isNotBlank() }))
    }
    Modal(open = true, title = if (existing == null) tr("Rate the provider") else tr("Edit your rating"), onDismiss = { if (!s.busy) close() }, variant = ModalVariant.Form, footer = {
        DialogFooter(s.busy, if (existing == null) tr("Send rating") else tr("Save rating"), onDismiss = close, onConfirm = save)
    }) {
        StarPicker(stars, error = if (stars !in 1..5) error else null) { stars = it; error = null }
        TextArea(tr("Comment (optional)"), comment, rows = 4, error = if (stars in 1..5) error else null, hint = tr("Other customers see this on the provider's page.")) { comment = it }
        DialogError(s.dialogError)
    }
}
