package com.wadii.features.provider.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.timeAgo
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.provider.OfferLineStatus
import com.wadii.domain.provider.OfferStatus
import com.wadii.domain.provider.ProviderRequestSummary
import com.wadii.domain.provider.ProviderRequestView
import com.wadii.domain.provider.TargetStatus
import com.wadii.features.comms.chat.ConversationKind
import com.wadii.features.comms.chat.StartChatButton
import com.wadii.features.provider.components.OfferLineDetail
import com.wadii.ui.AlertBox
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Countdown
import com.wadii.ui.DangerButton
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.Plate
import com.wadii.ui.PrimaryButton
import com.wadii.ui.PrivateGallery
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Requests WaDii matched to this workshop (API_V1 §7 `GET /provider/requests`). */
class ProviderInboxScreen : Screen {
    override val key: ScreenKey get() = "ProviderInboxScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderInboxViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Request inbox"), subtitle = tr("Customers near you who need a service you offer. Answer before the deadline."),
            actions = { SecondaryButton(tr("Refresh"), icon = Icons.REFRESH, small = true) { vm.onEvent(ProviderInboxEvent.Refresh) } }) {
            Tabs(listOf(ProviderInboxState.ALL to tr("All")) + TargetStatus.filters.map { it.name to it.label }, state.tab) {
                vm.onEvent(ProviderInboxEvent.Tab(it))
            }
            PagedView(state.requests, onRetry = { vm.onEvent(ProviderInboxEvent.Refresh) }, onMore = { vm.onEvent(ProviderInboxEvent.More) }, empty = {
                EmptyState(tr("Nothing here"), tr("New requests appear here as soon as a customer near you asks for a service you offer. Keep your services and branches up to date."), Icons.INBOX)
            }) { rows ->
                TicketList { rows.forEach { r -> InboxRow(r) { navigator.push(ProviderRequestScreen(r.requestId)) } } }
            }
        }
    }
}

@Composable
private fun InboxRow(r: ProviderRequestSummary, onOpen: () -> Unit) {
    val services = r.matchingCategories.joinToString(", ") { Catalog.categoryName(it) }.ifBlank { tr("Request #{0}", r.requestId) }
    Ticket(r.targetStatus.tone, onClick = onOpen, label = tr("Open request {0}: {1}", r.requestId, services)) {
        Div(attrs = { cls("stack-sm") }) {
            TicketHead(services, tag = {
                Div(attrs = { cls("row-tight") }) {
                    if (r.myOfferId != null && r.targetStatus != TargetStatus.OFFERED) Tag(tr("Offer sent"), Tone.OK)
                    Tag(r.targetStatus.label, r.targetStatus.tone)
                }
            }, meta = listOf(
                tr("#{0}", r.requestId),
                Catalog.areaName(r.areaId),
                r.distanceKm?.let { tr("{0} km away", (kotlin.math.round(it * 10) / 10).toString()) }.orEmpty(),
                r.invitedAt?.let { tr("Received {0}", timeAgo(it)) }.orEmpty()
            ))
            Div(attrs = { cls("row-between") }) {
                if (r.vehicleLabel != null) Plate(r.vehicleLabel) else Muted(tr("No vehicle needed"))
                if (r.targetStatus == TargetStatus.INVITED || r.targetStatus == TargetStatus.VIEWED) Countdown(r.responseDeadline, "Respond within {0}", "Deadline passed")
            }
        }
    }
}

/** One request seen by the provider (marks it viewed): details, the offer composer, or my existing offer. */
data class ProviderRequestScreen(val requestId: Long) : Screen {
    override val key: ScreenKey get() = "ProviderRequestScreen-$requestId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderRequestViewModel> { parametersOf(requestId) }
        val state by vm.state.collectAsState()

        Page(tr("Request #{0}", requestId), back = true, actions = {
            StartChatButton(ConversationKind.REQUEST, requestId, tr("Message customer"), small = true)
        }) {
            StateView(state.view, onRetry = { vm.onEvent(ProviderRequestEvent.Refresh) }) { v ->
                RequestDetails(v)
                val offer = v.myOffer
                val draft = state.draft
                when {
                    draft != null -> OfferComposer(draft, v.items, state.branches, state.sending, vm::onEvent)
                    offer != null -> MyOffer(v, vm::onEvent)
                    canOffer(v) -> Sheet(tr("Your answer")) {
                        Div(attrs = { cls("row") }) {
                            PrimaryButton(tr("Write offer"), icon = Icons.PENCIL) { vm.onEvent(ProviderRequestEvent.StartOffer) }
                        }
                    }
                    v.targetStatus == TargetStatus.DECLINED -> AlertBox(tr("You declined this request."), Tone.INFO)
                    else -> AlertBox(tr("This request no longer takes offers."), Tone.INFO)
                }
                if (offer == null && v.targetStatus != TargetStatus.DECLINED && canOffer(v)) Div(attrs = { cls("row") }) {
                    DangerButton(tr("Decline request"), icon = Icons.X_CIRCLE, small = true) { vm.onEvent(ProviderRequestEvent.AskDecline(true)) }
                }
            }
        }

        if (state.confirmDecline) {
            ConfirmDialog(tr("Decline this request?"), tr("The customer won't get an offer from you and the request leaves your open list."),
                tr("Decline request"), danger = true, busy = state.declineBusy,
                onConfirm = { vm.onEvent(ProviderRequestEvent.Decline) }, onCancel = { vm.onEvent(ProviderRequestEvent.AskDecline(false)) })
        }
        if (state.confirmWithdraw) {
            ConfirmDialog(tr("Withdraw offer?"), tr("Lines the customer hasn't accepted are withdrawn. Accepted lines and their orders stay."),
                tr("Withdraw offer"), danger = true, busy = state.withdrawBusy,
                onConfirm = { vm.onEvent(ProviderRequestEvent.Withdraw) }, onCancel = { vm.onEvent(ProviderRequestEvent.AskWithdraw(false)) })
        }
    }
}

@Composable
private fun RequestDetails(v: ProviderRequestView) {
    Sheet(tr("Request"), actions = { Tag(v.targetStatus.label, v.targetStatus.tone); Tag(v.requestStatus.label, v.requestStatus.tone) }) {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("row-between") }) {
                if (v.vehicle != null) Plate(v.vehicle.label, large = true) else Muted(tr("No vehicle needed"))
                Countdown(v.responseDeadline, "Respond within {0}", "Deadline passed")
            }
            val window = listOfNotNull(v.preferredTimeFrom, v.preferredTimeTo).joinToString("–")
            KeyValues(listOf(
                tr("Governorate") to Catalog.areaName(v.areaId),
                tr("Address") to v.address,
                tr("Preferred day") to v.preferredDate?.let { formatDate(it) },
                tr("Preferred time") to window.ifBlank { null },
                tr("Respond by") to v.responseDeadline?.let { formatDateTime(it) },
                tr("Customer notes") to v.notes
            ))
            Muted(tr("Customer contact details are shared once they accept your offer."))
            if (v.photoKeys.isNotEmpty()) Div(attrs = { cls("stack-sm") }) {
                Span(attrs = { cls("label") }) { Text(tr("Photos")) }
                PrivateGallery(v.photoKeys, tr("Request photo"))
            }
            Span(attrs = { cls("label") }) { Text(tr("Services for you")) }
            TicketList {
                v.items.forEach { item ->
                    Ticket(item.status.tone) {
                        TicketHead(item.category?.name ?: tr("Service #{0}", item.id), tag = { Tag(item.status.label, item.status.tone) },
                            meta = listOf(item.description))
                    }
                }
            }
        }
    }
}

@Composable
private fun MyOffer(v: ProviderRequestView, onEvent: (ProviderRequestEvent) -> Unit) {
    val offer = v.myOffer ?: return
    val active = offer.status == OfferStatus.ACTIVE
    Sheet(tr("Your offer"), actions = { Tag(offer.status.label, offer.status.tone) }) {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("row-between") }) {
                Muted(tr("Sent {0}", formatDateTime(offer.createdAt)))
                if (active) Countdown(offer.expiresAt)
            }
            offer.notes?.let { KeyValues(listOf(tr("Notes for the customer") to it)) }
            if (offer.locked) AlertBox(tr("The customer accepted a line, so this offer can't be edited any more."), Tone.INFO)
            offer.lines.forEach { OfferLineDetail(it) }
            if (active) Div(attrs = { cls("form-actions") }) {
                if (!offer.locked && canOffer(v)) SecondaryButton(tr("Edit offer"), icon = Icons.PENCIL) { onEvent(ProviderRequestEvent.EditOffer) }
                if (offer.lines.any { it.status == OfferLineStatus.PENDING }) {
                    DangerButton(tr("Withdraw offer"), icon = Icons.UNDO) { onEvent(ProviderRequestEvent.AskWithdraw(true)) }
                }
            } else if (canOffer(v)) Div(attrs = { cls("form-actions") }) {
                // Only one ACTIVE offer per request: after a withdrawal or expiry a new one can be sent.
                PrimaryButton(tr("Write a new offer"), icon = Icons.PENCIL) { onEvent(ProviderRequestEvent.StartOffer) }
            }
        }
    }
}
