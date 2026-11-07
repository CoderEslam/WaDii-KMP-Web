package com.wadii.features.admin.users

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.domain.admin.label
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.ContractNote
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CheckField
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.ErrorBox
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

/** Admin accounts (API_V1 §14 Admin accounts): create admins and change their roles. Super admin only. */
class AdminAccountsScreen : Screen {
    override val key: ScreenKey get() = "AdminAccountsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPER_ADMIN)) { NeedRole(tr("Admin accounts"), AdminRole.SUPER_ADMIN); return }
        val vm = koinScreenModel<AdminAccountsViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Admin accounts"), subtitle = tr("Who can run the console and what each person may do."),
            actions = { PrimaryButton(tr("New admin"), icon = Icons.USER_PLUS) { vm.onEvent(AdminAccountsEvent.OpenCreate) } }) {
            ContractNote(tr("The API has no list of admins, so this page reads the user list and keeps the admin accounts. Load more accounts if someone is missing."))
            FilterBar(onSubmit = { vm.onEvent(AdminAccountsEvent.Search) }) {
                TextField(tr("Name, email or phone"), state.query, { vm.onEvent(AdminAccountsEvent.QueryChanged(it)) }, type = "search")
                SearchButton()
            }
            val users = state.users
            when {
                users.initialLoading || (!users.loadedOnce && users.error == null) -> Skeleton()
                users.error != null && users.items.isEmpty() -> ErrorBox(users.error.message) { vm.onEvent(AdminAccountsEvent.Refresh) }
                else -> Div(attrs = { cls("stack") }) {
                    val admins = state.admins
                    if (admins.isEmpty()) {
                        Sheet { EmptyState(tr("No admin accounts found yet"), tr("Load more accounts, search by email, or create a new admin."), Icons.USERS) }
                    } else {
                        AdminTable(listOf(Col(tr("Account")), Col(tr("Name")), Col(tr("Email")), Col(tr("Roles")), Col(tr("Status")), Col(tr("Joined")), Col(tr("Actions"))), tr("Admin accounts")) {
                            admins.forEach { u ->
                                Tr {
                                    TextCell(ref(u.id), muted = true)
                                    Td(attrs = { cls("strong") }) {
                                        Text(u.fullName)
                                        if (u.id == Session.user?.id) { Text(" "); Tag(tr("You"), Tone.INFO) }
                                    }
                                    TextCell(u.email)
                                    Td { Div(attrs = { cls("row-tight") }) { u.adminRoles.forEach { Tag(it.label, Tone.INFO) }; if (u.adminRoles.isEmpty()) Muted(tr("No roles")) } }
                                    Td { Tag(u.status.label, u.status.tone) }
                                    TextCell(formatDate(u.createdAt), muted = true)
                                    ActionsCell { Btn(tr("Change roles"), BtnKind.SECONDARY, small = true) { vm.onEvent(AdminAccountsEvent.EditRoles(u)) } }
                                }
                            }
                        }
                    }
                    Muted(tr("Checked {0} of {1} accounts.", users.items.size, users.totalItems))
                    if (users.error != null) ErrorBox(users.error.message) { vm.onEvent(AdminAccountsEvent.More) }
                    if (!users.endReached) Div { SecondaryButton(tr("Load more accounts"), loading = users.loadingMore) { vm.onEvent(AdminAccountsEvent.More) } }
                }
            }
        }

        state.create?.let { f ->
            Dialog(tr("New admin"), onClose = { vm.onEvent(AdminAccountsEvent.Close) }, wide = true, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminAccountsEvent.Close) }
                Btn(tr("Create admin"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminAccountsEvent.SaveCreate) }
            }) {
                f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
                Div(attrs = { cls("grid-2") }) {
                    TextField(tr("Full name"), f.fullName, { vm.onEvent(AdminAccountsEvent.CreateChanged(f.copy(fullName = it, errors = f.errors - "fullName"))) }, error = f.errors["fullName"], required = true, autocomplete = "off")
                    TextField(tr("Email"), f.email, { vm.onEvent(AdminAccountsEvent.CreateChanged(f.copy(email = it, errors = f.errors - "email"))) }, type = "email", error = f.errors["email"], required = true, autocomplete = "off")
                    TextField(tr("Phone"), f.phone, { vm.onEvent(AdminAccountsEvent.CreateChanged(f.copy(phone = it, errors = f.errors - "phone"))) }, type = "tel", error = f.errors["phone"], required = true)
                    TextField(tr("Temporary password"), f.password, { vm.onEvent(AdminAccountsEvent.CreateChanged(f.copy(password = it, errors = f.errors - "password"))) }, type = "password",
                        error = f.errors["password"], required = true, autocomplete = "new-password", hint = tr("At least 8 characters. Share it privately; they should change it after signing in."))
                }
                RolePicker(f.roles, f.errors["roles"]) { vm.onEvent(AdminAccountsEvent.CreateChanged(f.copy(roles = it, errors = f.errors - "roles"))) }
            }
        }

        state.roles?.let { f ->
            Dialog(tr("Roles of {0}", f.user.fullName), onClose = { vm.onEvent(AdminAccountsEvent.Close) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminAccountsEvent.Close) }
                Btn(tr("Save roles"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminAccountsEvent.SaveRoles) }
            }) {
                if (f.user.id == Session.user?.id) AlertBox(tr("This is your own account. Removing Super admin locks you out of this page."), Tone.WARN)
                RolePicker(f.roles, f.error) { vm.onEvent(AdminAccountsEvent.RolesChanged(it)) }
            }
        }
    }
}

/** What each role may do, shown next to its checkbox. */
private fun AdminRole.scope(): String = tr(
    when (this) {
        AdminRole.SUPER_ADMIN -> "Everything, including configuration, categories, admin accounts and the audit log."
        AdminRole.SUPPORT_ADMIN -> "Users, providers, applications, requests, orders, disputes, warranty claims and fraud flags."
        AdminRole.FINANCE_ADMIN -> "Ledger, subscriptions, financial configuration and money outcomes of disputes."
        AdminRole.CONTENT_ADMIN -> "Used-item listings and ratings."
    }
)

@Composable
private fun RolePicker(selected: Set<AdminRole>, error: String?, onChange: (Set<AdminRole>) -> Unit) {
    Div(attrs = { cls("stack-sm"); attr("role", "group"); attr("aria-label", tr("Roles")) }) {
        Span(attrs = { cls("label") }) { Text(tr("Roles")) }
        AdminRole.entries.forEach { role ->
            CheckField(role.label, role in selected, { on -> onChange(if (on) selected + role else selected - role) }, hint = role.scope())
        }
        if (error != null) Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(error) }
    }
}
