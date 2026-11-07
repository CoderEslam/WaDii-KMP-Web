package com.wadii.ui

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.state.AppState
import kotlinx.coroutines.delay
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.attributes.required
import org.jetbrains.compose.web.dom.*
import org.jetbrains.compose.web.css.*

// classes() adds each argument to the DOM's classList as one atomic token, so a single
// argument containing a space (e.g. "flex items-center") throws InvalidCharacterError.
fun classNames(vararg parts: String?): Array<String> =
    parts.filterNotNull().flatMap { it.split(" ") }.filter { it.isNotBlank() }.toTypedArray()

@Composable
fun Spinner() {
    Span(attrs = { classes("spinner") }) {}
}

@Composable
fun LoadingScreen(label: String? = null) {
    Div(attrs = { classes("flex", "items-center", "justify-center", "min-h-64", "py-24"); attr("role", "status") }) {
        Div(attrs = { classes("flex", "flex-col", "items-center", "gap-4") }) {
            Div(attrs = { classes("relative", "w-12", "h-12") }) {
                Div(attrs = { classes("w-12", "h-12", "border-4", "border-brand", "border-t-transparent", "rounded-full", "animate-spin") }) {}
            }
            P(attrs = { classes("text-body-subtle", "text-sm") }) { Text(label ?: tr("Loading")) }
        }
    }
}

@Composable
fun LoadingSkeletons(count: Int = 4, height: String = "h-24") {
    Div(attrs = { classes("space-y-3"); attr("aria-busy", "true") }) {
        repeat(count) {
            Div(attrs = { classes("skeleton", "rounded-neu-base", height) }) {}
        }
    }
}

/**
 * A quiet, centred placeholder. [icon] is an [Icons] name (or any short text). [action] adds a single call to action,
 * because an empty screen should always say what to do next.
 */
@Composable
fun EmptyState(
    icon: String,
    message: String,
    hint: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Div(attrs = { classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-10", "text-center", "pop") }) {
        Div(attrs = {
            classes("mx-auto", "mb-4", "flex", "items-center", "justify-center", "rounded-full", "bg-surface-secondary", "text-body-subtle")
            style { property("width", "56px"); property("height", "56px") }
        }) { IconOrText(icon, 26) }
        P(attrs = { classes("text-heading", "font-semibold", "text-lg", "font-display") }) { Text(message) }
        if (hint != null) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "max-w-md", "mx-auto") }) { Text(hint) }
        if (actionLabel != null && onAction != null) {
            Div(attrs = { classes("mt-5", "flex", "justify-center") }) { PrimaryButton(actionLabel, onClick = onAction) }
        }
    }
}

@Composable
fun Toast() {
    val msg = AppState.toastMessage ?: return
    val variant = AppState.toastVariant

    LaunchedEffect(msg) {
        delay(3200)
        AppState.clearToast()
    }

    val (bg, border, text, icon) = when (variant) {
        com.wadii.state.ToastVariant.Success -> arrayOf("bg-success-soft", "border-success-subtle", "text-fg-success-strong", Icons.CHECK_CIRCLE)
        com.wadii.state.ToastVariant.Warning -> arrayOf("bg-warning-soft", "border-warning-subtle", "text-fg-warning", Icons.ALERT)
        com.wadii.state.ToastVariant.Error   -> arrayOf("bg-danger-soft", "border-danger-subtle", "text-fg-danger-strong", Icons.X_CIRCLE)
    }

    Div(attrs = {
        classes(
            "fixed", "top-4", "end-4", "z-50", "max-w-sm",
            "px-4", "py-3", "rounded-neu-base", "shadow-neu-lg", "border",
            "text-sm", "font-medium",
            "toast-enter", "flex", "items-start", "gap-2.5",
            bg, border, text
        )
        attr("role", "status")
        attr("aria-live", "polite")
    }) {
        Icon(icon, 18, "mt-0.5")
        Span { Text(msg) }
    }
}

/** A white panel on the grey floor. Pass hover classes to make it read as clickable. */
@Composable
fun Card(classes: String = "", content: @Composable () -> Unit) {
    val lift = if (classes.contains("hover:shadow-neu-md")) " card-lift" else ""
    Div(attrs = {
        classes("bg-surface", "border", "border-default", "rounded-neu-base", "shadow-neu-xs")
        if (classes.isNotEmpty()) attr("class",
            "bg-surface border border-default rounded-neu-base shadow-neu-xs $classes$lift")
    }) { content() }
}

enum class BadgeVariant { Brand, Alternative, Gray, Danger, Success, Warning, Dark }

private data class BadgeTokens(val bg: String, val border: String, val text: String, val closeHover: String)

private fun badgeTokens(variant: BadgeVariant): BadgeTokens = when (variant) {
    BadgeVariant.Brand       -> BadgeTokens("bg-brand-softer", "border-brand-subtle", "text-fg-brand-strong", "hover:bg-brand-soft")
    BadgeVariant.Alternative -> BadgeTokens("bg-surface", "border-default-medium", "text-heading", "hover:bg-surface-tertiary")
    BadgeVariant.Gray        -> BadgeTokens("bg-surface-secondary-medium", "border-default", "text-body", "hover:bg-surface-quaternary")
    BadgeVariant.Danger      -> BadgeTokens("bg-danger-soft", "border-danger-subtle", "text-fg-danger-strong", "hover:bg-danger-medium")
    BadgeVariant.Success     -> BadgeTokens("bg-success-soft", "border-success-subtle", "text-fg-success-strong", "hover:bg-success-medium")
    BadgeVariant.Warning     -> BadgeTokens("bg-warning-soft", "border-warning-subtle", "text-fg-warning", "hover:bg-warning-medium")
    BadgeVariant.Dark        -> BadgeTokens("bg-dark", "border-transparent", "text-white", "hover:bg-dark-strong")
}

@Composable
fun Badge(
    text: String,
    variant: BadgeVariant = BadgeVariant.Brand,
    pill: Boolean = false,
    large: Boolean = false,
    icon: String? = null,
    onDismiss: (() -> Unit)? = null
) {
    val t = badgeTokens(variant)
    Span(attrs = {
        classes(
            t.bg, t.border, t.text, "border", "inline-flex", "items-center", "whitespace-nowrap",
            if (large) "gap-1.5" else "gap-1",
            if (large) "text-sm" else "text-xs", "font-semibold",
            if (large) "px-3" else "px-2.5",
            if (large) "py-1" else "py-0.5",
            if (pill) "rounded-full" else "rounded-neu-default"
        )
    }) {
        if (icon != null) IconOrText(icon, if (large) 14 else 12)
        Text(text)
        if (onDismiss != null) {
            Button(attrs = {
                classes("inline-flex", "items-center", "justify-center", "rounded-full", "transition-colors", t.closeHover)
                attr("aria-label", tr("Remove {0}", text))
                style {
                    property("background", "none"); property("border", "none"); property("cursor", "pointer")
                    property("padding", "2px"); property("color", "inherit"); property("line-height", "1")
                }
                onClick { onDismiss() }
            }) { Icon(Icons.X, 12) }
        }
    }
}

private enum class ButtonKind { Solid, Secondary, Success, Danger, Ghost }

@Composable
private fun buttonBase(
    text: String,
    kind: ButtonKind,
    loading: Boolean,
    fullWidth: Boolean,
    icon: String?,
    disabledState: Boolean,
    onClick: () -> Unit
) {
    val look = when (kind) {
        ButtonKind.Solid -> "btn-solid-brand font-semibold"
        ButtonKind.Secondary -> "bg-surface border border-default-medium text-heading shadow-neu-xs hover:border-default-strong hover:shadow-neu-sm"
        ButtonKind.Success -> "bg-success-soft border border-success-subtle text-fg-success-strong hover:bg-success-medium"
        ButtonKind.Danger -> "bg-danger-soft border border-danger-subtle text-fg-danger-strong hover:bg-danger-medium"
        ButtonKind.Ghost -> "bg-transparent border border-transparent text-body hover:bg-surface-secondary hover:text-heading"
    }
    Button(attrs = {
        classes(*classNames(
            if (fullWidth) "w-full" else null, "px-4", "py-2.5", "min-h-11", "text-sm", "font-medium", "rounded-neu-default",
            look, "transition-all", "whitespace-nowrap",
            "disabled:opacity-60", "disabled:cursor-not-allowed",
            "inline-flex", "items-center", "justify-center", "gap-2"
        ))
        style { property("cursor", if (loading || disabledState) "not-allowed" else "pointer") }
        attr("type", "button")
        onClick { onClick() }
        if (loading || disabledState) disabled()
    }) {
        if (loading) {
            Spinner()
        } else {
            if (icon != null) IconOrText(icon, 18)
            Text(text)
        }
    }
}

/** The main call to action: solid signal yellow. Use once per view. */
@Composable
fun PrimaryButton(
    text: String, loading: Boolean = false, fullWidth: Boolean = false,
    icon: String? = null, disabled: Boolean = false, onClick: () -> Unit
) = buttonBase(text, ButtonKind.Solid, loading, fullWidth, icon, disabled, onClick)

@Composable
fun SecondaryButton(
    text: String, loading: Boolean = false, fullWidth: Boolean = false,
    icon: String? = null, disabled: Boolean = false, onClick: () -> Unit
) = buttonBase(text, ButtonKind.Secondary, loading, fullWidth, icon, disabled, onClick)

@Composable
fun SuccessButton(
    text: String, loading: Boolean = false, fullWidth: Boolean = false,
    icon: String? = null, disabled: Boolean = false, onClick: () -> Unit
) = buttonBase(text, ButtonKind.Success, loading, fullWidth, icon, disabled, onClick)

@Composable
fun DangerButton(
    text: String, loading: Boolean = false, fullWidth: Boolean = false,
    icon: String? = null, disabled: Boolean = false, onClick: () -> Unit
) = buttonBase(text, ButtonKind.Danger, loading, fullWidth, icon, disabled, onClick)

@Composable
fun GhostButton(
    text: String, loading: Boolean = false, fullWidth: Boolean = false,
    icon: String? = null, disabled: Boolean = false, onClick: () -> Unit
) = buttonBase(text, ButtonKind.Ghost, loading, fullWidth, icon, disabled, onClick)

/** A square icon-only button with an accessible label and a 40px touch target. */
@Composable
fun IconButton(icon: String, label: String, badge: Int = 0, danger: Boolean = false, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames("icon-btn", if (danger) "hover:text-fg-danger" else null))
        attr("type", "button")
        attr("aria-label", label)
        attr("title", label)
        onClick { onClick() }
    }) {
        IconOrText(icon, 20)
        if (badge > 0) Span(attrs = { classes("count-badge"); attr("aria-label", tr("{0} unread", badge)) }) {
            Text(if (badge > 99) "99+" else badge.toString())
        }
    }
}

/** A selectable filter chip. */
@Composable
fun Chip(label: String, active: Boolean, icon: String? = null, count: Int? = null, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames("chip", if (active) "active" else null))
        attr("type", "button")
        attr("aria-pressed", active.toString())
        onClick { onClick() }
    }) {
        if (icon != null) IconOrText(icon, 16)
        Text(label)
        if (count != null) Span(attrs = { classes("text-xs", "opacity-70", "tnum") }) { Text(count.toString()) }
    }
}

@Composable
fun InputField(
    label: String,
    value: String,
    placeholder: String = "",
    type: String = "text",
    required: Boolean = false,
    leadingIcon: String? = null,
    trailingIcon: String? = null,
    error: String? = null,
    hint: String? = null,
    onInput: (String) -> Unit
) {
    Div(attrs = { classes("flex", "flex-col", "gap-1.5") }) {
        if (label.isNotBlank()) Label(attrs = { classes("text-sm", "font-medium", "text-heading") }) {
            Text(label)
            if (required) Span(attrs = { classes("text-fg-danger", "ms-0.5"); attr("aria-hidden", "true") }) { Text("*") }
        }
        Div(attrs = { classes("relative") }) {
            if (leadingIcon != null) {
                Span(attrs = {
                    classes("absolute", "start-3", "top-1/2", "-translate-y-1/2", "text-body-subtle", "pointer-events-none", "inline-flex")
                }) { IconOrText(leadingIcon, 16) }
            }
            if (trailingIcon != null) {
                Span(attrs = {
                    classes("absolute", "end-3", "top-1/2", "-translate-y-1/2", "text-body-subtle", "pointer-events-none", "inline-flex")
                }) { IconOrText(trailingIcon, 16) }
            }
            Input(type = InputType.Text, attrs = {
                classes(*classNames("w-full", "py-2.5", "min-h-11", "border", "border-default-medium", "rounded-neu-default",
                    "bg-surface", "text-sm", "text-heading", "placeholder:text-fg-disabled",
                    if (leadingIcon != null) "ps-9" else "px-3.5",
                    if (trailingIcon != null) "pe-9" else if (leadingIcon != null) "pe-3.5" else null,
                    if (error != null) "input-invalid" else null,
                    "focus:outline-none", "focus:ring-2", "focus:ring-brand",
                    "focus:border-brand"))
                attr("type", type)
                attr("placeholder", placeholder)
                if (error != null) attr("aria-invalid", "true")
                value(value)
                if (required) required()
                onInput { event -> onInput(event.value) }
            })
        }
        if (error != null) P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(error) }
        else if (hint != null) P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(hint) }
    }
}

@Composable
fun TextArea(
    label: String,
    value: String,
    placeholder: String = "",
    rows: Int = 4,
    required: Boolean = false,
    error: String? = null,
    hint: String? = null,
    onInput: (String) -> Unit
) {
    val v = value
    Div(attrs = { classes("flex", "flex-col", "gap-1.5") }) {
        Label(attrs = { classes("text-sm", "font-medium", "text-heading") }) {
            Text(label)
            if (required) Span(attrs = { classes("text-fg-danger", "ms-0.5"); attr("aria-hidden", "true") }) { Text("*") }
        }
        org.jetbrains.compose.web.dom.TextArea(attrs = {
            classes(*classNames("w-full", "px-3.5", "py-2.5", "border", "border-default-medium", "rounded-neu-default",
                "bg-surface", "text-sm", "text-heading", "placeholder:text-fg-disabled",
                "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand", "resize-none",
                if (error != null) "input-invalid" else null))
            attr("placeholder", placeholder)
            attr("rows", rows.toString())
            if (error != null) attr("aria-invalid", "true")
            value(v)
            onInput { event -> onInput(event.value) }
        })
        if (error != null) P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(error) }
        else if (hint != null) P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(hint) }
    }
}

/** Page title with an optional one-line explanation and a single primary action. */
@Composable
fun PageHeader(
    title: String,
    actionLabel: String? = null,
    subtitle: String? = null,
    actionIcon: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onAction: (() -> Unit)? = null
) {
    Div(attrs = { classes("flex", "flex-wrap", "items-end", "justify-between", "gap-3", "mb-6") }) {
        Div(attrs = { classes("min-w-0") }) {
            H1(attrs = { classes("text-2xl", "md:text-3xl", "text-heading") }) { Text(title) }
            if (subtitle != null) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text(subtitle) }
        }
        Div(attrs = { classes("flex", "items-center", "gap-2") }) {
            trailing?.invoke()
            if (actionLabel != null && onAction != null) {
                PrimaryButton(actionLabel, icon = actionIcon, onClick = onAction)
            }
        }
    }
}

/** Section heading inside a page, with an optional right-hand action. */
@Composable
fun SectionTitle(title: String, icon: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "mb-3") }) {
        H2(attrs = { classes("text-lg", "text-heading", "inline-flex", "items-center", "gap-2") }) {
            if (icon != null) Icon(icon, 18, "text-body-subtle")
            Text(title)
        }
        trailing?.invoke()
    }
}

/** A key figure. [emoji] keeps its old name for call sites but takes an [Icons] name. */
@Composable
fun StatCard(label: String, value: String, emoji: String, bg: String = "bg-brand-softer", onClick: (() -> Unit)? = null) {
    val fg = when (bg) {
        "bg-warning-soft" -> "text-fg-warning"
        "bg-success-soft" -> "text-fg-success-strong"
        "bg-danger-soft" -> "text-fg-danger-strong"
        "bg-secondary-soft" -> "text-secondary"
        else -> "text-fg-brand-strong"
    }
    // Clickable tiles lean toward the pointer in 3D; numbers count up on first show.
    Tilt(classes = "rounded-neu-base", max = if (onClick != null) 6.0 else 0.0) {
        Div(attrs = {
            classes(*classNames(
                "bg-surface", "border", "border-default", "rounded-neu-base", "p-5", "transition-all", "flex", "items-start", "gap-4", "h-full",
                if (onClick != null) "cursor-pointer hover:shadow-neu-md" else null
            ))
            if (onClick != null) {
                attr("role", "button"); attr("tabindex", "0"); attr("aria-label", "$label: $value")
                onClick { onClick() }
                onKeyDown { if (it.key == "Enter" || it.key == " ") { it.preventDefault(); onClick() } }
            }
        }) {
            Div(attrs = {
                classes("tilt-pop", "inline-flex", "items-center", "justify-center", "rounded-neu-default", "flex-shrink-0", bg, fg)
                style { property("width", "44px"); property("height", "44px") }
            }) { IconOrText(emoji, 22) }
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("text-3xl", "font-display", "font-bold", "text-heading", "tnum", "leading-none") }) {
                    val n = value.toIntOrNull()
                    if (n != null) CountUp(n) else Text(value)
                }
                P(attrs = { classes("text-sm", "text-body-subtle", "mt-1.5") }) { Text(label) }
            }
        }
    }
}

@Composable
fun BackButton(text: String = "", showBackArrow: Boolean = true, onClick: () -> Unit = {}) {
    Button(attrs = {
        classes(
            "inline-flex", "items-center", "gap-1.5", "rounded-neu-default", "bg-transparent",
            "text-body", "text-sm", "font-medium", "transition-all", "min-h-10",
            "hover:bg-surface-secondary", "hover:text-heading"
        )
        attr("type", "button")
        attr("aria-label", text.ifBlank { tr("Back") })
        style { property("padding-block", "6px"); property("padding-inline", "6px 10px"); property("border", "none"); property("cursor", "pointer") }
        onClick { onClick() }
    }) {
        if (showBackArrow) Icon(Icons.ARROW_LEFT, 18)
        if (text.isNotEmpty()) Span { Text(text) }
    }
}

/** Label/value pair used on detail screens. */
@Composable
fun InfoRow(label: String, value: String, icon: String? = null) {
    Div(attrs = { classes("flex", "items-start", "gap-3") }) {
        if (icon != null) Span(attrs = { classes("text-body-subtle", "mt-0.5", "inline-flex") }) { Icon(icon, 16) }
        Div(attrs = { classes("min-w-0") }) {
            P(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(label) }
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mt-0.5", "break-words") }) { Text(value) }
        }
    }
}
