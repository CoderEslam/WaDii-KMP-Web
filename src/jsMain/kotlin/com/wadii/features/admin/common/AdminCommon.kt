package com.wadii.features.admin.common

import androidx.compose.runtime.Composable
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.utils.RequestState
import com.wadii.utils.StatusCode
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/**
 * Base of the admin console ViewModels. [set] updates the state synchronously (the base `updateState` launches),
 * so a function can read what it just wrote.
 */
abstract class AdminViewModel<S, E> : BaseViewModel<S, E>() {
    protected fun set(reducer: (S) -> S) { _state.value = reducer(_state.value) }
    protected val current: S get() = _state.value
}

/** True for a 403 / ACCESS_DENIED: the server refused this admin, as opposed to a failure worth retrying. */
fun RequestState.Error.isForbidden(): Boolean = apiCode == ErrorCodes.ACCESS_DENIED || code == StatusCode.Forbidden

/** Shown instead of a screen the signed-in admin's permissions don't include. [what] and [who] are already translated. */
@Composable
fun NoAccess(what: String, who: String) {
    EmptyState(Icons.LOCK, tr("You don't have access to {0}", what), tr("{0} can open this page. Ask a super admin if you need it.", who))
}

/** Small label / value pair used in detail panels and cards. */
@Composable
fun Fact(label: String, value: String) {
    Div(attrs = { classes("min-w-0") }) {
        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(label) }
        P(attrs = { classes("text-sm", "text-heading", "font-medium", "break-words") }) { Text(value) }
    }
}

/** A quiet inline note (e.g. why an action is unavailable). */
@Composable
fun Note(text: String) {
    P(attrs = { classes("text-sm", "text-body-subtle", "inline-flex", "items-start", "gap-1.5") }) {
        Span(attrs = { classes("inline-flex", "mt-0.5") }) { com.wadii.ui.Icon(Icons.INFO, 14) }
        Text(text)
    }
}

/** `12.3%` with one decimal. */
fun percent(v: Double): String = "${(kotlin.math.round(v * 10) / 10.0)}%"

/** Thousands separators for counts. */
fun count(n: Long): String = n.toString().reversed().chunked(3).joinToString(",").reversed()
