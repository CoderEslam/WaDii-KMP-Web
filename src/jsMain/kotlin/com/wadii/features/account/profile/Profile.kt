package com.wadii.features.account.profile

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.UploadFile
import com.wadii.core.formatDate
import com.wadii.core.i18n.AppLanguage
import com.wadii.core.i18n.I18n
import com.wadii.core.network.ApiConfig
import com.wadii.features.marketplace.policies.PlatformPoliciesScreen
import com.wadii.core.network.ErrorCodes
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Role
import com.wadii.core.session.Session
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.account.ProfileUpdate
import com.wadii.features.account.CityPicker
import com.wadii.features.provider.workspace.ProviderHomeScreen
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

data class ProfileState(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val newCityId: Long? = null,
    val changeCity: Boolean = false,
    val saving: Boolean = false,
    val fieldErrors: Map<String, String> = emptyMap(),
    val avatarUpload: UploadStatus = UploadStatus.Idle,
    val backgroundUpload: UploadStatus = UploadStatus.Idle,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val passwordErrors: Map<String, String> = emptyMap(),
    val changingPassword: Boolean = false,
    val confirmLogoutAll: Boolean = false,
    val loggingOutAll: Boolean = false,
    val applyName: String = "",
    val applyDescription: String = "",
    val applyError: String? = null,
    val applying: Boolean = false
)

sealed interface ProfileEvent {
    data class Field(val name: String, val value: String) : ProfileEvent
    data class ToggleCity(val on: Boolean) : ProfileEvent
    data class City(val id: Long?) : ProfileEvent
    data object Save : ProfileEvent
    data class Avatar(val file: UploadFile) : ProfileEvent
    data class Background(val file: UploadFile) : ProfileEvent
    data object ChangePassword : ProfileEvent
    data class AskLogoutAll(val open: Boolean) : ProfileEvent
    data object LogoutAll : ProfileEvent
    data object Apply : ProfileEvent
}

/** The caller's own account only (§3: there is no endpoint taking another user's id). */
class ProfileViewModel(private val account: AccountRepository) : BaseViewModel<ProfileState, ProfileEvent>() {
    override val initialState get() = Session.user.let { u -> ProfileState(firstName = u?.firstName.orEmpty(), lastName = u?.lastName.orEmpty(), phone = u?.phone.orEmpty()) }
    override val state: StateFlow<ProfileState> = _state.asStateFlow()

    init {
        // Refresh from the server: role, status and admin permissions may have changed.
        screenModelScope.launch {
            (account.me() as? RequestState.Success)?.data?.let { u ->
                Session.updateUser(u)
                updateState { it.copy(firstName = u.firstName, lastName = u.lastName, phone = u.phone.orEmpty()) }
            }
        }
    }

    override fun onEvent(event: ProfileEvent) {
        when (event) {
            is ProfileEvent.Field -> updateState {
                when (event.name) {
                    "firstName" -> it.copy(firstName = event.value, fieldErrors = it.fieldErrors - "firstName")
                    "lastName" -> it.copy(lastName = event.value)
                    "phone" -> it.copy(phone = event.value, fieldErrors = it.fieldErrors - "phone")
                    "currentPassword" -> it.copy(currentPassword = event.value, passwordErrors = it.passwordErrors - "currentPassword")
                    "newPassword" -> it.copy(newPassword = event.value, passwordErrors = it.passwordErrors - "newPassword")
                    "confirmPassword" -> it.copy(confirmPassword = event.value, passwordErrors = it.passwordErrors - "confirmPassword")
                    "applyName" -> it.copy(applyName = event.value, applyError = null)
                    "applyDescription" -> it.copy(applyDescription = event.value)
                    else -> it
                }
            }
            is ProfileEvent.ToggleCity -> updateState { it.copy(changeCity = event.on, newCityId = null) }
            is ProfileEvent.City -> updateState { it.copy(newCityId = event.id) }
            ProfileEvent.Save -> save()
            is ProfileEvent.Avatar -> upload(event.file, background = false)
            is ProfileEvent.Background -> upload(event.file, background = true)
            ProfileEvent.ChangePassword -> changePassword()
            is ProfileEvent.AskLogoutAll -> updateState { it.copy(confirmLogoutAll = event.open) }
            ProfileEvent.LogoutAll -> logoutAll()
            ProfileEvent.Apply -> apply()
        }
    }

    private fun save() = screenModelScope.launch {
        val s = _state.value
        val errors = buildMap {
            if (s.firstName.isBlank()) put("firstName", tr("Your first name can't be empty."))
            if (s.phone.isNotBlank() && !Regex("^\\+?[0-9 ]{7,20}$").matches(s.phone.trim())) put("phone", tr("Enter a valid phone number."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(fieldErrors = errors) }; return@launch }
        updateState { it.copy(saving = true) }
        val r = account.updateProfile(ProfileUpdate(s.firstName.trim(), s.lastName.trim(), s.phone.trim(), if (s.changeCity) s.newCityId else null))
        when (r) {
            is RequestState.Success -> {
                Session.updateUser(r.data)
                AppState.toast(tr("Profile saved"))
                updateState { it.copy(saving = false, changeCity = false, newCityId = null) }
            }
            is RequestState.Error -> {
                AppState.toast(r.message, true)
                updateState { it.copy(saving = false, fieldErrors = r.details) }
            }
            else -> {}
        }
    }

    private fun upload(file: UploadFile, background: Boolean) = screenModelScope.launch {
        // §1.8: profile images are jpg/png/webp/gif up to 5 MB; the server re-checks content.
        val tooBig = file.bytes.size > 5 * 1024 * 1024
        val badType = file.type !in setOf("image/jpeg", "image/png", "image/webp", "image/gif")
        val reject = when { badType -> tr("Use a JPG, PNG, WebP or GIF image."); tooBig -> tr("Images can be up to 5 MB."); else -> null }
        fun set(st: UploadStatus) = updateState { if (background) it.copy(backgroundUpload = st) else it.copy(avatarUpload = st) }
        if (reject != null) { set(UploadStatus.Failed(reject)); return@launch }
        set(UploadStatus.Uploading)
        when (val r = if (background) account.uploadBackground(file) else account.uploadImage(file)) {
            is RequestState.Success -> { Session.updateUser(r.data); set(UploadStatus.Done) }
            is RequestState.Error -> set(UploadStatus.Failed(r.message))
            else -> {}
        }
    }

    private fun changePassword() = screenModelScope.launch {
        val s = _state.value
        val errors = buildMap {
            if (s.currentPassword.isBlank()) put("currentPassword", tr("Enter your current password."))
            if (s.newPassword.length !in 8..72) put("newPassword", tr("Use 8 to 72 characters."))
            if (s.confirmPassword != s.newPassword) put("confirmPassword", tr("The passwords don't match."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(passwordErrors = errors) }; return@launch }
        updateState { it.copy(changingPassword = true) }
        when (val r = account.changePassword(s.currentPassword, s.newPassword)) {
            // Every token is revoked, this one included.
            is RequestState.Success -> Session.end(tr("Password changed. Sign in again with your new password."))
            is RequestState.Error -> {
                val wrongCurrent = r.apiCode == ErrorCodes.INVALID_CREDENTIALS
                val message = if (wrongCurrent) tr("The current password is wrong.") else r.message
                updateState { it.copy(changingPassword = false, passwordErrors = r.details.ifEmpty { mapOf("currentPassword" to message) }) }
            }
            else -> {}
        }
    }

    private fun logoutAll() = screenModelScope.launch {
        updateState { it.copy(loggingOutAll = true) }
        when (val r = account.logoutEverywhere()) {
            is RequestState.Success -> Session.end(tr("You were signed out on every device."))
            is RequestState.Error -> { AppState.toast(r.message, true); updateState { it.copy(loggingOutAll = false, confirmLogoutAll = false) } }
            else -> {}
        }
    }

    private fun apply() = screenModelScope.launch {
        val s = _state.value
        if (s.applyName.isBlank()) { updateState { it.copy(applyError = tr("Enter your workshop name.")) }; return@launch }
        updateState { it.copy(applying = true, applyError = null) }
        when (val r = account.applyAsProvider(s.applyName, s.applyDescription)) {
            // The role switched to PROVIDER and the current token was revoked (§5.2).
            is RequestState.Success -> Session.end(tr("Your workshop \"{0}\" was created and is waiting for verification. Sign in again to continue as a provider.", r.data.name))
            is RequestState.Error -> updateState { it.copy(applying = false, applyError = r.message) }
            else -> {}
        }
    }
}

class ProfileScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ProfileViewModel>()
        val s by vm.state.collectAsState()
        val user = Session.user ?: return
        fun set(name: String) = { v: String -> vm.onEvent(ProfileEvent.Field(name, v)) }

        Div(attrs = { classes("space-y-8", "max-w-3xl") }) {
            // ── Identity card ────────────────────────────────────────────────────────────────────
            Card(classes = "overflow-hidden") {
                val bg = ApiConfig.publicFile(user.backgroundImage)
                Div(attrs = {
                    classes("h-32", "md:h-40", "bg-surface-secondary", "relative")
                    if (bg != null) style { property("background-image", "url('$bg')"); property("background-size", "cover"); property("background-position", "center") }
                    else style { property("background-image", "linear-gradient(135deg, var(--brand-soft), var(--surface-secondary))") }
                })
                Div(attrs = { classes("px-5", "pb-5", "-mt-10", "flex", "flex-wrap", "items-end", "gap-4") }) {
                    Div(attrs = { classes("rounded-full", "ring-4", "ring-white") }) {
                        Avatar(imageUrl = ApiConfig.publicFile(user.image), initials = user.initials, size = AvatarSize.XXL)
                    }
                    Div(attrs = { classes("min-w-0", "flex-1", "pt-12") }) {
                        H1(attrs = { classes("text-2xl", "text-heading", "truncate") }) { Text(user.fullName.ifBlank { user.email }) }
                        P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) {
                            Text(listOfNotNull(user.email, user.cityName, user.createdAt?.let { tr("Member since {0}", formatDate(it)) }).joinToString(tr(", ")))
                        }
                    }
                    Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
                        StatusPill(roleLabel(Session.role), Tone.Brand)
                        Session.adminRoles.forEach { StatusPill(adminRoleLabel(it), Tone.Info) }
                    }
                }
            }

            // ── Personal details ─────────────────────────────────────────────────────────────────
            Section {
                SectionTitle(tr("Personal details"), Icons.USER)
                Card(classes = "p-5 space-y-4") {
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
                        InputField(tr("First name"), s.firstName, required = true, error = s.fieldErrors["firstName"], onInput = set("firstName"))
                        InputField(tr("Last name"), s.lastName, onInput = set("lastName"))
                    }
                    InputField(tr("Phone"), s.phone, "+20 100 123 4567", "tel", leadingIcon = Icons.PHONE, error = s.fieldErrors["phone"], onInput = set("phone"))
                    Div {
                        P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-1") }) { Text(tr("City")) }
                        if (!s.changeCity) {
                            Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                                Span(attrs = { classes("text-body") }) { Text(user.cityName ?: tr("Not set")) }
                                GhostButton(tr("Change"), icon = Icons.MAP_PIN) { vm.onEvent(ProfileEvent.ToggleCity(true)) }
                            }
                        } else {
                            CityPicker { vm.onEvent(ProfileEvent.City(it)) }
                            Div(attrs = { classes("mt-2") }) { GhostButton(user.cityName?.let { tr("Keep {0}", it) } ?: tr("Keep current city")) { vm.onEvent(ProfileEvent.ToggleCity(false)) } }
                        }
                    }
                    Div(attrs = { classes("flex", "justify-end") }) {
                        PrimaryButton(tr("Save changes"), loading = s.saving, icon = Icons.CHECK) { vm.onEvent(ProfileEvent.Save) }
                    }
                }
            }

            // ── Pictures ─────────────────────────────────────────────────────────────────────────
            Section {
                SectionTitle(tr("Pictures"), Icons.IMAGE)
                Card(classes = "p-5 space-y-4") {
                    P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("JPG, PNG, WebP or GIF, up to 5 MB. Both pictures are public.")) }
                    FilePickerButton(tr("Change profile photo"), ".jpg,.jpeg,.png,.webp,.gif", s.avatarUpload, Icons.CAMERA) { vm.onEvent(ProfileEvent.Avatar(it)) }
                    FilePickerButton(tr("Change cover image"), ".jpg,.jpeg,.png,.webp,.gif", s.backgroundUpload, Icons.IMAGE) { vm.onEvent(ProfileEvent.Background(it)) }
                }
            }

            Card(classes = "p-5 flex flex-wrap items-center justify-between gap-3") {
                P(attrs = { classes("text-body") }) { Text(tr("The terms that apply when a provider hasn't published their own.")) }
                SecondaryButton(tr("Platform policies"), icon = Icons.FILE) { navigator.push(PlatformPoliciesScreen()) }
            }

            // ── Become a provider (USER only) ────────────────────────────────────────────────────
            if (PermissionManager.can(Permission.APPLY_AS_PROVIDER)) {
                Section {
                    SectionTitle(tr("Run a workshop?"), Icons.WRENCH)
                    Card(classes = "p-5 space-y-4") {
                        P(attrs = { classes("text-sm", "text-body") }) {
                            Text(tr("Turn this account into a provider account. Our team verifies new workshops before they receive orders. You'll be signed out and can sign in again right away."))
                        }
                        InputField(tr("Workshop name"), s.applyName, tr("Fast Motors"), required = true, leadingIcon = Icons.STORE, error = s.applyError, onInput = set("applyName"))
                        TextArea(tr("About the workshop"), s.applyDescription, tr("What you do, since when, what makes you good"), onInput = set("applyDescription"))
                        Div(attrs = { classes("flex", "justify-end") }) {
                            SecondaryButton(tr("Apply as a provider"), loading = s.applying, icon = Icons.STORE) { vm.onEvent(ProfileEvent.Apply) }
                        }
                    }
                }
            }
            if (PermissionManager.can(Permission.MANAGE_PROVIDER_PROFILE)) {
                Card(classes = "p-5 flex flex-wrap items-center justify-between gap-3") {
                    P(attrs = { classes("text-body") }) { Text(tr("Your workshop profile, branches and policies are in the workspace.")) }
                    SecondaryButton(tr("Open workspace"), icon = Icons.ARROW_RIGHT) { navigator.push(ProviderHomeScreen()) }
                }
            }

            // ── Language ─────────────────────────────────────────────────────────────────────────
            Section {
                SectionTitle(tr("Language"), Icons.LANGUAGES)
                Card(classes = "p-5 flex flex-wrap items-center justify-between gap-3") {
                    P(attrs = { classes("text-sm", "text-body") }) { Text(tr("Choose the language of the app. Names and messages from other people stay as they wrote them.")) }
                    Div(attrs = { classes("flex", "gap-2"); attr("role", "group"); attr("aria-label", tr("Language")) }) {
                        AppLanguage.entries.forEach { lang ->
                            Span(attrs = { attr("lang", lang.code) }) {
                                Chip(lang.nativeName, active = I18n.language == lang) { I18n.select(lang) }
                            }
                        }
                    }
                }
            }

            // ── Security ─────────────────────────────────────────────────────────────────────────
            Section {
                SectionTitle(tr("Password and sessions"), Icons.SHIELD)
                Card(classes = "p-5 space-y-4") {
                    InputField(tr("Current password"), s.currentPassword, type = "password", leadingIcon = Icons.LOCK, error = s.passwordErrors["currentPassword"], onInput = set("currentPassword"))
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
                        InputField(tr("New password"), s.newPassword, tr("8 to 72 characters"), "password", error = s.passwordErrors["newPassword"], onInput = set("newPassword"))
                        InputField(tr("Repeat new password"), s.confirmPassword, type = "password", error = s.passwordErrors["confirmPassword"], onInput = set("confirmPassword"))
                    }
                    P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Changing your password signs you out on every device.")) }
                    Div(attrs = { classes("flex", "flex-wrap", "justify-between", "gap-2") }) {
                        GhostButton(tr("Sign out everywhere"), icon = Icons.LOGOUT) { vm.onEvent(ProfileEvent.AskLogoutAll(true)) }
                        SecondaryButton(tr("Change password"), loading = s.changingPassword, icon = Icons.KEY) { vm.onEvent(ProfileEvent.ChangePassword) }
                    }
                }
            }
        }

        ConfirmDialog(
            open = s.confirmLogoutAll,
            title = tr("Sign out everywhere?"),
            body = tr("Every device signed in to this account, this one included, will need to sign in again. Push notifications stop until you sign in."),
            confirmLabel = tr("Sign out everywhere"),
            danger = true,
            busy = s.loggingOutAll,
            onConfirm = { vm.onEvent(ProfileEvent.LogoutAll) },
            onDismiss = { vm.onEvent(ProfileEvent.AskLogoutAll(false)) }
        )
    }
}

fun roleLabel(role: Role): String = when (role) {
    Role.USER -> tr("Customer")
    Role.PROVIDER -> tr("Provider")
    Role.ADMIN -> tr("Admin")
    Role.UNKNOWN -> tr("Account")
}

fun adminRoleLabel(r: AdminRole): String = when (r) {
    AdminRole.SUPER_ADMIN -> tr("Super admin")
    AdminRole.SUPPORT_ADMIN -> tr("Support")
    AdminRole.CONTENT_ADMIN -> tr("Content")
    AdminRole.FINANCE_ADMIN -> tr("Finance")
}
