package com.wadii.screens.orders.new

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.screens.orders.list.OrdersScreen
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.BackButton
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.TextArea
import com.wadii.ui.Toggle
import com.wadii.ui.classNames
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

/**
 * [providerId] > 0 makes this a direct request to that seller (see ProviderDetailScreen); [offeredServiceIds] limits the
 * service choices to what they offer, because the server rejects a direct order for anything else.
 */
class NewOrderScreen(
    private val providerId: Long = 0,
    private val providerName: String = "",
    private val offeredServiceIds: List<Long> = emptyList()
) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<NewOrderViewModel> { parametersOf(providerId, offeredServiceIds) }
        val state by model.state.collectAsState()

        if (state.submitted) {
            LaunchedEffect(Unit) { navigator.replaceAll(OrdersScreen()) }
            return
        }

        Div(attrs = { classes("max-w-2xl", "mx-auto", "space-y-6") }) {
            BackButton("Back") { navigator.pop() }
            Div {
                H1(attrs = { classes("text-3xl", "text-heading") }) { Text(if (providerId > 0) "Ask ${providerName.ifBlank { "this seller" }} for a quote" else "New request") }
                P(attrs = { classes("text-body-subtle", "mt-1") }) {
                    Text(
                        if (providerId > 0) "Only this seller sees it. They must cover every service you pick."
                        else "Every seller that covers all the services you pick gets this request and replies with a price."
                    )
                }
            }

            when {
                state.isLoading -> LoadingScreen()
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                else -> Form(attrs = {
                    classes("space-y-5")
                    addEventListener("submit") { it.preventDefault(); model.onEvent(NewOrderEvent.Submit) }
                }) {
                    // ── 1. The car ─────────────────────────────────────────────
                    FormSection("1", "Your car", Icons.CAR) {
                        // Make comes from the admin-managed list (GET /car-types/show-all); model + year is typed.
                        val carError = state.fieldErrors["car"]
                        if (state.carTypes.isNotEmpty()) {
                            Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
                                SelectField(
                                    label = "Make",
                                    options = listOf("") + state.carTypes.map { it.name },
                                    selected = state.carMake,
                                    optionLabel = { it.ifEmpty { "Choose a make" } },
                                    required = true,
                                    error = carError?.takeIf { state.carMake.isBlank() }
                                ) { model.onEvent(NewOrderEvent.SetCarMake(it)) }
                                InputField(
                                    "Model and year", state.carDetails, "Camry 2022",
                                    required = true, error = carError?.takeIf { state.carMake.isNotBlank() }
                                ) { model.onEvent(NewOrderEvent.SetCar(it)) }
                            }
                        } else {
                            // Car list unavailable (still loading or failed): fall back to free text so ordering still works.
                            InputField(
                                "Make, model and year", state.carDetails, "Toyota Camry 2022",
                                required = true, error = carError
                            ) { model.onEvent(NewOrderEvent.SetCar(it)) }
                        }
                    }

                    // ── 2. The job ─────────────────────────────────────────────
                    FormSection("2", "The job", Icons.WRENCH) {
                        if (state.services.isNotEmpty()) {
                            Div {
                                P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) {
                                    Text("Services needed")
                                    Span(attrs = { classes("text-fg-danger", "ml-0.5"); attr("aria-hidden", "true") }) { Text("*") }
                                }
                                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                                    state.services.forEach { svc ->
                                        Chip(svc.name, active = svc.id in state.selectedServices, icon = if (svc.id in state.selectedServices) Icons.CHECK else null) {
                                            model.onEvent(NewOrderEvent.ToggleService(svc.id))
                                        }
                                    }
                                }
                                state.fieldErrors["services"]?.let { P(attrs = { classes("field-error", "mt-2"); attr("role", "alert") }) { Text(it) } }
                            }
                        }
                        TextArea("What's wrong, or what do you need?", state.comment, "Example: brakes squeal when stopping, needs new pads and a check.", 4) {
                            model.onEvent(NewOrderEvent.SetComment(it))
                        }
                        InputField(
                            "Needed by", state.date, type = "date", required = true, leadingIcon = Icons.CALENDAR,
                            error = state.fieldErrors["date"], hint = "The day you'd like the job done."
                        ) { model.onEvent(NewOrderEvent.SetDate(it)) }
                    }

                    // ── 3. Parts ───────────────────────────────────────────────
                    FormSection("3", "Spare parts", Icons.COG, optional = true) {
                        P(attrs = { classes("text-sm", "text-body-subtle", "-mt-2") }) { Text("List the parts you want priced. Sellers quote each one separately.") }
                        Div(attrs = { classes("space-y-2") }) {
                            state.spareParts.forEachIndexed { i, part ->
                                Div(attrs = { classes("flex", "gap-2", "items-center") }) {
                                    Input(type = InputType.Text, attrs = {
                                        classes(
                                            "flex-1", "px-3.5", "py-2.5", "min-h-11", "border", "border-default-medium", "rounded-neu-default",
                                            "bg-surface", "text-sm", "text-heading", "placeholder:text-fg-disabled",
                                            "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand"
                                        )
                                        attr("placeholder", "e.g. Brake pads")
                                        attr("aria-label", "Spare part ${i + 1}")
                                        value(part)
                                        onInput { model.onEvent(NewOrderEvent.SetSparePart(i, it.value)) }
                                    })
                                    if (state.spareParts.size > 1) {
                                        Button(attrs = {
                                            attr("type", "button")
                                            attr("aria-label", "Remove part")
                                            classes("icon-btn", "hover:text-fg-danger")
                                            onClick { model.onEvent(NewOrderEvent.RemoveSparePart(i)) }
                                        }) { Icon(Icons.X, 16) }
                                    }
                                }
                            }
                        }
                        Button(attrs = {
                            attr("type", "button")
                            classes("text-sm", "text-fg-brand", "font-semibold", "hover:underline", "inline-flex", "items-center", "gap-1", "min-h-10")
                            style { property("background", "none"); property("border", "none"); property("cursor", "pointer"); property("padding", "0") }
                            onClick { model.onEvent(NewOrderEvent.AddSparePart) }
                        }) { Icon(Icons.PLUS, 14); Text("Add another part") }
                        val unused = state.suggestions.filter { s -> state.spareParts.none { it.equals(s.name, ignoreCase = true) } }
                        if (unused.isNotEmpty()) {
                            Div {
                                P(attrs = { classes("text-xs", "text-body-subtle", "mb-2") }) { Text("Common parts, tap to add") }
                                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                                    unused.take(12).forEach { s ->
                                        Chip(s.name, active = false, icon = Icons.PLUS) { model.onEvent(NewOrderEvent.UseSuggestion(s.name)) }
                                    }
                                }
                            }
                        }
                        state.fieldErrors["parts"]?.let { P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(it) } }
                    }

                    // ── 4. Location (optional) ────────────────────────────────
                    Card(classes = "p-5") {
                        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-4") }) {
                            Div(attrs = { classes("flex", "items-start", "gap-3") }) {
                                Icon(Icons.MAP_PIN, 20, "text-body-subtle mt-0.5")
                                Div {
                                    P(attrs = { classes("font-medium", "text-heading") }) { Text("Share my location") }
                                    P(attrs = { classes("text-sm", "text-body-subtle") }) {
                                        Text(
                                            when {
                                                state.locating -> "Reading your position…"
                                                state.location != null -> "Attached. Sellers see roughly where the car is."
                                                else -> "Optional. Helps sellers judge distance and pickup."
                                            }
                                        )
                                    }
                                }
                            }
                            Toggle("share-location", checked = state.shareLocation, disabled = state.locating, onCheckedChange = { model.onEvent(NewOrderEvent.SetShareLocation(it)) })
                        }
                    }

                    PrimaryButton(
                        if (providerId > 0) "Send request to ${providerName.ifBlank { "seller" }}" else "Send request to sellers",
                        loading = state.submitting, fullWidth = true, icon = Icons.SEND
                    ) { model.onEvent(NewOrderEvent.Submit) }
                }
            }
        }
    }
}

@Composable
private fun FormSection(step: String, title: String, icon: String, optional: Boolean = false, content: @Composable () -> Unit) {
    Card(classes = "p-5 md:p-6") {
        Div(attrs = { classes("flex", "items-center", "gap-3", "mb-4") }) {
            Span(attrs = {
                classes("inline-flex", "items-center", "justify-center", "rounded-md", "bg-brand", "text-on-brand", "font-display", "font-bold", "text-sm", "flex-shrink-0")
                style { property("width", "26px"); property("height", "26px") }
            }) { Text(step) }
            H2(attrs = { classes("text-lg", "text-heading", "inline-flex", "items-center", "gap-2") }) {
                Icon(icon, 18, "text-body-subtle"); Text(title)
            }
            if (optional) Span(attrs = { classes("text-xs", "text-body-subtle", "ml-auto") }) { Text("Optional") }
        }
        Div(attrs = { classes("space-y-4") }) { content() }
    }
}
