package com.wadii.features.customer.requests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.i18n.tr
import com.wadii.core.todayDate
import com.wadii.domain.shared.FilePurpose
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CheckField
import com.wadii.ui.Icons
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.PhotoKeysEditor
import com.wadii.ui.PlateButton
import com.wadii.ui.QuietButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.attributes.onSubmit
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/**
 * New service request (`POST /requests`) or edit of one without offers (`PUT /requests/{id}`), API_V1 §6.
 * Sections follow the order a customer thinks in: services → vehicle → where / when → notes and photos.
 */
data class CreateRequestScreen(val providerId: Long? = null, val providerName: String? = null, val editRequestId: Long? = null) : Screen {
    override val key: ScreenKey get() = "CreateRequestScreen-$providerId-$providerName-$editRequestId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<CreateRequestViewModel> { parametersOf(CreateRequestArgs(providerId, providerName, editRequestId)) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(state.savedId) {
            val id = state.savedId ?: return@LaunchedEffect
            val previous = navigator.items.getOrNull(navigator.items.size - 2)
            // Editing from the request page: go back to it (it re-reads on return) instead of stacking a second copy.
            if (previous is RequestDetailScreen && previous.requestId == id) navigator.pop() else navigator.replace(RequestDetailScreen(id))
            vm.onEvent(CreateRequestEvent.NavigationHandled)
        }

        val title = if (state.editing) tr("Edit request") else tr("New request")
        Page(title, subtitle = if (state.editing) null else tr("Providers near you get it right away and send their prices."), back = true) {
            StateView(state.setup, onRetry = { vm.onEvent(CreateRequestEvent.Retry) }) { setup ->
                val f = state.form
                val e = state.errors
                fun change(clear: String? = null, block: (RequestForm) -> RequestForm) =
                    vm.onEvent(CreateRequestEvent.FormChanged(block(f), listOfNotNull(clear)))

                Form(attrs = { cls("stack-lg"); onSubmit { it.preventDefault(); vm.onEvent(CreateRequestEvent.Submit) } }) {
                    if (providerId != null && !state.editing) {
                        AlertBox(tr("Only this provider receives the request. Other workshops won't see it."), Tone.INFO,
                            title = tr("Request from {0} only", providerName ?: tr("this provider")))
                    }
                    state.lockedReason?.let { AlertBox(it, Tone.WARN, title = tr("This request can't be edited")) }
                    e["form"]?.let { AlertBox(it, Tone.BAD) }

                    // 1. Services
                    Sheet(tr("What does your car need?")) {
                        Div(attrs = { cls("stack") }) {
                            P(attrs = { cls("small", "muted") }) { Text(tr("Pick up to {0} services. Each one gets its own offers.", MAX_SERVICES)) }
                            if (setup.categories.isEmpty()) P(attrs = { cls("muted") }) { Text(tr("No services are available right now. Try again later.")) }
                            setup.categories.forEach { c ->
                                val draft = f.services.firstOrNull { it.categoryId == c.id }
                                Div(attrs = { cls("stack-sm") }) {
                                    CheckField(c.name, draft != null, { vm.onEvent(CreateRequestEvent.ToggleService(c.id)) },
                                        hint = if (c.vehicleRequired) tr("Needs your vehicle details") else null)
                                    if (draft != null) {
                                        TextAreaField(tr("Details for {0}", c.name), draft.description, { vm.onEvent(CreateRequestEvent.Description(c.id, it)) },
                                            hint = tr("Optional. Sizes, symptoms, brands you prefer."), error = e["desc:${c.id}"], rows = 2, maxLength = 1000)
                                    }
                                }
                            }
                            e["services"]?.let { Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(it) } }
                        }
                    }

                    // 2. Vehicle
                    val needs = state.vehicleNeededBy
                    Sheet(tr("Vehicle")) {
                        Div(attrs = { cls("stack") }) {
                            P(attrs = { cls("small", "muted") }) {
                                Text(if (needs.isNotEmpty()) tr("Required for {0}.", needs.joinToString(", ") { it.name }) else tr("Optional for the services you picked."))
                            }
                            Div(attrs = { cls("row"); attr("role", "group"); attr("aria-label", tr("Vehicle")) }) {
                                setup.vehicles.forEach { v ->
                                    PlateButton(v.label, f.vehicleMode == VehicleMode.SAVED && f.vehicleId == v.id) {
                                        change("vehicle") { it.copy(vehicleMode = VehicleMode.SAVED, vehicleId = v.id) }
                                    }
                                }
                                PlateButton(tr("Another car"), f.vehicleMode == VehicleMode.OTHER) { change("vehicle") { it.copy(vehicleMode = VehicleMode.OTHER) } }
                                if (needs.isEmpty() || f.vehicleMode == VehicleMode.NONE) {
                                    PlateButton(tr("No vehicle"), f.vehicleMode == VehicleMode.NONE) { change("vehicle") { it.copy(vehicleMode = VehicleMode.NONE) } }
                                }
                            }
                            e["vehicle"]?.let { Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(it) } }
                            if (f.vehicleMode == VehicleMode.OTHER) {
                                Div(attrs = { cls("grid-3") }) {
                                    TextField(tr("Make"), f.make, { v -> change("make") { it.copy(make = v) } }, error = e["make"], maxLength = 60, required = true, placeholder = tr("e.g. Kia"))
                                    TextField(tr("Model"), f.model, { v -> change("model") { it.copy(model = v) } }, error = e["model"], maxLength = 60, required = true, placeholder = tr("e.g. Cerato"))
                                    NumberField(tr("Year"), f.year, { v -> change("year") { it.copy(year = v) } }, error = e["year"], integer = true, required = true)
                                }
                                CheckField(tr("Save to my vehicles"), f.saveVehicle, { v -> change { it.copy(saveVehicle = v) } },
                                    hint = tr("Next time it's one tap."))
                            }
                        }
                    }

                    // 3. Where and when
                    Sheet(tr("Where and when")) {
                        Div(attrs = { cls("stack") }) {
                            SelectField(tr("Area"), f.areaId, setup.areas.map { it.id.toString() to it.name }, { v -> change("areaId") { it.copy(areaId = v) } },
                                error = e["areaId"], required = true, emptyLabel = tr("Choose the area"))
                            TextField(tr("Address"), f.address, { v -> change("address") { it.copy(address = v) } }, error = e["address"], required = true,
                                autocomplete = "street-address", maxLength = 255, placeholder = tr("District, street, landmark"))
                            Div(attrs = { cls("grid-2") }) {
                                TextField(tr("Latitude"), f.latitude, { v -> change("latitude") { it.copy(latitude = v) } }, error = e["latitude"], inputMode = "decimal")
                                TextField(tr("Longitude"), f.longitude, { v -> change("longitude") { it.copy(longitude = v) } }, error = e["longitude"], inputMode = "decimal")
                            }
                            Div(attrs = { cls("row") }) {
                                QuietButton(tr("Use my location"), icon = Icons.NAVIGATION, loading = state.locating, small = true) { vm.onEvent(CreateRequestEvent.UseMyLocation) }
                                Span(attrs = { cls("tiny", "muted") }) { Text(tr("Optional. Helps providers estimate the distance.")) }
                            }
                            TextField(tr("Preferred date"), f.preferredDate, { v -> change("preferredDate") { it.copy(preferredDate = v) } }, type = "date",
                                error = e["preferredDate"], min = todayDate(), hint = tr("Optional"))
                            Div(attrs = { cls("grid-2") }) {
                                TextField(tr("From"), f.timeFrom, { v -> change("preferredTimeFrom") { it.copy(timeFrom = v) } }, type = "time", error = e["preferredTimeFrom"])
                                TextField(tr("To"), f.timeTo, { v -> change("preferredTimeTo") { it.copy(timeTo = v) } }, type = "time", error = e["preferredTimeTo"])
                            }
                        }
                    }

                    // 4. Notes and photos
                    Sheet(tr("Notes and photos")) {
                        Div(attrs = { cls("stack") }) {
                            TextAreaField(tr("Notes"), f.notes, { v -> change("notes") { it.copy(notes = v) } }, error = e["notes"], rows = 3, maxLength = 2000,
                                hint = tr("Optional. Anything the provider should know."))
                            PhotoKeysEditor(tr("Photos"), f.photoKeys, FilePurpose.REQUEST_PHOTO, max = 6, onChange = { keys -> change("photoKeys") { it.copy(photoKeys = keys) } })
                            e["photoKeys"]?.let { Span(attrs = { cls("small", "t-bad") }) { Text(it) } }
                        }
                    }

                    Div(attrs = { cls("form-actions") }) {
                        Btn(if (state.editing) tr("Save changes") else tr("Send request"), BtnKind.PRIMARY, icon = if (state.editing) null else Icons.SEND,
                            loading = state.saving, enabled = state.lockedReason == null, submit = true)
                    }
                }
            }
        }
    }
}
