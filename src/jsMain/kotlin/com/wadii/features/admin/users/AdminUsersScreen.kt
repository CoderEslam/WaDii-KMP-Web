package com.wadii.features.admin.users

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import com.wadii.core.network.ApiConfig
import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Role
import com.wadii.core.session.Session
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.NewAdmin
import com.wadii.domain.admin.adminRoleOrder
import com.wadii.domain.admin.grants
import com.wadii.domain.admin.label
import com.wadii.domain.admin.tone
import com.wadii.features.admin.common.Fact
import com.wadii.features.admin.common.NoAccess
import com.wadii.features.admin.common.Note
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

/** Accounts (§22): search by role / name / email, open an account, change its status; super admins manage admins. */
class AdminUsersScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.MANAGE_USERS)) {
            PageHeader(tr("Users"))
            NoAccess(tr("accounts"), tr("Support and super admins"))
            return
        }
        val vm = koinScreenModel<AdminUsersViewModel>()
        val state by vm.state.collectAsState()
        val canManageAdmins = PermissionManager.can(Permission.MANAGE_ADMINS)

        PageHeader(
            tr("Users"),
            subtitle = tr("Find any account, check its status and suspend, ban or reactivate it."),
            actionLabel = if (canManageAdmins) tr("New admin") else null,
            actionIcon = Icons.USER_PLUS,
            onAction = if (canManageAdmins) ({ vm.onEvent(AdminUsersEvent.ShowDialog(UsersDialog.NewAdmin)) }) else null
        )

        Reveal(classes = "space-y-5") {
            Div(attrs = { classes("flex", "flex-col", "md:flex-row", "md:items-end", "gap-3") }) {
                Div(attrs = { classes("flex-1", "md:max-w-md") }) {
                    InputField(tr("Search"), state.query, placeholder = tr("Name or email"), leadingIcon = Icons.SEARCH) {
                        vm.onEvent(AdminUsersEvent.SetQuery(it))
                    }
                }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    Chip(tr("All"), state.role == null) { vm.onEvent(AdminUsersEvent.SetRole(null)) }
                    listOf(Role.USER to tr("Customers"), Role.PROVIDER to tr("Providers"), Role.ADMIN to tr("Admins")).forEach { (r, l) ->
                        Chip(l, state.role == r) { vm.onEvent(AdminUsersEvent.SetRole(r)) }
                    }
                }
            }
            Div {
                if (state.users.loadedOnce) P(attrs = { classes("text-sm", "text-body-subtle", "mb-3") }) {
                    Text(trCount(state.users.totalItems, "{0} account", "{0} accounts"))
                }
                PagedList(
                    paged = state.users,
                    emptyIcon = Icons.USERS,
                    emptyTitle = tr("No accounts match"),
                    emptyHint = if (state.query.isNotBlank()) tr("Try part of the name or the email address.") else tr("Accounts appear here as people sign up."),
                    onRetry = { vm.onEvent(AdminUsersEvent.Retry) },
                    onLoadMore = { vm.onEvent(AdminUsersEvent.LoadMore) },
                    containerClasses = "space-y-2",
                    key = { it.id }
                ) { u -> UserRow(u) { vm.onEvent(AdminUsersEvent.Open(u.id)) } }
            }
        }

        // One overlay at a time: a dialog replaces the detail while it is open.
        when (val d = state.dialog) {
            is UsersDialog.Status -> StatusDialog(d, state) { vm.onEvent(it) }
            is UsersDialog.Roles -> RolesDialog(d.user, state) { vm.onEvent(it) }
            UsersDialog.NewAdmin -> NewAdminDialog(state) { vm.onEvent(it) }
            null -> state.detail?.let { detail ->
                Modal(open = true, title = tr("Account"), onDismiss = { vm.onEvent(AdminUsersEvent.CloseDetail) }) {
                    StateView(detail, skeleton = { LoadingSkeletons(2, "h-20") }) { u -> AccountDetail(u, canManageAdmins) { vm.onEvent(it) } }
                }
            }
        }
    }
}

@Composable
private fun UserRow(u: AdminUser, onOpen: () -> Unit) {
    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-3", "md:p-4", "flex", "items-center", "gap-3", "cursor-pointer", "hover:shadow-neu-md", "transition-all")
        attr("role", "button"); attr("tabindex", "0"); attr("aria-label", tr("Open {0}", u.fullName))
        onClick { onOpen() }
        onKeyDown { if (it.key == "Enter" || it.key == " ") { it.preventDefault(); onOpen() } }
    }) {
        Avatar(ApiConfig.publicFile(u.image), u.initials, AvatarSize.LG)
        Div(attrs = { classes("min-w-0", "flex-1") }) {
            P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(u.fullName) }
            P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) { Text(u.email) }
            Div(attrs = { classes("flex", "flex-wrap", "gap-1.5", "mt-1.5", "md:hidden") }) { RoleAndStatus(u) }
        }
        Div(attrs = { classes("hidden", "md:flex", "flex-wrap", "justify-end", "gap-1.5", "max-w-[50%]") }) { RoleAndStatus(u) }
        Span(attrs = { classes("text-xs", "text-body-subtle", "whitespace-nowrap", "hidden", "lg:block", "w-24", "text-end") }) {
            Text(u.createdAt?.let { tr("Joined {0}", formatDate(it)) } ?: "")
        }
        Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
    }
}

@Composable
private fun RoleAndStatus(u: AdminUser) {
    StatusPill(u.role.label, u.role.tone)
    adminRoleOrder.filter { it in u.adminRoles }.forEach { Badge(it.label, BadgeVariant.Alternative, pill = true) }
    if (u.status != AccountStatus.ACTIVE) StatusPill(u.status.label, u.status.tone)
}

@Composable
private fun AccountDetail(u: AdminUser, canManageAdmins: Boolean, onEvent: (AdminUsersEvent) -> Unit) {
    val me = Session.user?.id
    Div(attrs = { classes("flex", "items-center", "gap-3") }) {
        Avatar(ApiConfig.publicFile(u.image), u.initials, AvatarSize.XL)
        Div(attrs = { classes("min-w-0") }) {
            P(attrs = { classes("font-display", "text-xl", "font-semibold", "text-heading", "truncate") }) { Text(u.fullName) }
            P(attrs = { classes("text-sm", "text-body-subtle", "break-all") }) { Text(u.email) }
        }
    }
    Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
        StatusPill(u.role.label, u.role.tone)
        StatusPill(u.status.label, u.status.tone)
    }
    Div(attrs = { classes("grid", "grid-cols-2", "gap-4") }) {
        Fact(tr("Account id"), "#${u.id}")
        Fact(tr("Joined"), u.createdAt?.let { formatDate(it) } ?: tr("Unknown"))
        Fact(tr("Phone"), u.phone?.takeIf { it.isNotBlank() } ?: tr("Not given"))
        Fact(tr("City"), u.cityName?.takeIf { it.isNotBlank() } ?: tr("Not given"))
    }
    if (u.isAdmin) {
        Div {
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(tr("Admin permissions")) }
            Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
                adminRoleOrder.filter { it in u.adminRoles }.forEach { Badge(it.label, BadgeVariant.Brand, pill = true) }
                if (u.adminRoles.isEmpty()) Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("None")) }
            }
            if (canManageAdmins) Div(attrs = { classes("mt-3") }) {
                SecondaryButton(tr("Change permissions"), icon = Icons.SHIELD) { onEvent(AdminUsersEvent.ShowDialog(UsersDialog.Roles(u))) }
            }
        }
    }
    Div(attrs = { classes("border-t", "border-default", "pt-4", "space-y-3") }) {
        P(attrs = { classes("text-sm", "font-medium", "text-heading") }) { Text(tr("Account status")) }
        when {
            u.id == me -> Note(tr("You can't change your own account status."))
            u.isAdmin && !canManageAdmins -> Note(tr("Only a super admin can change an admin account."))
            else -> Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                if (u.status != AccountStatus.ACTIVE) SuccessButton(tr("Reactivate"), icon = Icons.CHECK_CIRCLE) {
                    onEvent(AdminUsersEvent.ShowDialog(UsersDialog.Status(u, AccountStatus.ACTIVE)))
                }
                if (u.status != AccountStatus.SUSPENDED) SecondaryButton(tr("Suspend"), icon = Icons.PAUSE) {
                    onEvent(AdminUsersEvent.ShowDialog(UsersDialog.Status(u, AccountStatus.SUSPENDED)))
                }
                if (u.status != AccountStatus.BANNED) DangerButton(tr("Ban"), icon = Icons.X_CIRCLE) {
                    onEvent(AdminUsersEvent.ShowDialog(UsersDialog.Status(u, AccountStatus.BANNED)))
                }
            }
        }
    }
}

@Composable
private fun StatusDialog(d: UsersDialog.Status, state: AdminUsersState, onEvent: (AdminUsersEvent) -> Unit) {
    var reason by remember(d) { mutableStateOf("") }
    val (title, body, cta) = when (d.status) {
        AccountStatus.ACTIVE -> Triple(tr("Reactivate {0}?", d.user.fullName), tr("They can sign in and use WaDii again."), tr("Reactivate"))
        AccountStatus.SUSPENDED -> Triple(tr("Suspend {0}?", d.user.fullName), tr("They are signed out everywhere and can't sign in until reactivated."), tr("Suspend account"))
        else -> Triple(tr("Ban {0}?", d.user.fullName), tr("They are signed out everywhere and can't sign in. Use this for serious or repeated abuse."), tr("Ban account"))
    }
    val extraNote = if (d.user.role == Role.PROVIDER && d.status != AccountStatus.ACTIVE)
        " " + tr("This blocks the person's sign-in only; manage their provider profile from Providers.") else ""
    ConfirmDialog(
        open = true,
        title = title,
        body = body + extraNote,
        confirmLabel = cta,
        danger = d.status != AccountStatus.ACTIVE,
        busy = state.busy,
        onConfirm = { onEvent(AdminUsersEvent.ChangeStatus(reason)) },
        onDismiss = { onEvent(AdminUsersEvent.CloseDialog) }
    ) {
        Div(attrs = { classes("space-y-3") }) {
            TextArea(tr("Reason (optional)"), reason, placeholder = tr("Recorded in the audit log"), rows = 3, error = state.errors["reason"]) { reason = it }
            state.failure?.let { Alert(AlertVariant.Danger, it) }
        }
    }
}

@Composable
private fun RoleCheckboxes(selected: Set<AdminRole>, locked: Set<AdminRole>, error: String?, onChange: (Set<AdminRole>) -> Unit) {
    Div(attrs = { classes("space-y-3") }) {
        adminRoleOrder.forEach { r ->
            Div {
                Checkbox("role-${r.name}", r.label, r in selected, { on -> onChange(if (on) selected + r else selected - r) }, disabled = r in locked)
                P(attrs = { classes("text-xs", "text-body-subtle", "ms-7") }) { Text(r.grants) }
            }
        }
        if (selected.contains(AdminRole.SUPER_ADMIN) && selected.size > 1) {
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Super admin already includes the other permissions.")) }
        }
        if (error != null) P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(error) }
    }
}

@Composable
private fun RolesDialog(u: AdminUser, state: AdminUsersState, onEvent: (AdminUsersEvent) -> Unit) {
    var roles by remember(u) { mutableStateOf(u.adminRoles) }
    val self = u.id == Session.user?.id
    // A super admin can't drop their own SUPER_ADMIN (the server answers 409); lock the box instead.
    val locked = if (self && AdminRole.SUPER_ADMIN in u.adminRoles) setOf(AdminRole.SUPER_ADMIN) else emptySet()
    ConfirmDialog(
        open = true,
        title = tr("Permissions of {0}", u.fullName),
        body = if (self) tr("Saving signs you out everywhere, so the new permissions apply on the next sign-in.")
            else tr("Saving signs them out everywhere, so the new permissions apply on the next sign-in."),
        confirmLabel = tr("Save permissions"),
        busy = state.busy,
        onConfirm = { onEvent(AdminUsersEvent.SaveRoles(roles)) },
        onDismiss = { onEvent(AdminUsersEvent.CloseDialog) }
    ) {
        Div(attrs = { classes("space-y-3") }) {
            RoleCheckboxes(roles, locked, state.errors["adminRoles"]) { roles = it }
            if (locked.isNotEmpty()) Note(tr("You can't remove your own super admin permission."))
            state.failure?.let { Alert(AlertVariant.Danger, it) }
        }
    }
}

@Composable
private fun NewAdminDialog(state: AdminUsersState, onEvent: (AdminUsersEvent) -> Unit) {
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var roles by remember { mutableStateOf(setOf<AdminRole>()) }
    Modal(
        open = true,
        title = tr("New admin account"),
        variant = ModalVariant.Form,
        onDismiss = { onEvent(AdminUsersEvent.CloseDialog) },
        footer = {
            SecondaryButton(tr("Cancel"), disabled = state.busy) { onEvent(AdminUsersEvent.CloseDialog) }
            PrimaryButton(tr("Create admin"), loading = state.busy) {
                onEvent(AdminUsersEvent.CreateAdmin(NewAdmin(first, last.ifBlank { null }, email, password, roles)))
            }
        }
    ) {
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
            InputField(tr("First name"), first, required = true, error = state.errors["firstName"]) { first = it }
            InputField(tr("Last name"), last, error = state.errors["lastName"]) { last = it }
        }
        InputField(tr("Email"), email, type = "email", required = true, error = state.errors["email"]) { email = it }
        InputField(tr("Temporary password"), password, type = "password", required = true, error = state.errors["password"],
            hint = tr("12 to 72 characters. Share it privately; they can change it after signing in.")) { password = it }
        Div {
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(tr("Permissions")) }
            RoleCheckboxes(roles, emptySet(), state.errors["adminRoles"]) { roles = it }
        }
        state.failure?.let { Alert(AlertVariant.Danger, it) }
    }
}
