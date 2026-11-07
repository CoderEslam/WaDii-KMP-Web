package com.wadii.features.provider.application

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AppMode
import com.wadii.core.session.Session
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.DocumentType
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.ProviderStatus
import com.wadii.features.provider.components.CategoryChecklist
import com.wadii.features.provider.components.selectableCategories
import com.wadii.features.shell.switchMode
import com.wadii.ui.ACCEPT_IMAGES_PDF
import com.wadii.ui.AlertBox
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.EmptyState
import com.wadii.ui.FileUploadButton
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PrimaryButton
import com.wadii.ui.PrivateFileLink
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.Track
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Ul

/**
 * Become a provider (API_V1 §5): business details → documents → review & submit. Available in every mode, so a
 * customer applies from here. Once submitted the application is read-only until WaDii decides.
 */
class ProviderApplicationScreen : Screen {
    override val key: ScreenKey get() = "ProviderApplicationScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderApplicationViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Provider application"), subtitle = tr("Offer your workshop's services on WaDii. We review every application before it goes live.")) {
            StateView(state.application, onRetry = { vm.onEvent(ProviderApplicationEvent.Refresh) }) { app ->
                StatusBlock(app)
                if (app == null || app.applicationStatus.editable) Wizard(state, app, vm::onEvent) else ReadOnlySummary(app)
            }
        }

        state.deleting?.let { doc ->
            ConfirmDialog(tr("Remove {0}?", doc.type.label), tr("The file is removed from your application. You can upload another one."),
                tr("Remove document"), danger = true, busy = state.deleteBusy,
                onConfirm = { vm.onEvent(ProviderApplicationEvent.ConfirmDelete) }, onCancel = { vm.onEvent(ProviderApplicationEvent.AskDelete(null)) })
        }
        if (state.confirmSubmit) {
            ConfirmDialog(tr("Submit application?"), tr("WaDii reviews your details and documents. You can't change them while the review is running."),
                tr("Submit application"), busy = state.submitting,
                onConfirm = { vm.onEvent(ProviderApplicationEvent.Submit) }, onCancel = { vm.onEvent(ProviderApplicationEvent.AskSubmit(false)) })
        }
    }
}

@Composable
private fun StatusBlock(app: ProviderApplication?) {
    if (app == null) {
        AlertBox(tr("Start with your business details. You can save and come back before submitting."), Tone.INFO, title = tr("No application yet"))
        return
    }
    Sheet(tr("Status")) {
        Div(attrs = { cls("stack-sm") }) {
            Div(attrs = { cls("row-tight") }) {
                Tag(app.applicationStatus.label, app.applicationStatus.tone)
                if (app.applicationStatus == ApplicationStatus.VERIFIED) Tag(app.providerStatus.label, app.providerStatus.tone)
            }
            KeyValues(listOf(
                tr("Submitted") to app.submittedAt?.let { formatDateTime(it) },
                tr("Reviewed") to app.reviewedAt?.let { formatDateTime(it) }
            ))
        }
    }
    when (app.applicationStatus) {
        ApplicationStatus.SUBMITTED, ApplicationStatus.UNDER_REVIEW ->
            AlertBox(tr("We'll notify you when WaDii has reviewed it. Details can't change during the review."), Tone.INFO, title = tr("Your application is being reviewed"))
        ApplicationStatus.REJECTED ->
            AlertBox(app.rejectionReason ?: tr("No reason was given."), Tone.BAD, title = tr("Application rejected")) {
                Muted(tr("Fix what the reviewer asked for below, then submit again."))
            }
        ApplicationStatus.VERIFIED -> {
            val navigator = LocalNavigator.current
            if (app.providerStatus == ProviderStatus.SUSPENDED) {
                AlertBox(tr("Your provider account is suspended. Contact WaDii support."), Tone.BAD, title = tr("Verified, but suspended"))
            } else AlertBox(tr("You can now receive requests and send offers in provider mode."), Tone.OK, title = tr("You're a verified provider")) {
                if (Session.user?.canOperateAsProvider == true && navigator != null) Div {
                    SecondaryButton(tr("Open provider mode"), icon = Icons.STORE, small = true) { navigator.switchMode(AppMode.PROVIDER) }
                }
            }
        }
        else -> {}
    }
}

@Composable
private fun Wizard(state: ProviderApplicationState, app: ProviderApplication?, onEvent: (ProviderApplicationEvent) -> Unit) {
    val steps = listOf(tr("Business details"), tr("Documents"), tr("Review and submit"))
    Track(steps, state.step.ordinal, label = tr("Application steps"))
    when (state.step) {
        ApplicationStep.DETAILS -> DetailsStep(state, app, onEvent)
        ApplicationStep.DOCUMENTS -> DocumentsStep(state, app, onEvent)
        ApplicationStep.REVIEW -> ReviewStep(state, app, onEvent)
    }
}

@Composable
private fun DetailsStep(state: ProviderApplicationState, app: ProviderApplication?, onEvent: (ProviderApplicationEvent) -> Unit) {
    val f = state.form
    val change: (ApplicationForm) -> Unit = { onEvent(ProviderApplicationEvent.FormChanged(it)) }
    Sheet(tr("1. Business details")) {
        Div(attrs = { cls("stack") }) {
            f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
            TextField(tr("Business name"), f.businessName, { change(f.copy(businessName = it, errors = f.errors - "businessName")) },
                error = f.errors["businessName"], required = true, maxLength = 120)
            TextAreaField(tr("Description"), f.description, { change(f.copy(description = it)) },
                hint = tr("What you fix, brands you know, years of experience. Customers see this."), rows = 3, maxLength = 2000)
            Div(attrs = { cls("grid-2") }) {
                TextField(tr("Business phone"), f.phone, { change(f.copy(phone = it, errors = f.errors - "phone")) }, type = "tel",
                    error = f.errors["phone"], required = true, autocomplete = "tel")
                SelectField(tr("Governorate"), f.areaId, Catalog.areas.map { it.id.toString() to it.name }, { change(f.copy(areaId = it, errors = f.errors - "areaId")) },
                    error = f.errors["areaId"], required = true, emptyLabel = tr("Pick a governorate"))
            }
            TextField(tr("Workshop address"), f.address, { change(f.copy(address = it, errors = f.errors - "address")) },
                error = f.errors["address"], required = true, maxLength = 255)
            CategoryChecklist(tr("Services you offer"), selectableCategories(app?.categories.orEmpty()), f.categoryIds, f.errors["categoryIds"]) { id, on ->
                onEvent(ProviderApplicationEvent.ToggleCategory(id, on))
            }
            Div(attrs = { cls("form-actions") }) {
                if (app != null) SecondaryButton(tr("Skip to documents")) { onEvent(ProviderApplicationEvent.GoTo(ApplicationStep.DOCUMENTS)) }
                PrimaryButton(tr("Save and continue"), loading = state.savingDetails) { onEvent(ProviderApplicationEvent.SaveDetails) }
            }
        }
    }
}

@Composable
private fun DocumentsStep(state: ProviderApplicationState, app: ProviderApplication?, onEvent: (ProviderApplicationEvent) -> Unit) {
    Sheet(tr("2. Documents")) {
        Div(attrs = { cls("stack") }) {
            Muted(tr("Upload your commercial register, tax card, national ID or a photo of the shop. JPG, PNG, WebP or PDF, up to 10 MB."))
            Div(attrs = { cls("filters") }) {
                SelectField(tr("Document type"), state.docType.name, DocumentType.selectable.map { it.name to it.label }, { v ->
                    DocumentType.selectable.firstOrNull { it.name == v }?.let { onEvent(ProviderApplicationEvent.DocTypeChanged(it)) }
                })
                FileUploadButton(tr("Upload document"), FilePurpose.PROVIDER_DOCUMENT, ACCEPT_IMAGES_PDF, enabled = !state.addingDocument) { ref ->
                    onEvent(ProviderApplicationEvent.DocumentUploaded(ref.key))
                }
            }
            if (app == null || app.documents.isEmpty()) EmptyState(tr("No documents yet"), tr("Add at least one document so WaDii can verify your business."), Icons.FILE)
            else DocumentList(app, removable = true, onEvent = onEvent)
            Div(attrs = { cls("form-actions") }) {
                SecondaryButton(tr("Back to details")) { onEvent(ProviderApplicationEvent.GoTo(ApplicationStep.DETAILS)) }
                PrimaryButton(tr("Continue to review"), enabled = !state.addingDocument) { onEvent(ProviderApplicationEvent.GoTo(ApplicationStep.REVIEW)) }
            }
        }
    }
}

@Composable
private fun DocumentList(app: ProviderApplication, removable: Boolean, onEvent: (ProviderApplicationEvent) -> Unit = {}) {
    TicketList {
        app.documents.forEach { d ->
            Ticket(Tone.INFO) {
                Div(attrs = { cls("row-between") }) {
                    Div(attrs = { cls("stack-sm") }) {
                        Span(attrs = { cls("ticket-title") }) { Text(d.type.label) }
                        d.uploadedAt?.let { Muted(tr("Uploaded {0}", formatDateTime(it))) }
                    }
                    Div(attrs = { cls("row-tight") }) {
                        PrivateFileLink(d.fileKey, d.type.label, d.contentType)
                        if (removable) QuietButton(tr("Remove"), icon = Icons.TRASH, small = true) { onEvent(ProviderApplicationEvent.AskDelete(d)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewStep(state: ProviderApplicationState, app: ProviderApplication?, onEvent: (ProviderApplicationEvent) -> Unit) {
    Sheet(tr("3. Review and submit")) {
        Div(attrs = { cls("stack") }) {
            if (app == null) AlertBox(tr("Save your business details first."), Tone.WARN)
            else {
                Summary(app)
                if (state.submitErrors.isNotEmpty()) AlertBox("", Tone.BAD, title = tr("Before you submit")) {
                    Ul { state.submitErrors.forEach { Li { Text(it) } } }
                }
                Div(attrs = { cls("form-actions") }) {
                    SecondaryButton(tr("Edit details")) { onEvent(ProviderApplicationEvent.GoTo(ApplicationStep.DETAILS)) }
                    SecondaryButton(tr("Edit documents")) { onEvent(ProviderApplicationEvent.GoTo(ApplicationStep.DOCUMENTS)) }
                    PrimaryButton(if (app.applicationStatus == ApplicationStatus.REJECTED) tr("Fix and resubmit") else tr("Submit application"),
                        icon = Icons.SEND, loading = state.submitting) { onEvent(ProviderApplicationEvent.AskSubmit(true)) }
                }
            }
        }
    }
}

@Composable
private fun Summary(app: ProviderApplication) {
    KeyValues(listOf(
        tr("Business name") to app.businessName,
        tr("Description") to app.description,
        tr("Business phone") to app.phone,
        tr("Governorate") to Catalog.areaName(app.areaId),
        tr("Workshop address") to app.address,
        tr("Services") to app.categories.joinToString(", ") { it.name }.ifBlank { tr("None picked") },
        tr("Documents") to app.documents.size.toString()
    ))
    if (app.documents.isNotEmpty()) DocumentList(app, removable = false)
}

@Composable
private fun ReadOnlySummary(app: ProviderApplication) {
    Sheet(tr("Your application")) {
        Div(attrs = { cls("stack") }) { Summary(app) }
    }
}
