package com.wadii.pages.shared.profile

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.data.api.to1dp
import com.wadii.domain.model.auth.Role
import com.wadii.pages.provider.dashboard.ProviderDashboardScreen
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarSize
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.DangerButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InfoRow
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SectionTitle
import com.wadii.ui.Spinner
import com.wadii.utils.Constants.BASE_URL_USER_IMAGES
import kotlinx.browser.document
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.dom.*
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.asList

class ProfileScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<ProfileViewModel>()
        val state by model.state.collectAsState()

        fun pickFile(onFile: (org.w3c.files.File) -> Unit) {
            val input = document.createElement("input") as HTMLInputElement
            input.type = "file"
            input.accept = "image/jpeg,image/png,image/webp,image/gif"
            input.onchange = { input.files?.asList()?.firstOrNull()?.let(onFile); null }
            input.click()
        }

        Div(attrs = { classes("max-w-3xl", "mx-auto", "space-y-6") }) {
            H1(attrs = { classes("text-3xl", "text-heading") }) { Text("Profile") }

            when {
                state.isLoading -> LoadingScreen()
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error ?: "")
            }
            val u = state.user
            val cover = u.backgroundImage?.takeIf { it.isNotBlank() && it != "download.jpeg" }

            Card(classes = "overflow-hidden") {
                Div(attrs = {
                    classes("relative", "h-36", "md:h-44", "bg-surface-secondary")
                    if (cover != null) style {
                        property("background-image", "url('$BASE_URL_USER_IMAGES/$cover')"); property("background-size", "cover"); property("background-position", "center")
                    }
                }) {
                    Button(attrs = {
                        classes(
                            "absolute", "bottom-3", "right-3", "px-3", "min-h-9", "bg-surface", "text-heading", "text-xs", "font-semibold",
                            "rounded-neu-default", "shadow-neu-sm", "hover:shadow-neu-md", "transition-all", "disabled:opacity-60",
                            "inline-flex", "items-center", "gap-1.5", "border", "border-default"
                        )
                        attr("type", "button")
                        style { property("cursor", "pointer") }
                        onClick { pickFile { file -> model.onEvent(ProfileEvent.UploadBackground(file)) } }
                        if (state.uploadingBg) disabled()
                    }) { if (state.uploadingBg) Spinner() else { Icon(Icons.IMAGE, 14); Text("Change cover") } }
                }
                Div(attrs = { classes("px-6", "pb-6") }) {
                    Div(attrs = { classes("flex", "items-end", "justify-between", "gap-4", "-mt-10", "mb-4") }) {
                        Div(attrs = { classes("relative") }) {
                            Avatar(
                                imageUrl = u.image?.takeIf { it.isNotBlank() }?.let { "$BASE_URL_USER_IMAGES/$it" },
                                initials = u.firstName.take(1).uppercase(),
                                size = AvatarSize.XXL,
                                bordered = true
                            )
                            Button(attrs = {
                                classes(
                                    "absolute", "-bottom-1", "-right-1", "bg-brand", "text-on-brand", "rounded-full",
                                    "inline-flex", "items-center", "justify-center", "shadow-neu-sm", "hover:shadow-neu-md",
                                    "transition-all", "disabled:opacity-60", "border-2", "border-surface"
                                )
                                attr("type", "button")
                                attr("aria-label", "Change profile photo")
                                style { property("width", "30px"); property("height", "30px"); property("cursor", "pointer") }
                                onClick { pickFile { file -> model.onEvent(ProfileEvent.UploadAvatar(file)) } }
                                if (state.uploadingAvatar) disabled()
                            }) { if (state.uploadingAvatar) Spinner() else Icon(Icons.CAMERA, 14) }
                        }
                    }
                    Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "flex-wrap") }) {
                        Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                            H2(attrs = { classes("text-2xl", "text-heading") }) { Text("${u.firstName} ${u.lastName}".trim().ifBlank { u.email }) }
                            val roleVariant = when (u.role) {
                                Role.ADMIN.name -> BadgeVariant.Danger
                                Role.PROVIDER.name -> BadgeVariant.Brand
                                else -> BadgeVariant.Success
                            }
                            Badge(when (u.role) { "ADMIN" -> "Admin"; "PROVIDER" -> "Seller"; else -> "Buyer" }, variant = roleVariant, pill = true)
                        }
                        SecondaryButton("Edit profile", icon = Icons.PENCIL) { navigator.push(EditProfileScreen()) }
                    }
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4", "mt-5") }) {
                        InfoRow("Email", u.email, Icons.MAIL)
                        if (u.phone.isNotBlank()) InfoRow("Phone", u.phone, Icons.PHONE)
                        u.city.takeIf { it.name.isNotBlank() }?.let { city ->
                            InfoRow("Area", listOf(city.name, city.province.name, city.province.country.name).filter { it.isNotBlank() }.joinToString(", "), Icons.MAP_PIN)
                        }
                    }
                }
            }

            u.provider?.takeIf { it.id != 0L }?.let { prov ->
                Card(classes = "p-6") {
                    SectionTitle("Your shop", Icons.STORE) {
                        SecondaryButton("Open dashboard", icon = Icons.DASHBOARD) { navigator.replaceAll(ProviderDashboardScreen()) }
                    }
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-3", "gap-4") }) {
                        InfoRow("Shop name", prov.name, Icons.STORE)
                        InfoRow("Rating", if (prov.rate > 0) prov.rate.to1dp() else "No ratings yet", Icons.STAR)
                        InfoRow("Followers", prov.followersCount.toString(), Icons.USERS)
                    }
                }
            }

            if (u.role != Role.ADMIN.name) {
                val isSeller = u.role == Role.PROVIDER.name
                // Roles are not self-service: a buyer applies and an admin approves (provider-requests).
                if (!isSeller) {
                    Card(classes = "p-6 border-brand-subtle") {
                        Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-center", "gap-4") }) {
                            Div(attrs = {
                                classes("inline-flex", "items-center", "justify-center", "rounded-neu-default", "bg-brand-softer", "text-fg-brand", "flex-shrink-0")
                                style { property("width", "48px"); property("height", "48px") }
                            }) { Icon(Icons.STORE, 24) }
                            Div(attrs = { classes("flex-1") }) {
                                H2(attrs = { classes("text-lg", "text-heading") }) { Text("Sell parts and services on WaDii") }
                                P(attrs = { classes("text-sm", "text-body-subtle", "mt-0.5") }) {
                                    Text("Apply once with your shop details and documents. An admin reviews it, then buyer requests start reaching you.")
                                }
                            }
                            PrimaryButton("Become a seller", icon = Icons.ARROW_RIGHT) { navigator.push(RequestProviderScreen()) }
                        }
                    }
                }
            }

            Card(classes = "p-5") {
                Div(attrs = { classes("flex", "items-center", "justify-between", "gap-4") }) {
                    Div {
                        P(attrs = { classes("font-medium", "text-heading") }) { Text("Signed in as ${u.email}") }
                        P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("Sign out on this device.") }
                    }
                    DangerButton("Sign out", icon = Icons.LOGOUT) { AppState.logout() }
                }
            }
        }
    }
}
