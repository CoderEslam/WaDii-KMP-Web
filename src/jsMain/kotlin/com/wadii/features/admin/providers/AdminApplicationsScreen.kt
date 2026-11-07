package com.wadii.features.admin.providers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import org.jetbrains.compose.web.dom.Td

/** Provider applications queue (API_V1 §14 Applications). Support role. */
class AdminApplicationsScreen : Screen {
    override val key: ScreenKey get() = "AdminApplicationsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Provider applications"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminApplicationsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        LaunchedEffect(Unit) { vm.onEvent(AdminApplicationsEvent.Shown) }

        Page(tr("Provider applications"), subtitle = tr("Check the documents, then approve or reject with a reason the provider will see."),
            actions = { SecondaryButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(AdminApplicationsEvent.Refresh) } }) {
            Tabs(tabs.map { it.name to it.label }, state.status.name) { vm.onEvent(AdminApplicationsEvent.StatusChanged(wireEnum(it, ApplicationStatus.SUBMITTED))) }
            PagedView(state.applications, onRetry = { vm.onEvent(AdminApplicationsEvent.Refresh) }, onMore = { vm.onEvent(AdminApplicationsEvent.More) },
                empty = { NoRows(tr("No applications here"), if (state.status == ApplicationStatus.SUBMITTED) tr("New applications appear here as soon as providers submit them.") else tr("Pick another tab to see other applications.")) }
            ) { apps ->
                Muted(tr("{0} applications", state.applications.totalItems))
                AdminTable(listOf(Col(tr("Business")), Col(tr("Provider")), Col(tr("Area")), Col(tr("Services")), Col(tr("Documents"), numeric = true), Col(tr("Submitted")), Col(tr("Status"))), tr("Provider applications")) {
                    apps.forEach { a ->
                        val open = { navigator.push(AdminApplicationScreen(a.providerId)) }
                        ClickRow(open) {
                            OpenCell(a.businessName.ifBlank { tr("Unnamed business") }, tr("Open application of {0}", a.businessName), open)
                            TextCell(ref(a.providerId), muted = true)
                            TextCell(Catalog.areaName(a.areaId))
                            TextCell(a.categories.joinToString(", ") { it.name })
                            NumCell(a.documents.size.toString())
                            TextCell(formatDateTime(a.submittedAt), muted = true)
                            Td { Tag(a.applicationStatus.label, a.applicationStatus.tone) }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        val tabs = listOf(ApplicationStatus.SUBMITTED, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.REJECTED, ApplicationStatus.VERIFIED, ApplicationStatus.DRAFT)
    }
}
