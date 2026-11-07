package com.wadii.ui

import org.jetbrains.compose.web.attributes.disabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import cafe.adriel.voyager.navigator.LocalNavigator
import com.wadii.core.i18n.tr
import org.jetbrains.compose.web.attributes.AttrsScope
import org.jetbrains.compose.web.dom.Button

import org.jetbrains.compose.web.dom.Div


import org.jetbrains.compose.web.dom.H1
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Section
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.w3c.dom.HTMLElement

/*
 * Core pieces of the "Plate & Ticket" design language (docs/DESIGN.md). CSS lives in resources/wadii.css;
 * components here only assemble class names and semantics. Colours never appear in Kotlin.
 */

/** Status tone → `tag-*` / `stripe-*` / `alert-*` class suffix. */
enum class Tone(val css: String) { OK("ok"), WARN("warn"), BAD("bad"), INFO("info"), MUTED("muted") }

/** Splits space-separated class strings and drops nulls/blanks: `classes(*classNames("btn btn-primary", extra))`. */
fun classNames(vararg parts: String?): Array<String> =
    parts.filterNotNull().flatMap { it.split(' ') }.filter { it.isNotBlank() }.toTypedArray()

fun AttrsScope<out HTMLElement>.cls(vararg parts: String?) {
    val c = classNames(*parts)
    if (c.isNotEmpty()) classes(*c)
}

private var idCounter = 0

/** A DOM id unique for this composition slot (labels ↔ inputs, aria-describedby). */
@Composable
fun rememberDomId(prefix: String = "f"): String = remember { "$prefix${++idCounter}" }

// ── Page scaffolding ───────────────────────────────────────────────────────────────────────────────

/**
 * Standard page: title row with optional back button (pops the Voyager stack) and actions on the end side.
 * Every screen starts with this.
 */
@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    back: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val navigator = LocalNavigator.current
    Div(attrs = { cls("stack-lg") }) {
        Div(attrs = { cls("page-head") }) {
            Div(attrs = { cls("grow") }) {
                if (back && navigator != null && navigator.canPop) {
                    Button(attrs = { cls("back"); attr("type", "button"); onClick { navigator.pop() } }) {
                        Icon(Icons.ARROW_LEFT, 16); Text(tr("Back"))
                    }
                }
                H1 { Text(title) }
                if (!subtitle.isNullOrBlank()) P(attrs = { cls("sub") }) { Text(subtitle) }
            }
            if (actions != null) Div(attrs = { cls("actions-bar") }) { actions() }
        }
        content()
    }
}

/** A flat white section. Use for page sections only; never nest sheets. */
@Composable
fun Sheet(
    title: String? = null,
    actions: (@Composable () -> Unit)? = null,
    flush: Boolean = false,
    attrsId: String? = null,
    content: @Composable () -> Unit
) {
    Section(attrs = { cls("sheet", if (flush) "flush" else null); if (attrsId != null) id(attrsId) }) {
        if (title != null || actions != null) {
            Div(attrs = { cls("sheet-head") }) {
                if (title != null) H2 { Text(title) }
                if (actions != null) Div(attrs = { cls("row-tight") }) { actions() }
            }
        }
        content()
    }
}

/** Status tag: always text, never colour only. */
@Composable
fun Tag(label: String, tone: Tone = Tone.MUTED) {
    Span(attrs = { cls("tag", "tag-${tone.css}") }) { Text(label) }
}

/** Container for [Ticket] rows. */
@Composable
fun TicketList(content: @Composable () -> Unit) {
    Div(attrs = { cls("tickets"); attr("role", "list") }) { content() }
}

/**
 * One list row with the status stripe on the inline-start edge. Clickable rows are real buttons
 * (keyboard operable); put a [Tag] with the same tone inside so status is not colour-only.
 */
@Composable
fun Ticket(tone: Tone = Tone.MUTED, onClick: (() -> Unit)? = null, label: String? = null, content: @Composable () -> Unit) {
    if (onClick != null) {
        Button(attrs = {
            cls("ticket", "stripe-${tone.css}"); attr("type", "button"); attr("role", "listitem")
            if (label != null) attr("aria-label", label)
            onClick { onClick() }
        }) { content() }
    } else {
        Div(attrs = { cls("ticket", "stripe-${tone.css}"); attr("role", "listitem") }) { content() }
    }
}

/** Title + meta line inside a ticket. */
@Composable
fun TicketHead(title: String, tag: (@Composable () -> Unit)? = null, meta: List<String> = emptyList()) {
    Div(attrs = { cls("stack-sm") }) {
        Div(attrs = { cls("row-between") }) {
            Span(attrs = { cls("ticket-title") }) { Text(title) }
            tag?.invoke()
        }
        val shown = meta.filter { it.isNotBlank() }
        if (shown.isNotEmpty()) Div(attrs = { cls("ticket-meta") }) { shown.forEach { Span { Text(it) } } }
    }
}

// ── Buttons ────────────────────────────────────────────────────────────────────────────────────────

enum class BtnKind(val css: String) { PRIMARY("btn-primary"), SECONDARY("btn-secondary"), QUIET("btn-quiet"), DANGER("btn-danger"), DANGER_SOLID("btn-danger-solid"), OK("btn-ok") }

@Composable
fun Btn(
    label: String,
    kind: BtnKind = BtnKind.SECONDARY,
    icon: String? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    small: Boolean = false,
    block: Boolean = false,
    submit: Boolean = false,
    onClick: () -> Unit = {}
) {
    Button(attrs = {
        cls("btn", kind.css, if (small) "btn-small" else null, if (block) "btn-block" else null, if (loading) "loading" else null,
            if (kind == BtnKind.PRIMARY) "btn-mobile-block" else null)
        attr("type", if (submit) "submit" else "button")
        if (!enabled || loading) disabled()
        if (loading) attr("aria-busy", "true")
        onClick { if (enabled && !loading) onClick() }
    }) {
        if (icon != null) Icon(icon, if (small) 16 else 18)
        Text(label)
    }
}

@Composable fun PrimaryButton(label: String, icon: String? = null, loading: Boolean = false, enabled: Boolean = true, small: Boolean = false, block: Boolean = false, onClick: () -> Unit) =
    Btn(label, BtnKind.PRIMARY, icon, loading, enabled, small, block, onClick = onClick)

@Composable fun SecondaryButton(label: String, icon: String? = null, loading: Boolean = false, enabled: Boolean = true, small: Boolean = false, block: Boolean = false, onClick: () -> Unit) =
    Btn(label, BtnKind.SECONDARY, icon, loading, enabled, small, block, onClick = onClick)

@Composable fun QuietButton(label: String, icon: String? = null, loading: Boolean = false, enabled: Boolean = true, small: Boolean = false, onClick: () -> Unit) =
    Btn(label, BtnKind.QUIET, icon, loading, enabled, small, onClick = onClick)

@Composable fun DangerButton(label: String, icon: String? = null, loading: Boolean = false, enabled: Boolean = true, small: Boolean = false, onClick: () -> Unit) =
    Btn(label, BtnKind.DANGER, icon, loading, enabled, small, onClick = onClick)

/** Icon-only button; [label] is required for screen readers. */
@Composable
fun IconButton(icon: String, label: String, badge: Int = 0, onClick: () -> Unit) {
    Button(attrs = { cls("icon-btn"); attr("type", "button"); attr("aria-label", if (badge > 0) "$label ($badge)" else label); onClick { onClick() } }) {
        Icon(icon, 22)
        if (badge > 0) Span(attrs = { cls("badge-dot"); attr("aria-hidden", "true") }) { Text(if (badge > 99) "99+" else badge.toString()) }
    }
}

// ── Facts ──────────────────────────────────────────────────────────────────────────────────────────

/** Label / value grid; rows whose value is null or blank are skipped. */
@Composable
fun KeyValues(rows: List<Pair<String, String?>>) {
    val shown = rows.filter { !it.second.isNullOrBlank() }
    if (shown.isEmpty()) return
    Div(attrs = { cls("kv") }) {
        shown.forEach { (k, v) -> Span(attrs = { cls("kv-k") }) { Text(k) }; Span(attrs = { cls("kv-v") }) { Text(v!!) } }
    }
}

/** Inline alert (info / warn / bad / ok). */
@Composable
fun AlertBox(text: String, tone: Tone = Tone.INFO, title: String? = null, content: (@Composable () -> Unit)? = null) {
    Div(attrs = { cls("alert", "alert-${if (tone == Tone.MUTED) "info" else tone.css}"); attr("role", if (tone == Tone.BAD) "alert" else "status") }) {
        Icon(when (tone) { Tone.BAD -> Icons.ALERT; Tone.WARN -> Icons.CLOCK; Tone.OK -> Icons.CHECK_CIRCLE; else -> Icons.INFO }, 18)
        Div(attrs = { cls("stack-sm", "grow") }) {
            if (title != null) Span(attrs = { cls("strong") }) { Text(title) }
            if (text.isNotBlank()) Span { Text(text) }
            content?.invoke()
        }
    }
}

/** In-page tabs (filters by status etc.). [options] are value → label. */
@Composable
fun Tabs(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Div(attrs = { cls("tabs"); attr("role", "tablist") }) {
        options.forEach { (value, label) ->
            Button(attrs = {
                attr("type", "button"); attr("role", "tab"); attr("aria-selected", (value == selected).toString())
                onClick { onSelect(value) }
            }) { Text(label) }
        }
    }
}

/** Segmented single choice (small sets, e.g. 30 / 90 days). */
@Composable
fun Segmented(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Div(attrs = { cls("seg"); attr("role", "group"); attr("aria-label", label) }) {
        options.forEach { (value, text) ->
            Button(attrs = { attr("type", "button"); attr("aria-pressed", (value == selected).toString()); onClick { onSelect(value) } }) { Text(text) }
        }
    }
}

/** A grid of label/number cells for dashboards. */
@Composable
fun Metrics(items: List<Pair<String, String>>) {
    Div(attrs = { cls("metrics") }) {
        items.forEach { (label, value) ->
            Div(attrs = { cls("metric") }) {
                Div(attrs = { cls("v") }) { Text(value) }
                Div(attrs = { cls("l") }) { Text(label) }
            }
        }
    }
}

@Composable
fun Muted(text: String, small: Boolean = true) {
    Span(attrs = { cls("muted", if (small) "small" else null) }) { Text(text) }
}

@Composable
fun Divider() {
    Div(attrs = { cls("divider"); attr("role", "separator") })
}
