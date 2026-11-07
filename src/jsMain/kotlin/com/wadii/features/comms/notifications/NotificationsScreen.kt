package com.wadii.features.comms.notifications

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class NotificationsScreen : Screen {
    override val key: ScreenKey get() = "NotificationsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Notifications"))
}

/**
 * Mounted once by the app shell while signed in: polls `GET /notifications/unread-count` and writes
 * `AppState.unreadNotifications`, which the navigation badges read.
 */
@Composable
fun NotificationPoller() {}
