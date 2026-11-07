package com.wadii.screens.auth.register

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.screens.auth.AuthShell
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.PrimaryButton
import com.wadii.ui.classNames
import org.jetbrains.compose.web.attributes.selected
import org.jetbrains.compose.web.dom.*

class RegisterScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<RegisterViewModel>()
        val s by model.state.collectAsState()

        AuthShell(
            title = "Create your account",
            lead = "Buy parts and services, or sell them. You can apply to become a seller later, too."
        ) {
            Form(attrs = {
                classes("space-y-5")
                addEventListener("submit") { it.preventDefault(); model.onEvent(RegisterEvent.Submit) }
            }) {
                // Account type: buyer (userType 0) or seller (userType 1 + shop name), per POST /auth/register.
                Div(attrs = { classes("grid", "grid-cols-2", "gap-2"); attr("role", "radiogroup"); attr("aria-label", "Account type") }) {
                    AccountTypeOption(Icons.CAR, "I need parts", "Buyer account", s.userType == 0) { model.onEvent(RegisterEvent.SetUserType(0)) }
                    AccountTypeOption(Icons.STORE, "I sell parts", "Seller account", s.userType == 1) { model.onEvent(RegisterEvent.SetUserType(1)) }
                }

                if (s.userType == 1) {
                    InputField(
                        "Shop or workshop name", s.providerName, "Fast Motors",
                        required = true, leadingIcon = Icons.STORE, error = s.errors["providerName"],
                        hint = "Shown to buyers on every proposal you send."
                    ) { model.onEvent(RegisterEvent.SetProviderName(it)) }
                }

                Div(attrs = { classes("grid", "grid-cols-2", "gap-3") }) {
                    InputField("First name", s.firstName, "Ali", required = true, error = s.errors["firstName"]) { model.onEvent(RegisterEvent.SetFirstName(it)) }
                    InputField("Last name", s.lastName, "Hassan", required = true, error = s.errors["lastName"]) { model.onEvent(RegisterEvent.SetLastName(it)) }
                }
                InputField("Email", s.email, "you@example.com", "email", true, leadingIcon = Icons.MAIL, error = s.errors["email"]) { model.onEvent(RegisterEvent.SetEmail(it)) }
                InputField("Phone", s.phone, "+20 100 123 4567", "tel", required = true, leadingIcon = Icons.PHONE, error = s.errors["phone"]) { model.onEvent(RegisterEvent.SetPhone(it)) }
                InputField(
                    "Password", s.password, "At least 8 characters", "password", true, leadingIcon = Icons.LOCK,
                    error = s.errors["password"], hint = "Mix letters and numbers."
                ) { model.onEvent(RegisterEvent.SetPassword(it)) }

                Div(attrs = { classes("space-y-3") }) {
                    P(attrs = { classes("text-sm", "font-medium", "text-heading") }) { Text("Where are you?") }
                    SelectField("Country", s.countries.map { it.id to it.name }, s.selectedCountry) { model.onEvent(RegisterEvent.SelectCountry(it)) }
                    if (s.provinces.isNotEmpty())
                        SelectField("Province", s.provinces.map { it.id to it.name }, s.selectedProvince) { model.onEvent(RegisterEvent.SelectProvince(it)) }
                    if (s.cities.isNotEmpty())
                        SelectField("Area", s.cities.map { it.id to it.name }, s.selectedCity) { model.onEvent(RegisterEvent.SelectCity(it)) }
                    s.errors["city"]?.let { P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(it) } }
                }

                PrimaryButton(if (s.userType == 1) "Create seller account" else "Create account", loading = s.loading, fullWidth = true) {
                    model.onEvent(RegisterEvent.Submit)
                }
            }

            P(attrs = { classes("mt-6", "text-center", "text-sm", "text-body-subtle") }) {
                Text("Already have an account? ")
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "bg-transparent", "border-0", "p-0", "cursor-pointer")
                    attr("type", "button")
                    onClick { navigator.pop() }
                }) { Text("Sign in") }
            }
        }
    }
}

@Composable
private fun AccountTypeOption(icon: String, title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames(
            "flex", "flex-col", "items-start", "gap-2", "p-3", "rounded-neu-default", "border", "text-left", "transition-all", "min-h-11",
            if (selected) "border-brand bg-brand-softer" else "border-default-medium bg-surface hover:border-default-strong"
        ))
        attr("type", "button")
        attr("role", "radio")
        attr("aria-checked", selected.toString())
        onClick { onClick() }
    }) {
        Icon(icon, 20, if (selected) "text-fg-brand" else "text-body-subtle")
        Div {
            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(title) }
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(subtitle) }
        }
    }
}

@Composable
private fun SelectField(
    label: String,
    options: List<Pair<Long, String>>,
    selectedId: Long,
    onChange: (Long) -> Unit
) {
    Div(attrs = { classes("flex", "flex-col", "gap-1.5") }) {
        Label(attrs = { classes("text-sm", "font-medium", "text-heading") }) { Text(label) }
        Select(attrs = {
            classes(
                "w-full", "px-3.5", "py-2.5", "min-h-11", "border", "border-default-medium", "rounded-neu-default",
                "bg-surface", "text-sm", "text-heading",
                "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand"
            )
            onChange { event -> onChange((event.value ?: "").toLongOrNull() ?: 0) }
        }) {
            Option(value = "0", attrs = { if (selectedId == 0L) selected() }) { Text("Select $label") }
            options.forEach { (id, name) ->
                Option(value = id.toString(), attrs = { if (selectedId == id) selected() }) { Text(name) }
            }
        }
    }
}
