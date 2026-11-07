package com.wadii.features.comms

import com.wadii.data.comms.CommsRepositoryImpl
import com.wadii.domain.comms.CommsRepository
import com.wadii.features.comms.chat.ConversationViewModel
import com.wadii.features.comms.chat.ConversationsViewModel
import com.wadii.features.comms.notifications.NotificationsViewModel
import org.koin.dsl.module

/** Koin bindings of chat and notifications: repositories (single) and ViewModels (factory). */
val commsModule = module {
    single<CommsRepository> { CommsRepositoryImpl(get()) }
    factory { ConversationsViewModel(get()) }
    factory { (conversationId: Long) -> ConversationViewModel(conversationId, get()) }
    factory { NotificationsViewModel(get()) }
}
