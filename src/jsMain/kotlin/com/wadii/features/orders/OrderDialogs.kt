package com.wadii.features.orders

import androidx.compose.runtime.Composable
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.orders.OrderAction
import com.wadii.domain.orders.OrderDetail
import com.wadii.domain.orders.OrderRole
import com.wadii.domain.shared.FilePurpose
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Dialog
import com.wadii.ui.NumberField
import com.wadii.ui.PhotoKeysEditor
import com.wadii.ui.SecondaryButton
import com.wadii.ui.StarPicker
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Actions without a body: a confirmation that says what happens. */
private val confirmOnly = setOf(
    OrderAction.START, OrderAction.CONFIRM_COMPLETION, OrderAction.REPORT_NO_SHOW, OrderAction.ACCEPT_INTERRUPTION, OrderAction.CONFIRM_CASH
)

@Composable
internal fun OrderActionDialog(order: OrderDetail, form: ActionForm, busy: Boolean, vm: OrderDetailViewModel) {
    val close = { vm.onEvent(OrderDetailEvent.CloseForm) }
    val change: (ActionForm) -> Unit = { vm.onEvent(OrderDetailEvent.FormChanged(it)) }
    val formError: @Composable () -> Unit = { form.errors["form"]?.let { AlertBox(it, Tone.BAD) } }

    if (form.action in confirmOnly) {
        val (title, body, confirm) = confirmTexts(order, form.action)
        ConfirmDialog(
            title, body, confirm,
            danger = form.action == OrderAction.REPORT_NO_SHOW, busy = busy,
            onConfirm = { vm.onEvent(OrderDetailEvent.Submit) }, onCancel = close, extra = formError
        )
        return
    }

    val danger = form.action in setOf(OrderAction.CANCEL, OrderAction.COMPLAIN, OrderAction.DISPUTE_INTERRUPTION, OrderAction.DISPUTE_CASH)
    Dialog(dialogTitle(form.action), onClose = close, footer = {
        SecondaryButton(tr("Cancel"), enabled = !busy, onClick = close)
        Btn(form.action.label, if (danger) BtnKind.DANGER_SOLID else BtnKind.PRIMARY, loading = busy) { vm.onEvent(OrderDetailEvent.Submit) }
    }) {
        formError()
        when (form.action) {
            OrderAction.MARK_COMPLETED -> {
                AlertBox(tr("The customer is asked to check the work and confirm. Cash becomes due now."), Tone.INFO)
                TextAreaField(tr("Note for the customer (optional)"), form.text, { change(form.copy(text = it, errors = form.errors - "note")) },
                    error = form.errors["note"], maxLength = 1000, rows = 3)
            }
            OrderAction.CANCEL -> {
                AlertBox(tr("Canceling before the work starts is free in this version. The other side is told your reason."), Tone.INFO)
                TextAreaField(tr("Reason"), form.text, { change(form.copy(text = it, errors = form.errors - "reason")) },
                    error = form.errors["reason"], required = true, maxLength = 500, rows = 3)
            }
            OrderAction.RESCHEDULE -> {
                TextField(tr("New appointment"), form.whenLocal, { change(form.copy(whenLocal = it, errors = form.errors - "appointmentStart")) },
                    type = "datetime-local", error = form.errors["appointmentStart"], required = true,
                    hint = tr("The branch's working hours and free slots are checked when you save."))
                TextAreaField(tr("Reason (optional)"), form.text2, { change(form.copy(text2 = it, errors = form.errors - "reason")) },
                    error = form.errors["reason"], maxLength = 500, rows = 2)
            }
            OrderAction.REQUEST_INTERRUPTION -> {
                AlertBox(tr("The provider then submits what was done and the amount for it. You accept that statement or dispute it."), Tone.INFO)
                TextAreaField(tr("Why do you want to stop?"), form.text, { change(form.copy(text = it, errors = form.errors - "reason")) },
                    error = form.errors["reason"], required = true, maxLength = 500, rows = 3)
            }
            OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> {
                AlertBox(tr("The customer accepts or disputes this. If they accept, the proposed amount becomes the amount due."), Tone.INFO)
                TextAreaField(tr("Work done"), form.text, { change(form.copy(text = it, errors = form.errors - "workDone")) },
                    error = form.errors["workDone"], required = true, maxLength = 4000, rows = 4)
                NumberField(tr("Labour cost"), form.labor, { change(form.copy(labor = it, errors = form.errors - "laborCost")) }, error = form.errors["laborCost"], required = true)
                NumberField(tr("Parts cost"), form.parts, { change(form.copy(parts = it, errors = form.errors - "partsCost")) }, error = form.errors["partsCost"], required = true)
                NumberField(tr("Proposed amount"), form.amount, { change(form.copy(amount = it, errors = form.errors - "proposedAmount")) },
                    error = form.errors["proposedAmount"], required = true, hint = tr("What you ask the customer to pay in cash for the work done."))
                PhotoKeysEditor(tr("Evidence photos"), form.keys, FilePurpose.EVIDENCE, 10, { change(form.copy(keys = it)) })
            }
            OrderAction.COMPLAIN, OrderAction.DISPUTE_INTERRUPTION -> {
                AlertBox(
                    if (form.action == OrderAction.COMPLAIN) tr("This opens a service-quality dispute that WaDii reviews. The order stays open until it's resolved.")
                    else tr("This opens a dispute. WaDii reviews the statement and your evidence and decides the final amount."),
                    Tone.WARN
                )
                TextAreaField(tr("What happened?"), form.text, { change(form.copy(text = it, errors = form.errors - "description")) },
                    error = form.errors["description"], required = true, maxLength = 4000, rows = 4)
                PhotoKeysEditor(tr("Evidence photos"), form.keys, FilePurpose.EVIDENCE, 10, { change(form.copy(keys = it)) })
            }
            OrderAction.REPORT_CASH -> {
                AlertBox(tr("The customer is asked to confirm. WaDii records what you report and does not verify cash."), Tone.INFO)
                NumberField(tr("Cash you collected"), form.amount, { change(form.copy(amount = it, errors = form.errors - "amount")) },
                    error = form.errors["amount"], required = true,
                    hint = tr("Amount due: {0}. Enter it in full if you collected everything; a smaller amount is recorded as partly collected.", formatMoney(order.amountDue)))
            }
            OrderAction.DISPUTE_CASH -> {
                AlertBox(tr("Use this if the provider's cash report is wrong. A dispute opens and WaDii reviews it."), Tone.WARN)
                TextAreaField(tr("What's wrong with the report?"), form.text, { change(form.copy(text = it, errors = form.errors - "description")) },
                    error = form.errors["description"], required = true, maxLength = 4000, rows = 4)
            }
            OrderAction.PROPOSE_CHARGE -> {
                AlertBox(tr("The customer approves or rejects it. Approved charges are added to the amount due."), Tone.INFO)
                TextField(tr("What is it for?"), form.text, { change(form.copy(text = it, errors = form.errors - "description")) },
                    error = form.errors["description"], required = true, maxLength = 500)
                NumberField(tr("Amount"), form.amount, { change(form.copy(amount = it, errors = form.errors - "amount")) }, error = form.errors["amount"], required = true)
            }
            OrderAction.RATE -> {
                Div(attrs = { cls("stack-sm") }) {
                    Span(attrs = { cls("label") }) { Text(tr("Your rating")) }
                    StarPicker(form.stars) { change(form.copy(stars = it, errors = form.errors - "stars")) }
                    form.errors["stars"]?.let { Span(attrs = { cls("err") }) { Text(it) } }
                }
                TextAreaField(tr("Comment (optional)"), form.text, { change(form.copy(text = it, errors = form.errors - "comment")) },
                    error = form.errors["comment"], maxLength = 2000, rows = 3)
            }
            else -> {}
        }
    }
}

@Composable
internal fun ChargeDecisionDialog(d: ChargeDecision, busy: Boolean, vm: OrderDetailViewModel) {
    ConfirmDialog(
        if (d.approve) tr("Approve this charge?") else tr("Reject this charge?"),
        if (d.approve) tr("{0} for \"{1}\" is added to the amount you pay in cash.", formatMoney(d.charge.amount), d.charge.description)
        else tr("The provider isn't paid {0} for \"{1}\" through this order.", formatMoney(d.charge.amount), d.charge.description),
        if (d.approve) tr("Approve charge") else tr("Reject charge"),
        danger = !d.approve, busy = busy,
        onConfirm = { vm.onEvent(OrderDetailEvent.ConfirmCharge) },
        onCancel = { vm.onEvent(OrderDetailEvent.AskCharge(null)) }
    )
}

private fun dialogTitle(a: OrderAction): String = when (a) {
    OrderAction.MARK_COMPLETED -> tr("Mark the work as completed")
    OrderAction.CANCEL -> tr("Cancel this order")
    OrderAction.RESCHEDULE -> tr("Reschedule the appointment")
    OrderAction.REQUEST_INTERRUPTION -> tr("Ask to stop the work")
    OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> tr("Statement of work done")
    OrderAction.COMPLAIN -> tr("Report a problem with the work")
    OrderAction.DISPUTE_INTERRUPTION -> tr("Dispute the stop statement")
    OrderAction.REPORT_CASH -> tr("Report cash collected")
    OrderAction.DISPUTE_CASH -> tr("Dispute the cash report")
    OrderAction.PROPOSE_CHARGE -> tr("Propose an extra charge")
    OrderAction.RATE -> tr("Rate the service")
    else -> a.label
}

private fun confirmTexts(o: OrderDetail, a: OrderAction): Triple<String, String, String> = when (a) {
    OrderAction.START -> Triple(
        tr("Start work?"),
        tr("The customer sees the order as in progress. After this the order can't be canceled; stopping early follows the stop-work process."),
        a.label
    )
    OrderAction.CONFIRM_COMPLETION -> Triple(
        tr("Confirm the work is done?"),
        tr("Only confirm after you've checked the work. Confirming completes the order, starts the warranty and lets you rate the provider. Nothing completes automatically, so if something is wrong, report a problem instead."),
        a.label
    )
    OrderAction.REPORT_NO_SHOW -> Triple(
        tr("Report a no-show?"),
        if (o.myRole == OrderRole.PROVIDER) tr("This reports that the customer didn't come to the appointment and cancels the order. You can report it only once the grace period after the appointment time has passed.")
        else tr("This reports that the provider didn't show up for the appointment and cancels the order. You can report it only once the grace period after the appointment time has passed."),
        a.label
    )
    OrderAction.ACCEPT_INTERRUPTION -> Triple(
        tr("Accept the stop statement?"),
        tr("The order ends here and the amount due becomes {0}, the amount the provider proposed. You pay it in cash to the provider.", formatMoney(o.interruption?.proposedAmount)),
        a.label
    )
    OrderAction.CONFIRM_CASH -> Triple(
        tr("Confirm you paid in cash?"),
        tr("Confirm only if you handed {0} in cash to the provider. WaDii records your confirmation; it doesn't move or verify money.", formatMoney(o.cashReportedAmount ?: o.amountDue)),
        tr("I paid this in cash")
    )
    else -> Triple(a.label, "", a.label)
}
