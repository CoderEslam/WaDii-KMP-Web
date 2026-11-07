package com.wadii.ui

import androidx.compose.runtime.Composable
import com.wadii.core.epochOf
import com.wadii.core.formatDuration
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.rememberNow
import com.wadii.core.session.AppMode
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.CommissionPayer
import com.wadii.domain.shared.Part
import com.wadii.domain.shared.Pricing
import com.wadii.domain.shared.Warranty
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr
import org.jetbrains.compose.web.dom.Ul

/*
 * Marketplace-specific components: the plate (signature element), execution track, cash strip, countdown,
 * price breakdown, parts, warranty, stars and timeline.
 */

/**
 * The plate chip: white body, ink border, coloured top band ("مصر EGYPT" like the real plates).
 * Vehicles use the private-plate blue; the header uses the band of the current [mode].
 */
@Composable
fun Plate(label: String, mode: AppMode = AppMode.CUSTOMER, large: Boolean = false, selected: Boolean = false) {
    Span(attrs = {
        cls("plate", if (large) "plate-lg" else null, if (selected) "selected" else null)
        style { property("--plate-band", mode.bandVar) }
    }) {
        Span(attrs = { cls("plate-band"); attr("aria-hidden", "true") }) { Span { Text("EGYPT") }; Span { Text("مصر") } }
        Span(attrs = { cls("plate-text") }) { Text(label) }
    }
}

/** A plate that is a toggle button (vehicle pickers). */
@Composable
fun PlateButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(attrs = { cls("plate-button"); attr("type", "button"); attr("aria-pressed", selected.toString()); onClick { onClick() } }) {
        Plate(label, selected = selected)
    }
}

/**
 * Execution status as a road of segments. [steps] are labels; [current] is the index reached;
 * [broken] marks the current segment red (dispute / cancel / interruption).
 */
@Composable
fun Track(steps: List<String>, current: Int, broken: Boolean = false, label: String = tr("Service progress")) {
    Div(attrs = { cls("track"); attr("role", "list"); attr("aria-label", label) }) {
        steps.forEachIndexed { i, s ->
            val state = when {
                i < current -> "done"
                i == current -> if (broken) "off" else "current"
                else -> null
            }
            Div(attrs = { cls("track-step", state); attr("role", "listitem"); if (i == current) attr("aria-current", "step") }) {
                Div(attrs = { cls("bar") })
                Span { Text(s) }
            }
        }
    }
}

/**
 * Cash collection on its own dashed strip, separate from service execution. Wording is declarative:
 * WaDii records what the parties report and never verifies cash.
 */
@Composable
fun CashStrip(status: CashStatus, amountDue: Double?, reportedAmount: Double?, reportedAt: String?, confirmedAt: String?, content: (@Composable () -> Unit)? = null) {
    Div(attrs = { cls("cash-strip", "stack-sm") }) {
        Div(attrs = { cls("row-between") }) {
            Span(attrs = { cls("row-tight", "strong") }) { Icon(Icons.BANKNOTE, 18); Text(tr("Cash between you")) }
            Tag(status.label, status.tone)
        }
        val rows = listOfNotNull(
            amountDue?.let { tr("Amount due") to formatMoney(it) },
            reportedAmount?.let { tr("Reported by provider") to formatMoney(it) },
            reportedAt?.let { tr("Reported at") to com.wadii.core.formatDateTime(it) },
            confirmedAt?.let { tr("Customer confirmed at") to com.wadii.core.formatDateTime(it) }
        )
        KeyValues(rows)
        Span(attrs = { cls("tiny", "muted") }) { Text(tr("Paid in cash directly to the provider. WaDii records what each side reports and does not verify cash.")) }
        content?.invoke()
    }
}

/** Live countdown ("Expires in 3h 25m"), amber, red under one hour. Display only — the server decides expiry. */
@Composable
fun Countdown(until: String?, verb: String = "Expires in {0}", expiredText: String = "Expired") {
    val end = epochOf(until) ?: return
    val now = rememberNow(30_000)
    val left = end - now
    Span(attrs = { cls("small", "num", "row-tight", if (left <= 0 || left < 3_600_000) "t-bad" else "t-warn") }) {
        Icon(Icons.CLOCK, 14)
        Text(if (left <= 0) tr(expiredText) else tr(verb, formatDuration(left)))
    }
}

@Composable
fun Money(amount: Double?, strong: Boolean = false) {
    Span(attrs = { cls("num", if (strong) "strong" else null) }) { Text(formatMoney(amount)) }
}

/**
 * Server-computed price breakdown. Only shows the numbers the server sent; the commission line appears when it
 * is customer-facing, and a provider sees what WaDii deducts.
 */
@Composable
fun PriceBreakdown(p: Pricing, forProvider: Boolean = false) {
    Table(attrs = { cls("breakdown") }) {
        Tbody {
            row(tr("Service"), p.servicePrice)
            if (p.laborCost != 0.0) row(tr("Labour"), p.laborCost)
            if (p.partsTotal != 0.0) row(tr("Parts"), p.partsTotal)
            if (p.discount != 0.0) row(tr("Discount"), -p.discount, minus = true)
            if (p.commissionAmount != 0.0 && p.commissionPayer == CommissionPayer.CUSTOMER) {
                row(tr("Provider price"), p.providerTotal)
                row(tr("WaDii fee"), p.commissionAmount)
            }
            Tr(attrs = { cls("total") }) {
                Td { Text(tr("Customer pays")) }
                Td { Text(formatMoney(p.customerTotal)) }
            }
            if (forProvider && p.commissionAmount != 0.0 && p.commissionPayer == CommissionPayer.PROVIDER) {
                row(tr("WaDii commission you owe"), p.commissionAmount)
            }
        }
    }
}

@Composable
private fun row(label: String, value: Double, minus: Boolean = false) {
    Tr(attrs = { if (minus) cls("minus") }) { Td { Text(label) }; Td { Text(formatMoney(value)) } }
}

@Composable
fun PartsTable(parts: List<Part>) {
    if (parts.isEmpty()) return
    Div(attrs = { cls("table-wrap") }) {
        Table(attrs = { cls("table") }) {
            Thead { Tr { Th { Text(tr("Part")) }; Th(attrs = { cls("n") }) { Text(tr("Qty")) }; Th(attrs = { cls("n") }) { Text(tr("Unit price")) }; Th(attrs = { cls("n") }) { Text(tr("Total")) } } }
            Tbody {
                parts.forEach { p ->
                    Tr { Td { Text(p.name) }; Td(attrs = { cls("n") }) { Text(p.quantity.toString()) }; Td(attrs = { cls("n") }) { Text(formatMoney(p.unitPrice)) }; Td(attrs = { cls("n") }) { Text(formatMoney(p.total)) } }
                }
            }
        }
    }
}

/** Warranty terms of one offer line / order. "No warranty" is stated explicitly. */
@Composable
fun WarrantyBlock(w: Warranty) {
    Div(attrs = { cls("stack-sm") }) {
        Span(attrs = { cls("row-tight", if (w.provided) "t-ok" else "muted", "small", "strong") }) {
            Icon(if (w.provided) Icons.SHIELD_CHECK else Icons.SHIELD, 16); Text(tr("Warranty: {0}", w.summary))
        }
        if (w.provided) KeyValues(listOf(tr("Excludes") to w.exclusions, tr("Conditions") to w.conditions))
    }
}

/** "★ 4.6 (12)" with an accessible label. */
@Composable
fun Stars(average: Double?, count: Int?) {
    if (count == null || count == 0 || average == null) { Span(attrs = { cls("small", "muted") }) { Text(tr("No ratings yet")) }; return }
    val avg = (kotlin.math.round(average * 10) / 10).toString()
    Span(attrs = { cls("small", "row-tight"); attr("aria-label", tr("Rated {0} out of 5 from {1} ratings", avg, count)) }) {
        Span(attrs = { cls("stars"); attr("aria-hidden", "true") }) { Text("★") }
        Span(attrs = { cls("num", "strong"); attr("aria-hidden", "true") }) { Text(avg) }
        Span(attrs = { cls("muted"); attr("aria-hidden", "true") }) { Text("($count)") }
    }
}

@Composable
fun StarPicker(value: Int, onChange: (Int) -> Unit) {
    Div(attrs = { cls("star-picker"); attr("role", "group"); attr("aria-label", tr("Stars")) }) {
        (1..5).forEach { n ->
            Button(attrs = {
                attr("type", "button"); attr("aria-pressed", (n <= value).toString()); attr("aria-label", tr("{0} of 5", n))
                onClick { onChange(n) }
            }) { Text("★") }
        }
    }
}

/** Vertical timeline; each entry is (title, meta). */
@Composable
fun Timeline(entries: List<Pair<String, String>>) {
    Ul(attrs = { cls("timeline") }) {
        entries.forEach { (title, meta) ->
            Li { Div(attrs = { cls("strong", "small") }) { Text(title) }; Div(attrs = { cls("tiny", "muted") }) { Text(meta) } }
        }
    }
}
