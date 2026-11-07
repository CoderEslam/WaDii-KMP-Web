package com.wadii.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.wadii.core.i18n.tr
import com.wadii.core.network.ApiClient
import com.wadii.core.network.ApiConfig
import com.wadii.core.toUpload
import com.wadii.domain.catalog.FilesRepository
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.FileRef
import com.wadii.utils.RequestState
import kotlinx.browser.document
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Img
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.asList
import org.w3c.dom.url.URL

/*
 * Files (API_V1 §4). Private files are only served with the bearer token, so they are fetched into an object URL
 * ([PrivateImage], [PrivateFileLink]); never put `/files/{key}` in a plain <img src>. Public listing photos use
 * `/api/v1/files/public/{key}` directly ([PublicImage]).
 */

const val ACCEPT_IMAGES = "image/jpeg,image/png,image/webp"
const val ACCEPT_IMAGES_PDF = "image/jpeg,image/png,image/webp,application/pdf"

/** Opens the browser file picker. */
fun pickFile(accept: String, onPicked: (org.w3c.files.File) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.accept = accept
    input.onchange = { input.files?.asList()?.firstOrNull()?.let(onPicked); null }
    input.click()
}

@Composable
private fun rememberPrivateUrl(key: String): Pair<String?, Boolean> {
    val api = koinInject<ApiClient>()
    var url by remember(key) { mutableStateOf<String?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        val u = api.privateFileUrl(ApiConfig.privateFilePath(key))
        if (u == null) failed = true else url = u
    }
    DisposableEffect(key) { onDispose { url?.let { URL.revokeObjectURL(it) } } }
    return url to failed
}

/** A private image fetched with the token. Click opens it full size in a new tab. */
@Composable
fun PrivateImage(key: String, alt: String, classes: String = "thumb") {
    val (url, failed) = rememberPrivateUrl(key)
    when {
        failed -> Span(attrs = { cls("small", "muted", "row-tight") }) { Icon(Icons.ALERT, 14); Text(tr("Can't open this file")) }
        url == null -> Div(attrs = { cls("skeleton", classes) })
        else -> A(href = url, attrs = { attr("target", "_blank"); attr("rel", "noopener"); attr("aria-label", tr("Open {0}", alt)) }) {
            Img(src = url, alt = alt, attrs = { cls(classes) })
        }
    }
}

/** A private document link (PDF or image), fetched with the token on click-ready. */
@Composable
fun PrivateFileLink(key: String, label: String, contentType: String? = null) {
    if (contentType == null || contentType.startsWith("image/")) { PrivateImage(key, label); return }
    val (url, failed) = rememberPrivateUrl(key)
    when {
        failed -> Span(attrs = { cls("small", "muted") }) { Text(tr("Can't open this file")) }
        url == null -> Span(attrs = { cls("small", "muted") }) { Text(tr("Loading")) }
        else -> A(href = url, attrs = { attr("target", "_blank"); attr("rel", "noopener"); cls("row-tight") }) { Icon(Icons.FILE, 16); Text(tr("Open {0}", label)) }
    }
}

/** Public listing photo. */
@Composable
fun PublicImage(key: String, alt: String, classes: String = "thumb") {
    val src = ApiConfig.publicFile(key) ?: return
    Img(src = src, alt = alt, attrs = { cls(classes); attr("loading", "lazy") })
}

/**
 * Picks one file, uploads it with `POST /files` for [purpose] and hands the [FileRef] back. Shows progress and
 * the server's error (type / size) inline.
 */
@Composable
fun FileUploadButton(label: String, purpose: FilePurpose, accept: String = ACCEPT_IMAGES, enabled: Boolean = true, onUploaded: (FileRef) -> Unit) {
    val files = koinInject<FilesRepository>()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Div(attrs = { cls("stack-sm") }) {
        SecondaryButton(label, icon = Icons.UPLOAD, loading = busy, enabled = enabled) {
            pickFile(accept) { f ->
                if (f.size.toDouble() > 10 * 1024 * 1024) { error = tr("That file is too large. The limit is 10 MB."); return@pickFile }
                scope.launch {
                    busy = true; error = null
                    when (val r = files.upload(f.toUpload(), purpose)) {
                        is RequestState.Success -> onUploaded(r.data)
                        is RequestState.Error -> error = r.message
                        else -> {}
                    }
                    busy = false
                }
            }
        }
        if (error != null) Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(error!!) }
    }
}

/**
 * Edits a list of photo keys (request photos, evidence, listing photos): thumbnails with remove buttons and an
 * upload button until [max] is reached. [public] decides whether thumbnails load from the public endpoint.
 */
@Composable
fun PhotoKeysEditor(label: String, keys: List<String>, purpose: FilePurpose, max: Int, onChange: (List<String>) -> Unit, public: Boolean = false, accept: String = ACCEPT_IMAGES) {
    Div(attrs = { cls("stack-sm") }) {
        Span(attrs = { cls("label") }) { Text(label) }
        if (keys.isNotEmpty()) Div(attrs = { cls("thumbs") }) {
            keys.forEach { key ->
                Div(attrs = { cls("thumb") }) {
                    if (public) PublicImage(key, label, "thumb") else PrivateImage(key, label, "thumb")
                    Button(attrs = { cls("x"); attr("type", "button"); attr("aria-label", tr("Remove photo")); onClick { onChange(keys - key) } }) { Icon(Icons.X, 14) }
                }
            }
        }
        if (keys.size < max) FileUploadButton(tr("Add photo"), purpose, accept) { ref -> onChange(keys + ref.key) }
        Span(attrs = { cls("tiny", "muted") }) { Text(tr("{0} of {1} added", keys.size, max)) }
    }
}

/** Read-only row of private evidence / photos. */
@Composable
fun PrivateGallery(keys: List<String>, alt: String) {
    if (keys.isEmpty()) return
    Div(attrs = { cls("thumbs") }) { keys.forEach { PrivateFileLink(it, alt, contentType = if (it.endsWith(".pdf")) "application/pdf" else null) } }
}
