package com.wadii.pages.shared.chat

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.isNotNullOrEmptyString
import com.wadii.domain.model.call.CallChannel
import com.wadii.domain.model.chat.ChatContact
import com.wadii.pages.shared.call.CallScreen
import com.wadii.state.AppState
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarSize
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Spinner
import com.wadii.ui.classNames
import com.wadii.utils.Constants
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.dom.*
import org.w3c.dom.HTMLDivElement

/**
 * Two-pane messenger. Conversations exist only between a buyer and the seller of an accepted order, so the list is the
 * server's chat-list and there is no "new conversation" affordance here: chats start from an order.
 */
class ChatScreen(private val initialContact: ChatContact? = null) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<ChatViewModel>()
        val state by model.state.collectAsState()
        val myId = AppState.user?.id
        val hasSelection = state.selectedContact != ChatContact()

        LaunchedEffect(initialContact) {
            initialContact?.let { model.onEvent(ChatEvent.SelectContact(it)) }
        }

        Div(attrs = {
            classes("flex", "bg-surface", "border", "border-default", "rounded-neu-base", "shadow-neu-sm", "overflow-hidden")
            style { property("height", "calc(100vh - 9.5rem)"); property("min-height", "480px") }
        }) {
            // ── Conversation list (hidden on phones while a chat is open) ─────────
            Div(attrs = {
                classes(*classNames(
                    "w-full", "md:w-80", "border-r", "border-default", "flex-col", "flex-shrink-0",
                    if (hasSelection) "hidden md:flex" else "flex"
                ))
            }) {
                Div(attrs = { classes("px-4", "h-14", "flex", "items-center", "border-b", "border-default") }) {
                    H2(attrs = { classes("text-lg", "text-heading") }) { Text("Messages") }
                }
                Div(attrs = { classes("flex-1", "overflow-y-auto") }) {
                    when {
                        state.isLoading && state.contacts.isEmpty() -> Div(attrs = { classes("p-3") }) { LoadingSkeletons(4, "h-14") }
                        state.error.isNotNullOrEmptyString() && state.contacts.isEmpty() -> P(attrs = { classes("p-6", "text-sm", "text-fg-danger") }) { Text(state.error) }
                        state.contacts.isEmpty() -> Div(attrs = { classes("p-8", "text-center") }) {
                            Div(attrs = { classes("mx-auto", "mb-3", "inline-flex", "items-center", "justify-center", "rounded-full", "bg-surface-secondary", "text-body-subtle"); style { property("width", "48px"); property("height", "48px") } }) { Icon(Icons.CHAT, 22) }
                            P(attrs = { classes("text-heading", "font-medium") }) { Text("No conversations yet") }
                            P(attrs = { classes("text-body-subtle", "text-sm", "mt-1") }) { Text("Chat opens with a seller once you accept their proposal.") }
                        }
                        else -> state.contacts.forEach { chatContact ->
                            val displayName = chatContact.contact.fullName.trim().ifBlank { "Unknown" }
                            val isSelected = state.selectedContact.id == chatContact.id
                            Button(attrs = {
                                classes(*classNames(
                                    "w-full", "flex", "items-center", "gap-3", "px-4", "py-3", "text-left", "transition-colors", "border-0", "cursor-pointer",
                                    if (isSelected) "bg-brand-softer" else "bg-transparent hover:bg-surface-secondary"
                                ))
                                attr("type", "button")
                                if (isSelected) attr("aria-current", "true")
                                onClick { model.onEvent(ChatEvent.SelectContact(chatContact)) }
                            }) {
                                Avatar(
                                    imageUrl = chatContact.contact.image?.takeIf { it.isNotBlank() }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" },
                                    initials = displayName.take(1).uppercase(),
                                    size = AvatarSize.LG
                                )
                                Div(attrs = { classes("flex-1", "min-w-0") }) {
                                    P(attrs = { classes("font-semibold", "text-heading", "truncate", "text-sm") }) { Text(displayName) }
                                    P(attrs = { classes("text-xs", "text-body-subtle", "truncate", "mt-0.5") }) { Text(chatContact.lastMessage.ifBlank { "Say hello" }) }
                                }
                                if (chatContact.unreadCount > 0) {
                                    Span(attrs = { classes("min-w-5", "h-5", "px-1.5", "rounded-full", "bg-brand", "text-on-brand", "text-xs", "font-bold", "inline-flex", "items-center", "justify-center") }) { Text(chatContact.unreadCount.toString()) }
                                }
                            }
                        }
                    }
                }
            }

            // ── Thread ───────────────────────────────────────────────────────────
            Div(attrs = { classes(*classNames("flex-1", "flex-col", "min-w-0", if (hasSelection) "flex" else "hidden md:flex")) }) {
                if (!hasSelection) {
                    Div(attrs = { classes("flex-1", "flex", "items-center", "justify-center", "text-center", "p-8") }) {
                        Div {
                            Div(attrs = { classes("mx-auto", "mb-3", "inline-flex", "items-center", "justify-center", "rounded-full", "bg-surface-secondary", "text-body-subtle"); style { property("width", "56px"); property("height", "56px") } }) { Icon(Icons.CHAT, 26) }
                            P(attrs = { classes("text-lg", "font-display", "font-semibold", "text-heading") }) { Text("Pick a conversation") }
                            P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text("Messages, calls and video with the other side of your deal.") }
                        }
                    }
                } else {
                    val contact = state.selectedContact
                    val displayName = contact.contact.fullName.trim().ifBlank { "Unknown" }
                    Div(attrs = { classes("px-3", "md:px-5", "h-14", "border-b", "border-default", "flex", "items-center", "gap-2") }) {
                        Div(attrs = { classes("md:hidden") }) {
                            IconButton(Icons.ARROW_LEFT, "Back to conversations") { model.onEvent(ChatEvent.SelectContact(ChatContact())) }
                        }
                        Div(attrs = { classes("relative") }) {
                            Avatar(
                                imageUrl = contact.contact.image?.takeIf { it.isNotBlank() }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" },
                                initials = displayName.take(1).uppercase(),
                                size = AvatarSize.Base
                            )
                            if (state.contactOnline == true) Span(attrs = {
                                classes("absolute", "-bottom-0.5", "-right-0.5", "w-3", "h-3", "rounded-full", "bg-success", "border-2", "border-surface")
                                attr("aria-label", "Online")
                            }) {}
                        }
                        Div(attrs = { classes("min-w-0", "flex-1") }) {
                            P(attrs = { classes("font-semibold", "text-heading", "truncate", "leading-tight") }) { Text(displayName) }
                            P(attrs = { classes("text-xs", "text-body-subtle", "leading-tight") }) {
                                Text(when (state.contactOnline) { true -> "Online"; false -> "Offline"; null -> " " })
                            }
                        }
                        Div(attrs = { classes("flex", "gap-1") }) {
                            IconButton(Icons.PHONE, "Voice call") {
                                val me = AppState.user?.id ?: return@IconButton
                                navigator.push(CallScreen(CallChannel.name(me, contact.contact.id), contact.contact.id, displayName, contact.contact.image, withVideo = false, isCaller = true))
                            }
                            IconButton(Icons.VIDEO, "Video call") {
                                val me = AppState.user?.id ?: return@IconButton
                                navigator.push(CallScreen(CallChannel.name(me, contact.contact.id), contact.contact.id, displayName, contact.contact.image, withVideo = true, isCaller = true))
                            }
                        }
                    }

                    var messagesContainer by remember { mutableStateOf<HTMLDivElement?>(null) }
                    var scrollHeightBeforeLoad by remember { mutableStateOf(0.0) }
                    LaunchedEffect(state.isLoadingMoreMessages) {
                        if (state.isLoadingMoreMessages) scrollHeightBeforeLoad = messagesContainer?.scrollHeight?.toDouble() ?: 0.0
                    }
                    LaunchedEffect(state.messages.size, state.selectedContact.id) {
                        messagesContainer?.let {
                            if (state.isLoadingMoreMessages) {
                                val diff = it.scrollHeight - scrollHeightBeforeLoad
                                it.scrollTop = it.scrollTop + diff
                            } else {
                                it.scrollTop = it.scrollHeight.toDouble()
                            }
                        }
                    }
                    Div(attrs = {
                        classes("flex-1", "overflow-y-auto", "px-4", "md:px-6", "py-5", "space-y-2", "bg-page")
                        attr("role", "log")
                        attr("aria-live", "polite")
                        ref { element ->
                            messagesContainer = element
                            val onScroll: (org.w3c.dom.events.Event) -> Unit = {
                                if (element.scrollTop < 80.0) model.onEvent(ChatEvent.LoadMoreMessages)
                            }
                            element.addEventListener("scroll", onScroll)
                            onDispose {
                                element.removeEventListener("scroll", onScroll)
                                messagesContainer = null
                            }
                        }
                    }) {
                        if (state.messagesLoading) {
                            Div(attrs = { classes("flex", "justify-center", "py-8") }) { Spinner() }
                        } else if (state.messages.isEmpty()) {
                            Div(attrs = { classes("flex", "items-center", "justify-center", "h-full", "text-body-subtle", "text-sm", "text-center") }) {
                                Text("No messages yet. Agree the time, the price and where to meet.")
                            }
                        } else {
                            state.messages.forEachIndexed { i, msg ->
                                val isMe = msg.fromUser.id == myId
                                val prevSame = i > 0 && state.messages[i - 1].fromUser.id == msg.fromUser.id
                                Div(attrs = { classes("flex", if (isMe) "justify-end" else "justify-start", if (prevSame) "mt-0.5" else "mt-3") }) {
                                    Div(attrs = {
                                        classes(*classNames(
                                            "max-w-[78%]", "md:max-w-md", "px-3.5", "py-2", "text-sm", "shadow-neu-xs",
                                            if (isMe) "bg-brand text-on-brand rounded-2xl rounded-br-md" else "bg-surface text-heading border border-default rounded-2xl rounded-bl-md"
                                        ))
                                    }) {
                                        Span(attrs = { style { property("white-space", "pre-wrap"); property("word-break", "break-word") } }) { Text(msg.text) }
                                        P(attrs = { classes("text-[10px]", "mt-1", "text-right", "tnum", if (isMe) "opacity-70" else "text-body-subtle") }) {
                                            Text(msg.createdAt.drop(11).take(5).ifBlank { msg.createdAt.take(16).replace("T", " ") })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Div(attrs = { classes("px-3", "md:px-5", "py-3", "border-t", "border-default") }) {
                        Div(attrs = { classes("flex", "gap-2", "items-center") }) {
                            Input(type = InputType.Text, attrs = {
                                classes(
                                    "flex-1", "px-4", "h-11", "border", "border-default-medium", "rounded-full", "bg-surface", "text-sm", "text-heading",
                                    "placeholder:text-fg-disabled", "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand"
                                )
                                attr("placeholder", "Write a message")
                                attr("aria-label", "Message")
                                value(state.messageText)
                                onInput { model.onEvent(ChatEvent.SetMessage(it.value)) }
                                onKeyDown { e ->
                                    if (e.key == "Enter" && !e.shiftKey) { e.preventDefault(); model.onEvent(ChatEvent.Send) }
                                }
                            })
                            Button(attrs = {
                                classes("btn-solid-brand", "rounded-full", "inline-flex", "items-center", "justify-center", "flex-shrink-0", "disabled:opacity-60", "disabled:cursor-not-allowed")
                                style { property("width", "44px"); property("height", "44px"); property("cursor", "pointer") }
                                attr("type", "button")
                                attr("aria-label", "Send")
                                onClick { model.onEvent(ChatEvent.Send) }
                                if (state.sending || state.messageText.isBlank()) disabled()
                            }) { if (state.sending) Spinner() else Icon(Icons.SEND, 18) }
                        }
                    }
                }
            }
        }
    }
}
