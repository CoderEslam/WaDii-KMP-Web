package com.wadii.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.wadii.core.i18n.tr
import com.wadii.state.AppState
import kotlinx.browser.document
import kotlinx.coroutines.delay
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent

/** Open dialogs, oldest first; only the last one answers Esc. */
private val openDialogs = mutableListOf<Any>()

/**
 * Modal dialog (bottom sheet on phones). `role="dialog"` + `aria-modal`, labelled by its title; focus moves to the
 * first control inside on open and returns to the opener on close; Esc and the scrim close it.
 * [footer] holds the actions (end-aligned).
 */
@Composable
fun Dialog(
    title: String,
    onClose: () -> Unit,
    wide: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val titleId = rememberDomId("dlg")
    val latestClose = rememberUpdatedState(onClose)
    // Esc is handled at document level so it works wherever focus is; only the top-most open dialog reacts,
    // so a confirmation opened over another dialog closes alone.
    DisposableEffect(Unit) {
        val opener = document.activeElement as? HTMLElement
        val token = Any()
        openDialogs.add(token)
        val onKey: (Event) -> Unit = { e ->
            if ((e as? KeyboardEvent)?.key == "Escape" && openDialogs.lastOrNull() === token) {
                e.stopPropagation()
                latestClose.value()
            }
        }
        document.addEventListener("keydown", onKey)
        onDispose {
            document.removeEventListener("keydown", onKey)
            openDialogs.remove(token)
            opener?.focus()
        }
    }
    Div(attrs = {
        cls("scrim")
        onClick { e -> if (e.target == e.currentTarget) onClose() }
    }) {
        Div(attrs = {
            cls("dialog", if (wide) "wide" else null)
            attr("role", "dialog"); attr("aria-modal", "true"); attr("aria-labelledby", titleId); attr("tabindex", "-1")
            ref { el ->
                // Children are mounted after this callback, so focus moves on the next tick.
                window.setTimeout({
                    val first = el.querySelector("input, select, textarea, button:not(.dialog-close):not([disabled])") as? HTMLElement
                    (first ?: el).focus()
                }, 0)
                onDispose { }
            }
        }) {
            Div(attrs = { cls("dialog-head") }) {
                H2(attrs = { id(titleId) }) { Text(title) }
                org.jetbrains.compose.web.dom.Button(attrs = {
                    cls("icon-btn", "dialog-close"); attr("type", "button"); attr("aria-label", tr("Close")); onClick { onClose() }
                }) { Icon(Icons.X, 20) }
            }
            Div(attrs = { cls("stack") }) { content() }
            if (footer != null) Div(attrs = { cls("form-actions"); style { property("margin-top", "24px") } }) { footer() }
        }
    }
}

/** Confirmation for irreversible or money actions. [body] says what will happen, in plain words. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    danger: Boolean = false,
    busy: Boolean = false,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    Dialog(title, onCancel, footer = {
        SecondaryButton(tr("Cancel"), enabled = !busy, onClick = onCancel)
        Btn(confirmLabel, if (danger) BtnKind.DANGER_SOLID else BtnKind.PRIMARY, loading = busy, onClick = onConfirm)
    }) {
        P(attrs = { cls("prose") }) { Text(body) }
        extra?.invoke()
    }
}

/** The single app toast. Mounted once by the app shell; show with `AppState.toast(...)`. */
@Composable
fun Toast() {
    val msg = AppState.toastMessage ?: return
    val id = AppState.toastId
    LaunchedEffect(id) {
        delay(if (AppState.toastIsError) 6000 else 3500)
        if (AppState.toastId == id) AppState.clearToast()
    }
    Div(attrs = { cls("toast", if (AppState.toastIsError) "error" else null); attr("role", if (AppState.toastIsError) "alert" else "status") }) {
        Icon(if (AppState.toastIsError) Icons.ALERT else Icons.CHECK_CIRCLE, 18)
        Span(attrs = { cls("grow") }) { Text(msg) }
        org.jetbrains.compose.web.dom.Button(attrs = {
            cls("icon-btn"); attr("type", "button"); attr("aria-label", tr("Dismiss")); style { property("color", "#fff") }
            onClick { AppState.clearToast() }
        }) { Icon(Icons.X, 16) }
    }
}
