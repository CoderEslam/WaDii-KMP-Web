package com.wadii.features.comms.chat

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.UploadFile
import com.wadii.core.epochOf
import com.wadii.core.formatDate
import com.wadii.core.network.ApiClient
import com.wadii.core.readBytes
import com.wadii.data.comms.StompState
import com.wadii.domain.comms.CallType
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.MessageType
import com.wadii.features.comms.Comms
import com.wadii.features.comms.call.CallController
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarSize
import com.wadii.ui.ErrorPanel
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PrivateFile
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Spinner
import com.wadii.ui.UploadStatus
import com.wadii.ui.classNames
import com.wadii.ui.pickFile
import kotlinx.browser.document
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.dom.events.Event
import kotlin.js.Date

/** One order conversation: messages, composer, attachments, typing, read receipts, call buttons. */
class ConversationScreen(val conversationId: Long) : Screen {
    override val key: ScreenKey = "Conversation-$conversationId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ConversationViewModel> { parametersOf(conversationId) }
        val s by vm.state.collectAsState()
        val scope = rememberCoroutineScope()

        // Visible = this screen is on top and the tab is in front: mark read and suppress toasts for this chat.
        DisposableEffect(conversationId) {
            Comms.openConversationId = conversationId
            val onVisibility: (Event) -> Unit = { vm.setVisible(!document.asDynamic().hidden.unsafeCast<Boolean>()) }
            document.addEventListener("visibilitychange", onVisibility)
            vm.setVisible(!document.asDynamic().hidden.unsafeCast<Boolean>())
            onDispose {
                if (Comms.openConversationId == conversationId) Comms.openConversationId = null
                document.removeEventListener("visibilitychange", onVisibility)
                vm.setVisible(false)
            }
        }

        Div(attrs = { classes("flex", "flex-col", "gap-3", "max-w-3xl", "mx-auto", "w-full") }) {
            Header(s, conversationId, onBack = if (navigator.canPop) ({ navigator.pop() }) else null, onOrder = { id -> navigator.push(OrderDetailScreen(id)) })
            if (s.readOnly) Alert(AlertVariant.Brand, tr("You're viewing this chat as support. Only the customer and the provider can write here."), heading = tr("Read-only"))
            Messages(s, onOlder = { vm.onEvent(ConversationEvent.LoadOlder) }, onRetry = { vm.onEvent(ConversationEvent.Retry) })
            if (!s.readOnly) Composer(s,
                onDraft = { vm.onEvent(ConversationEvent.Draft(it)) },
                onSend = { vm.onEvent(ConversationEvent.Send) },
                onRemove = { vm.onEvent(ConversationEvent.RemoveAttachment) },
                onPick = {
                    pickFile(ACCEPT) { f ->
                        if (f.size.toDouble() > MAX_MEDIA_BYTES) AppState.toast(tr("That file is over 10 MB."), isError = true)
                        else scope.launch { vm.onEvent(ConversationEvent.Attach(f.toChatUpload())) }
                    }
                })
        }
    }
}

private const val ACCEPT = ".jpg,.jpeg,.png,.webp,.mp3,.ogg,.oga,.m4a,image/jpeg,image/png,image/webp,audio/mpeg,audio/ogg,audio/mp4,audio/x-m4a"

/** Real MIME type for the server's check; browsers sometimes leave `type` empty for audio. */
private suspend fun org.w3c.files.File.toChatUpload(): UploadFile {
    val ext = name.substringAfterLast('.', "").lowercase()
    val mime = type.ifBlank {
        when (ext) {
            "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
            "mp3" -> "audio/mpeg"; "ogg", "oga" -> "audio/ogg"; "m4a" -> "audio/mp4"
            else -> "application/octet-stream"
        }
    }
    return UploadFile(readBytes(), name, mime)
}

@Composable
private fun Header(s: ConversationState, conversationId: Long, onBack: (() -> Unit)?, onOrder: (Long) -> Unit) {
    val c = s.conversation
    Div(attrs = { classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-3", "flex", "items-center", "gap-3") }) {
        if (onBack != null) IconButton(Icons.ARROW_LEFT, tr("Back")) { onBack() }
        Avatar(initials = if (c == null) "#" else c.counterpartLabel(s.me).take(1), size = AvatarSize.LG)
        Div(attrs = { classes("flex-1", "min-w-0") }) {
            if (c != null) {
                Button(attrs = {
                    classes("bg-transparent", "border-0", "p-0", "text-start", "cursor-pointer", "inline-flex", "items-center", "gap-1", "text-heading", "font-semibold", "text-lg", "font-display", "hover:text-fg-brand")
                    attr("type", "button")
                    attr("aria-label", tr("Open order #{0}", c.orderId))
                    onClick { onOrder(c.orderId) }
                }) { Text(tr("Order #{0}", c.orderId)); Icon(Icons.CHEVRON_RIGHT, 16) }
            } else {
                P(attrs = { classes("text-heading", "font-semibold", "text-lg", "font-display") }) { Text(tr("Order chat")) }
            }
            P(attrs = { classes("text-sm", "text-body-subtle", "truncate"); attr("aria-live", "polite") }) {
                when {
                    s.otherTyping -> Span(attrs = { classes("text-fg-brand", "font-medium") }) { Text(tr("{0} is typing", c?.counterpartLabel(s.me) ?: tr("Other side"))) }
                    Comms.connectionState == StompState.RECONNECTING -> Text(tr("Reconnecting. Messages will appear when you're back online."))
                    c != null -> Text(c.counterpartLabel(s.me))
                    else -> Text(tr("Customer and provider"))
                }
            }
        }
        if (!s.readOnly) {
            Div(attrs = { classes("flex", "items-center", "gap-1") }) {
                val busy = CallController.inCall
                IconButton(Icons.PHONE, tr("Start voice call")) { if (!busy) CallController.startCall(conversationId, CallType.AUDIO) }
                IconButton(Icons.VIDEO, tr("Start video call")) { if (!busy) CallController.startCall(conversationId, CallType.VIDEO) }
            }
        }
    }
}

@Composable
private fun Messages(s: ConversationState, onOlder: () -> Unit, onRetry: () -> Unit) {
    var box by remember { mutableStateOf<HTMLElement?>(null) }
    var stick by remember { mutableStateOf(true) }
    var anchor by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    // New tail (first load, sent, received): follow it when the reader is at the bottom.
    LaunchedEffect(s.tailVersion) {
        val el = box ?: return@LaunchedEffect
        val last = s.messages.lastOrNull()
        if (stick || last?.senderId == s.me) { delay(16); el.scrollTop = el.scrollHeight.toDouble() }
    }
    // Older page prepended: keep the reader's position.
    LaunchedEffect(s.messages.firstOrNull()?.id) {
        val el = box ?: return@LaunchedEffect
        val a = anchor ?: return@LaunchedEffect
        delay(16)
        el.scrollTop = el.scrollHeight - a.first + a.second
        anchor = null
    }
    fun older() {
        val el = box
        if (el != null) anchor = el.scrollHeight.toDouble() to el.scrollTop
        onOlder()
    }

    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-3", "overflow-y-auto")
        style { property("height", "calc(100dvh - 330px)"); property("min-height", "320px") }
        attr("role", "log")
        attr("aria-label", tr("Messages"))
        attr("aria-live", "polite")
        ref { el -> box = el; onDispose { box = null } }
        addEventListener("scroll") {
            val el = box ?: return@addEventListener
            stick = el.scrollHeight - el.scrollTop - el.clientHeight < 120
            if (el.scrollTop < 40 && s.hasOlder && !s.loading) older()
        }
    }) {
        when {
            !s.loadedOnce && s.loadError != null -> ErrorPanel(s.loadError, onRetry)
            !s.loadedOnce -> LoadingSkeletons(4, "h-12")
            else -> {
                if (s.hasOlder || s.loading) {
                    Div(attrs = { classes("flex", "justify-center", "mb-3") }) {
                        SecondaryButton(if (s.loading) tr("Loading") else tr("Load earlier messages"), loading = s.loading) { older() }
                    }
                }
                if (s.loadError != null) P(attrs = { classes("text-sm", "text-fg-danger", "text-center", "mb-2") }) { Text(s.loadError.message) }
                if (s.messages.isEmpty()) {
                    P(attrs = { classes("text-sm", "text-body-subtle", "text-center", "py-10") }) { Text(tr("No messages yet. Say hello and agree on the details of the job.")) }
                }
                var lastDay = ""
                s.messages.forEach { m ->
                    val day = formatDate(m.createdAt)
                    if (day != lastDay) {
                        lastDay = day
                        DaySeparator(dayLabel(m.createdAt, day))
                    }
                    key(m.id) { Bubble(m, s) }
                }
                if (s.otherTyping) {
                    Div(attrs = { classes("flex", "items-center", "gap-2", "text-sm", "text-body-subtle", "mt-2") }) {
                        Span(attrs = { classes("typing-dots") }) { Text("•••") }
                        Text(tr("typing"))
                    }
                }
            }
        }
    }
}

private fun dayLabel(iso: String?, formatted: String): String {
    val today = formatDate(Date().toISOString())
    val yesterday = formatDate(Date(Date.now() - 86_400_000).toISOString())
    return when (formatted) { today -> tr("Today"); yesterday -> tr("Yesterday"); else -> formatted }
}

private fun timeOf(iso: String?): String {
    val ms = epochOf(iso) ?: return ""
    val d = Date(ms)
    return "${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}"
}

@Composable
private fun DaySeparator(label: String) {
    Div(attrs = { classes("flex", "items-center", "gap-3", "my-3"); attr("role", "separator") }) {
        Div(attrs = { classes("flex-1", "border-t", "border-default") })
        Span(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(label) }
        Div(attrs = { classes("flex-1", "border-t", "border-default") })
    }
}

@Composable
private fun Bubble(m: ChatMessage, s: ConversationState) {
    if (m.isSystem) {
        Div(attrs = { classes("flex", "justify-center", "my-2") }) {
            Span(attrs = { classes("text-xs", "text-body-subtle", "bg-surface-secondary", "rounded-full", "px-3", "py-1", "text-center") }) {
                Text(m.text.orEmpty())
            }
        }
        return
    }
    val mine = m.senderId == s.me
    val c: Conversation? = s.conversation
    val who = when {
        mine -> null
        s.readOnly && c != null -> if (m.senderId == c.customerId) tr("Customer") else tr("Provider")
        s.readOnly -> tr("User #{0}", m.senderId)
        else -> null
    }
    Div(attrs = { classes(*classNames("flex my-1", if (mine) "justify-end" else "justify-start")) }) {
        Div(attrs = {
            classes(*classNames("rounded-neu-base px-3 py-2", if (mine) "bg-brand-softer text-heading" else "bg-surface-secondary text-heading"))
            style { property("max-width", "min(80%, 520px)"); property("overflow-wrap", "anywhere") }
        }) {
            if (who != null) P(attrs = { classes("text-xs", "font-semibold", "text-fg-brand-strong", "mb-0.5") }) { Text(who) }
            when (m.type) {
                MessageType.IMAGE -> m.filePath?.let { PrivateFile(it, m.contentType, tr("Photo"), "max-w-full max-h-72 object-cover rounded-neu-default") }
                MessageType.AUDIO -> m.filePath?.let { AudioAttachment(it) }
                else -> {}
            }
            if (!m.text.isNullOrBlank()) {
                P(attrs = { classes(*classNames("text-sm whitespace-pre-wrap", if (m.hasFile) "mt-1.5" else null)) }) { Text(m.text) }
            }
            Div(attrs = { classes("flex", "items-center", "justify-end", "gap-1", "mt-0.5", "text-xs", "text-body-subtle") }) {
                Span(attrs = { attr("title", com.wadii.core.formatDateTime(m.createdAt)) }) { Text(timeOf(m.createdAt)) }
                if (mine) {
                    if (m.isRead) Span(attrs = { classes("inline-flex", "text-fg-brand"); attr("title", tr("Read {0}", com.wadii.core.formatDateTime(m.readAt))) }) {
                        Icon(Icons.CHECK_CIRCLE, 13, label = tr("Read"))
                    } else Span(attrs = { classes("inline-flex"); attr("title", tr("Sent")) }) { Icon(Icons.CHECK, 13, label = tr("Sent")) }
                }
            }
        }
    }
}

/** Voice message: private file fetched with the token into an object URL (revoked when it leaves the screen). */
@Composable
private fun AudioAttachment(path: String) {
    val api = koinInject<ApiClient>()
    var url by remember(path) { mutableStateOf<String?>(null) }
    var failed by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        val u = api.privateFileUrl(path)
        if (u == null) failed = true else url = u
    }
    DisposableEffect(path) { onDispose { url?.let { org.w3c.dom.url.URL.revokeObjectURL(it) } } }
    when {
        failed -> Span(attrs = { classes("text-sm", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.ALERT, 14); Text(tr("Can't play this voice message")) }
        url == null -> Div(attrs = { classes("skeleton", "h-10", "rounded-neu-default"); style { property("width", "240px") } })
        else -> Div(attrs = {
            ref { el ->
                val audio = document.createElement("audio").asDynamic()
                audio.controls = true
                audio.preload = "metadata"
                audio.src = url
                audio.setAttribute("aria-label", tr("Voice message"))
                audio.style.maxWidth = "100%"
                audio.style.width = "260px"
                el.appendChild(audio.unsafeCast<org.w3c.dom.Node>())
                onDispose { el.innerHTML = "" }
            }
        })
    }
}

@Composable
private fun Composer(s: ConversationState, onDraft: (String) -> Unit, onSend: () -> Unit, onRemove: () -> Unit, onPick: () -> Unit) {
    Div(attrs = { classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-2") }) {
        s.attachment?.let { a ->
            Div(attrs = { classes("flex", "items-center", "gap-2", "p-2", "mb-2", "rounded-neu-default", "bg-surface-secondary") }) {
                Icon(if (a.type.startsWith("audio/")) Icons.PLAY else Icons.IMAGE, 18)
                Div(attrs = { classes("flex-1", "min-w-0") }) {
                    P(attrs = { classes("text-sm", "text-heading", "truncate") }) { Text(a.name) }
                    P(attrs = { classes("text-xs", "text-body-subtle") }) {
                        Text(when (val u = s.upload) {
                            UploadStatus.Uploading -> tr("Uploading")
                            is UploadStatus.Failed -> tr("Upload failed: {0}", u.message)
                            else -> tr("{0} KB · add a caption below or press send", (a.bytes.size / 1024).coerceAtLeast(1))
                        })
                    }
                }
                if (s.upload is UploadStatus.Uploading) Spinner()
                else IconButton(Icons.X, tr("Remove attachment")) { onRemove() }
            }
        }
        if (s.sendError != null) P(attrs = { classes("text-sm", "text-fg-danger", "px-2", "pb-1"); attr("role", "alert") }) { Text(s.sendError) }
        Div(attrs = { classes("flex", "items-end", "gap-2") }) {
            IconButton(Icons.IMAGE, tr("Attach a photo or voice message")) { if (!s.sending) onPick() }
            org.jetbrains.compose.web.dom.TextArea(attrs = {
                classes(*classNames("flex-1 px-3 py-2.5 min-h-11 border border-default-medium rounded-neu-default bg-surface text-sm text-heading placeholder:text-fg-disabled focus:outline-none focus:ring-2 focus:ring-brand focus:border-brand resize-none"))
                attr("rows", "1")
                attr("placeholder", if (s.attachment != null) tr("Add a caption (optional)") else tr("Write a message"))
                attr("aria-label", tr("Message"))
                attr("maxlength", MAX_TEXT.toString())
                style { property("max-height", "140px") }
                value(s.draft)
                onInput { e ->
                    onDraft(e.value)
                    val ta = e.target.unsafeCast<HTMLTextAreaElement>()
                    ta.style.height = "auto"
                    ta.style.height = "${minOf(ta.scrollHeight, 140)}px"
                }
                onKeyDown { e ->
                    if (e.key == "Enter" && !e.shiftKey && !e.asDynamic().isComposing.unsafeCast<Boolean>()) {
                        e.preventDefault()
                        onSend()
                    }
                }
            })
            Button(attrs = {
                classes(*classNames("inline-flex items-center justify-center min-h-11 px-4 rounded-neu-default btn-solid-brand font-medium gap-2 disabled:opacity-60"))
                attr("type", "button")
                attr("aria-label", tr("Send message"))
                if (!s.canSend) attr("disabled", "")
                onClick { onSend() }
            }) {
                if (s.sending) Spinner() else Icon(Icons.SEND, 18)
            }
        }
        if (s.draft.length > MAX_TEXT - 300) {
            P(attrs = { classes(*classNames("text-xs text-end px-2 pt-1 tnum", if (s.draft.length >= MAX_TEXT) "text-fg-danger" else "text-body-subtle")) }) {
                Text("${s.draft.length} / $MAX_TEXT")
            }
        }
    }
}
