package com.wadii.pages.admin.ads

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.DangerButton
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Modal
import com.wadii.ui.ModalVariant
import com.wadii.ui.PageHeader
import com.wadii.ui.SecondaryButton
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

private enum class AdFilter(val label: String, val status: String?) {
    All("All", null), Active("Live", "ACTIVE"), Inactive("Paused", "INACTIVE"), Expired("Expired", "EXPIRED")
}

/**
 * Admin list of every advertisement, whatever its status. `/advertisements/show-all` only returns live ads, so this
 * screen reads `/by-status/{status}` for ACTIVE, INACTIVE and EXPIRED and merges them (see AdsScreenModel).
 */
class AdsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<AdsScreenModel> { parametersOf(null) }
        val state by model.state.collectAsState()
        var filter by remember { mutableStateOf(AdFilter.All) }
        var deleting by remember { mutableStateOf<Long?>(null) }

        Div(attrs = { classes("space-y-6") }) {
            PageHeader(
                "Advertisements", "New ad", actionIcon = Icons.PLUS,
                subtitle = "Banners on the home screen. A nightly job sets ads live or expired by their dates; paused ads stay paused."
            ) { navigator.push(CreateAdScreen()) }

            when {
                state.isLoading && state.ads.isEmpty() -> LoadingSkeletons(4, "h-24")
                state.error.isNotBlank() && state.ads.isEmpty() -> Alert(variant = AlertVariant.Danger, body = state.error)
                state.ads.isEmpty() -> EmptyState(Icons.MEGAPHONE, "No advertisements yet", "Create one with a date range and a priority. Higher priority shows first.", actionLabel = "Create an ad") {
                    navigator.push(CreateAdScreen())
                }
                else -> {
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                        AdFilter.entries.forEach { f ->
                            Chip(f.label, active = f == filter, count = if (f.status == null) state.ads.size else state.ads.count { it.status == f.status }) { filter = f }
                        }
                    }
                    val visible = state.ads
                        .filter { filter.status == null || it.status == filter.status }
                        .sortedWith(compareByDescending<com.wadii.domain.model.ads.Ads> { it.status == "ACTIVE" }.thenByDescending { it.priority })
                    if (visible.isEmpty()) {
                        EmptyState(Icons.FILTER, "No ads in this view", "Pick another filter.")
                    } else {
                        Div(attrs = { classes("space-y-3", "stagger") }) {
                            visible.forEach { ad ->
                                Card(classes = "p-4 md:p-5") {
                                    Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-center", "gap-4") }) {
                                        if (ad.imageUrl.isNotBlank()) {
                                            Img(src = ad.imageUrl, alt = "", attrs = { classes("w-full", "sm:w-24", "h-32", "sm:h-16", "rounded-neu-default", "object-cover", "flex-shrink-0", "bg-surface-secondary") })
                                        } else {
                                            Div(attrs = { classes("hidden", "sm:inline-flex", "w-24", "h-16", "rounded-neu-default", "bg-surface-secondary", "items-center", "justify-center", "text-body-subtle", "flex-shrink-0") }) { Icon(Icons.IMAGE, 20) }
                                        }
                                        Div(attrs = { classes("flex-1", "min-w-0") }) {
                                            Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                                                P(attrs = { classes("font-semibold", "text-heading") }) { Text(ad.title) }
                                                when (ad.status) {
                                                    "ACTIVE" -> Badge("Live", variant = BadgeVariant.Success, pill = true)
                                                    "INACTIVE" -> Badge("Paused", variant = BadgeVariant.Warning, pill = true)
                                                    "EXPIRED" -> Badge("Expired", variant = BadgeVariant.Gray, pill = true)
                                                    else -> Badge(ad.status, variant = BadgeVariant.Gray, pill = true)
                                                }
                                                if (ad.priority > 0) Badge("Priority ${ad.priority}", variant = BadgeVariant.Alternative, pill = true)
                                            }
                                            P(attrs = { classes("text-sm", "text-body-subtle", "truncate", "mt-0.5") }) { Text(ad.advertiserName.ifBlank { "No advertiser name" }) }
                                            Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-x-4", "gap-y-1", "text-xs", "text-body-subtle", "mt-1.5") }) {
                                                Span(attrs = { classes("inline-flex", "items-center", "gap-1", "tnum") }) { Icon(Icons.EYE, 12); Text("${ad.impressions} views") }
                                                Span(attrs = { classes("inline-flex", "items-center", "gap-1", "tnum") }) { Icon(Icons.CLICK, 12); Text("${ad.clicks} clicks") }
                                                Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text("${ad.startDate.take(10)} to ${ad.endDate.take(10)}") }
                                            }
                                        }
                                        Div(attrs = { classes("flex", "gap-1", "flex-shrink-0") }) {
                                            if (ad.status == "ACTIVE") IconButton(Icons.PAUSE, "Pause ad") { model.onEvent(AdsEvent.SetStatus(ad.id, "INACTIVE")) }
                                            else IconButton(Icons.PLAY, "Set ad live") { model.onEvent(AdsEvent.SetStatus(ad.id, "ACTIVE")) }
                                            IconButton(Icons.PENCIL, "Edit ad") { navigator.push(CreateAdScreen(ad)) }
                                            IconButton(Icons.TRASH, "Delete ad", danger = true) { deleting = ad.id }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Modal(
            open = deleting != null,
            title = "Delete this ad?",
            onDismiss = { deleting = null },
            variant = ModalVariant.Form,
            footer = {
                SecondaryButton("Keep it") { deleting = null }
                DangerButton("Delete", icon = Icons.TRASH, onClick = { deleting?.let { model.onEvent(AdsEvent.Delete(it)) }; deleting = null })
            }
        ) {
            P(attrs = { classes("text-sm", "text-body") }) { Text("Its impressions and clicks are lost. Pause it instead if you may want it back.") }
        }
    }
}
