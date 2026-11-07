package com.wadii.features.comms.call

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.wadii.core.rememberNow
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.classNames
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.w3c.dom.HTMLElement

/** Incoming-call card, full call screen or minimized call pill, depending on [CallController.ui]. */
@Composable
fun CallLayer() {
    val ui = CallController.ui
    when {
        ui.phase == CallPhase.IDLE -> {}
        ui.phase == CallPhase.INCOMING -> IncomingCall(ui)
        ui.minimized -> MinimizedCall(ui)
        else -> ActiveCall(ui)
    }
}

private fun incomingLabel(ui: CallUi) = if (ui.video) tr("Incoming video call") else tr("Incoming voice call")

private fun statusLine(ui: CallUi, now: Double): String = when (ui.phase) {
    CallPhase.OUTGOING -> if (ui.busy) tr("Calling") else tr("Ringing")
    CallPhase.CONNECTING -> tr("Connecting")
    CallPhase.ACTIVE -> ui.connectedAt?.let { clock(now - it) } ?: tr("Connected")
    else -> ""
}

private fun clock(ms: Double): String {
    val total = (ms / 1000).toLong().coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
}

@Composable
private fun IncomingCall(ui: CallUi) {
    Div(attrs = {
        classes("fixed", "z-50", "bg-surface", "border", "border-default", "rounded-neu-base", "shadow-neu-xl", "p-4", "pop")
        style { property("top", "16px"); property("inset-inline-start", "16px"); property("inset-inline-end", "16px"); property("max-width", "420px"); property("margin", "0 auto") }
        attr("role", "alertdialog")
        attr("aria-live", "assertive")
        attr("aria-label", incomingLabel(ui))
    }) {
        Div(attrs = { classes("flex", "items-center", "gap-3") }) {
            Span(attrs = {
                classes("flex", "items-center", "justify-center", "rounded-full", "bg-brand-softer", "text-fg-brand-strong", "flex-shrink-0", "call-ring")
                style { property("width", "48px"); property("height", "48px") }
            }) { Icon(if (ui.video) Icons.VIDEO else Icons.PHONE, 22) }
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading") }) { Text(incomingLabel(ui)) }
                P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) { Text(ui.orderLabel?.let { tr("From your {0} chat", it) } ?: tr("From an order chat")) }
            }
        }
        Div(attrs = { classes("mt-4", "flex", "gap-3") }) {
            RoundAction(PHONE_OFF, tr("Decline"), tone = "var(--danger)", wide = true) { CallController.reject() }
            RoundAction(if (ui.video) Icons.VIDEO else Icons.PHONE, tr("Accept"), tone = "var(--success)", wide = true, busy = ui.busy) { CallController.accept() }
        }
    }
    RingStyle()
}

@Composable
private fun ActiveCall(ui: CallUi) {
    val now = rememberNow(1000)
    Div(attrs = {
        classes("fixed", "inset-0", "z-50", "flex", "flex-col", "bg-dark-strong", "text-white")
        attr("role", "dialog")
        attr("aria-modal", "true")
        attr("aria-label", tr("Call in progress"))
    }) {
        // Remote video fills the screen; audio-only calls show a calm placeholder.
        Div(attrs = { classes("relative", "flex-1", "overflow-hidden") }) {
            key(ui.call?.id) {
                Div(attrs = {
                    classes("absolute", "inset-0")
                    style { property("display", if (ui.remoteVideo) "block" else "none") }
                    ref { el -> CallController.mountRemote(el as HTMLElement); onDispose { CallController.releaseRemote(el) } }
                })
            }
            if (!ui.remoteVideo) {
                Div(attrs = { classes("absolute", "inset-0", "flex", "flex-col", "items-center", "justify-center", "gap-4", "p-6", "text-center") }) {
                    Span(attrs = {
                        classes(*classNames("flex items-center justify-center rounded-full bg-brand text-on-brand", if (ui.phase != CallPhase.ACTIVE) "call-ring" else null))
                        style { property("width", "96px"); property("height", "96px") }
                    }) { Icon(if (ui.video) Icons.VIDEO else Icons.PHONE, 40) }
                    H2(attrs = { classes("text-2xl", "font-display") }) { Text(ui.orderLabel ?: tr("Order chat")) }
                    P(attrs = { classes("tnum", "opacity-80") ; attr("aria-live", "polite") }) { Text(statusLine(ui, now)) }
                }
            } else {
                Div(attrs = {
                    classes("absolute", "start-0", "end-0", "top-0", "p-4", "flex", "justify-between", "items-center")
                    style { property("background", "linear-gradient(rgba(0,0,0,.55), transparent)") }
                }) {
                    Span(attrs = { classes("font-semibold") }) { Text(ui.orderLabel ?: tr("Order chat")) }
                    Span(attrs = { classes("tnum", "opacity-80") }) { Text(statusLine(ui, now)) }
                }
            }
            if (ui.video) {
                Div(attrs = {
                    classes("absolute", "rounded-neu-base", "overflow-hidden", "border", "border-default", "bg-dark")
                    style {
                        property("inset-inline-end", "16px"); property("bottom", "16px"); property("width", "120px"); property("height", "160px")
                        property("display", if (ui.cameraOn) "block" else "none")
                    }
                    attr("aria-label", tr("Your camera"))
                    ref { el -> CallController.mountLocal(el as HTMLElement); onDispose { CallController.releaseLocal(el) } }
                })
            }
            Button(attrs = {
                classes("absolute", "icon-btn")
                style { property("inset-inline-start", "12px"); property("top", if (ui.remoteVideo) "56px" else "12px"); property("color", "white") }
                attr("type", "button")
                attr("aria-label", tr("Minimize call"))
                attr("title", tr("Minimize call"))
                onClick { CallController.setMinimized(true) }
            }) { Icon(Icons.CHEVRON_DOWN, 22) }
        }
        Div(attrs = {
            classes("flex", "items-center", "justify-center", "gap-5", "p-5")
            style { property("padding-bottom", "max(20px, env(safe-area-inset-bottom))") }
        }) {
            RoundAction(if (ui.muted) MIC_OFF else MIC, if (ui.muted) tr("Unmute microphone") else tr("Mute microphone"),
                tone = if (ui.muted) "var(--surface)" else "rgba(255,255,255,.16)", dark = ui.muted, pressed = ui.muted) { CallController.toggleMute() }
            if (ui.video) {
                RoundAction(if (ui.cameraOn) Icons.VIDEO else VIDEO_OFF, if (ui.cameraOn) tr("Turn camera off") else tr("Turn camera on"),
                    tone = if (!ui.cameraOn) "var(--surface)" else "rgba(255,255,255,.16)", dark = !ui.cameraOn, pressed = !ui.cameraOn) { CallController.toggleCamera() }
            }
            RoundAction(PHONE_OFF, tr("Hang up"), tone = "var(--danger)") { CallController.hangUp() }
        }
    }
    RingStyle()
}

@Composable
private fun MinimizedCall(ui: CallUi) {
    val now = rememberNow(1000)
    Div(attrs = {
        classes("fixed", "z-50", "flex", "items-center", "gap-2", "rounded-full", "bg-dark-strong", "text-white", "shadow-neu-xl", "pop")
        style { property("inset-inline-start", "16px"); property("bottom", "88px"); property("padding-block", "6px"); property("padding-inline", "14px 6px") }
        attr("role", "region")
        attr("aria-label", tr("Ongoing call"))
    }) {
        Icon(if (ui.video) Icons.VIDEO else Icons.PHONE, 16)
        Span(attrs = { classes("text-sm", "tnum") }) { Text(statusLine(ui, now)) }
        // Keep the remote media mounted so video keeps playing in a hidden box while minimized.
        Div(attrs = {
            style { property("display", "none") }
            ref { el -> CallController.mountRemote(el as HTMLElement); onDispose { CallController.releaseRemote(el) } }
        })
        Button(attrs = {
            classes("icon-btn"); style { property("color", "white") }
            attr("type", "button"); attr("aria-label", tr("Open call")); attr("title", tr("Open call"))
            onClick { CallController.setMinimized(false) }
        }) { Icon(Icons.CHEVRON_UP, 18) }
        RoundAction(PHONE_OFF, tr("Hang up"), tone = "var(--danger)", size = 36) { CallController.hangUp() }
    }
}

/** Round call control. [icon] is an [Icons] name or raw SVG markup from this file. */
@Composable
private fun RoundAction(
    icon: String,
    label: String,
    tone: String,
    wide: Boolean = false,
    dark: Boolean = false,
    pressed: Boolean? = null,
    busy: Boolean = false,
    size: Int = 56,
    onClick: () -> Unit
) {
    Button(attrs = {
        classes(*classNames("inline-flex items-center justify-center gap-2 font-semibold transition-all border-0", if (wide) "flex-1 rounded-neu-default min-h-11" else "rounded-full"))
        style {
            property("background", tone)
            property("color", if (dark) "var(--heading)" else "white")
            if (!wide) { property("width", "${size}px"); property("height", "${size}px") }
            property("cursor", "pointer")
        }
        attr("type", "button")
        attr("aria-label", label)
        attr("title", label)
        if (pressed != null) attr("aria-pressed", pressed.toString())
        if (busy) attr("disabled", "")
        onClick { onClick() }
    }) {
        if (icon.startsWith("<")) RawIcon(icon, if (size < 48) 18 else 22) else Icon(icon, if (size < 48) 18 else 22)
        if (wide) Text(label)
    }
}

@Composable
private fun RawIcon(paths: String, size: Int) {
    Span(attrs = {
        classes("ic")
        style { property("width", "${size}px"); property("height", "${size}px"); property("display", "inline-flex") }
        attr("aria-hidden", "true")
        ref { el ->
            el.innerHTML = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="$size" height="$size" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">$paths</svg>"""
            onDispose { }
        }
    })
}

/** Injects the ring keyframes once (respecting reduced motion). */
@Composable
private fun RingStyle() {
    androidx.compose.runtime.SideEffect {
        if (kotlinx.browser.document.getElementById("wadii-call-ring") == null) {
            val el = kotlinx.browser.document.createElement("style")
            el.id = "wadii-call-ring"
            el.textContent = "@keyframes wadiiCallRing { 0% { box-shadow: 0 0 0 0 rgba(255,211,0,.55) } 100% { box-shadow: 0 0 0 18px rgba(255,211,0,0) } }" +
                " .call-ring { animation: wadiiCallRing 1.4s ease-out infinite; }" +
                " @media (prefers-reduced-motion: reduce) { .call-ring { animation: none; } }"
            kotlinx.browser.document.head?.appendChild(el)
        }
    }
}

// Lucide paths for controls ui/Icons.kt doesn't have (mic, mic-off, video-off, phone-off).
private const val MIC = """<path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" x2="12" y1="19" y2="22"/>"""
private const val MIC_OFF = """<line x1="2" x2="22" y1="2" y2="22"/><path d="M18.89 13.23A7.12 7.12 0 0 0 19 12v-2"/><path d="M5 10v2a7 7 0 0 0 12 5"/><path d="M15 9.34V5a3 3 0 0 0-5.68-1.33"/><path d="M9 9v3a3 3 0 0 0 5.12 2.12"/><line x1="12" x2="12" y1="19" y2="22"/>"""
private const val VIDEO_OFF = """<path d="M10.66 6H14a2 2 0 0 1 2 2v2.34l1 1L22 8v8"/><path d="M16 16a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2l10 10Z"/><line x1="2" x2="22" y1="2" y2="22"/>"""
private const val PHONE_OFF = """<path d="M10.68 13.31a16 16 0 0 0 3.41 2.6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7 2 2 0 0 1 1.72 2v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.42 19.42 0 0 1-3.33-2.67m-2.67-3.34a19.79 19.79 0 0 1-3.07-8.63A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91"/><line x1="22" x2="2" y1="2" y2="22"/>"""
