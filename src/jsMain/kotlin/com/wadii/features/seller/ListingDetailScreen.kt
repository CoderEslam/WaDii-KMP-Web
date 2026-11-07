package com.wadii.features.seller

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.timeAgo
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ContactMethod
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.features.comms.chat.ConversationKind
import com.wadii.features.comms.chat.StartChatButton
import com.wadii.features.disputes.DisputeDetailScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PublicImage
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** One used-item listing (API_V1 §11 `GET /listings/{id}`): photos, facts, contact, owner actions, report. */
data class ListingDetailScreen(val listingId: Long) : Screen {
    override val key: ScreenKey get() = "ListingDetailScreen-$listingId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ListingDetailViewModel> { parametersOf(listingId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(Unit) { vm.onEvent(ListingDetailEvent.Appear) }
        LaunchedEffect(state.openedDisputeId) {
            state.openedDisputeId?.let { id ->
                vm.onEvent(ListingDetailEvent.DisputeShown)
                navigator.push(DisputeDetailScreen(id))
            }
        }

        val loaded = state.listing.getSuccessDataOrNull()
        Page(loaded?.title ?: tr("Listing"), back = true) {
            StateView(state.listing, onRetry = { vm.onEvent(ListingDetailEvent.Refresh) }, loading = { Skeleton(3) }) { l ->
                Div(attrs = { cls("grid-2") }) {
                    Photos(l)
                    Div(attrs = { cls("stack") }) {
                        Facts(l)
                        if (l.mine) OwnerSheet(l, state.busy, onEdit = { navigator.push(ListingEditorScreen(l.id)) }) { vm.onEvent(ListingDetailEvent.Ask(it)) }
                        else Contact(l)
                    }
                }
                Sheet(tr("Description")) { P(attrs = { cls("prose") }) { Text(l.description) } }
                if (!l.mine) Div(attrs = { cls("row") }) {
                    QuietButton(tr("Report this listing"), icon = Icons.FLAG) { vm.onEvent(ListingDetailEvent.OpenReport) }
                }
            }
        }

        val l = loaded
        val asking = state.asking
        if (l != null && asking != null) {
            ListingActionConfirm(l, asking, state.busy, onConfirm = { vm.onEvent(ListingDetailEvent.Confirm) }, onCancel = { vm.onEvent(ListingDetailEvent.Ask(null)) })
        }

        state.report?.let { form ->
            Dialog(tr("Report this listing"), onClose = { vm.onEvent(ListingDetailEvent.CloseReport) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !form.busy) { vm.onEvent(ListingDetailEvent.CloseReport) }
                Btn(tr("Send report"), BtnKind.PRIMARY, loading = form.busy) { vm.onEvent(ListingDetailEvent.SendReport) }
            }) {
                P(attrs = { cls("prose", "small", "muted") }) {
                    Text(tr("WaDii opens a dispute and a team member reviews the listing. The seller is not told who reported it."))
                }
                TextAreaField(tr("What's wrong with this listing?"), form.description,
                    { vm.onEvent(ListingDetailEvent.ReportChanged(form.copy(description = it, error = null))) },
                    hint = tr("For example: misleading photos, stolen part, wrong price, or the seller asked for payment in advance."),
                    error = form.error, required = true, maxLength = 4000)
            }
        }
    }
}

@Composable
private fun Photos(l: Listing) {
    var selected by remember(l.id) { mutableStateOf(0) }
    val keys = l.photoKeys
    Div(attrs = { cls("stack-sm") }) {
        if (keys.isEmpty()) {
            Div(attrs = { cls("listing") ; style { property("cursor", "default") } }) {
                Div(attrs = { cls("photo") }) { Icon(Icons.IMAGE, 40, label = tr("No photo")) }
            }
        } else {
            val shown = keys[selected.coerceIn(0, keys.size - 1)]
            PublicImage(shown, l.title, "photo-lg")
            if (keys.size > 1) Div(attrs = { cls("thumbs"); attr("role", "group"); attr("aria-label", tr("Photos")) }) {
                keys.forEachIndexed { i, k ->
                    Button(attrs = {
                        cls("thumb"); attr("type", "button")
                        attr("aria-label", tr("Show photo {0} of {1}", i + 1, keys.size))
                        attr("aria-pressed", (i == selected).toString())
                        style { property("padding", "0"); property("cursor", "pointer") }
                        onClick { selected = i }
                    }) { PublicImage(k, "", "") }
                }
            }
        }
    }
}

@Composable
private fun Facts(l: Listing) {
    Sheet {
        Div(attrs = { cls("stack-sm") }) {
            Div(attrs = { cls("row-between") }) {
                Span(attrs = { cls("price-tag") }) { Text(formatMoney(l.price)) }
                Tag(l.status.label, l.status.tone)
            }
            KeyValues(
                listOf(
                    tr("Category") to categoryOf(l),
                    tr("Condition") to conditionOf(l),
                    tr("Area") to Catalog.areaName(l.areaId),
                    tr("Location") to l.locationText,
                    tr("Seller") to l.sellerName,
                    tr("Published") to l.publishedAt?.let { "${formatDate(it)} (${timeAgo(it)})" },
                    tr("Listed until") to l.expiresAt?.let { formatDate(it) }
                )
            )
        }
    }
}

@Composable
private fun Contact(l: Listing) {
    Sheet(tr("Contact the seller")) {
        Div(attrs = { cls("stack-sm") }) {
            when {
                l.status == ListingStatus.SOLD -> AlertBox(tr("This item is sold."), Tone.INFO)
                l.status != ListingStatus.ACTIVE -> AlertBox(tr("This listing isn't on sale right now."), Tone.INFO)
                l.contactMethod == ContactMethod.PHONE -> {
                    val phone = l.phone
                    if (phone != null) {
                        A(href = "tel:$phone", attrs = { cls("btn", "btn-secondary") }) { Icon(Icons.PHONE, 18); Text(tr("Call {0}", phone)) }
                    } else Muted(tr("The seller prefers phone calls, but no number is shown right now."))
                }
                else -> StartChatButton(ConversationKind.LISTING, l.id, tr("Message seller"))
            }
            Muted(tr("Meet in a safe public place and check the item before you pay. WaDii doesn't handle payment for used items."))
        }
    }
}

@Composable
private fun OwnerSheet(l: Listing, busy: Boolean, onEdit: () -> Unit, onAction: (ListingAction) -> Unit) {
    Sheet(tr("Your listing")) {
        Div(attrs = { cls("stack") }) {
            if (l.status == ListingStatus.REJECTED) {
                AlertBox(l.rejectionReason ?: tr("WaDii didn't give a reason."), Tone.BAD, title = tr("WaDii rejected this listing")) {
                    Span(attrs = { cls("small") }) { Text(tr("Edit it and submit it again.")) }
                }
            }
            if (l.status == ListingStatus.PENDING_REVIEW) AlertBox(tr("WaDii is reviewing this listing. Buyers see it once it's approved."), Tone.INFO)
            if (l.status == ListingStatus.DRAFT) AlertBox(tr("Only you can see this draft. Submit it for review to publish it."), Tone.INFO)
            if (l.contactMethod == ContactMethod.PHONE) Muted(tr("Buyers see the phone number on your account while the listing is active."))
            val hasActions = ListingAction.canEdit(l.status) || ListingAction.forStatus(l.status).isNotEmpty()
            if (hasActions) Div(attrs = { cls("row-tight") }) { ListingOwnerButtons(l.status, busy, small = false, onEdit = onEdit, onAction = onAction) }
            else Muted(tr("No changes are possible in this status."))
        }
    }
}
