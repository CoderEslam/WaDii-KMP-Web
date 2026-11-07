package com.wadii.features.money.components

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.formatDateTime
import com.wadii.core.network.ErrorCodes
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.browser.window
import org.jetbrains.compose.web.dom.*

// Shared building blocks of the money feature: the mutation rule, small form helpers and row layouts.

/**
 * The mutation rule of the money feature: toast the outcome, re-fetch from the server after a success, and also
 * after a stale-state error (the server moved on). A 403 shows the server's "no permission" sentence.
 * Returns true on success.
 */
suspend fun <T> RequestState<T>.settle(successMessage: String?, refetch: suspend () -> Unit): Boolean = when (this) {
    is RequestState.Success -> {
        successMessage?.let { AppState.toast(it) }
        refetch()
        true
    }
    is RequestState.Error -> {
        AppState.toast(message, isError = true)
        if (apiCode in ErrorCodes.staleState) refetch()
        false
    }
    else -> false
}

/** Parses a typed amount ("150", "150.5", "1,250.75"); null when not a positive number. */
fun parseAmount(text: String): Double? {
    val t = text.trim().replace(" ", "")
    val normalized = if (t.count { it == ',' } == 1 && !t.contains('.')) t.replace(',', '.') else t.replace(",", "")
    return normalized.toDoubleOrNull()?.takeIf { it > 0.0 && !it.isNaN() && !it.isInfinite() }
}

fun copyToClipboard(text: String) {
    try {
        val clipboard = window.navigator.asDynamic().clipboard
        if (clipboard != null) {
            clipboard.writeText(text)
            AppState.toast(tr("Copied"))
        } else AppState.toast(tr("Copy isn't available in this browser. Select the text instead."), isError = true)
    } catch (e: Throwable) {
        AppState.toast(tr("Copy isn't available in this browser. Select the text instead."), isError = true)
    }
}

/** A value with a copy button (payee account name / number). */
@Composable
fun CopyRow(label: String, value: String) {
    Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "py-2", "border-b", "border-default") }) {
        Div(attrs = { classes("min-w-0") }) {
            P(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(label) }
            P(attrs = { classes("text-base", "font-semibold", "text-heading", "tnum", "break-all", "select-all") }) { Text(value) }
        }
        GhostButton(tr("Copy"), icon = Icons.CLIPBOARD) { copyToClipboard(value) }
    }
}

/** A titled card block inside an order section. */
@Composable
fun MoneyBlock(title: String, icon: String, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Card("p-4 md:p-5") {
        SectionTitle(title, icon, trailing)
        content()
    }
}

/** A muted one-line explanation. */
@Composable
fun Hint(text: String) {
    P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(text) }
}

/** Small "label · date" line under a row. */
@Composable
fun MetaLine(vararg parts: String?) {
    val text = parts.filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
    if (text.isNotEmpty()) P(attrs = { classes("text-xs", "text-body-subtle", "mt-0.5") }) { Text(text) }
}

fun dateOrNull(iso: String?): String? = iso?.takeIf { it.isNotBlank() }?.let { formatDateTime(it) }

/** A clickable list row with a title, meta line and a trailing status pill. */
@Composable
fun ListRow(title: String, meta: List<String?>, pillLabel: String, pillTone: Tone, amount: String? = null, onClick: () -> Unit) {
    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-4", "flex", "items-center", "justify-between",
            "gap-3", "cursor-pointer", "hover:bg-surface-secondary")
        attr("role", "button")
        attr("tabindex", "0")
        onClick { onClick() }
        onKeyDown { if (it.key == "Enter") onClick() }
    }) {
        Div(attrs = { classes("min-w-0") }) {
            P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(title) }
            MetaLine(*meta.toTypedArray())
        }
        Div(attrs = { classes("flex", "flex-col", "items-end", "gap-1", "shrink-0") }) {
            if (amount != null) Span(attrs = { classes("tnum", "font-semibold", "text-heading") }) { Text(amount) }
            StatusPill(pillLabel, pillTone)
        }
    }
}

/** A modal with a free-text field and a confirm button, used for reasons and notes. */
@Composable
fun ReasonDialog(
    open: Boolean,
    title: String,
    body: String,
    fieldLabel: String,
    confirmLabel: String,
    required: Boolean,
    danger: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(open) { mutableStateOf("") }
    var error by remember(open) { mutableStateOf<String?>(null) }
    ConfirmDialog(
        open = open, title = title, body = body, confirmLabel = confirmLabel, danger = danger,
        onConfirm = {
            if (required && text.isBlank()) error = tr("Please write a short reason.")
            else onConfirm(text.trim())
        },
        onDismiss = onDismiss,
        extra = { TextArea(fieldLabel, text, rows = 3, required = required, error = error) { text = it; error = null } }
    )
}

/** Tabs-like chip filter row ("All" + values). */
@Composable
fun <T> FilterChips(options: List<T>, selected: T?, label: (T) -> String, allLabel: String = tr("All"), onSelect: (T?) -> Unit) {
    Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-4") }) {
        Chip(allLabel, selected == null) { onSelect(null) }
        options.forEach { o -> Chip(label(o), selected == o) { onSelect(o) } }
    }
}
