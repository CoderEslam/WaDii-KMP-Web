package com.wadii.features.comms.chat

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.Conversation
import com.wadii.features.comms.Comms
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.SecondaryButton
import com.wadii.utils.RequestState
import com.wadii.utils.StatusCode
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject

/**
 * Opens the order's conversation (`GET /orders/{orderId}/conversation`). It exists only once an offer is accepted:
 * 404 `CONVERSATION_NOT_FOUND` shows a hint, 403 hides the button. The backend gives no per-conversation unread
 * count, so the badge only marks messages that arrived live while this order is on screen.
 */
@Composable
fun OrderChatButton(orderId: Long) {
    val chat = koinInject<ChatRepository>()
    val navigator = LocalNavigator.currentOrThrow
    var state by remember(orderId) { mutableStateOf<RequestState<Conversation>>(RequestState.Loading) }
    var attempt by remember(orderId) { mutableStateOf(0) }
    var liveUnread by remember(orderId) { mutableStateOf(0) }

    LaunchedEffect(orderId, attempt) {
        state = RequestState.Loading
        val r = chat.forOrder(orderId)
        if (r is RequestState.Success) Comms.remember(r.data)
        state = r
    }
    // Messages arriving while the order page is open.
    val conversationId = (state as? RequestState.Success)?.data?.id
    LaunchedEffect(conversationId) {
        if (conversationId == null) return@LaunchedEffect
        Comms.messages.collect { m ->
            if (m.conversationId == conversationId && m.senderId != Comms.myId) liveUnread++
        }
    }

    when (val s = state) {
        is RequestState.Success -> {
            Div(attrs = { classes("relative", "inline-flex") }) {
                SecondaryButton(if (liveUnread > 0) tr("Open chat ({0} new)", liveUnread) else tr("Open chat"), icon = Icons.CHAT) {
                    liveUnread = 0
                    navigator.push(ConversationScreen(s.data.id))
                }
            }
        }
        is RequestState.Error -> when {
            s.code == StatusCode.Forbidden || s.apiCode == "ACCESS_DENIED" -> {}
            s.apiCode == "CONVERSATION_NOT_FOUND" || s.code == StatusCode.NotFound -> {
                Div(attrs = {
                    classes("inline-flex", "items-center", "gap-2", "text-sm", "text-body-subtle", "px-3", "py-2", "rounded-neu-default", "border", "border-default", "bg-surface-secondary")
                    attr("aria-disabled", "true")
                    attr("role", "note")
                }) { Icon(Icons.CHAT, 16); Text(tr("Chat opens once an offer is accepted")) }
            }
            else -> Button(attrs = {
                classes("inline-flex", "items-center", "gap-2", "text-sm", "text-fg-danger", "bg-transparent", "border-0", "cursor-pointer", "p-0")
                attr("type", "button")
                onClick { attempt++ }
            }) { Icon(Icons.REFRESH, 14); Span { Text(tr("Chat unavailable. Try again")) } }
        }
        else -> Div(attrs = { classes("skeleton", "h-11", "rounded-neu-default"); style { property("width", "140px") } })
    }
}
