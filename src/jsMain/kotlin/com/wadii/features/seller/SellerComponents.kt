package com.wadii.features.seller

import androidx.compose.runtime.Composable
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.timeAgo
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.CommissionMode
import com.wadii.domain.shared.FeeTiming
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.ListingVocabulary
import com.wadii.domain.shared.PaymentMethod
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Dialog
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.PublicImage
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/*
 * Pieces shared by the seller screens: the marketplace card, owner actions per status (API_V1 §11), the seller fee
 * sentence from `/config/public`, and the report-paid dialog for seller fees.
 */

/** Owner actions on a listing. Allowed statuses come straight from the §11 table. */
enum class ListingAction {
    SUBMIT, MARK_SOLD, CLOSE;

    fun allowedFor(status: ListingStatus): Boolean = when (this) {
        SUBMIT -> status == ListingStatus.DRAFT || status == ListingStatus.REJECTED
        MARK_SOLD -> status == ListingStatus.ACTIVE
        CLOSE -> status == ListingStatus.DRAFT || status == ListingStatus.PENDING_REVIEW || status == ListingStatus.ACTIVE
    }

    val label: String get() = when (this) {
        SUBMIT -> tr("Submit for review"); MARK_SOLD -> tr("Mark sold"); CLOSE -> tr("Close listing")
    }

    val doneToast: String get() = when (this) {
        SUBMIT -> tr("Submitted for review"); MARK_SOLD -> tr("Marked sold"); CLOSE -> tr("Listing closed")
    }

    fun confirmTitle(title: String): String = when (this) {
        SUBMIT -> tr("Submit \"{0}\" for review?", title)
        MARK_SOLD -> tr("Mark \"{0}\" as sold?", title)
        CLOSE -> tr("Close \"{0}\"?", title)
    }

    val confirmBody: String get() = when (this) {
        SUBMIT -> listOf(tr("WaDii reviews the listing before buyers can see it."), quotaSentence(), sellerFeeSentence()).joinToString(" ")
        MARK_SOLD -> listOf(tr("Buyers will see it as sold and can no longer contact you about it."), sellerFeeSentence()).joinToString(" ")
        CLOSE -> tr("The listing comes off the marketplace. A closed listing can't be reopened.")
    }

    val danger: Boolean get() = this == CLOSE

    companion object {
        fun forStatus(status: ListingStatus): List<ListingAction> = entries.filter { it.allowedFor(status) }
        /** Edit is allowed while DRAFT or REJECTED (`PUT /listings/{id}`). */
        fun canEdit(status: ListingStatus): Boolean = status == ListingStatus.DRAFT || status == ListingStatus.REJECTED
    }
}

private fun plainNumber(v: Double): String = if (v == kotlin.math.floor(v)) v.toLong().toString() else v.toString()

/** The seller fee rule in one sentence (`Catalog.config.seller`). Display only; the server creates the fee. */
fun sellerFeeSentence(): String {
    val s = Catalog.config.seller
    if (s.feeMode == CommissionMode.NONE || s.feeMode == CommissionMode.UNKNOWN || s.feeValue <= 0.0) return tr("WaDii charges no seller fee.")
    val amount = if (s.feeMode == CommissionMode.PERCENT) tr("{0}% of the price", plainNumber(s.feeValue)) else formatMoney(s.feeValue)
    return when (s.feeTiming) {
        FeeTiming.ON_SOLD -> tr("WaDii charges a seller fee of {0} when you mark the item sold. You pay it outside the app and report it under Limits and fees.", amount)
        else -> tr("WaDii charges a seller fee of {0} when the listing is published. You pay it outside the app and report it under Limits and fees.", amount)
    }
}

/** The quota rule in one sentence. */
fun quotaSentence(): String {
    val s = Catalog.config.seller
    return tr("You can have up to {0} listings active or waiting for review at a time; each stays up for {1} days.", s.maxActiveListings, s.listingDurationDays)
}

fun conditionOf(l: Listing): String = ListingVocabulary.condition(l.condition)
fun categoryOf(l: Listing): String = ListingVocabulary.category(l.category)

/** Marketplace card (`.listing`), the whole card is one button. */
@Composable
fun ListingCard(l: Listing, onOpen: () -> Unit) {
    Button(attrs = { cls("listing"); attr("type", "button"); onClick { onOpen() } }) {
        Div(attrs = { cls("photo") }) {
            val key = l.photoKeys.firstOrNull()
            if (key != null) PublicImage(key, l.title, "") else Icon(Icons.IMAGE, 32, label = tr("No photo"))
        }
        Div(attrs = { cls("body") }) {
            Span(attrs = { cls("strong") }) { Text(l.title) }
            Span(attrs = { cls("num", "strong") }) { Text(formatMoney(l.price)) }
            Span(attrs = { cls("tiny", "muted") }) {
                Text(listOf(conditionOf(l), Catalog.areaName(l.areaId), timeAgo(l.publishedAt ?: l.createdAt)).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
    }
}

/** Confirm dialog for an owner action. */
@Composable
fun ListingActionConfirm(listing: Listing, action: ListingAction, busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    ConfirmDialog(action.confirmTitle(listing.title), action.confirmBody, action.label, danger = action.danger, busy = busy,
        onConfirm = onConfirm, onCancel = onCancel)
}

/** Owner action buttons for [status]; [onEdit] shows Edit when editing is allowed. */
@Composable
fun ListingOwnerButtons(status: ListingStatus, busy: Boolean, small: Boolean, onEdit: () -> Unit, onAction: (ListingAction) -> Unit) {
    if (ListingAction.canEdit(status)) SecondaryButton(tr("Edit"), icon = Icons.PENCIL, small = small, enabled = !busy, onClick = onEdit)
    ListingAction.forStatus(status).forEach { a ->
        Btn(a.label, if (a == ListingAction.CLOSE) BtnKind.QUIET else BtnKind.SECONDARY,
            icon = when (a) { ListingAction.SUBMIT -> Icons.SEND; ListingAction.MARK_SOLD -> Icons.CHECK; ListingAction.CLOSE -> Icons.X_CIRCLE },
            enabled = !busy, small = small) { onAction(a) }
    }
}

/** The report-paid form for one seller fee. */
data class ReportPaidForm(
    val entryId: Long,
    val amount: Double,
    val method: String = "",
    val reference: String = "",
    val error: String? = null,
    val busy: Boolean = false
)

@Composable
fun ReportPaidDialog(form: ReportPaidForm, onChange: (ReportPaidForm) -> Unit, onSubmit: () -> Unit, onClose: () -> Unit) {
    Dialog(tr("Report fee as paid"), onClose = onClose, footer = {
        SecondaryButton(tr("Cancel"), enabled = !form.busy, onClick = onClose)
        Btn(tr("Report as paid"), BtnKind.PRIMARY, loading = form.busy, onClick = onSubmit)
    }) {
        AlertBox(tr("Reporting doesn't settle the fee. WaDii checks the payment and then marks it settled."), Tone.INFO,
            title = tr("Amount: {0}", formatMoney(form.amount)))
        SelectField(tr("How did you pay?"), form.method, PaymentMethod.selectable.map { it.name to it.label },
            { onChange(form.copy(method = it, error = null)) }, emptyLabel = tr("Choose a method"), required = true,
            error = form.error)
        TextField(tr("Reference (optional)"), form.reference, { onChange(form.copy(reference = it)) },
            hint = tr("Transfer number, wallet receipt or a note that helps WaDii find the payment."), maxLength = 120)
    }
}
