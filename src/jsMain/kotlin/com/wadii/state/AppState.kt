package com.wadii.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * App-wide UI state that belongs to no feature: the toast and the badge counters shown in the navigation.
 * The signed-in account lives in [com.wadii.core.session.Session]; the mode in `AppModeState`.
 */
object AppState {
    var toastMessage by mutableStateOf<String?>(null)
        private set
    var toastIsError by mutableStateOf(false)
        private set
    var toastId by mutableStateOf(0)
        private set

    /** Unread notifications (`GET /notifications/unread-count`), kept fresh by the comms poller. */
    var unreadNotifications by mutableStateOf(0)

    /** Sum of `Conversation.unread` from the last conversations fetch. */
    var unreadMessages by mutableStateOf(0)

    fun toast(msg: String, isError: Boolean = false) {
        toastMessage = msg
        toastIsError = isError
        toastId += 1
    }

    fun clearToast() {
        toastMessage = null
    }
}
