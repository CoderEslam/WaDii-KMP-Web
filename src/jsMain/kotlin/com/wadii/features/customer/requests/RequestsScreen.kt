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
import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import com.wadii.core.timeAgo
import com.wadii.core.wireEnum
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.ui.Countdown
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.Plate
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div

/** Statuses whose response deadline still matters (offers can still arrive or be accepted). */
internal val RequestStatus.live: Boolean
    get() = this == RequestStatus.MATCHING || this == RequestStatus.OFFERS_AVAILABLE || this == RequestStatus.PARTIALLY_MATCHED

/** My service requests (API_V1 §6 `GET /requests`), newest first, filtered by status. */
class RequestsScreen : Screen {
    override val key: ScreenKey get() = "RequestsScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<RequestsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        LaunchedEffect(Unit) { vm.onEvent(RequestsEvent.Appeared) }

        Page(tr("My requests"), subtitle = tr("Ask once, compare offers from nearby workshops, pick the one you like."),
            actions = { PrimaryButton(tr("New request"), icon = Icons.PLUS) { navigator.push(CreateRequestScreen()) } }) {
            val filters = listOf("" to tr("All")) + listOf(
                RequestStatus.MATCHING, RequestStatus.OFFERS_AVAILABLE, RequestStatus.PARTIALLY_MATCHED,
                RequestStatus.CLOSED, RequestStatus.CANCELED, RequestStatus.EXPIRED
            ).map { it.name to it.label }
            Tabs(filters, state.status?.name ?: "") { v ->
                vm.onEvent(RequestsEvent.Filter(if (v.isEmpty()) null else wireEnum(v, RequestStatus.UNKNOWN)))
            }
            PagedView(state.requests, onRetry = { vm.onEvent(RequestsEvent.Refresh) }, onMore = { vm.onEvent(RequestsEvent.LoadMore) },
                empty = {
                    if (state.status == null) {
                        EmptyState(tr("No requests yet"), tr("Describe what your car needs and providers near you send their prices."), Icons.WRENCH) {
                            SecondaryButton(tr("New request"), icon = Icons.PLUS) { navigator.push(CreateRequestScreen()) }
                        }
                    } else {
                        EmptyState(tr("Nothing here"), tr("No requests with this status. Try another filter."), Icons.FILTER) {
                            SecondaryButton(tr("Show all requests")) { vm.onEvent(RequestsEvent.Filter(null)) }
                        }
                    }
                }) { items ->
                TicketList { items.forEach { RequestRow(it) { navigator.push(RequestDetailScreen(it.id)) } } }
            }
        }
    }
}

@Composable
private fun RequestRow(r: RequestSummary, onOpen: () -> Unit) {
    val title = r.categories.joinToString(", ") { Catalog.categoryName(it) }.ifBlank { tr("Request #{0}", r.id) }
    Ticket(r.status.tone, onClick = onOpen, label = tr("Open request: {0}", title)) {
        Div(attrs = { cls("stack-sm") }) {
            TicketHead(title, tag = { Tag(r.status.label, r.status.tone) }, meta = listOf(
                trCount(r.itemCount, "{0} service", "{0} services"),
                trCount(r.offerCount, "{0} offer", "{0} offers"),
                if (r.acceptedCount > 0) tr("{0} accepted", r.acceptedCount) else "",
                Catalog.areaName(r.areaId),
                timeAgo(r.createdAt)
            ))
            if (r.vehicleLabel != null || (r.status.live && r.responseDeadline != null)) {
                Div(attrs = { cls("row") }) {
                    r.vehicleLabel?.let { Plate(it) }
                    if (r.status.live) Countdown(r.responseDeadline, verb = "Offers close in {0}", expiredText = "Offers closed")
                }
            }
        }
    }
}
