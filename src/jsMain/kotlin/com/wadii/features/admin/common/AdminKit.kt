package com.wadii.features.admin.common

import androidx.compose.runtime.Composable
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.core.network.Page
import com.wadii.core.session.AdminRole
import com.wadii.domain.admin.label
import com.wadii.state.AppState
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.TextAreaField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.web.attributes.onSubmit
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Pre
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr

/*
 * Pieces shared by the admin console screens: role gate, data tables with keyboard-operable rows, the reason dialog
 * every moderation action needs, and the paging / mutation helpers the ViewModels use.
 */

// ── Role gate ──────────────────────────────────────────────────────────────────────────────────────

/**
 * Shown instead of a screen when the signed-in admin lacks [role]. The shell already hides the nav item; this covers
 * deep links and role changes during a session.
 */
@Composable
fun NeedRole(title: String, role: AdminRole) {
    Page(title) {
        Sheet {
            EmptyState(
                tr("You need the {0} role", role.label),
                tr("Ask a super admin to grant it if this work is part of your job."),
                Icons.LOCK
            )
        }
    }
}

// ── Paging & mutations (ViewModels) ────────────────────────────────────────────────────────────────

/** Applies one page result to a [Paged] list (page 0 replaces the rows, later pages append). */
fun <T> Paged<T>.after(r: RequestState<Page<T>>): Paged<T> = when (r) {
    is RequestState.Success -> loaded(r.data)
    is RequestState.Error -> failed(r)
    else -> this
}

/**
 * Settles the result of an admin action. Success toasts [success]; a stale-state error (the record moved on) toasts
 * the server message. Both return null: close the dialog and re-fetch. Any other error is returned for the dialog.
 */
fun RequestState<*>.settle(success: String): RequestState.Error? = when (this) {
    is RequestState.Success -> { AppState.toast(success); null }
    is RequestState.Error -> if (apiCode in ErrorCodes.staleState) { AppState.toast(message, isError = true); null } else this
    else -> null
}

/** The message to show inside a dialog for [e]: field errors when the server sent them, else its message. */
fun dialogMessage(e: RequestState.Error): String = e.details.values.joinToString(" ").ifBlank { e.message }

/**
 * A pending row action that needs a written reason / note. [A] is the screen's action enum; [subject] names the row in
 * the dialog title.
 */
data class Prompt<A>(
    val action: A,
    val id: Long,
    val subject: String = "",
    val text: String = "",
    val error: String? = null,
    val busy: Boolean = false
)

/** Validation shared by every reason / note field. */
fun reasonError(text: String): String? = if (text.isBlank()) tr("Write the reason. It is saved in the audit log.") else null

/**
 * Dialog collecting a required reason or note before an action. [body] says what will happen; the confirm label and
 * the toast use the same verb.
 */
@Composable
fun ReasonDialog(
    title: String,
    body: String,
    fieldLabel: String,
    confirmLabel: String,
    text: String,
    error: String?,
    busy: Boolean,
    danger: Boolean = false,
    onText: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(title, onCancel, footer = {
        SecondaryButton(tr("Cancel"), enabled = !busy, onClick = onCancel)
        Btn(confirmLabel, if (danger) BtnKind.DANGER_SOLID else BtnKind.PRIMARY, loading = busy, onClick = onConfirm)
    }) {
        P(attrs = { cls("prose") }) { Text(body) }
        TextAreaField(fieldLabel, text, onText, error = error, required = true, rows = 3, maxLength = 1000)
    }
}

// ── Tables ─────────────────────────────────────────────────────────────────────────────────────────

/** A column header; [numeric] right-aligns it (tabular numbers). */
data class Col(val label: String, val numeric: Boolean = false)

/** Admin data table: sticky header, hairline rows, horizontal scroll inside its own box. */
@Composable
fun AdminTable(cols: List<Col>, label: String, rows: @Composable () -> Unit) {
    Div(attrs = { cls("table-wrap"); attr("role", "region"); attr("aria-label", label); attr("tabindex", "0") }) {
        Table(attrs = { cls("table") }) {
            Thead { Tr { cols.forEach { c -> Th(attrs = { attr("scope", "col"); if (c.numeric) cls("n") }) { Text(c.label) } } } }
            Tbody { rows() }
        }
    }
}

/** A row that opens a detail when clicked. Keyboard users reach the same action through [OpenCell]. */
@Composable
fun ClickRow(onOpen: () -> Unit, content: @Composable () -> Unit) {
    Tr(attrs = { cls("clickable"); onClick { onOpen() } }) { content() }
}

/** First cell of a [ClickRow]: the row's name as a real button (focusable, Enter / Space open it). */
@Composable
fun OpenCell(text: String, accessibleLabel: String = text, onOpen: () -> Unit) {
    Td {
        Button(attrs = {
            cls("btn", "btn-quiet", "btn-small"); attr("type", "button"); attr("aria-label", accessibleLabel)
            onClick { e -> e.stopPropagation(); onOpen() }
        }) { Text(text) }
    }
}

/** A cell holding row buttons; clicks here never open the row. */
@Composable
fun ActionsCell(content: @Composable () -> Unit) {
    Td(attrs = { onClick { e -> e.stopPropagation() } }) { Div(attrs = { cls("row-tight") }) { content() } }
}

@Composable
fun TextCell(text: String?, muted: Boolean = false) {
    Td(attrs = { if (muted) cls("muted") }) { Text(text?.ifBlank { null } ?: "—") }
}

@Composable
fun NumCell(text: String) {
    Td(attrs = { cls("n") }) { Text(text) }
}

/**
 * Filter bar above a table (kit fields go inside). It is a form: Enter in a text filter, or the [SearchButton],
 * calls [onSubmit]. Selects usually apply on change.
 */
@Composable
fun FilterBar(onSubmit: () -> Unit = {}, content: @Composable () -> Unit) {
    Form(attrs = {
        cls("filters"); attr("role", "search")
        onSubmit { e -> e.preventDefault(); onSubmit() }
    }) { content() }
}

/** Submit button of a [FilterBar]. */
@Composable
fun SearchButton(label: String = tr("Search")) = Btn(label, BtnKind.SECONDARY, icon = Icons.SEARCH, submit = true)

/** Empty result of a filtered table: says so and offers to clear the filters. */
@Composable
fun NoRows(title: String, body: String, onClear: (() -> Unit)? = null) {
    Sheet {
        EmptyState(title, body, Icons.INBOX) {
            if (onClear != null) SecondaryButton(tr("Clear filters"), icon = Icons.X, small = true, onClick = onClear)
        }
    }
}

/** A short note that a feature works around a gap in the API contract. */
@Composable
fun ContractNote(text: String) = AlertBox(text, Tone.INFO)

// ── Formatting ─────────────────────────────────────────────────────────────────────────────────────

/** `12,480` for counts. */
fun count(n: Number): String {
    val v = n.toDouble()
    val cents = kotlin.math.round(kotlin.math.abs(v) * 100).toLong()
    val whole = (cents / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val sign = if (v < 0) "-" else ""
    return if (cents % 100 != 0L) "$sign$whole.${(cents % 100).toString().padStart(2, '0')}" else "$sign$whole"
}

/** "#123". */
fun ref(id: Long?): String = id?.let { "#$it" } ?: "—"

/** Turns a wire constant (`PROVIDER_MARKED_COMPLETED`) into readable text when no label exists. */
fun humanize(code: String): String = code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

private val prettyJsonFormat = Json { prettyPrint = true }

/** Indented JSON; a string that itself holds JSON is unwrapped first. */
fun prettyJson(el: JsonElement): String {
    val inner = (el as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { s ->
        try { Json.parseToJsonElement(s) } catch (_: Throwable) { return s }
    } ?: el
    return prettyJsonFormat.encodeToString(JsonElement.serializer(), inner)
}

/** Read-only JSON block. */
@Composable
fun JsonBlock(el: JsonElement) {
    Pre(attrs = {
        cls("small", "num")
        style { property("white-space", "pre-wrap"); property("overflow-wrap", "anywhere"); property("margin", "0") }
    }) { Text(prettyJson(el)) }
}
