package com.wadii.features.account.auth

import org.jetbrains.compose.web.attributes.onSubmit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.core.session.Session
import com.wadii.core.session.ThemePreference
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.QuietButton
import com.wadii.ui.Plate
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form
import org.jetbrains.compose.web.dom.H1
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Shared frame of the signed-out screens: mode band, word mark with the plate, then the form. */
@Composable
private fun AuthFrame(title: String, content: @Composable () -> Unit) {
    Div(attrs = { cls("auth") }) {
        Div(attrs = { cls("band") })
        Div(attrs = { cls("auth-body") }) {
            Div(attrs = { cls("auth-mark") }) {
                Span(attrs = { cls("word") }) { Text("WaDii") }
                Plate(tr("Car service, quoted"), large = true)
            }
            Div(attrs = { cls("sheet", "auth-card", "stack") }) {
                H1 { Text(title) }
                content()
            }
            Div(attrs = { cls("row-tight") }) {
                QuietButton(if (I18n.isRtl) "English" else "العربية") { I18n.toggle() }
                QuietButton(tr(if (ThemePreference.isDark) "Light mode" else "Dark mode")) { ThemePreference.toggle() }
            }
        }
    }
}

class SignInScreen : Screen {
    @Composable
    override fun Content() {
        val vm = koinScreenModel<SignInViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        AuthFrame(tr("Sign in")) {
            Session.endedReason?.let { AlertBox(it, Tone.WARN) }
            (state.submit as? RequestState.Error)?.let { if (state.fieldErrors.isEmpty()) AlertBox(it.message, Tone.BAD) }
            Form(attrs = { cls("stack"); onSubmit { it.preventDefault(); vm.onEvent(SignInEvent.Submit) } }) {
                TextField(tr("Email"), state.email, { vm.onEvent(SignInEvent.Email(it)) }, type = "email", autocomplete = "email",
                    error = state.fieldErrors["email"], required = true)
                TextField(tr("Password"), state.password, { vm.onEvent(SignInEvent.Password(it)) }, type = "password",
                    autocomplete = "current-password", error = state.fieldErrors["password"], required = true)
                Btn(tr("Sign in"), BtnKind.PRIMARY, loading = state.submit.isLoading(), block = true, submit = true)
            }
            P(attrs = { cls("small", "muted") }) {
                Text(tr("New to WaDii?") + " ")
            }
            Btn(tr("Create an account"), BtnKind.SECONDARY, block = true) { navigator.push(RegisterScreen()) }
        }
    }
}

class RegisterScreen : Screen {
    @Composable
    override fun Content() {
        val vm = koinScreenModel<RegisterViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        AuthFrame(tr("Create your account")) {
            P(attrs = { cls("small", "muted") }) {
                Text(tr("One account lets you request car services, sell used parts, and later apply to offer services as a provider."))
            }
            (state.submit as? RequestState.Error)?.let { if (state.fieldErrors.isEmpty()) AlertBox(it.message, Tone.BAD) }
            Form(attrs = { cls("stack"); onSubmit { it.preventDefault(); vm.onEvent(RegisterEvent.Submit) } }) {
                TextField(tr("Full name"), state.fullName, { vm.onEvent(RegisterEvent.FullName(it)) }, autocomplete = "name",
                    error = state.fieldErrors["fullName"], required = true)
                TextField(tr("Email"), state.email, { vm.onEvent(RegisterEvent.Email(it)) }, type = "email", autocomplete = "email",
                    error = state.fieldErrors["email"], required = true)
                TextField(tr("Mobile number"), state.phone, { vm.onEvent(RegisterEvent.Phone(it)) }, type = "tel", autocomplete = "tel",
                    inputMode = "tel", hint = tr("11 digits, starting with 01"), error = state.fieldErrors["phone"], required = true)
                TextField(tr("Password"), state.password, { vm.onEvent(RegisterEvent.Password(it)) }, type = "password",
                    autocomplete = "new-password", hint = tr("At least 8 characters"), error = state.fieldErrors["password"], required = true)
                Btn(tr("Create account"), BtnKind.PRIMARY, loading = state.submit.isLoading(), block = true, submit = true)
            }
            Btn(tr("I already have an account"), BtnKind.QUIET, block = true) { navigator.pop() }
        }
    }
}
