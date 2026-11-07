package com.wadii.features.seller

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
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.shared.ListingStatus
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.PrimaryButton
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

private val statusTabs = listOf(
    ListingStatus.DRAFT, ListingStatus.PENDING_REVIEW, ListingStatus.ACTIVE, ListingStatus.REJECTED,
    ListingStatus.SOLD, ListingStatus.CLOSED, ListingStatus.EXPIRED
)

/** The seller's own listings by status, with owner actions and the active-listing quota (API_V1 §11). */
class MyListingsScreen : Screen {
    override val key: ScreenKey get() = "MyListingsScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<MyListingsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(Unit) { vm.onEvent(MyListingsEvent.Appear) }

        Page(tr("My listings"), subtitle = quotaLine(state.account),
            actions = { PrimaryButton(tr("New listing"), icon = Icons.PLUS) { navigator.push(ListingEditorScreen()) } }) {
            Tabs(listOf("" to tr("All")) + statusTabs.map { it.name to it.label }, state.status?.name ?: "") { v ->
                vm.onEvent(MyListingsEvent.Status(statusTabs.firstOrNull { it.name == v }))
            }
            PagedView(state.listings, onRetry = { vm.onEvent(MyListingsEvent.Refresh) }, onMore = { vm.onEvent(MyListingsEvent.More) },
                empty = {
                    if (state.status == null) EmptyState(tr("You haven't listed anything yet"), tr("List a used part or accessory. It goes live after WaDii reviews it."), Icons.TAG) {
                        SecondaryButton(tr("New listing"), icon = Icons.PLUS) { navigator.push(ListingEditorScreen()) }
                    } else EmptyState(tr("No listings with this status"), tr("Pick another tab to see the rest of your listings."), Icons.TAG)
                }) { items ->
                TicketList {
                    items.forEach { l ->
                        Ticket(l.status.tone) {
                            Div(attrs = { cls("stack-sm") }) {
                                TicketHead(l.title, tag = { Tag(l.status.label, l.status.tone) }, meta = listOf(
                                    formatMoney(l.price),
                                    categoryOf(l),
                                    l.expiresAt?.let { if (l.status == ListingStatus.ACTIVE) tr("Listed until {0}", formatDate(it)) else "" } ?: ""
                                ))
                                if (l.status == ListingStatus.REJECTED && !l.rejectionReason.isNullOrBlank()) {
                                    Span(attrs = { cls("small", "t-bad") }) { Text(tr("Rejected: {0}", l.rejectionReason)) }
                                }
                                Div(attrs = { cls("row-tight") }) {
                                    QuietButton(tr("View"), icon = Icons.EYE, small = true) { navigator.push(ListingDetailScreen(l.id)) }
                                    ListingOwnerButtons(l.status, state.busy, small = true,
                                        onEdit = { navigator.push(ListingEditorScreen(l.id)) }) { a -> vm.onEvent(MyListingsEvent.Ask(l, a)) }
                                }
                            }
                        }
                    }
                }
            }
            Muted(quotaSentence())
        }

        state.asking?.let { (l, a) ->
            ListingActionConfirm(l, a, state.busy, onConfirm = { vm.onEvent(MyListingsEvent.Confirm) }, onCancel = { vm.onEvent(MyListingsEvent.CancelAsk) })
        }
    }
}

private fun quotaLine(account: RequestState<SellerAccount>): String? =
    (account as? RequestState.Success)?.data?.let { tr("{0} of {1} active listings", it.activeListings, it.maxActiveListings) }

