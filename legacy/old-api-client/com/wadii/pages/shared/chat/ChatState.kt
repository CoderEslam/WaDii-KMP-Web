package com.wadii.pages.shared.chat

import com.wadii.domain.model.chat.ChatContact
import com.wadii.domain.model.chat.PageMessages

data class ChatState(
    val contacts: List<ChatContact> = emptyList(),
    val selectedContact: ChatContact = ChatContact(),
    val messages: MutableList<PageMessages.Content> = mutableListOf(),
    val messagesLoading: Boolean = false,
    val isLoadingMoreMessages: Boolean = false,
    val messageText: String = "",
    val sending: Boolean = false,
    val isLoading: Boolean = false,
    val error: String = "",
    /** GET /users/{id}/online for the selected contact; null until known. Only revealed for accepted-order counterparts. */
    val contactOnline: Boolean? = null
)
