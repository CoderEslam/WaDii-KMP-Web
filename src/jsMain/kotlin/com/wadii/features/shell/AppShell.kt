package com.wadii.features.shell

import org.jetbrains.compose.web.attributes.disabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.core.session.AppMode
import com.wadii.core.session.AppModeState
import com.wadii.core.session.Session
import com.wadii.core.session.ThemePreference
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.Plate
import com.wadii.ui.Sheet
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Header
import org.jetbrains.compose.web.dom.Main
import org.jetbrains.compose.web.dom.Nav
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Navigates to a top-level destination: replaces the stack and marks it current. */
fun Navigator.goTo(item: NavItem) {
    ShellState.currentKey = item.key
    replaceAll(item.screen())
}

/** Switches mode and lands on that mode's home. */
fun Navigator.switchMode(mode: AppMode) {
    AppModeState.select(mode)
    ShellState.currentKey = homeKeyFor(mode)
    replaceAll(homeScreenFor(mode))
}

/**
 * The signed-in frame (docs/DESIGN.md §5): mode band, inline-start rail on desktop, top bar + bottom tabs on phones.
 * Admin pages get the full width; everything else is capped at 1120px.
 */
@Composable
fun AppShell(content: @Composable () -> Unit) {
    val navigator = LocalNavigator.currentOrThrow
    val mode = AppModeState.mode
    val items = destinationsFor(mode)
    val current = ShellState.currentKey ?: homeKeyFor(mode)
    var moreOpen by remember { mutableStateOf(false) }
    var modeOpen by remember { mutableStateOf(false) }
    val user = Session.user

    Div(attrs = { cls("band") })
    Div(attrs = { cls("shell") }) {
        // Desktop rail
        Nav(attrs = { cls("rail"); attr("aria-label", tr("Main")) }) {
            Div(attrs = { cls("brand") }) { Text("WaDii") }
            ModeBadge(mode) { modeOpen = true }
            var lastGroup: String? = null
            items.forEach { item ->
                if (item.group != null && item.group != lastGroup) Div(attrs = { cls("rail-group") }) { Text(item.group) }
                lastGroup = item.group
                Button(attrs = {
                    cls("rail-link"); attr("type", "button")
                    if (item.key == current) attr("aria-current", "page")
                    onClick { navigator.goTo(item) }
                }) {
                    Icon(item.icon, 18); Span { Text(item.label) }
                    val n = item.badge()
                    if (n > 0) Span(attrs = { cls("count"); attr("aria-label", tr("{0} unread", n)) }) { Text(if (n > 99) "99+" else n.toString()) }
                }
            }
            Div(attrs = { cls("rail-foot") }) {
                Span(attrs = { cls("small", "strong") }) { Text(user?.fullName ?: "") }
                Button(attrs = { cls("rail-link"); attr("type", "button"); onClick { I18n.toggle() } }) {
                    Icon(Icons.LANGUAGES, 18); Span { Text(if (I18n.isRtl) "English" else "العربية") }
                }
                ThemeButton("rail-link")
            }
        }

        Div(attrs = { style { property("min-width", "0") } }) {
            // Phone top bar
            Header(attrs = { cls("topbar", "hide-desktop") }) {
                Span(attrs = { cls("brand") }) { Text("WaDii") }
                ModeBadge(mode) { modeOpen = true }
                Div(attrs = { cls("end", "row-tight") }) {
                    IconButton(Icons.BELL, tr("Notifications"), com.wadii.state.AppState.unreadNotifications) {
                        items.firstOrNull { it.key == "notifications" }?.let { navigator.goTo(it) }
                    }
                }
            }
            Main(attrs = { cls("main", if (mode == AppMode.ADMIN) "wide" else null); attr("id", "main") }) { content() }
        }
    }

    // Phone bottom tabs: up to 4 destinations + More
    val tabs = items.filter { it.tab }.take(4)
    Nav(attrs = { cls("tabbar"); attr("aria-label", tr("Main")) }) {
        tabs.forEach { item ->
            Button(attrs = { cls("tab"); attr("type", "button"); if (item.key == current) attr("aria-current", "page"); onClick { navigator.goTo(item) } }) {
                Icon(item.icon, 22); Span { Text(item.label) }
                val n = item.badge()
                if (n > 0) Span(attrs = { cls("badge-dot"); attr("aria-hidden", "true") }) { Text(if (n > 99) "99+" else n.toString()) }
            }
        }
        Button(attrs = { cls("tab"); attr("type", "button"); attr("aria-haspopup", "dialog"); onClick { moreOpen = true } }) {
            Icon(Icons.MENU, 22); Span { Text(tr("More")) }
        }
    }

    if (moreOpen) Dialog(tr("Menu"), onClose = { moreOpen = false }) {
        Div(attrs = { cls("stack-sm") }) {
            items.filter { it !in tabs }.forEach { item ->
                Button(attrs = { cls("mode-opt"); attr("type", "button"); onClick { moreOpen = false; navigator.goTo(item) } }) {
                    Icon(item.icon, 20); Span(attrs = { cls("grow") }) { Text(item.label) }
                    val n = item.badge()
                    if (n > 0) Span(attrs = { cls("tag", "tag-bad") }) { Text(n.toString()) }
                }
            }
            Button(attrs = { cls("mode-opt"); attr("type", "button"); onClick { I18n.toggle() } }) {
                Icon(Icons.LANGUAGES, 20); Span { Text(if (I18n.isRtl) "English" else "العربية") }
            }
            ThemeButton("mode-opt")
        }
    }

    if (modeOpen) Dialog(tr("Switch mode"), onClose = { modeOpen = false }) {
        ModeSwitcher { picked -> modeOpen = false; navigator.switchMode(picked) }
    }
}

@Composable
private fun ThemeButton(buttonClass: String) {
    Button(attrs = { cls(buttonClass); attr("type", "button"); onClick { ThemePreference.toggle() } }) {
        Text(tr(if (ThemePreference.isDark) "Light mode" else "Dark mode"))
    }
}

/** The header plate showing the current mode; opens the mode switcher. */
@Composable
private fun ModeBadge(mode: AppMode, onClick: () -> Unit) {
    Button(attrs = {
        cls("plate-button"); attr("type", "button"); attr("aria-label", tr("Mode: {0}. Switch mode", mode.label))
        onClick { onClick() }
    }) { Plate(mode.label, mode) }
}

/**
 * Lists every mode with a one-line explanation. Modes the account can't use yet are shown disabled with the reason
 * (e.g. provider application under review), so the user learns how to get them.
 */
@Composable
fun ModeSwitcher(onPick: (AppMode) -> Unit) {
    val user = Session.user
    val available = AppModeState.available(user)
    val provider = user?.capabilities?.provider
    Div(attrs = { cls("modes") }) {
        AppMode.entries.forEach { mode ->
            if (mode == AppMode.ADMIN && user?.admin != true) return@forEach
            // Staff accounts cannot use the marketplace, so they see no customer/provider/seller hints.
            if (mode != AppMode.ADMIN && user?.admin == true) return@forEach
            val enabled = mode in available
            val note = when (mode) {
                AppMode.CUSTOMER -> tr("Request services and manage your orders")
                AppMode.PROVIDER -> when {
                    enabled -> tr("Answer requests and run your workshop")
                    provider == null -> tr("Apply first: Account → Offer your services")
                    provider.providerStatus == "SUSPENDED" -> tr("Your provider account is suspended")
                    else -> tr("Available once your application is verified")
                }
                AppMode.SELLER -> tr("Sell used parts and accessories")
                AppMode.ADMIN -> tr("Run the marketplace")
            }
            Button(attrs = {
                cls("mode-opt"); attr("type", "button"); attr("aria-pressed", (mode == AppModeState.mode).toString())
                if (!enabled) disabled()
                onClick { if (enabled) onPick(mode) }
            }) {
                Span(attrs = { cls("mode-swatch"); style { property("background", mode.bandVar) } })
                Span(attrs = { cls("stack-sm", "grow") }) {
                    Span(attrs = { cls("strong") }) { Text(mode.label) }
                    Span(attrs = { cls("small", "muted") }) { Text(note) }
                }
            }
        }
    }
}
