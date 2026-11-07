package com.wadii.features.provider.profile

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.BranchDraft
import com.wadii.domain.provider.WorkingHours
import com.wadii.features.provider.FormError
import com.wadii.features.provider.parseAmount

import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

private data class DayRow(val open: Boolean, val opensAt: String, val closesAt: String)

/** Add / edit a branch: name, address, phone, optional lat/long pair, active flag and weekly hours (one slot per day). */
@Composable
internal fun BranchDialog(
    branch: Branch?,
    saving: Boolean,
    error: RequestState.Error?,
    onDismiss: () -> Unit,
    onSave: (BranchDraft) -> Unit
) {
    var name by remember { mutableStateOf(branch?.name.orEmpty()) }
    var address by remember { mutableStateOf(branch?.address.orEmpty()) }
    var phone by remember { mutableStateOf(branch?.phone.orEmpty()) }
    var lat by remember { mutableStateOf(branch?.latitude?.let { coord(it) }.orEmpty()) }
    var lng by remember { mutableStateOf(branch?.longitude?.let { coord(it) }.orEmpty()) }
    var active by remember { mutableStateOf(branch?.active ?: true) }
    var days by remember {
        mutableStateOf((1..7).map { d ->
            val h = branch?.workingHours?.firstOrNull { it.dayOfWeek == d }
            DayRow(h != null || (branch == null && d <= 6), h?.opensAt ?: "09:00", h?.closesAt ?: "18:00")
        })
    }
    var locating by remember { mutableStateOf(false) }

    val latV = parseAmount(lat)
    val lngV = parseAmount(lng)
    val latError = when {
        latV == null -> if (lngV != null) tr("Enter both coordinates or neither.") else null
        latV.isNaN() || latV < -90 || latV > 90 -> tr("Between -90 and 90.")
        else -> null
    }
    val lngError = when {
        lngV == null -> if (latV != null) tr("Enter both coordinates or neither.") else null
        lngV.isNaN() || lngV < -180 || lngV > 180 -> tr("Between -180 and 180.")
        else -> null
    }
    val nameError = if (name.isBlank()) tr("Give the branch a name.") else if (name.length > 150) tr("At most 150 characters.") else null
    val dayErrors = days.map { d -> if (d.open && (d.opensAt.isBlank() || d.closesAt.isBlank() || d.closesAt <= d.opensAt)) tr("Closing time must be after opening time.") else null }
    val valid = nameError == null && latError == null && lngError == null && dayErrors.all { it == null } &&
        address.length <= 500 && phone.length <= 30

    Modal(open = true, title = if (branch == null) tr("Add branch") else tr("Edit branch"), onDismiss = { if (!saving) onDismiss() }, variant = ModalVariant.Form, footer = {
        SecondaryButton(tr("Cancel"), disabled = saving, onClick = onDismiss)
        PrimaryButton(if (branch == null) tr("Add branch") else tr("Save branch"), loading = saving, disabled = !valid) {
            onSave(
                BranchDraft(
                    name = name,
                    address = address,
                    latitude = latV,
                    longitude = lngV,
                    phone = phone,
                    active = if (branch == null) null else active,
                    workingHours = days.mapIndexedNotNull { i, d -> if (d.open) WorkingHours(i + 1, d.opensAt, d.closesAt) else null }
                )
            )
        }
    }) {
        InputField(tr("Name"), name, required = true, error = nameError) { name = it }
        InputField(tr("Address"), address, leadingIcon = Icons.MAP_PIN, error = if (address.length > 500) tr("At most 500 characters.") else null) { address = it }
        InputField(tr("Phone"), phone, type = "tel", leadingIcon = Icons.PHONE, error = if (phone.length > 30) tr("At most 30 characters.") else null) { phone = it }
        Div {
            Div(attrs = { classes("grid", "grid-cols-2", "gap-3") }) {
                InputField(tr("Latitude"), lat, type = "number", error = latError) { lat = it }
                InputField(tr("Longitude"), lng, type = "number", error = lngError) { lng = it }
            }
            Div(attrs = { classes("mt-2", "flex", "items-center", "gap-2") }) {
                GhostButton(if (locating) tr("Locating") else tr("Use my current location"), loading = locating, icon = Icons.NAVIGATION) {
                    locating = true
                    currentPosition(
                        onOk = { la, lo -> lat = coord(la); lng = coord(lo); locating = false },
                        onFail = { locating = false; com.wadii.state.AppState.toast(tr("Couldn't read your location."), true) }
                    )
                }
            }
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) { Text(tr("Used to match nearby orders and show distance. Both or neither.")) }
        }
        if (branch != null) Toggle("branch-active", active, { active = it }, label = tr("Active (can receive orders)"))

        Div {
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(tr("Opening hours")) }
            Div(attrs = { classes("flex", "flex-col", "gap-2") }) {
                days.forEachIndexed { i, d ->
                    Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2") }) {
                        Div(attrs = { classes("w-28") }) {
                            Checkbox("day-$i", WorkingHours.dayName(i + 1), d.open, { v -> days = days.toMutableList().also { it[i] = d.copy(open = v) } })
                        }
                        if (d.open) {
                            TimeInput(d.opensAt) { v -> days = days.toMutableList().also { it[i] = d.copy(opensAt = v) } }
                            Span(attrs = { classes("text-body-subtle") }) { Text(tr("to")) }
                            TimeInput(d.closesAt) { v -> days = days.toMutableList().also { it[i] = d.copy(closesAt = v) } }
                        } else {
                            Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Closed")) }
                        }
                    }
                    dayErrors[i]?.let { P(attrs = { classes("field-error") }) { Text(it) } }
                }
            }
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) { Text(tr("Saving replaces all hours. Proposed appointments must fall inside them.")) }
        }
        FormError(error)
    }
}

@Composable
private fun TimeInput(value: String, onChange: (String) -> Unit) {
    Input(org.jetbrains.compose.web.attributes.InputType.Time, attrs = {
        classes("px-2", "py-2", "border", "border-default-medium", "rounded-neu-default", "bg-surface", "text-sm", "text-heading", "tnum")
        value(value)
        onInput { onChange(it.value) }
    })
}

/** Browser geolocation; fills the coordinates field pair. */
private fun currentPosition(onOk: (Double, Double) -> Unit, onFail: () -> Unit) {
    val geo = kotlinx.browser.window.navigator.asDynamic().geolocation
    if (geo == null || geo == undefined) { onFail(); return }
    geo.getCurrentPosition(
        { pos: dynamic -> onOk(pos.coords.latitude as Double, pos.coords.longitude as Double) },
        { _: dynamic -> onFail() }
    )
}

/** Coordinates keep 6 decimals (~10 cm). */
private fun coord(v: Double): String = (kotlin.math.round(v * 1_000_000) / 1_000_000).toString()
