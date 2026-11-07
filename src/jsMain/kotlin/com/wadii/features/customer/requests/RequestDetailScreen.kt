package com.wadii.features.customer.requests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.formatDuration
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import com.wadii.core.session.AppMode
import com.wadii.core.session.AppModeState
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.requests.OfferLineForCustomer
import com.wadii.domain.requests.OfferLineStatus
import com.wadii.domain.requests.RequestDetail
import com.wadii.domain.requests.ServiceItem
import com.wadii.features.comms.chat.ConversationKind
import com.wadii.features.comms.chat.StartChatButton
import com.wadii.features.customer.providers.PublicProviderScreen
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Countdown
import com.wadii.ui.Dialog
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.WarrantyBlock
import com.wadii.ui.KeyValues
import com.wadii.ui.Page
import com.wadii.ui.PartsTable
import com.wadii.ui.Plate
import com.wadii.ui.PriceBreakdown
import com.wadii.ui.PrivateGallery
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Stars
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/**
 * One request (API_V1 §6 `GET /requests/{id}`): the request header, then one section per service item with the
 * offers compared side by side. Customer actions (accept / decline / cancel / edit) are hidden in the admin console.
 */
data class RequestDetailScreen(val requestId: Long) : Screen {
    override val key: ScreenKey get() = "RequestDetailScreen-$requestId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<RequestDetailViewModel> { parametersOf(requestId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val customer = AppModeState.mode != AppMode.ADMIN

        LaunchedEffect(Unit) { vm.onEvent(RequestDetailEvent.Appeared) }
        LaunchedEffect(state.openOrderId) {
            val id = state.openOrderId ?: return@LaunchedEffect
            vm.onEvent(RequestDetailEvent.NavigationHandled)
            navigator.push(OrderDetailScreen(id))
        }

        val detail = state.detail.getSuccessDataOrNull()
        Page(tr("Request #{0}", requestId), back = true, actions = if (customer && detail != null) {
            {
                if (detail.editable) SecondaryButton(tr("Edit request"), icon = Icons.PENCIL) { navigator.push(CreateRequestScreen(editRequestId = requestId)) }
                if (detail.status.live) QuietButton(tr("Cancel request"), icon = Icons.X_CIRCLE) { vm.onEvent(RequestDetailEvent.AskCancelRequest) }
            }
        } else null) {
            StateView(state.detail, onRetry = { vm.onEvent(RequestDetailEvent.Refresh) }) { r ->
                RequestHeader(r)
                r.items.forEach { item ->
                    ItemSection(r, item, customer,
                        onAccept = { line -> vm.onEvent(RequestDetailEvent.AskAccept(item, line)) },
                        onDecline = { line -> vm.onEvent(RequestDetailEvent.AskDecline(line)) },
                        onCancel = { vm.onEvent(RequestDetailEvent.AskCancelItem(item)) },
                        onOpenOrder = { navigator.push(OrderDetailScreen(it)) },
                        onOpenProvider = { navigator.push(PublicProviderScreen(it)) })
                }
            }
        }

        state.accepting?.let { draft -> AcceptDialog(draft, vm) }

        state.declining?.let { line ->
            ConfirmDialog(tr("Decline this offer?"), tr("{0} is told you declined. You can't undo this.", line.provider.businessName),
                tr("Decline offer"), danger = true, busy = state.busy,
                onConfirm = { vm.onEvent(RequestDetailEvent.ConfirmDecline) }, onCancel = { vm.onEvent(RequestDetailEvent.CloseDialogs) })
        }

        state.cancelingItem?.let { item ->
            ConfirmDialog(tr("Cancel {0}?", item.category.name), tr("Pending offers for this service are closed. The other services in the request stay open."),
                tr("Cancel this service"), danger = true, busy = state.busy,
                onConfirm = { vm.onEvent(RequestDetailEvent.ConfirmCancelItem) }, onCancel = { vm.onEvent(RequestDetailEvent.CloseDialogs) })
        }

        if (state.cancelingRequest) {
            Dialog(tr("Cancel request?"), onClose = { vm.onEvent(RequestDetailEvent.CloseDialogs) }, footer = {
                SecondaryButton(tr("Keep request"), enabled = !state.busy) { vm.onEvent(RequestDetailEvent.CloseDialogs) }
                Btn(tr("Cancel request"), BtnKind.DANGER_SOLID, loading = state.busy) { vm.onEvent(RequestDetailEvent.ConfirmCancelRequest) }
            }) {
                P(attrs = { cls("prose") }) { Text(tr("Every service that isn't accepted yet is canceled and its offers are closed. Orders you already accepted are not affected.")) }
                TextAreaField(tr("Reason"), state.cancelReason, { vm.onEvent(RequestDetailEvent.CancelReason(it)) }, hint = tr("Optional"), rows = 3, maxLength = 500)
            }
        }
    }
}

@Composable
private fun RequestHeader(r: RequestDetail) {
    Sheet {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("row-between") }) {
                Div(attrs = { cls("row") }) {
                    Tag(r.status.label, r.status.tone)
                    if (r.status.live) Countdown(r.responseDeadline, verb = "Offers close in {0}", expiredText = "Offers closed")
                }
                r.vehicle?.let { Plate(it.label) }
            }
            val window = listOfNotNull(
                r.preferredDate?.let { formatDate(it) },
                if (r.preferredTimeFrom != null && r.preferredTimeTo != null) tr("{0} to {1}", r.preferredTimeFrom.take(5), r.preferredTimeTo.take(5)) else null
            ).joinToString(", ")
            KeyValues(listOf(
                tr("Area") to Catalog.areaName(r.areaId),
                tr("Address") to r.address,
                tr("Preferred time") to window,
                tr("Notes") to r.notes,
                tr("Sent to") to trCount(r.invitedProviders, "{0} provider", "{0} providers"),
                tr("Created") to formatDateTime(r.createdAt)
            ))
            if (r.vehicle == null) Span(attrs = { cls("small", "muted") }) { Text(tr("No vehicle on this request.")) }
            if (r.photoKeys.isNotEmpty()) PrivateGallery(r.photoKeys, tr("Request photo"))
        }
    }
}

@Composable
private fun ItemSection(
    r: RequestDetail,
    item: ServiceItem,
    customer: Boolean,
    onAccept: (OfferLineForCustomer) -> Unit,
    onDecline: (OfferLineForCustomer) -> Unit,
    onCancel: () -> Unit,
    onOpenOrder: (Long) -> Unit,
    onOpenProvider: (Long) -> Unit
) {
    Sheet(item.category.name, actions = { Tag(item.status.label, item.status.tone) }) {
        Div(attrs = { cls("stack") }) {
            if (item.description.isNotBlank()) P(attrs = { cls("prose") }) { Text(item.description) }
            if (item.orderId != null || (customer && item.status.open)) {
                Div(attrs = { cls("row") }) {
                    item.orderId?.let { id -> SecondaryButton(tr("Open order"), icon = Icons.ARROW_RIGHT, small = true) { onOpenOrder(id) } }
                    if (customer && item.status.open) QuietButton(tr("Cancel this service"), icon = Icons.X, small = true, onClick = onCancel)
                }
            }
            if (item.offers.isEmpty()) {
                if (item.status.open) {
                    AlertBox(tr("No offers yet. Providers have until {0}.", formatDateTime(r.responseDeadline)), Tone.INFO)
                } else P(attrs = { cls("small", "muted") }) { Text(tr("No offers were made for this service.")) }
            } else {
                Span(attrs = { cls("small", "muted") }) { Text(trCount(item.offers.size, "{0} offer", "{0} offers")) }
                Div {
                    item.offers.forEach { line ->
                        OfferLine(r.id, line, canAct = customer && item.status.open && line.status == OfferLineStatus.PENDING, customer = customer,
                            onAccept = { onAccept(line) }, onDecline = { onDecline(line) }, onOpenProvider = { onOpenProvider(line.provider.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun OfferLine(
    requestId: Long,
    line: OfferLineForCustomer,
    canAct: Boolean,
    customer: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onOpenProvider: () -> Unit
) {
    Div(attrs = { cls("offer", "stack") }) {
        Div(attrs = { cls("offer-head") }) {
            Div(attrs = { cls("stack-sm") }) {
                Span(attrs = { cls("strong") }) { Text(line.provider.businessName) }
                Div(attrs = { cls("row-tight") }) {
                    Stars(line.provider.ratingAverage, line.provider.ratingCount)
                    Span(attrs = { cls("small", "muted") }) { Text(trCount(line.provider.completedOrders, "{0} completed order", "{0} completed orders")) }
                }
                line.branch?.let { b ->
                    Span(attrs = { cls("small", "muted", "row-tight") }) {
                        Icon(Icons.MAP_PIN, 14)
                        Text(listOf(b.name, b.address, Catalog.areaName(b.areaId), b.distanceKm?.let { tr("{0} km away", oneDecimal(it)) } ?: "")
                            .filter { it.isNotBlank() }.joinToString(" · "))
                    }
                }
            }
            Div(attrs = { cls("stack-sm", "end") }) {
                Span(attrs = { cls("price-tag") }) { Text(formatMoney(line.pricing.customerTotal)) }
                Div(attrs = { cls("row-tight") }) {
                    Tag(line.status.label, line.status.tone)
                    if (line.status == OfferLineStatus.PENDING) Countdown(line.expiresAt)
                }
            }
        }
        Div(attrs = { cls("grid-2") }) {
            PriceBreakdown(line.pricing)
            Div(attrs = { cls("stack-sm") }) {
                WarrantyBlock(line.warranty)
                KeyValues(listOf(
                    tr("Estimated time") to line.estimatedMinutes?.let { formatDuration(it * 60_000.0) },
                    tr("Proposed start") to line.proposedStart?.let { formatDateTime(it) },
                    tr("Provider notes") to line.notes
                ))
            }
        }
        PartsTable(line.parts)
        Div(attrs = { cls("row") }) {
            if (canAct) {
                Btn(tr("Accept offer"), BtnKind.OK, icon = Icons.CHECK, onClick = onAccept)
                QuietButton(tr("Decline offer"), small = true, onClick = onDecline)
            }
            if (customer) StartChatButton(ConversationKind.REQUEST, requestId, tr("Message provider"), providerId = line.provider.id, small = true)
            QuietButton(tr("View provider"), icon = Icons.STORE, small = true, onClick = onOpenProvider)
        }
    }
}

private fun oneDecimal(v: Double): String = (kotlin.math.round(v * 10) / 10).toString()

@Composable
private fun AcceptDialog(draft: AcceptDraft, vm: RequestDetailViewModel) {
    Dialog(tr("Accept offer"), onClose = { vm.onEvent(RequestDetailEvent.CloseDialogs) }, footer = {
        SecondaryButton(tr("Cancel"), enabled = !draft.busy) { vm.onEvent(RequestDetailEvent.CloseDialogs) }
        Btn(tr("Accept offer"), BtnKind.PRIMARY, loading = draft.busy) { vm.onEvent(RequestDetailEvent.ConfirmAccept) }
    }) {
        Div(attrs = { cls("stack-sm") }) {
            Span(attrs = { cls("small", "muted") }) { Text(tr("{0} from {1}", draft.item.category.name, draft.line.provider.businessName)) }
            Span(attrs = { cls("price-tag") }) { Text(formatMoney(draft.line.pricing.customerTotal)) }
            Span(attrs = { cls("small", "muted") }) { Text(tr("You pay this in cash, directly to the provider, after the service.")) }
        }
        TextField(tr("Appointment"), draft.appointment, { vm.onEvent(RequestDetailEvent.Appointment(it)) }, type = "datetime-local",
            hint = if (draft.initial.isNotBlank()) tr("The provider proposed this time. Change it only if you need another one.")
            else tr("Optional. Leave empty to agree the time with the provider."),
            error = draft.error)
        P(attrs = { cls("small", "muted") }) { Text(tr("Accepting creates an order and closes the other offers for this service.")) }
    }
}
