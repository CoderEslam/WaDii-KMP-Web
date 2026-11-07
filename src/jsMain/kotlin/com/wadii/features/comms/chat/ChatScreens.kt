package com.wadii.features.comms.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.timeAgo
import com.wadii.domain.comms.ChatKind
import com.wadii.domain.comms.CommsRepository
import com.wadii.domain.shared.FilePurpose
import com.wadii.state.AppState
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.EmptyState
import com.wadii.ui.FileUploadButton
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.PrivateImage
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import org.w3c.dom.HTMLElement

/** What a conversation is about (API_V1 §12 `Conversation.kind`). */
enum class ConversationKind { ORDER, REQUEST, LISTING }

private const val LIST_POLL_MS = 15_000L
private const val THREAD_POLL_MS = 4_000L

/** Conversations of the signed-in user (API_V1 §12 `GET /conversations`), refreshed every 15 s while shown. */
class ConversationsScreen : Screen {
    override val key: ScreenKey get() = "ConversationsScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ConversationsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        // Runs only while this screen is the visible one; Voyager leaves the composition when another screen is pushed.
        LaunchedEffect(Unit) {
            while (true) {
                vm.onEvent(ConversationsEvent.Poll)
                delay(LIST_POLL_MS)
            }
        }

        Page(tr("Messages"), subtitle = tr("Chats about your orders, requests and used-item listings.")) {
            PagedView(state.conversations, onRetry = { vm.onEvent(ConversationsEvent.Retry) }, onMore = { vm.onEvent(ConversationsEvent.More) },
                empty = { EmptyState(tr("No messages yet"), tr("Start a chat from an order, a request or a listing. It shows up here."), Icons.CHAT) }) { items ->
                TicketList {
                    items.forEach { c ->
                        val title = c.title.ifBlank { c.kind.label }
                        Ticket(if (c.unread > 0) Tone.INFO else Tone.MUTED, onClick = { navigator.push(ConversationScreen(c.id, title)) }) {
                            Div(attrs = { cls("stack-sm") }) {
                                TicketHead(title, tag = {
                                    Div(attrs = { cls("row-tight") }) {
                                        Tag(c.kind.label, Tone.MUTED)
                                        if (c.unread > 0) Tag(tr("{0} unread", c.unread), Tone.INFO)
                                    }
                                }, meta = listOf(c.counterpartName, timeAgo(c.lastMessageAt)))
                                c.lastMessage?.takeIf { it.isNotBlank() }?.let {
                                    Span(attrs = { cls("small", if (c.unread > 0) "strong" else "muted") }) { Text(it.take(140)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One conversation (API_V1 §12): messages ascending, new ones polled every 4 s while the screen is shown. */
data class ConversationScreen(val conversationId: Long, val title: String = "") : Screen {
    override val key: ScreenKey get() = "ConversationScreen-$conversationId-$title"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ConversationViewModel> { parametersOf(conversationId) }
        val state by vm.state.collectAsState()

        // Tied to the composition: stops when the screen is popped or covered by another one.
        LaunchedEffect(Unit) {
            while (true) {
                vm.onEvent(ConversationEvent.Poll)
                delay(THREAD_POLL_MS)
            }
        }

        Page(title.ifBlank { tr("Conversation") }, back = true) {
            StateView(state.messages, onRetry = { vm.onEvent(ConversationEvent.Retry) }, loading = { Skeleton(4, blocks = false) }) { messages ->
                var thread by remember { mutableStateOf<HTMLElement?>(null) }
                val lastId = messages.lastOrNull()?.id
                // Auto-scroll to the newest message when one arrives.
                LaunchedEffect(lastId, thread) {
                    thread?.let { it.scrollTop = it.scrollHeight.toDouble() }
                }
                Div(attrs = {
                    cls("thread"); attr("role", "log"); attr("aria-live", "polite"); attr("aria-label", tr("Messages")); attr("tabindex", "0")
                    ref { el -> thread = el; onDispose { thread = null } }
                }) {
                    if (messages.isEmpty()) {
                        EmptyState(tr("No messages yet"), tr("Say hello and ask your question. The other side sees it here."), Icons.CHAT)
                    }
                    messages.forEach { m ->
                        Div(attrs = { cls("msg", if (m.mine) "mine" else null) }) {
                            Span(attrs = { cls("sr-only") }) { Text(if (m.mine) tr("You said:") else tr("They said:")) }
                            m.fileKey?.let { k -> Div { PrivateImage(k, tr("Attached photo")) } }
                            m.body?.takeIf { it.isNotBlank() }?.let { Span { Text(it) } }
                            Div(attrs = { cls("when"); attr("title", formatDateTime(m.createdAt)) }) { Text(timeAgo(m.createdAt)) }
                        }
                    }
                }
                Composer(state, vm)
            }
        }
    }
}

@Composable
private fun Composer(state: ConversationState, vm: ConversationViewModel) {
    Div(attrs = { cls("stack-sm") }) {
        state.attachmentKey?.let { key ->
            Div(attrs = { cls("row-tight") }) {
                PrivateImage(key, tr("Photo to send"))
                QuietButton(tr("Remove photo"), icon = Icons.X, small = true) { vm.onEvent(ConversationEvent.Attach(null)) }
            }
        }
        Div(attrs = { cls("composer") }) {
            Div(attrs = { cls("grow") }) {
                TextAreaField(tr("Message"), state.draft, { vm.onEvent(ConversationEvent.Draft(it)) }, rows = 2, maxLength = 4000,
                    error = state.sendError, placeholder = tr("Write a message"))
            }
        }
        Div(attrs = { cls("row-between") }) {
            if (state.attachmentKey == null) FileUploadButton(tr("Attach photo"), FilePurpose.CHAT, enabled = !state.sending) { ref -> vm.onEvent(ConversationEvent.Attach(ref.key)) }
            else Span {}
            Btn(tr("Send"), BtnKind.PRIMARY, icon = Icons.SEND, loading = state.sending,
                enabled = state.draft.isNotBlank() || state.attachmentKey != null) { vm.onEvent(ConversationEvent.Send) }
        }
    }
}

/**
 * Get-or-create a conversation (`POST /conversations {kind, refId, providerId?}`) and open it.
 * REQUEST chats started by the customer need [providerId]. Contract used by orders / requests / listings.
 */
@Composable
fun StartChatButton(kind: ConversationKind, refId: Long, label: String, providerId: Long? = null, small: Boolean = false) {
    val repo = koinInject<CommsRepository>()
    val navigator = LocalNavigator.currentOrThrow
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    SecondaryButton(label, icon = Icons.CHAT, small = small, loading = busy) {
        scope.launch {
            busy = true
            when (val r = repo.start(ChatKind.valueOf(kind.name), refId, providerId)) {
                is RequestState.Success -> navigator.push(ConversationScreen(r.data.id, r.data.title))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            busy = false
        }
    }
}
