package com.wadii.features.provider

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.ProviderDocument
import com.wadii.domain.provider.ProviderProfile
import com.wadii.domain.provider.VerificationStatus
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

/** Small building blocks shared by the provider screens. */

/** `12.5` -> `12.5`, `12.0` -> `12`. */
internal fun trimNumber(v: Double): String =
    if (v == kotlin.math.floor(v)) v.toLong().toString() else ((kotlin.math.round(v * 100) / 100)).toString()

/** A 0..1 rate as `87%`, or a dash. */
internal fun percent(rate: Double?): String = rate?.let { "${kotlin.math.round(it * 100).toInt()}%" } ?: "-"

/** Parses a money / number input; blank -> null, invalid -> NaN so callers can flag it. */
internal fun parseAmount(text: String): Double? {
    val t = text.trim().replace(",", "")
    if (t.isEmpty()) return null
    return t.toDoubleOrNull() ?: Double.NaN
}

/** Text of a numeric input field for an existing value. */
internal fun amountText(v: Double?): String = v?.let { trimNumber(it) } ?: ""

/** A one-line explanation of the verification state, for the owner. Null when nothing to say. */
internal fun verificationMessage(p: ProviderProfile): Pair<AlertVariant, String>? = when (p.verificationStatus) {
    VerificationStatus.PENDING -> AlertVariant.Warning to
        tr("Your account is waiting for verification. Upload your national ID and tax documents under Business > Documents; support reviews them and you start receiving orders once verified.")
    VerificationStatus.REJECTED -> AlertVariant.Danger to
        (p.statusReason?.let { tr("Verification was rejected. Reason: {0}. Upload corrected documents and contact support.", it) }
            ?: tr("Verification was rejected. Upload corrected documents and contact support."))
    VerificationStatus.SUSPENDED -> AlertVariant.Danger to
        (p.statusReason?.let { tr("Your provider account is suspended. Reason: {0}. You can't receive new orders until support reactivates it.", it) }
            ?: tr("Your provider account is suspended. You can't receive new orders until support reactivates it."))
    else -> null
}

/** Inline mutation error shown under a form. */
@Composable
internal fun FormError(error: RequestState.Error?) {
    if (error == null) return
    Div(attrs = { classes("mt-2") }) {
        Alert(AlertVariant.Danger, error.message + error.details.entries.joinToString("") { "\n${it.key}: ${it.value}" })
    }
}

@Composable
internal fun BranchHours(branch: Branch) {
    if (branch.workingHours.isEmpty()) {
        P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("No opening hours published (schedule unknown).")) }
        return
    }
    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-x-6", "gap-y-1") }) {
        branch.workingHours.forEach { h ->
            Div(attrs = { classes("flex", "justify-between", "text-sm") }) {
                Span(attrs = { classes("text-body") }) { Text(com.wadii.domain.provider.WorkingHours.dayName(h.dayOfWeek)) }
                Span(attrs = { classes("text-heading", "tnum") }) { Text("${h.opensAt} - ${h.closesAt}") }
            }
        }
    }
}

/** One document row with its status and the private file. */
@Composable
internal fun DocumentRow(doc: ProviderDocument) {
    Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-center", "gap-3", "py-3", "border-b", "border-default") }) {
        Div(attrs = { classes("flex-1", "min-w-0") }) {
            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(doc.type.label) }
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-0.5") }) {
                Text(doc.reviewedAt?.let { tr("Uploaded {0} · reviewed {1}", formatDateTime(doc.uploadedAt), formatDate(it)) }
                    ?: tr("Uploaded {0}", formatDateTime(doc.uploadedAt)))
            }
        }
        StatusPill(doc.status.label, doc.status.tone)
        Div(attrs = { classes("sm:w-40") }) {
            PrivateFile(doc.filePath, doc.contentType, label = doc.type.label, classes = "w-full h-24 object-cover rounded-neu-default")
        }
    }
}
