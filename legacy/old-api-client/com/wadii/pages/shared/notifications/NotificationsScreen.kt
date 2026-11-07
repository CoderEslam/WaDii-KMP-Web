package com.wadii.pages.shared.notifications

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.model.notification.UserNotification
import com.wadii.pages.provider.dashboard.ProviderDashboardScreen
import com.wadii.pages.provider.respond.RespondToOrderScreen
import com.wadii.screens.orders.detail.OrderDetailScreen
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.ui.classNames
import org.jetbrains.compose.web.dom.*

/** Server notification types: NEW_ORDER, NEW_RESPONSE, RESPONSE_ACCEPTED, RESPONSE_DECLINED, RESPONSE_REJECTED, ORDER_CANCELED, ORDER_STARTED, ORDER_COMPLETED, PROVIDER_ACCEPTED, PROVIDER_REJECTED. */
private data class NotificationLook(val icon: String, val tone: String)

private fun lookFor(n: UserNotification): NotificationLook = when (n.type?.uppercase()) {
    "RESPONSE_ACCEPTED" -> NotificationLook(Icons.TROPHY, "bg-success-soft text-fg-success")
    "PROVIDER_ACCEPTED" -> NotificationLook(Icons.BADGE_CHECK, "bg-success-soft text-fg-success")
    "RESPONSE_REJECTED", "RESPONSE_DECLINED", "PROVIDER_REJECTED" -> NotificationLook(Icons.X_CIRCLE, "bg-warning-soft text-fg-warning")
    "NEW_ORDER" -> NotificationLook(Icons.INBOX, "bg-brand-softer text-fg-brand")
    "NEW_RESPONSE" -> NotificationLook(Icons.RECEIPT, "bg-brand-softer text-fg-brand")
    "ORDER_CANCELED" -> NotificationLook(Icons.X_CIRCLE, "bg-danger-soft text-fg-danger")
    "ORDER_STARTED" -> NotificationLook(Icons.WRENCH, "bg-secondary-soft text-secondary")
    "ORDER_COMPLETED" -> NotificationLook(Icons.FLAG, "bg-success-soft text-fg-success")
    else -> when {
        n.title.contains("order", true) -> NotificationLook(Icons.PACKAGE, "bg-surface-secondary text-body")
        n.title.contains("offer", true) || n.title.contains("deal", true) -> NotificationLook(Icons.TAG, "bg-surface-secondary text-body")
        n.title.contains("message", true) -> NotificationLook(Icons.CHAT, "bg-surface-secondary text-body")
        else -> NotificationLook(Icons.BELL, "bg-surface-secondary text-body")
    }
}

/**
 * Where a notification leads. Provider-side events open the order as a seller sees it; customer-side events open
 * the order detail. Only an order id is ever in a notification, never contact details.
 */
private fun openTarget(n: UserNotification, navigator: Navigator, model: NotificationsViewModel) {
    val orderId = n.orderId?.toInt()
    val seller = AppState.user?.role == "PROVIDER"
    when (n.type?.uppercase()) {
        "NEW_ORDER", "RESPONSE_ACCEPTED", "RESPONSE_DECLINED", "RESPONSE_REJECTED", "ORDER_COMPLETED" ->
            orderId?.let { navigator.push(RespondToOrderScreen(it)) }
        // A cancelled order is told to sellers who replied; a buyer only ever sees their own orders.
        "ORDER_CANCELED" -> orderId?.let { navigator.push(if (seller) RespondToOrderScreen(it) else OrderDetailScreen(it)) }
        "NEW_RESPONSE", "ORDER_STARTED" -> orderId?.let { navigator.push(OrderDetailScreen(it)) }
        "PROVIDER_ACCEPTED" -> model.onEvent(NotificationsEvent.RefreshRole)
        else -> orderId?.let { navigator.push(if (seller) RespondToOrderScreen(it) else OrderDetailScreen(it)) }
    }
}

private fun timeLabel(iso: String): String {
    if (iso.isBlank()) return ""
    val today = com.wadii.utils.todayIso()
    val day = iso.take(10)
    val time = iso.drop(11).take(5)
    return if (day == today) "Today, $time" else "$day $time"
}

class NotificationsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<NotificationsViewModel>()
        val state by model.state.collectAsState()

        LaunchedEffect(state.becameSeller) {
            if (state.becameSeller) navigator.replaceAll(ProviderDashboardScreen())
        }
        val unread = state.notifications.count { !it.isRead }

        Div(attrs = { classes("max-w-3xl", "mx-auto", "space-y-6") }) {
            PageHeader(
                "Notifications",
                subtitle = when {
                    state.isLoading || state.notifications.isEmpty() -> null
                    unread == 0 -> "You're all caught up."
                    unread == 1 -> "1 unread"
                    else -> "$unread unread"
                },
                trailing = { if (unread > 0) GhostButton("Mark all as read", icon = Icons.CHECK) { model.onEvent(NotificationsEvent.MarkAllRead) } }
            )
            when {
                state.isLoading -> LoadingSkeletons(5, "h-20")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                state.notifications.isEmpty() ->
                    EmptyState(Icons.BELL, "Nothing new yet", "We'll tell you the moment a seller replies or an order moves.")
                else -> {
                    Div(attrs = { classes("space-y-2", "stagger") }) {
                        state.notifications.forEach { n ->
                            val look = lookFor(n)
                            Div(attrs = {
                                style { property("cursor", "pointer") }
                                onClick {
                                    if (!n.isRead) model.onEvent(NotificationsEvent.MarkRead(n.id))
                                    openTarget(n, navigator, model)
                                }
                            }) {
                                Card(classes = "flex items-start gap-4 px-4 py-4 hover:shadow-neu-md transition-all ${if (n.isRead) "" else "border-brand-subtle"}") {
                                    Div(attrs = {
                                        classes(*classNames("w-10", "h-10", "rounded-full", "flex-shrink-0", "inline-flex", "items-center", "justify-center", look.tone))
                                    }) { Icon(look.icon, 18) }
                                    Div(attrs = { classes("flex-1", "min-w-0") }) {
                                        Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                                            P(attrs = { classes("text-heading", "text-sm", if (n.isRead) "font-medium" else "font-semibold") }) { Text(n.title) }
                                            if (!n.isRead) Span(attrs = {
                                                classes("w-2", "h-2", "rounded-full", "bg-brand", "flex-shrink-0")
                                                attr("aria-label", "Unread")
                                            }) {}
                                        }
                                        if (n.body.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-0.5") }) { Text(n.body) }
                                        Div(attrs = { classes("flex", "items-center", "gap-3", "mt-1.5", "text-xs", "text-body-subtle") }) {
                                            if (n.createdAt.isNotBlank()) Span { Text(timeLabel(n.createdAt)) }
                                            if (n.orderId != null) Span(attrs = { classes("inline-flex", "items-center", "gap-1", "tnum") }) { Icon(Icons.PACKAGE, 12); Text("Order #${n.orderId}") }
                                        }
                                    }
                                    Div(attrs = { onClick { it.stopPropagation() } }) {
                                        IconButton(Icons.TRASH, "Delete notification", danger = true) { model.onEvent(NotificationsEvent.Delete(n.id)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
