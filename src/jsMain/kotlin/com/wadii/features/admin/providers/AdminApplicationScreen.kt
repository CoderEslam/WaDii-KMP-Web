package com.wadii.features.admin.providers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.ProviderApplication
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PrivateFileLink
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Tr

/** One provider application with its private documents and the review actions (API_V1 §14 Applications). */
data class AdminApplicationScreen(val providerId: Long) : Screen {
    override val key: ScreenKey get() = "AdminApplicationScreen-$providerId"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Application"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminApplicationViewModel> { org.koin.core.parameter.parametersOf(providerId) }
        val state by vm.state.collectAsState()
        val app = state.application.getSuccessDataOrNull()

        Page(app?.businessName ?: tr("Application"), subtitle = tr("Provider {0}", ref(providerId)), back = true,
            actions = { if (app != null) ReviewActions(app.applicationStatus) { vm.onEvent(AdminApplicationEvent.Ask(it)) } }) {
            StateView(state.application, onRetry = { vm.onEvent(AdminApplicationEvent.Refresh) }, loading = { Skeleton(5, blocks = false) }) { a -> ApplicationBody(a) }
        }

        state.prompt?.let { p ->
            val name = app?.businessName.orEmpty()
            when (p.action) {
                ApplicationAction.REJECT -> ReasonDialog(
                    tr("Reject {0}?", name), tr("The provider sees this reason and can fix the application and submit it again."),
                    tr("Reason the provider will see"), tr("Reject application"), p.text, p.error, p.busy, danger = true,
                    onText = { vm.onEvent(AdminApplicationEvent.PromptText(it)) }, onConfirm = { vm.onEvent(AdminApplicationEvent.Confirm) },
                    onCancel = { vm.onEvent(AdminApplicationEvent.Dismiss) })
                ApplicationAction.APPROVE -> ConfirmDialog(
                    tr("Approve {0}?", name), tr("The provider becomes verified and starts receiving requests in its area and services."),
                    tr("Approve application"), busy = p.busy,
                    onConfirm = { vm.onEvent(AdminApplicationEvent.Confirm) }, onCancel = { vm.onEvent(AdminApplicationEvent.Dismiss) },
                    extra = { p.error?.let { AlertBox(it, Tone.BAD) } })
                ApplicationAction.START_REVIEW -> ConfirmDialog(
                    tr("Start reviewing {0}?", name), tr("The provider sees that the application is under review."),
                    tr("Start review"), busy = p.busy,
                    onConfirm = { vm.onEvent(AdminApplicationEvent.Confirm) }, onCancel = { vm.onEvent(AdminApplicationEvent.Dismiss) },
                    extra = { p.error?.let { AlertBox(it, Tone.BAD) } })
            }
        }
    }
}

/** Review actions allowed for [status]; the server re-checks (APPLICATION_INVALID_STATE). */
@Composable
private fun ReviewActions(status: ApplicationStatus, onAsk: (ApplicationAction) -> Unit) {
    if (status == ApplicationStatus.SUBMITTED) Btn(tr("Start review"), BtnKind.SECONDARY) { onAsk(ApplicationAction.START_REVIEW) }
    if (status == ApplicationStatus.SUBMITTED || status == ApplicationStatus.UNDER_REVIEW) {
        Btn(tr("Reject"), BtnKind.DANGER) { onAsk(ApplicationAction.REJECT) }
        Btn(tr("Approve"), BtnKind.PRIMARY, icon = Icons.BADGE_CHECK) { onAsk(ApplicationAction.APPROVE) }
    }
}

@Composable
private fun ApplicationBody(a: ProviderApplication) {
    Div(attrs = { cls("row-tight") }) {
        Tag(a.applicationStatus.label, a.applicationStatus.tone)
        Tag(tr("Provider account: {0}", a.providerStatus.label), a.providerStatus.tone)
        Tag(if (a.acceptingOrders) tr("Accepting orders") else tr("Not accepting orders"), if (a.acceptingOrders) Tone.OK else Tone.MUTED)
    }
    a.rejectionReason?.takeIf { a.applicationStatus == ApplicationStatus.REJECTED }?.let { AlertBox(it, Tone.BAD, title = tr("Rejection reason")) }
    Div(attrs = { cls("grid-2") }) {
        Sheet(tr("Business")) {
            KeyValues(listOf(
                tr("Business name") to a.businessName,
                tr("Phone") to a.phone,
                tr("Area") to Catalog.areaName(a.areaId),
                tr("Address") to a.address,
                tr("Description") to a.description,
                tr("Submitted") to a.submittedAt?.let { formatDateTime(it) },
                tr("Reviewed") to a.reviewedAt?.let { formatDateTime(it) }
            ))
        }
        Sheet(tr("Services")) {
            if (a.categories.isEmpty()) Muted(tr("No services picked."))
            else Div(attrs = { cls("row-tight") }) { a.categories.forEach { Tag(it.name, Tone.INFO) } }
        }
    }
    Sheet(tr("Documents"), flush = a.documents.isNotEmpty()) {
        if (a.documents.isEmpty()) Muted(tr("No documents uploaded. An application needs at least one before it can be approved."))
        else AdminTable(listOf(Col(tr("Type")), Col(tr("Uploaded")), Col(tr("File"))), tr("Documents")) {
            a.documents.forEach { d ->
                Tr {
                    TextCell(d.type.label)
                    TextCell(formatDateTime(d.uploadedAt), muted = true)
                    Td { PrivateFileLink(d.fileKey, d.type.label, d.contentType) }
                }
            }
        }
    }
}
