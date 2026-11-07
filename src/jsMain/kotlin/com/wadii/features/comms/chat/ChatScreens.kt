package com.wadii.features.comms.chat

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class ConversationsScreen : Screen {
    override val key: ScreenKey get() = "ConversationsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Messages"))
}

data class ConversationScreen(val conversationId: Long, val title: String = "") : Screen {
    override val key: ScreenKey get() = "ConversationScreen-$conversationId-$title"

    @Composable
    override fun Content() = NotBuiltYet(tr("Conversation"))
}

/** What a conversation is about (API_V1 §12 `Conversation.kind`). */
enum class ConversationKind { ORDER, REQUEST, LISTING }

/**
 * Get-or-create a conversation (`POST /conversations {kind, refId, providerId?}`) and open it.
 * REQUEST chats started by the customer need [providerId]. Contract used by orders / requests / listings.
 */
@Composable
fun StartChatButton(kind: ConversationKind, refId: Long, label: String, providerId: Long? = null, small: Boolean = false) {
    com.wadii.ui.SecondaryButton(label, icon = com.wadii.ui.Icons.CHAT, small = small, enabled = false) {}
}
