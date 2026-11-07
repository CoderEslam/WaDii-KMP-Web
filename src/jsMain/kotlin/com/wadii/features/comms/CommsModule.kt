package com.wadii.features.comms

import com.wadii.data.comms.CallsRepositoryImpl
import com.wadii.data.comms.ChatRepositoryImpl
import com.wadii.data.comms.NotificationsRepositoryImpl
import com.wadii.domain.comms.CallsRepository
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.NotificationsRepository
import com.wadii.features.comms.chat.ConversationViewModel
import com.wadii.features.comms.chat.ConversationsViewModel
import com.wadii.features.comms.notifications.NotificationsViewModel
import org.koin.dsl.module

/** Koin bindings of the comms feature (repositories, ViewModels). Registered in core/di/Modules.kt. */
val commsModule = module {
    single<ChatRepository> { ChatRepositoryImpl(get()) }
    single<CallsRepository> { CallsRepositoryImpl(get()) }
    single<NotificationsRepository> { NotificationsRepositoryImpl(get()) }

    factory { ConversationsViewModel(get()) }
    factory { (conversationId: Long) -> ConversationViewModel(conversationId, get()) }
    factory { NotificationsViewModel(get()) }
}
