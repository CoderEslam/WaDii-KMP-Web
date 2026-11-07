package com.wadii

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import com.wadii.core.di.initializeKoin
import com.wadii.core.i18n.I18n
import com.wadii.core.session.Session
import com.wadii.data.firebase.FcmService
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.account.ProfileUpdate
import com.wadii.features.account.auth.SignInScreen
import com.wadii.features.comms.Comms
import com.wadii.features.comms.CommsLayer
import com.wadii.state.AppState
import com.wadii.ui.Layout
import com.wadii.ui.Toast
import com.wadii.ui.startScreenFor
import com.wadii.utils.RequestState
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.awaitCancellation
import org.jetbrains.compose.web.renderComposable
import org.koin.compose.KoinContext
import org.koin.compose.koinInject

fun main() {
    initializeKoin()
    window.addEventListener("unhandledrejection", { event ->
        if (event.asDynamic().reason?.name == "AbortError") event.preventDefault()
    })
    renderComposable(rootElementId = "root") {
        KoinContext {
            App()
        }
    }
}

/** The push token the server last accepted from this browser. */
private const val FCM_SENT_KEY = "wadii.fcm.sent"

@Composable
fun App() {
    val darkMode = AppState.darkMode
    SideEffect {
        val cl = document.documentElement?.classList ?: return@SideEffect
        if (darkMode) cl.add("dark") else cl.remove("dark")
    }
    // <html lang dir> follow the language: RTL layout and the Arabic font for العربية.
    LaunchedEffect(I18n.language) { I18n.applyToDocument() }

    val user = Session.user
    val token = Session.token
    val account = koinInject<AccountRepository>()

    // Realtime (STOMP) lives exactly as long as the session.
    LaunchedEffect(token) {
        if (token != null) Comms.start() else Comms.stop()
    }

    // Re-read the account on start: role, status and admin permissions may have changed server-side
    // (a 401 / suspended answer ends the session inside ApiClient).
    LaunchedEffect(user?.id) {
        if (user == null) return@LaunchedEffect
        (account.me() as? RequestState.Success)?.data?.let { Session.updateUser(it) }
    }

    // A restored session never went through sign-in, so a changed push token reaches the server here. Failures stay
    // silent and retry on the next load: push must not affect the session.
    LaunchedEffect(user?.id) {
        if (user == null) return@LaunchedEffect
        val fcmToken = FcmService.tokenIfAllowed() ?: return@LaunchedEffect
        if (fcmToken == localStorage.getItem(FCM_SENT_KEY)) return@LaunchedEffect
        if (account.updateProfile(ProfileUpdate(fcmToken = fcmToken)) is RequestState.Success) localStorage.setItem(FCM_SENT_KEY, fcmToken)
    }

    // Push while the tab is open: FCM is a delivery channel only; the inbox is the source of truth.
    LaunchedEffect(user?.id) {
        if (user == null) return@LaunchedEffect
        val unsubscribe = FcmService.observeForegroundMessages { title, body ->
            AppState.toast(if (body.isNotBlank()) tr("{0}: {1}", title, body) else title)
            Comms.refreshCounts()
        }
        try {
            awaitCancellation()
        } finally {
            unsubscribe()
        }
    }

    if (user == null || token == null) {
        Navigator(SignInScreen()) { CurrentScreen() }
        Toast()
        return
    }

    // A new account or role (e.g. after re-login as provider) gets a fresh navigation stack.
    key(user.id, user.role, user.adminRoles) {
        Navigator(startScreenFor()) {
            Layout { CurrentScreen() }
            CommsLayer()
        }
    }
    Toast()
}
