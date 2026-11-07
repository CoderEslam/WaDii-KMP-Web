package com.wadii.features.account.auth

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import com.wadii.core.i18n.AppLanguage
import com.wadii.core.i18n.I18n
import com.wadii.state.AppState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.Reveal
import com.wadii.ui.WheelScene
import org.jetbrains.compose.web.dom.*

/**
 * Split auth layout: a dark brand panel that explains the product in three lines, and the form on the right.
 * On phones the panel collapses to a compact header so the form stays above the fold.
 */
@Composable
fun AuthShell(title: String, lead: String, content: @Composable () -> Unit) {
    val darkMode = AppState.darkMode
    Div(attrs = { classes("min-h-screen", "flex", "flex-col", "lg:flex-row") }) {
        // Brand panel
        Div(attrs = { classes("auth-panel", "auth-grid", "lg:w-5/12", "xl:w-1/2", "p-6", "lg:p-12", "flex", "flex-col", "justify-between") }) {
            Div(attrs = { classes("flex", "items-center", "justify-between") }) {
                Span(attrs = { classes("wordmark", "text-2xl"); style { property("color", "#EAF1FD") } }) {
                    Span(attrs = { classes("wordmark-plate") }) { Text("WA") }
                    Span { Text("DII") }
                }
                Div(attrs = { classes("flex", "items-center", "gap-1") }) {
                    AuthLanguageSwitch()
                    Button(attrs = {
                        classes("icon-btn")
                        style { property("color", "#EAF1FD") }
                        attr("type", "button")
                        attr("aria-label", if (darkMode) tr("Switch to light mode") else tr("Switch to dark mode"))
                        attr("title", if (darkMode) tr("Switch to light mode") else tr("Switch to dark mode"))
                        onClick { AppState.toggleDarkMode() }
                    }) { Icon(if (darkMode) Icons.SUN else Icons.MOON, 20) }
                }
            }
            Div(attrs = { classes("hidden", "lg:block", "relative", "h-64", "-mx-6", "my-4") }) {
                WheelScene("absolute inset-0", tyre = 0x1B2638)
            }
            Reveal(classes = "hidden lg:block mb-12", stagger = 0.1) {
                H1(attrs = {
                    classes("text-5xl", "xl:text-6xl", "font-display", "font-bold", "leading-none", "max-w-md")
                    style { property("color", "#FFFFFF") }
                }) { Text(tr("One request. Every seller near you.")) }
                P(attrs = { classes("mt-6", "text-lg", "max-w-md"); style { property("color", "rgba(234,241,253,.78)") } }) {
                    Text(tr("Tell WaDii what your car needs. Workshops and parts sellers reply with real prices, you pick one, and the deal is tracked from quote to done."))
                }
                Div(attrs = { classes("mt-10", "grid", "grid-cols-3", "gap-4", "max-w-md") }) {
                    AuthStep("1", tr("Describe the job"))
                    AuthStep("2", tr("Compare proposals"))
                    AuthStep("3", tr("Accept and rate"))
                }
            }
            P(attrs = { classes("hidden", "lg:block", "text-xs"); style { property("color", "rgba(234,241,253,.55)") } }) {
                Text(tr("Egypt's car-services marketplace"))
            }
        }

        // Form panel
        Div(attrs = { classes("flex-1", "flex", "items-center", "justify-center", "p-4", "py-10", "lg:p-12", "bg-page") }) {
            Div(attrs = { classes("w-full", "max-w-md") }) {
                H2(attrs = { classes("text-3xl", "text-heading", "mb-1") }) { Text(title) }
                P(attrs = { classes("text-body-subtle", "mb-8") }) { Text(lead) }
                Div(attrs = { classes("bg-surface", "rounded-neu-base", "shadow-neu-md", "p-6", "sm:p-8", "border", "border-default") }) {
                    content()
                }
            }
        }
    }
}

/** English / Arabic switch for the signed-out pages (they have no app shell). Shows the other language, in that language. */
@Composable
private fun AuthLanguageSwitch() {
    val other = if (I18n.language == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR
    Button(attrs = {
        classes("inline-flex", "items-center", "gap-1.5", "px-3", "min-h-10", "rounded-full", "text-sm", "font-semibold", "transition-colors")
        style {
            property("color", "#EAF1FD"); property("background", "rgba(234,241,253,.08)")
            property("border", "1px solid rgba(234,241,253,.22)"); property("cursor", "pointer")
        }
        attr("type", "button")
        attr("lang", other.code)
        attr("aria-label", other.nativeName)
        onClick { I18n.toggle() }
    }) {
        Icon(Icons.LANGUAGES, 18)
        Span { Text(other.nativeName) }
    }
}

@Composable
private fun AuthStep(n: String, label: String) {
    Div {
        Span(attrs = {
            classes("inline-flex", "items-center", "justify-center", "rounded-md", "font-display", "font-bold", "text-sm")
            style {
                property("width", "28px"); property("height", "28px")
                property("background", "#FFD300"); property("color", "#0B1220")
            }
        }) { Text(n) }
        P(attrs = { classes("mt-2", "text-sm", "font-medium"); style { property("color", "#EAF1FD") } }) { Text(label) }
    }
}
