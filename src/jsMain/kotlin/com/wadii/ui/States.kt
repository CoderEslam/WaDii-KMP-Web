package com.wadii.ui

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.Paged
import com.wadii.core.UploadFile
import com.wadii.core.network.ApiClient
import com.wadii.core.toUpload
import com.wadii.utils.RequestState
import kotlinx.browser.document
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.compose.koinInject
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.asList

/**
 * Shared loading / empty / error / retry building blocks (frontend brief §51). Every screen uses these so no
 * screen is ever blank: a skeleton while loading, a sentence and a retry on error, a hint when empty.
 */

/** Error panel with the server's (already friendly) message and a retry. */
@Composable
fun ErrorPanel(error: RequestState.Error, onRetry: (() -> Unit)? = null) {
    Div(attrs = { classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-8", "text-center") }) {
        Div(attrs = {
            classes("mx-auto", "mb-3", "flex", "items-center", "justify-center", "rounded-full", "bg-danger-soft", "text-fg-danger")
            style { property("width", "48px"); property("height", "48px") }
        }) { Icon(Icons.ALERT, 22) }
        P(attrs = { classes("text-heading", "font-semibold") }) { Text(error.message) }
        if (onRetry != null) {
            Div(attrs = { classes("mt-4", "flex", "justify-center") }) {
                SecondaryButton(tr("Try again"), icon = Icons.REFRESH, onClick = onRetry)
            }
        }
    }
}

/**
 * Renders one loaded entity: skeleton while loading, [ErrorPanel] with retry on error, [content] on success.
 * Idle renders the skeleton too, because screens start loading on first composition.
 */
@Composable
fun <T> StateView(
    state: RequestState<T>,
    onRetry: (() -> Unit)? = null,
    skeleton: @Composable () -> Unit = { LoadingSkeletons(3, "h-28") },
    content: @Composable (T) -> Unit
) {
    when (state) {
        is RequestState.Success -> content(state.data)
        is RequestState.Error -> ErrorPanel(state, onRetry)
        else -> skeleton()
    }
}

/**
 * A paginated list (§1.4 / brief §42): first-load skeleton, error with retry, empty state, rows, then a
 * "Load more" button until the end is reached.
 */
@Composable
fun <T> PagedList(
    paged: Paged<T>,
    emptyIcon: String,
    emptyTitle: String,
    emptyHint: String? = null,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    containerClasses: String = "space-y-3",
    key: ((T) -> Any)? = null,
    item: @Composable (T) -> Unit
) {
    when {
        paged.initialLoading || (!paged.loadedOnce && paged.error == null) -> LoadingSkeletons(3, "h-24")
        paged.error != null && paged.items.isEmpty() -> ErrorPanel(paged.error, onRetry)
        paged.isEmpty -> EmptyState(emptyIcon, emptyTitle, emptyHint)
        else -> {
            Div(attrs = { classes(*classNames(containerClasses)) }) {
                paged.items.forEach { row ->
                    if (key != null) key(key(row)) { item(row) } else item(row)
                }
            }
            Div(attrs = { classes("mt-4", "flex", "flex-col", "items-center", "gap-2") }) {
                if (paged.error != null) P(attrs = { classes("text-sm", "text-fg-danger") }) { Text(paged.error.message) }
                if (!paged.endReached) {
                    SecondaryButton(if (paged.loadingMore) tr("Loading") else tr("Load more"), loading = paged.loadingMore, onClick = onLoadMore)
                } else if (paged.totalItems > 0) {
                    P(attrs = { classes("text-xs", "text-body-subtle") }) {
                        Text(if (paged.totalItems == 1L) tr("1 item") else tr("All {0} items shown", paged.totalItems))
                    }
                }
            }
        }
    }
}

/** Tone of a status pill. Map each domain status to one of these in the feature, never inline colours. */
enum class Tone { Neutral, Info, Brand, Success, Warning, Danger }

@Composable
fun StatusPill(label: String, tone: Tone, icon: String? = null) {
    val variant = when (tone) {
        Tone.Neutral -> BadgeVariant.Gray
        Tone.Info -> BadgeVariant.Alternative
        Tone.Brand -> BadgeVariant.Brand
        Tone.Success -> BadgeVariant.Success
        Tone.Warning -> BadgeVariant.Warning
        Tone.Danger -> BadgeVariant.Danger
    }
    Badge(label, variant = variant, pill = true, icon = icon)
}

/** Confirmation for irreversible or money-moving actions (brief §63 "proper confirmation dialogs"). */
@Composable
fun ConfirmDialog(
    open: Boolean,
    title: String,
    body: String,
    confirmLabel: String,
    danger: Boolean = false,
    busy: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    Modal(open = open, title = title, onDismiss = { if (!busy) onDismiss() }, footer = {
        Div(attrs = { classes("flex", "justify-end", "gap-2") }) {
            SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
            if (danger) DangerButton(confirmLabel, loading = busy, onClick = onConfirm)
            else PrimaryButton(confirmLabel, loading = busy, onClick = onConfirm)
        }
    }) {
        P(attrs = { classes("text-body") }) { Text(body) }
        if (extra != null) Div(attrs = { classes("mt-4") }) { extra() }
    }
}

/**
 * Picks one file and hands over an [UploadFile] (bytes + real MIME type). [accept] is an `accept` attribute
 * value such as ".jpg,.png,.pdf". The upload itself is the caller's job; the UI must not show
 * success until the server confirms (brief §40).
 */
fun pickFile(accept: String, onPicked: (org.w3c.files.File) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.accept = accept
    input.onchange = { input.files?.asList()?.firstOrNull()?.let(onPicked); null }
    input.click()
}

/** Upload progress of one file in a form. */
sealed interface UploadStatus {
    data object Idle : UploadStatus
    data object Uploading : UploadStatus
    data object Done : UploadStatus
    data class Failed(val message: String) : UploadStatus
}

/** Picker button + status line; [onPick] receives the converted file (convert with `File.toUpload()`). */
@Composable
fun FilePickerButton(
    label: String,
    accept: String,
    status: UploadStatus = UploadStatus.Idle,
    icon: String = Icons.UPLOAD,
    onPick: (UploadFile) -> Unit
) {
    val scope = rememberCoroutineScope()
    Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-3") }) {
        SecondaryButton(label, icon = icon, loading = status is UploadStatus.Uploading) {
            pickFile(accept) { f -> scope.launch { onPick(f.toUpload()) } }
        }
        when (status) {
            UploadStatus.Uploading -> Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Uploading")) }
            UploadStatus.Done -> Span(attrs = { classes("text-sm", "text-fg-success", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CHECK, 14); Text(tr("Uploaded")) }
            is UploadStatus.Failed -> Span(attrs = { classes("text-sm", "text-fg-danger") }) { Text(status.message) }
            UploadStatus.Idle -> {}
        }
    }
}

/**
 * A private file (proof, document, evidence, attachment, chat image) fetched with the Bearer token and shown
 * from an object URL. Never put a private path in a plain `<img src>`.
 */
@Composable
fun PrivateFile(path: String, contentType: String? = null, label: String? = null, classes: String = "w-full h-40 object-cover rounded-neu-default") {
    val api = koinInject<ApiClient>()
    var url by remember(path) { mutableStateOf<String?>(null) }
    var failed by remember(path) { mutableStateOf(false) }
    var lightbox by remember { mutableStateOf(false) }
    LaunchedEffect(path) {
        val u = api.privateFileUrl(path)
        if (u == null) failed = true else url = u
    }
    val shownLabel = label ?: tr("Attachment")
    val isImage = contentType == null || contentType.startsWith("image/")
    when {
        failed -> Span(attrs = { classes("text-sm", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.ALERT, 14); Text(tr("Can't open this file")) }
        url == null -> Div(attrs = { classes(*classNames("skeleton", classes)) })
        isImage -> {
            Img(src = url!!, alt = shownLabel, attrs = { classes(*classNames(classes, "cursor-zoom-in")); onClick { lightbox = true } })
            if (lightbox) ImageLightbox(url) { lightbox = false }
        }
        else -> A(href = url!!, attrs = { attr("target", "_blank"); attr("rel", "noopener"); classes("inline-flex", "items-center", "gap-2", "text-fg-brand", "font-medium") }) {
            Icon(Icons.FILE, 16); Text(tr("Open {0}", shownLabel))
        }
    }
}

/** Two-column label / value line for money breakdowns and facts. */
@Composable
fun KeyValue(label: String, value: String, strong: Boolean = false, tone: Tone = Tone.Neutral) {
    Div(attrs = { classes("flex", "items-baseline", "justify-between", "gap-4", "py-1.5") }) {
        Span(attrs = { classes("text-sm", "text-body") }) { Text(label) }
        Span(attrs = {
            classes(*classNames("tnum", "text-end",
                if (strong) "font-semibold text-heading" else "text-heading",
                when (tone) { Tone.Danger -> "text-fg-danger"; Tone.Success -> "text-fg-success"; else -> null }))
        }) { Text(value) }
    }
}
