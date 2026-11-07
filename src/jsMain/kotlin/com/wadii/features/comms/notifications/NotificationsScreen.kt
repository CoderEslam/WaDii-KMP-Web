package com.wadii.features.comms.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AppMode
import com.wadii.core.session.AppModeState
import com.wadii.core.session.Session
import com.wadii.core.timeAgo
import com.wadii.domain.comms.CommsRepository
import com.wadii.domain.comms.Notification
import com.wadii.domain.comms.NotificationRef
import com.wadii.features.customer.requests.RequestDetailScreen
import com.wadii.features.disputes.DisputeDetailScreen
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.features.provider.application.ProviderApplicationScreen
import com.wadii.features.provider.finance.ProviderFinanceScreen
import com.wadii.features.provider.inbox.ProviderRequestScreen
import com.wadii.features.provider.offers.ProviderOffersScreen
import com.wadii.features.seller.ListingDetailScreen
import com.wadii.features.warranty.WarrantiesScreen
import com.wadii.state.AppState
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import kotlinx.coroutines.delay
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject
import cafe.adriel.voyager.core.screen.Screen as VoyagerScreen

private const val UNREAD_POLL_MS = 30_000L

/** Notifications with All / Unread tabs (API_V1 §12). Opening one marks it read and goes to what it is about. */
class NotificationsScreen : Screen {
    override val key: ScreenKey get() = "NotificationsScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<NotificationsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(Unit) { vm.onEvent(NotificationsEvent.Appear) }

        Page(tr("Notifications"), actions = {
            if (AppState.unreadNotifications > 0 || state.notifications.items.any { !it.read }) {
                SecondaryButton(tr("Mark all read"), icon = Icons.CHECK, loading = state.markingAll) { vm.onEvent(NotificationsEvent.MarkAllRead) }
            }
        }) {
            Tabs(listOf("all" to tr("All"), "unread" to tr("Unread")), if (state.unreadOnly) "unread" else "all") {
                vm.onEvent(NotificationsEvent.UnreadOnly(it == "unread"))
            }
            PagedView(state.notifications, onRetry = { vm.onEvent(NotificationsEvent.Retry) }, onMore = { vm.onEvent(NotificationsEvent.More) },
                empty = {
                    if (state.unreadOnly) EmptyState(tr("You're all caught up"), tr("No unread notifications. Switch to All to see older ones."), Icons.CHECK_CIRCLE)
                    else EmptyState(tr("No notifications yet"), tr("Offers, order updates and replies from WaDii appear here."), Icons.BELL)
                }) { items ->
                TicketList {
                    items.forEach { n ->
                        Ticket(if (n.read) Tone.MUTED else Tone.INFO, onClick = {
                            vm.onEvent(NotificationsEvent.Opened(n))
                            targetOf(n)?.let { navigator.push(it) }
                        }) {
                            Div(attrs = { cls("stack-sm") }) {
                                Div(attrs = { cls("row-between") }) {
                                    Span(attrs = { cls("ticket-title") }) { Text(n.title) }
                                    if (!n.read) Tag(tr("New"), Tone.INFO)
                                }
                                if (n.body.isNotBlank()) Span(attrs = { cls("small", if (n.read) "muted" else null) }) { Text(n.body) }
                                Span(attrs = { cls("tiny", "muted"); attr("title", formatDateTime(n.createdAt)) }) { Text(timeAgo(n.createdAt)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Where a notification leads (`refType` / `refId`). OFFER carries an offer id, which only the provider's offers list
 * can show, so customers stay on this screen.
 */
private fun targetOf(n: Notification): VoyagerScreen? {
    val ref = n.refType ?: return null
    val id = n.refId
    val mode = AppModeState.mode
    return when (ref) {
        NotificationRef.ORDER -> id?.let { OrderDetailScreen(it) }
        // refType REQUEST doesn't say which side it's for: invitations ("NEW_MATCHING_REQUEST") go to providers.
        NotificationRef.REQUEST -> id?.let {
            val forProvider = mode == AppMode.PROVIDER ||
                (Session.user?.canOperateAsProvider == true && Regex("MATCHING|INVIT|TARGET").containsMatchIn(n.type))
            if (forProvider) ProviderRequestScreen(it) else RequestDetailScreen(it)
        }
        NotificationRef.OFFER -> if (mode == AppMode.PROVIDER) ProviderOffersScreen() else null
        NotificationRef.DISPUTE -> id?.let { DisputeDetailScreen(it) }
        NotificationRef.WARRANTY_CLAIM -> WarrantiesScreen(asProvider = mode == AppMode.PROVIDER)
        NotificationRef.LISTING -> id?.let { ListingDetailScreen(it) }
        NotificationRef.SUBSCRIPTION -> ProviderFinanceScreen()
        NotificationRef.APPLICATION -> ProviderApplicationScreen()
        NotificationRef.UNKNOWN -> null
    }
}

/**
 * Mounted once by the app shell while signed in: polls `GET /notifications/unread-count` and writes
 * `AppState.unreadNotifications`, which the navigation badges read. Errors are ignored (next tick retries).
 */
@Composable
fun NotificationPoller() {
    val repo = koinInject<CommsRepository>()
    LaunchedEffect(Unit) {
        while (true) {
            val r = repo.unreadCount()
            if (r is RequestState.Success) AppState.unreadNotifications = r.data
            val m = repo.unreadMessages()
            if (m is RequestState.Success) AppState.unreadMessages = m.data
            delay(UNREAD_POLL_MS)
        }
    }
}
