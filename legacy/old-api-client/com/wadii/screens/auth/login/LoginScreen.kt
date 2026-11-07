package com.wadii.screens.auth.login

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.screens.auth.AuthShell
import com.wadii.screens.auth.register.RegisterScreen
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.PrimaryButton
import org.jetbrains.compose.web.dom.*

class LoginScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<LoginViewModel>()
        val state by model.state.collectAsState()

        AuthShell(
            title = "Sign in",
            lead = "Welcome back. Your orders, proposals and messages are waiting."
        ) {
            Form(attrs = {
                classes("space-y-5")
                addEventListener("submit") { it.preventDefault(); model.onEvent(LoginEvent.Submit) }
            }) {
                InputField("Email", state.email, "you@example.com", "email", true, leadingIcon = Icons.MAIL, error = state.errors["email"]) { model.onEvent(LoginEvent.SetEmail(it)) }
                InputField("Password", state.password, "Your password", "password", true, leadingIcon = Icons.LOCK, error = state.errors["password"]) { model.onEvent(LoginEvent.SetPassword(it)) }
                PrimaryButton("Sign in", loading = state.loading, fullWidth = true, icon = Icons.LOGIN) {
                    model.onEvent(LoginEvent.Submit)
                }
            }

            P(attrs = { classes("mt-6", "text-center", "text-sm", "text-body-subtle") }) {
                Text("New to WaDii? ")
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "bg-transparent", "border-0", "p-0", "cursor-pointer")
                    attr("type", "button")
                    onClick { navigator.push(RegisterScreen()) }
                }) { Text("Create an account") }
            }
        }
    }
}
