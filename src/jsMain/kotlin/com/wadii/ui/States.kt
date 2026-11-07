package com.wadii.ui

import androidx.compose.runtime.Composable
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/*
 * Loading / empty / error / success. Every screen renders its data through [StateView] (one object) or
 * [PagedView] (a paginated list), so no screen forgets a state.
 */

@Composable
fun Skeleton(rows: Int = 4, blocks: Boolean = true) {
    Div(attrs = { cls("stack-sm"); attr("aria-busy", "true"); attr("aria-label", tr("Loading")) }) {
        if (blocks) Div(attrs = { cls("tickets") }) { repeat(rows) { Div(attrs = { cls("skeleton", "sk-block") }) } }
        else repeat(rows) { i -> Div(attrs = { cls("skeleton", "sk-line"); style { property("width", "${90 - i * 12}%") } }) }
    }
}

@Composable
fun EmptyState(title: String, body: String? = null, icon: String = Icons.INBOX, action: (@Composable () -> Unit)? = null) {
    Div(attrs = { cls("empty") }) {
        Icon(icon, 32)
        Span(attrs = { cls("empty-title") }) { Text(title) }
        if (body != null) Span(attrs = { cls("prose") }) { Text(body) }
        action?.invoke()
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    AlertBox(message, Tone.BAD, title = tr("This didn't load")) {
        if (onRetry != null) Div { SecondaryButton(tr("Try again"), icon = Icons.REFRESH, small = true, onClick = onRetry) }
    }
}

/** Renders one [RequestState]: skeleton while idle/loading, [ErrorBox] with retry, or [content]. */
@Composable
fun <T> StateView(
    state: RequestState<T>,
    onRetry: (() -> Unit)? = null,
    loading: @Composable () -> Unit = { Skeleton() },
    content: @Composable (T) -> Unit
) {
    when (state) {
        is RequestState.Idle, is RequestState.Loading -> loading()
        is RequestState.Error -> ErrorBox(state.message, onRetry)
        is RequestState.Success -> content(state.data)
    }
}

/**
 * A paginated list kept as [Paged] in the ViewModel state: skeleton on first load, [empty] when nothing came back,
 * the error with retry, then [content] with all rows loaded so far and a "Show more" button until the last page.
 */
@Composable
fun <T> PagedView(
    paged: Paged<T>,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    empty: @Composable () -> Unit,
    content: @Composable (List<T>) -> Unit
) {
    when {
        paged.initialLoading || (!paged.loadedOnce && paged.error == null) -> Skeleton()
        paged.error != null && paged.items.isEmpty() -> ErrorBox(paged.error.message, onRetry)
        paged.isEmpty -> empty()
        else -> Div(attrs = { cls("stack") }) {
            content(paged.items)
            if (paged.error != null) ErrorBox(paged.error.message, onRetry)
            if (!paged.endReached) Div(attrs = { cls("row"); style { property("justify-content", "center") } }) {
                SecondaryButton(tr("Show more"), loading = paged.loadingMore, onClick = onMore)
            }
        }
    }
}
