package com.wadii

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import com.wadii.core.di.initializeKoin
import com.wadii.core.i18n.I18n
import com.wadii.core.session.AppModeState
import com.wadii.core.session.Session
import com.wadii.data.firebase.FcmService
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.features.account.auth.SignInScreen
import com.wadii.features.comms.notifications.NotificationPoller
import com.wadii.features.shell.AppShell
import com.wadii.features.shell.ShellState
import com.wadii.features.shell.homeKeyFor
import com.wadii.features.shell.homeScreenFor
import com.wadii.ui.Toast
import com.wadii.utils.RequestState
import kotlinx.browser.localStorage
import kotlinx.browser.window
import org.jetbrains.compose.web.renderComposable
import org.koin.compose.KoinContext
import org.koin.compose.koinInject

fun main() {
    initializeKoin()
    window.addEventListener("unhandledrejection", { event ->
        if (event.asDynamic().reason?.name == "AbortError") event.preventDefault()
    })
    I18n.applyToDocument()
    AppModeState.applyToDocument()
    renderComposable(rootElementId = "root") {
        KoinContext { App() }
    }
}

/** The push token the server last accepted from this browser (`PUT /me/push-token`). */
private const val FCM_SENT_KEY = "wadii.fcm.sent"

@Composable
fun App() {
    LaunchedEffect(I18n.language) { I18n.applyToDocument() }

    val user = Session.user
    val token = Session.token
    val account = koinInject<AccountRepository>()
    val catalog = koinInject<CatalogRepository>()

    // Reference data is public; load it once for every screen's lookups (area names, categories, limits).
    LaunchedEffect(Unit) {
        catalog.categories(); catalog.areas(); catalog.publicConfig()
    }

    // Re-read the account on start: capabilities, status and admin roles may have changed server-side
    // (a 401 / suspended answer ends the session inside ApiClient).
    LaunchedEffect(user?.id) {
        if (user == null) return@LaunchedEffect
        (account.me() as? RequestState.Success)?.data?.let { Session.updateUser(it) }
    }

    // Push token registration is best effort and never affects the session.
    LaunchedEffect(user?.id) {
        if (user == null) return@LaunchedEffect
        val fcmToken = FcmService.tokenIfAllowed() ?: return@LaunchedEffect
        val sentToken = runCatching { localStorage.getItem(FCM_SENT_KEY) }.getOrNull()
        if (fcmToken == sentToken) return@LaunchedEffect
        if (account.registerPushToken(fcmToken) is RequestState.Success) {
            runCatching { localStorage.setItem(FCM_SENT_KEY, fcmToken) }
        }
    }

    if (user == null || token == null) {
        Navigator(SignInScreen()) { CurrentScreen() }
        Toast()
        return
    }

    NotificationPoller()
    val mode = AppModeState.mode
    // A new account or mode gets a fresh navigation stack that starts at the mode's home.
    key(user.id, mode) {
        remember { ShellState.currentKey = homeKeyFor(mode) }
        Navigator(homeScreenFor(mode)) {
            AppShell { CurrentScreen() }
        }
    }
    Toast()
}
