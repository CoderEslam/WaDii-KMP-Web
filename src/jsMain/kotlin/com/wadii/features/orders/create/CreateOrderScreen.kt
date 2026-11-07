package com.wadii.features.orders.create

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.shared.NamedRef
import com.wadii.features.orders.components.FieldDetails
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

private val shownFields = setOf("carTypeId", "carDescription", "requestedDate", "address", "serviceIds", "spareParts", "comment", "files", "latitude", "longitude")

/** New order (§6.2–6.3). Opened from "New order" or from a provider page ([providerId] = only that provider is invited). */
class CreateOrderScreen(val providerId: Long? = null, val providerName: String? = null, val serviceIds: List<Long> = emptyList()) : Screen {
    override val key: ScreenKey = "CreateOrder-${providerId ?: "any"}-${serviceIds.joinToString(".")}"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        if (!PermissionManager.can(Permission.PLACE_ORDERS)) {
            PageHeader(tr("New order"))
            EmptyState(Icons.LOCK, tr("This account can't place orders."), tr("Admin accounts manage the platform; sign in with a customer account to order a repair."))
            return
        }
        val vm = koinScreenModel<CreateOrderViewModel> { parametersOf(providerId, serviceIds) }
        val s by vm.state.collectAsState()

        LaunchedEffect(s.createdOrderId) {
            val id = s.createdOrderId ?: return@LaunchedEffect
            val failed = s.uploadProblems.size
            if (failed == 0) AppState.toast(tr("Order #{0} created.", id))
            else if (failed == 1) AppState.toast(tr("Order #{0} created, but 1 file didn't upload. Add it again from the order.", id), isError = true)
            else AppState.toast(tr("Order #{0} created, but {1} files didn't upload. Add them again from the order.", id, failed), isError = true)
            navigator.replace(OrderDetailScreen(id))
        }

        Reveal {
            PageHeader(
                title = tr("New order"),
                subtitle = tr("Tell providers what your car needs. You compare their offers and choose one; nothing is charged until you accept.")
            )
        }

        Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-6", "items-start") }) {
            Div(attrs = { classes("lg:col-span-2", "flex", "flex-col", "gap-5") }) {
                if (s.providerId != null) ProviderNote(providerName, s.submitting) { vm.onEvent(CreateOrderEvent.ClearProvider) }

                s.failure?.let { f ->
                    val providerProblem = f.apiCode in setOf("PROVIDER_NOT_ELIGIBLE", "PROVIDER_SERVICES_MISMATCH", "SELF_ORDER_FORBIDDEN", "PROVIDER_NOT_FOUND")
                    Alert(
                        AlertVariant.Danger,
                        body = if (providerProblem && s.providerId != null)
                            tr("{0} You can change the services, or invite all matching providers instead.", f.message)
                        else f.message,
                        heading = tr("The order wasn't created")
                    )
                    FieldDetails(f.details, shownFields)
                }

                CarCard(s, vm::onEvent)
                ServicesCard(s, vm::onEvent)
                WhereWhenCard(s, vm::onEvent)
                PartsAndNotesCard(s, vm::onEvent)
                AttachmentsCard(s, vm::onEvent)

                Div(attrs = { classes("flex", "flex-wrap", "items-center", "justify-end", "gap-3") }) {
                    s.progress?.let { Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(it) } }
                    SecondaryButton(tr("Cancel"), disabled = s.submitting) { navigator.pop() }
                    PrimaryButton(
                        if (s.providerId != null) (providerName?.let { tr("Send order to {0}", it) } ?: tr("Send order to the provider")) else tr("Send order"),
                        loading = s.submitting, icon = Icons.SEND, disabled = s.createdOrderId != null
                    ) { vm.onEvent(CreateOrderEvent.Submit) }
                }
            }
            HowItWorks(s.providerId != null, providerName)
        }
    }
}

@Composable
private fun ProviderNote(providerName: String?, busy: Boolean, onClear: () -> Unit) {
    Card(classes = "p-4 border-brand-subtle") {
        Div(attrs = { classes("flex", "flex-wrap", "items-center", "justify-between", "gap-3") }) {
            Div(attrs = { classes("flex", "items-start", "gap-3", "min-w-0") }) {
                IconShape(Icons.STORE, IconShapeSize.SM)
                Div {
                    P(attrs = { classes("font-semibold", "text-heading") }) { Text(providerName?.let { tr("Only {0} will be invited", it) } ?: tr("Only this provider will be invited")) }
                    P(attrs = { classes("text-sm", "text-body") }) { Text(tr("No other provider sees this order. They must offer every service you pick.")) }
                }
            }
            GhostButton(tr("Invite all matching providers"), disabled = busy, onClick = onClear)
        }
    }
}

@Composable
private fun CarCard(s: CreateOrderState, on: (CreateOrderEvent) -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(tr("Your car"), Icons.CAR)
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
            when (val cars = s.carTypes) {
                is RequestState.Success -> {
                    val options: List<NamedRef?> = listOf<NamedRef?>(null) + cars.data
                    SelectField(
                        label = tr("Car type"),
                        options = options,
                        selected = cars.data.firstOrNull { it.id == s.carTypeId },
                        optionLabel = { it?.name ?: tr("Not sure / other") },
                        error = s.errors["carTypeId"]
                    ) { on(CreateOrderEvent.SetCarType(it?.id)) }
                }
                is RequestState.Error -> Div {
                    P(attrs = { classes("text-sm", "text-fg-danger") }) { Text(tr("Car types didn't load: {0}", cars.message)) }
                    GhostButton(tr("Try again"), icon = Icons.REFRESH) { on(CreateOrderEvent.RetryCatalog) }
                }
                else -> Div(attrs = { classes("skeleton", "rounded-neu-default", "h-11", "self-end") })
            }
            InputField(
                label = tr("Car description"),
                value = s.carDescription,
                placeholder = tr("Make, model and year, e.g. Toyota Corolla 2018"),
                required = true,
                error = s.errors["carDescription"],
                hint = tr("Providers use this to price parts correctly.")
            ) { on(CreateOrderEvent.SetCarDescription(it)) }
        }
    }
}

@Composable
private fun ServicesCard(s: CreateOrderState, on: (CreateOrderEvent) -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(tr("Services"), Icons.WRENCH, trailing = {
            if (s.serviceIds.isNotEmpty()) Span(attrs = { classes("text-sm", "text-body-subtle", "tnum") }) { Text(tr("{0} selected", s.serviceIds.size)) }
        })
        P(attrs = { classes("text-sm", "text-body", "mb-3") }) { Text(tr("Pick everything you need done. Only providers who offer all of them are invited.")) }
        when (val services = s.services) {
            is RequestState.Success -> {
                if (services.data.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("No services are available right now.")) }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2"); attr("role", "group"); attr("aria-label", tr("Services")) }) {
                    services.data.forEach { svc ->
                        Chip(svc.name, active = svc.id in s.serviceIds, icon = if (svc.id in s.serviceIds) Icons.CHECK else null) {
                            on(CreateOrderEvent.ToggleService(svc.id))
                        }
                    }
                }
            }
            is RequestState.Error -> Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                P(attrs = { classes("text-sm", "text-fg-danger") }) { Text(tr("Services didn't load: {0}", services.message)) }
                GhostButton(tr("Try again"), icon = Icons.REFRESH) { on(CreateOrderEvent.RetryCatalog) }
            }
            else -> LoadingSkeletons(1, "h-10")
        }
        s.errors["serviceIds"]?.let { P(attrs = { classes("field-error", "mt-2"); attr("role", "alert") }) { Text(it) } }
    }
}

@Composable
private fun WhereWhenCard(s: CreateOrderState, on: (CreateOrderEvent) -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(tr("When and where"), Icons.MAP_PIN)
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
            InputField(
                label = tr("Preferred day"),
                value = s.requestedDate,
                type = "date",
                required = true,
                error = s.errors["requestedDate"],
                hint = tr("Today or later. The exact time is agreed after you accept an offer.")
            ) { on(CreateOrderEvent.SetDate(it)) }
            InputField(
                label = tr("Address"),
                value = s.address,
                placeholder = tr("Area or street, e.g. Nasr City"),
                error = s.errors["address"],
                hint = tr("Optional. Shown to providers to estimate travel.")
            ) { on(CreateOrderEvent.SetAddress(it)) }
        }
        Div(attrs = { classes("mt-4", "rounded-neu-default", "bg-surface-secondary", "p-3", "flex", "flex-wrap", "items-center", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                val c = s.coordinates
                P(attrs = { classes("text-sm", "font-medium", "text-heading") }) {
                    Text(if (c == null) tr("Location (optional)") else tr("Location added"))
                }
                P(attrs = { classes("text-xs", "text-body-subtle") }) {
                    Text(
                        if (c == null) tr("Share your location so we invite providers near you and can show distances on offers.")
                        else tr("{0}, {1}. Used only to find nearby providers.", c.first.asCoord(), c.second.asCoord())
                    )
                }
                s.locationProblem?.let { P(attrs = { classes("text-xs", "text-fg-danger", "mt-1") }) { Text(it) } }
                (s.errors["latitude"] ?: s.errors["longitude"])?.let { P(attrs = { classes("field-error") }) { Text(it) } }
            }
            if (s.coordinates == null) SecondaryButton(tr("Use my location"), loading = s.locating, icon = Icons.NAVIGATION) { on(CreateOrderEvent.Locate) }
            else GhostButton(tr("Remove"), icon = Icons.X) { on(CreateOrderEvent.ClearLocation) }
        }
    }
}

private fun Double.asCoord(): String = (kotlin.math.round(this * 10000) / 10000).toString()

@Composable
private fun PartsAndNotesCard(s: CreateOrderState, on: (CreateOrderEvent) -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(tr("Spare parts and notes"), Icons.PACKAGE)
        Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "gap-2", "sm:items-end") }) {
            Div(attrs = { classes("flex-1") }) {
                InputField(
                    label = tr("Spare parts you think are needed"),
                    value = s.partInput,
                    placeholder = tr("e.g. Brake pads"),
                    error = s.errors["spareParts"],
                    hint = tr("Optional. Providers can price each part separately.")
                ) { on(CreateOrderEvent.SetPartInput(it)) }
            }
            SecondaryButton(tr("Add part"), icon = Icons.PLUS, disabled = s.partInput.isBlank()) { on(CreateOrderEvent.AddPart(s.partInput)) }
        }
        val query = s.partInput.trim()
        val suggestions = s.partSuggestions
            .filter { p -> s.spareParts.none { it.equals(p.name, ignoreCase = true) } }
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
            .take(8)
        if (suggestions.isNotEmpty()) {
            Div(attrs = { classes("mt-2", "flex", "flex-wrap", "items-center", "gap-2") }) {
                Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Suggestions:")) }
                suggestions.forEach { p -> Chip(p.name, active = false, icon = Icons.PLUS) { on(CreateOrderEvent.AddPart(p.name)) } }
            }
        }
        if (s.spareParts.isNotEmpty()) {
            Div(attrs = { classes("mt-3", "flex", "flex-wrap", "gap-2") }) {
                s.spareParts.forEachIndexed { i, name -> Badge(name, BadgeVariant.Alternative, pill = true, onDismiss = { on(CreateOrderEvent.RemovePart(i)) }) }
            }
        }
        Div(attrs = { classes("mt-4") }) {
            TextArea(
                label = tr("Anything else providers should know"),
                value = s.comment,
                placeholder = tr("Symptoms, noises, warning lights, when it started..."),
                rows = 4,
                error = s.errors["comment"],
                hint = "${s.comment.length} / ${OrderLimits.COMMENT}"
            ) { on(CreateOrderEvent.SetComment(it)) }
        }
    }
}

@Composable
private fun AttachmentsCard(s: CreateOrderState, on: (CreateOrderEvent) -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(tr("Photos and documents"), Icons.IMAGE)
        P(attrs = { classes("text-sm", "text-body", "mb-3") }) {
            Text(tr("Optional. Up to {0} files (JPG, PNG, WEBP or PDF, 10 MB each). They upload right after the order is created and only invited providers and support can open them.", OrderLimits.ATTACHMENTS))
        }
        if (s.files.size < OrderLimits.ATTACHMENTS) {
            FilePickerButton(tr("Add a file"), OrderLimits.ATTACHMENT_ACCEPT) { on(CreateOrderEvent.AddFile(it)) }
        }
        s.errors["files"]?.let { P(attrs = { classes("field-error", "mt-2"); attr("role", "alert") }) { Text(it) } }
        if (s.files.isNotEmpty()) {
            Ul(attrs = { classes("mt-3", "divide-y", "divide-default", "border", "border-default", "rounded-neu-default") }) {
                s.files.forEachIndexed { i, f ->
                    Li(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "px-3", "py-2") }) {
                        Span(attrs = { classes("inline-flex", "items-center", "gap-2", "min-w-0", "text-sm", "text-heading") }) {
                            Icon(if (f.type.startsWith("image/")) Icons.IMAGE else Icons.FILE, 16, "text-body-subtle")
                            Span(attrs = { classes("truncate") }) { Text(f.name) }
                            Span(attrs = { classes("text-xs", "text-body-subtle", "tnum", "flex-shrink-0") }) { Text(sizeLabel(f.bytes.size.toLong())) }
                        }
                        IconButton(Icons.TRASH, tr("Remove {0}", f.name), danger = true) { on(CreateOrderEvent.RemoveFile(i)) }
                    }
                }
            }
        }
    }
}

internal fun sizeLabel(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

@Composable
private fun HowItWorks(explicit: Boolean, providerName: String?) {
    Card(classes = "p-4 md:p-5 lg:sticky lg:top-20") {
        SectionTitle(tr("How matching works"), Icons.LIGHTBULB)
        Ol(attrs = { classes("space-y-3", "text-sm", "text-body", "list-decimal", "ps-5") }) {
            if (explicit) {
                Li { Text(providerName?.let { tr("Only {0} is invited. It must be taking orders and offer every service you pick.", it) } ?: tr("Only the provider you chose is invited. It must be taking orders and offer every service you pick.")) }
            } else {
                Li { Text(tr("We invite eligible providers that offer all the services you pick and have a branch open on your day, nearest first when you share your location.")) }
                Li { Text(tr("If nobody matches yet, the order waits in \"Finding providers\" and we keep looking until its 48-hour deadline.")) }
            }
            Li { Text(tr("Providers send offers with a price breakdown. Each offer has its own expiry.")) }
            Li { Text(tr("You accept one offer. The others are declined automatically, and payment opens for the accepted price.")) }
            Li { Text(tr("Without an accepted offer, the order expires after 48 hours. Nothing is charged.")) }

        }
    }
}
