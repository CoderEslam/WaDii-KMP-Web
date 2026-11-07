package com.wadii.pages.admin.provider

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.DangerButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.utils.Constants.BASE_URL_USER_IMAGES
import org.jetbrains.compose.web.dom.*
import com.wadii.ui.Icons
import com.wadii.ui.Icon

class AllProvidersScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<AllProvidersViewModel>()
        val state by model.state.collectAsState()

        Div(attrs = { classes("space-y-6") }) {
            Div(attrs = { classes("flex", "items-center", "justify-between") }) {
                H1(attrs = {
                    classes(
                        "text-2xl",
                        "font-semibold",
                        "text-heading"
                    )
                }) { Text("Providers") }
                PrimaryButton("+ Add Provider") { navigator.push(AddProviderScreen()) }
            }

            when {
                state.isLoading -> LoadingScreen()
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)

                else -> {
                    val providers = state.providers
                    if (providers.isEmpty()) {
                        EmptyState(Icons.STORE, "No providers found.")
                    } else {
                        Div(attrs = { classes("space-y-4") }) {
                            providers.forEach { provider ->
                                Card(classes = "p-6") {
                                    Div(attrs = {
                                        classes(
                                            "flex",
                                            "flex-col",
                                            "sm:flex-row",
                                            "items-start",
                                            "justify-between",
                                            "gap-4"
                                        )
                                    }) {
                                        Div(attrs = {
                                            classes(
                                                "flex",
                                                "items-start",
                                                "gap-4",
                                                "min-w-0"
                                            )
                                        }) {
                                            val img = provider.user.image
                                            if (img != null) {
                                                Img(
                                                    src = "$BASE_URL_USER_IMAGES/$img",
                                                    attrs = {
                                                        classes(
                                                            "w-12",
                                                            "h-12",
                                                            "rounded-full",
                                                            "object-cover",
                                                            "border",
                                                            "border-default",
                                                            "shrink-0"
                                                        )
                                                    }
                                                )
                                            } else {
                                                Div(attrs = {
                                                    classes(
                                                        "w-12",
                                                        "h-12",
                                                        "rounded-full",
                                                        "bg-brand-softer",
                                                        "flex",
                                                        "items-center",
                                                        "justify-center",
                                                        "text-fg-brand-strong",
                                                        "font-semibold",
                                                        "shrink-0"
                                                    )
                                                }) { Text(provider.name.take(1).uppercase()) }
                                            }
                                            Div(attrs = { classes("space-y-1", "min-w-0") }) {
                                                H3(attrs = {
                                                    classes(
                                                        "font-semibold",
                                                        "text-heading",
                                                        "text-lg"
                                                    )
                                                }) { Text(provider.name) }
                                                P(attrs = {
                                                    classes("text-sm", "text-body-subtle", "inline-flex", "items-center", "gap-1")
                                                }) { Icon(Icons.PHONE, 14); Text(" ${provider.user.phone}") }
                                                if (provider.user.email.isNotBlank()) {
                                                    P(attrs = {
                                                        classes(
                                                            "text-sm",
                                                            "text-body-subtle",
                                                            "break-words"
                                                        )
                                                    }) { Icon(Icons.MAIL, 14); Text(" ${provider.user.email}") }
                                                }
                                                provider.branches.takeIf { it.isNotEmpty() }
                                                    ?.let { branches ->
                                                        branches.forEach { branch ->
                                                            P(attrs = {
                                                                classes(
                                                                    "text-sm",
                                                                    "text-body-subtle",
                                                                    "break-words"
                                                                )
                                                            }) { Icon(Icons.MAP_PIN, 14); Text(" ${branch.name} · ${branch.address}") }
                                                        }
                                                    }
                                                provider.services.takeIf { it.isNotEmpty() }
                                                    ?.let { svcs ->
                                                        Div(attrs = {
                                                            classes(
                                                                "flex",
                                                                "flex-wrap",
                                                                "gap-1",
                                                                "mt-2"
                                                            )
                                                        }) {
                                                            svcs.forEach { s ->
                                                                Span(attrs = {
                                                                    classes(
                                                                        "px-2",
                                                                        "py-0.5",
                                                                        "bg-warning-soft",
                                                                        "text-fg-warning",
                                                                        "text-xs",
                                                                        "rounded-full"
                                                                    )
                                                                }) { Text(s.name) }
                                                            }
                                                        }
                                                    }
                                                provider.links.takeIf { it.isNotEmpty() }
                                                    ?.let { links ->
                                                        Div(attrs = {
                                                            classes(
                                                                "space-y-1",
                                                                "mt-1"
                                                            )
                                                        }) {
                                                            links.forEach { link ->
                                                                A(
                                                                    href = link.link,
                                                                    attrs = {
                                                                        classes(
                                                                            "text-sm",
                                                                            "text-fg-warning",
                                                                            "hover:underline",
                                                                            "block",
                                                                            "break-words"
                                                                        )
                                                                        attr("target", "_blank")
                                                                        attr(
                                                                            "rel",
                                                                            "noopener noreferrer"
                                                                        )
                                                                    }
                                                                ) { Icon(Icons.LINK, 14); Text(" ${link.link}") }
                                                            }
                                                        }
                                                    }
                                            }
                                        }
                                        Div(attrs = {
                                            classes(
                                                "flex",
                                                "flex-row",
                                                "sm:flex-col",
                                                "items-center",
                                                "sm:items-end",
                                                "justify-between",
                                                "sm:justify-start",
                                                "gap-1",
                                                "w-full",
                                                "sm:w-auto",
                                                "shrink-0"
                                            )
                                        }) {
                                            Div(attrs = {
                                                classes(
                                                    "flex",
                                                    "sm:flex-col",
                                                    "items-center",
                                                    "sm:items-end",
                                                    "gap-2",
                                                    "sm:gap-1"
                                                )
                                            }) {
                                                Span(attrs = {
                                                    classes(
                                                        "text-sm",
                                                        "font-semibold",
                                                        "text-heading"
                                                    )
                                                }) { Icon(Icons.STAR, 14); Text(" ${provider.rate}") }
                                                Span(attrs = {
                                                    classes(
                                                        "text-xs",
                                                        "text-body-subtle"
                                                    )
                                                }) { Text("${provider.followersCount} followers") }
                                            }
                                            GhostButton("Edit", icon = Icons.PENCIL) {
                                                navigator.push(EditProviderScreen(provider))
                                            }
                                            val busy = state.busyProviderId == provider.id
                                            if (provider.active) {
                                                DangerButton("Suspend", disabled = busy) { model.onEvent(AllProvidersEvent.SetActive(provider.id, false)) }
                                            } else {
                                                Badge("Suspended", variant = BadgeVariant.Danger, pill = true)
                                                SecondaryButton("Reactivate", disabled = busy) { model.onEvent(AllProvidersEvent.SetActive(provider.id, true)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
