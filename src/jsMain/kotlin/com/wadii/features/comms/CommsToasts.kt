package com.wadii.features.comms

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import cafe.adriel.voyager.navigator.LocalNavigator
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.NotificationsRepository
import com.wadii.features.comms.chat.ConversationScreen
import com.wadii.features.comms.notifications.openNotificationTarget
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.classNames
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject

/** Stack of realtime toasts (bottom-right on desktop, above the tab bar on phones). Tapping opens the target. */
@Composable
internal fun CommsToasts() {
    if (Comms.toasts.isEmpty()) return
    val navigator = LocalNavigator.current
    val chat = koinInject<ChatRepository>()
    val inbox = koinInject<NotificationsRepository>()
    val scope = rememberCoroutineScope()
    Div(attrs = {
        classes("fixed", "z-40", "flex", "flex-col", "gap-2")
        style {
            property("inset-inline-end", "16px"); property("inset-inline-start", "16px"); property("bottom", "88px")
            property("max-width", "380px"); property("margin-inline-start", "auto")
            property("pointer-events", "none")
        }
        attr("aria-live", "polite")
        attr("role", "status")
    }) {
        Comms.toasts.toList().forEach { t ->
            key(t.id) {
                Div(attrs = {
                    classes("bg-surface", "border", "border-default", "rounded-neu-base", "shadow-neu-xl", "p-3", "flex", "items-start", "gap-3", "pop")
                    style { property("pointer-events", "auto") }
                }) {
                    Span(attrs = {
                        classes("flex", "items-center", "justify-center", "rounded-full", "bg-brand-softer", "text-fg-brand-strong", "flex-shrink-0")
                        style { property("width", "36px"); property("height", "36px") }
                    }) { Icon(t.icon, 18) }
                    Button(attrs = {
                        classes("flex-1", "min-w-0", "text-start", "bg-transparent", "border-0", "p-0", "cursor-pointer")
                        attr("type", "button")
                        attr("aria-label", tr("Open: {0}", t.title))
                        onClick {
                            Comms.dismissToast(t.id)
                            val nav = navigator ?: return@onClick
                            scope.launch {
                                t.notification?.let { n ->
                                    if (!n.read) launch { inbox.markRead(n.id); Comms.refreshCounts() }
                                    openNotificationTarget(n, nav, chat)
                                }
                                t.conversationId?.let { nav.push(ConversationScreen(it)) }
                            }
                        }
                    }) {
                        P(attrs = { classes("text-sm", "font-semibold", "text-heading", "truncate") }) { Text(t.title) }
                        if (t.body.isNotBlank()) P(attrs = { classes(*classNames("text-sm text-body line-clamp-2")) }) { Text(t.body) }
                    }
                    Button(attrs = {
                        classes("icon-btn", "flex-shrink-0")
                        attr("type", "button")
                        attr("aria-label", tr("Dismiss"))
                        onClick { Comms.dismissToast(t.id) }
                    }) { Icon(Icons.X, 16) }
                }
            }
        }
    }
}
