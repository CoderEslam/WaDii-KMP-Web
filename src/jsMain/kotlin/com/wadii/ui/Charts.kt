package com.wadii.ui

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.wadii.core.i18n.I18n
import kotlinx.browser.document
import kotlinx.browser.window
import org.jetbrains.compose.web.dom.*
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Dashboard charts. Rules (dataviz skill): colour comes from the validated `--chart-1..5` slots in fixed
 * order, one y-axis, 2px lines, recessive grid, text in ink tokens (never the series colour), a legend for
 * two or more series, hover on every mark, and a screen-reader table for every chart.
 */
object ChartColor {
    const val C1 = "var(--chart-1)"
    const val C2 = "var(--chart-2)"
    const val C3 = "var(--chart-3)"
    const val C4 = "var(--chart-4)"
    const val C5 = "var(--chart-5)"
    val ordered = listOf(C1, C2, C3, C4, C5)
}

data class ChartSeries(val name: String, val color: String, val values: List<Int>)
data class ChartSlice(val label: String, val value: Int, val color: String)
data class ChartBar(val label: String, val value: Double, val display: String, val note: String? = null)

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** A round axis maximum (1, 2, 2.5, 5 × 10ⁿ) at or above [v]. */
private fun niceMax(v: Double): Double {
    if (v <= 4) return 4.0
    val exp = 10.0.pow(kotlin.math.floor(log10(v)))
    val f = v / exp
    val nice = when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 2.5 -> 2.5; f <= 5 -> 5.0; else -> 10.0 }
    return nice * exp
}

private fun fmt(v: Double): String = if (v == kotlin.math.floor(v)) v.toLong().toString() else ((v * 10).roundToInt() / 10.0).toString()

/** Hidden data table so every chart can be read without seeing it. */
@Composable
private fun ChartTable(caption: String, head: List<String>, rows: List<List<String>>) {
    Table(attrs = { classes("sr-only") }) {
        Caption { Text(caption) }
        Thead { Tr { head.forEach { Th { Text(it) } } } }
        Tbody { rows.forEach { r -> Tr { r.forEach { Td { Text(it) } } } } }
    }
}

@Composable
fun ChartLegend(items: List<Pair<String, String>>) {
    Div(attrs = { classes("legend") }) {
        items.forEach { (label, color) ->
            Span {
                Span(attrs = { classes("swatch"); style { property("background", color) } })
                Text(label)
            }
        }
    }
}

private fun showTip(tip: HTMLElement, host: HTMLElement, html: String, x: Double, y: Double) {
    tip.innerHTML = html
    tip.classList.add("show")
    val w = tip.offsetWidth.toDouble()
    val left = (x + 14).let { if (it + w > host.clientWidth) x - w - 14 else it }.coerceAtLeast(0.0)
    tip.style.left = "${left}px"
    tip.style.top = "${(y - 10).coerceAtLeast(0.0)}px"
}

/**
 * Multi-series daily line chart with a crosshair: hovering a day shows every series' value for it.
 * The first series also gets a faint area so the main measure reads first.
 */
@Composable
fun TrendChart(days: List<String>, dayLabels: List<String>, series: List<ChartSeries>, height: Int = 240, caption: String) {
    if (series.size > 1) {
        Div(attrs = { classes("mb-3") }) { ChartLegend(series.map { it.name to it.color }) }
    }
    key(days, series) {
        Div(attrs = {
            classes("chart")
            style { property("height", "${height}px") }
            attr("aria-hidden", "true")
            ref { host ->
                val tip = document.createElement("div") as HTMLElement
                tip.className = "chart-tip"
                var animated = false

                fun render() {
                    val w = host.clientWidth.toDouble().coerceAtLeast(200.0)
                    val h = height.toDouble()
                    val l = 34.0; val r = 10.0; val t = 10.0; val b = 24.0
                    val pw = w - l - r; val ph = h - t - b
                    val n = days.size
                    val yMax = niceMax(series.flatMap { it.values }.maxOrNull()?.toDouble() ?: 0.0)
                    fun x(i: Int) = l + if (n <= 1) pw / 2 else pw * i / (n - 1)
                    fun y(v: Int) = t + ph - ph * v / yMax

                    val sb = StringBuilder()
                    sb.append("<svg width=\"$w\" height=\"$h\" viewBox=\"0 0 $w $h\">")
                    for (k in 0..4) {
                        val gy = t + ph - ph * k / 4
                        sb.append("<line x1=\"$l\" x2=\"${w - r}\" y1=\"$gy\" y2=\"$gy\" style=\"stroke:var(--chart-grid)\" />")
                        sb.append("<text x=\"${l - 8}\" y=\"${gy + 4}\" text-anchor=\"end\">${fmt(yMax * k / 4)}</text>")
                    }
                    val every = max(1, ceil(n / (w / 70)).toInt())
                    dayLabels.forEachIndexed { i, lab ->
                        // Skip a regular tick that would crowd the always-shown last label.
                        if ((i % every == 0 && n - 1 - i >= every) || i == n - 1) {
                            val anchor = if (i == 0) "start" else if (i == n - 1) "end" else "middle"
                            sb.append("<text x=\"${x(i)}\" y=\"${h - 6}\" text-anchor=\"$anchor\">${esc(lab)}</text>")
                        }
                    }
                    series.firstOrNull()?.let { s0 ->
                        val pts = s0.values.mapIndexed { i, v -> "${x(i)},${y(v)}" }
                        sb.append("<path class=\"area\" d=\"M${x(0)},${t + ph} L${pts.joinToString(" L")} L${x(n - 1)},${t + ph} Z\" style=\"fill:${s0.color};opacity:.12\" />")
                    }
                    series.forEachIndexed { si, s ->
                        val d = "M" + s.values.mapIndexed { i, v -> "${x(i)},${y(v)}" }.joinToString(" L")
                        sb.append("<path class=\"line mark\" data-s=\"$si\" d=\"$d\" style=\"fill:none;stroke:${s.color};stroke-width:2;stroke-linejoin:round;stroke-linecap:round\" />")
                    }
                    sb.append("<line class=\"cross\" y1=\"$t\" y2=\"${t + ph}\" style=\"stroke:var(--chart-axis);stroke-dasharray:3 3;opacity:0\" />")
                    series.forEachIndexed { si, s ->
                        sb.append("<circle class=\"dot\" data-s=\"$si\" r=\"4.5\" style=\"fill:${s.color};stroke:var(--surface);stroke-width:2;opacity:0\" />")
                    }
                    sb.append("<rect class=\"hit\" x=\"$l\" y=\"$t\" width=\"$pw\" height=\"$ph\" />")
                    sb.append("</svg>")
                    host.innerHTML = sb.toString()
                    host.appendChild(tip)

                    val svg = host.querySelector("svg")!!
                    val cross = svg.querySelector(".cross")!!
                    val dots = svg.querySelectorAll(".dot")
                    val hit = svg.querySelector(".hit")!!
                    hit.addEventListener("pointermove", { ev: Event ->
                        val m = ev as MouseEvent
                        val rect = host.getBoundingClientRect()
                        val mx = m.clientX - rect.left
                        val i = if (n <= 1) 0 else (((mx - l) / pw) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                        cross.setAttribute("x1", "${x(i)}"); cross.setAttribute("x2", "${x(i)}")
                        cross.asDynamic().style.opacity = "1"
                        for (k in 0 until dots.length) {
                            val dot = dots.item(k) as Element
                            val s = series[k]
                            dot.setAttribute("cx", "${x(i)}"); dot.setAttribute("cy", "${y(s.values[i])}")
                            dot.asDynamic().style.opacity = "1"
                        }
                        val rows = series.joinToString("") { s ->
                            "<div class=\"row\"><span><span class=\"swatch\" style=\"background:${s.color}\"></span> ${esc(s.name)}</span><b>${s.values[i]}</b></div>"
                        }
                        showTip(tip, host, "<div style=\"margin-bottom:4px\"><b>${esc(dayLabels[i])}</b></div>$rows", x(i), m.clientY - rect.top)
                    })
                    hit.addEventListener("pointerleave", { _: Event ->
                        tip.classList.remove("show")
                        cross.asDynamic().style.opacity = "0"
                        for (k in 0 until dots.length) (dots.item(k) as Element).asDynamic().style.opacity = "0"
                    })

                    if (!animated && Motion.enabled) {
                        animated = true
                        val gsap = Motion.gsap
                        val lines = svg.querySelectorAll(".line")
                        for (k in 0 until lines.length) {
                            val p = lines.item(k).asDynamic()
                            val len = p.getTotalLength() as Double
                            gsap.fromTo(p, obj("strokeDasharray" to len, "strokeDashoffset" to len),
                                obj("strokeDashoffset" to 0, "duration" to 1.4, "delay" to k * 0.15, "ease" to "power2.inOut",
                                    "clearProps" to "strokeDasharray,strokeDashoffset"))
                        }
                        svg.querySelector(".area")?.let { gsap.from(it, obj("opacity" to 0, "duration" to 1.2, "delay" to 0.5)) }
                    }
                }

                render()
                val ro = construct(window.asDynamic().ResizeObserver, { render() })
                ro.observe(host)
                onDispose { ro.disconnect(); Motion.gsap?.killTweensOf(host.querySelectorAll("path")) }
            }
        })
    }
    ChartTable(caption, listOf(tr("Day")) + series.map { it.name }, days.indices.map { i -> listOf(dayLabels[i]) + series.map { it.values[i].toString() } })
}

/** Part-to-whole ring with the total in the middle and a legend with counts and shares. */
@Composable
fun DonutChart(slices: List<ChartSlice>, centerLabel: String, caption: String, size: Int = 184) {
    val total = slices.sumOf { it.value }
    // Always stacked: the donut usually sits in a narrow column, where a side legend would overflow.
    Div(attrs = { classes("flex", "flex-col", "items-center", "gap-5") }) {
        key(slices) {
            Div(attrs = {
                classes("chart", "flex-shrink-0")
                style { property("width", "${size}px"); property("height", "${size}px") }
                attr("aria-hidden", "true")
                ref { host ->
                    val tip = document.createElement("div") as HTMLElement
                    tip.className = "chart-tip"
                    val c = size / 2.0
                    val rr = c - 16
                    val circ = 2 * PI * rr
                    val sb = StringBuilder("<svg width=\"$size\" height=\"$size\" viewBox=\"0 0 $size $size\">")
                    sb.append("<circle cx=\"$c\" cy=\"$c\" r=\"$rr\" style=\"fill:none;stroke:var(--chart-track);stroke-width:22\" />")
                    var offset = 0.0
                    val shown = slices.filter { it.value > 0 }
                    shown.forEachIndexed { i, s ->
                        val len = circ * s.value / max(1, total)
                        val seg = if (shown.size > 1) (len - 2).coerceAtLeast(0.5) else len
                        sb.append("<circle class=\"mark seg\" data-i=\"$i\" data-len=\"$seg\" cx=\"$c\" cy=\"$c\" r=\"$rr\" transform=\"rotate(-90 $c $c)\" " +
                            "style=\"fill:none;stroke:${s.color};stroke-width:22;stroke-dasharray:$seg ${circ - seg};stroke-dashoffset:${-offset};cursor:pointer\" />")
                        offset += len
                    }
                    sb.append("<text x=\"$c\" y=\"${c - 2}\" text-anchor=\"middle\" style=\"font-size:30px;font-weight:700;fill:var(--heading);font-family:'Barlow Semi Condensed',Barlow,sans-serif\">$total</text>")
                    sb.append("<text x=\"$c\" y=\"${c + 18}\" text-anchor=\"middle\">${esc(centerLabel)}</text></svg>")
                    host.innerHTML = sb.toString()
                    host.appendChild(tip)

                    val segs = host.querySelectorAll(".seg")
                    for (k in 0 until segs.length) {
                        val el = segs.item(k) as Element
                        val s = shown[k]
                        el.addEventListener("pointermove", { ev: Event ->
                            val m = ev as MouseEvent
                            val rect = host.getBoundingClientRect()
                            host.classList.add("dim"); el.classList.add("on")
                            val pct = (s.value * 100.0 / max(1, total)).roundToInt()
                            showTip(tip, host, "<b>${esc(s.label)}</b><div>${s.value} · $pct%</div>", m.clientX - rect.left, m.clientY - rect.top)
                        })
                        el.addEventListener("pointerleave", { _: Event ->
                            host.classList.remove("dim"); el.classList.remove("on"); tip.classList.remove("show")
                        })
                    }
                    if (Motion.enabled) {
                        val g = Motion.gsap
                        g.from(host.querySelector("svg"), obj("rotation" to -90, "scale" to 0.85, "transformOrigin" to "50% 50%", "duration" to 1.1, "ease" to "power3.out"))
                        for (k in 0 until segs.length) {
                            val el = segs.item(k).asDynamic()
                            val seg = (el.getAttribute("data-len") as String).toDouble()
                            g.fromTo(el, obj("strokeDasharray" to "0 $circ"), obj("strokeDasharray" to "$seg ${circ - seg}", "duration" to 0.9, "delay" to 0.1 + k * 0.08, "ease" to "power2.out"))
                        }
                    }
                    onDispose { Motion.gsap?.killTweensOf(host.querySelectorAll("circle")) }
                }
            })
        }
        Div(attrs = { classes("flex-1", "w-full", "space-y-2") }) {
            slices.forEach { s ->
                val pct = if (total == 0) 0 else (s.value * 100.0 / total).roundToInt()
                Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "text-sm") }) {
                    Span(attrs = { classes("flex", "items-center", "gap-2", "text-body", "min-w-0") }) {
                        Span(attrs = { classes("swatch"); style { property("background", s.color) } })
                        Span(attrs = { classes("truncate") }) { Text(s.label) }
                    }
                    Span(attrs = { classes("tnum", "text-body-subtle", "whitespace-nowrap") }) {
                        B(attrs = { classes("text-heading", "font-semibold") }) { Text(s.value.toString()) }
                        Text("  $pct%")
                    }
                }
            }
        }
    }
    ChartTable(caption, listOf(tr("Group"), tr("Count"), tr("Share")), slices.map {
        listOf(it.label, it.value.toString(), "${if (total == 0) 0 else (it.value * 100.0 / total).roundToInt()}%")
    })
}

/** Ranked horizontal bars, one hue, value labels on every bar (so no tooltip is needed to read them). */
@Composable
fun BarList(rows: List<ChartBar>, color: String = ChartColor.C1, caption: String, emptyText: String? = null) {
    if (rows.isEmpty()) {
        P(attrs = { classes("text-sm", "text-body-subtle", "py-6", "text-center") }) { Text(emptyText ?: tr("Nothing to show yet.")) }
        return
    }
    val top = rows.maxOf { it.value }.coerceAtLeast(0.0001)
    key(rows) {
        Div(attrs = {
            classes("space-y-3")
            attr("aria-hidden", "true")
            ref { el ->
                var tw: dynamic = null
                var stop: () -> Unit = {}
                if (Motion.enabled) {
                    tw = Motion.gsap.from(el.querySelectorAll(".bar-fill"), obj(
                        "scaleX" to 0, "transformOrigin" to (if (I18n.isRtl) "right center" else "left center"), "duration" to 0.9, "stagger" to 0.06, "ease" to "power3.out", "paused" to true
                    ))
                    stop = whenVisible(el) { tw.play() }
                }
                onDispose { stop(); tw?.revert() }
            }
        }) {
            rows.forEach { row ->
                Div(attrs = { attr("title", "${row.label}: ${row.display}") }) {
                    Div(attrs = { classes("flex", "justify-between", "items-baseline", "gap-3", "text-sm", "mb-1") }) {
                        Span(attrs = { classes("text-body", "truncate") }) { Text(row.label) }
                        Span(attrs = { classes("tnum", "whitespace-nowrap") }) {
                            B(attrs = { classes("text-heading", "font-semibold") }) { Text(row.display) }
                            if (row.note != null) Span(attrs = { classes("text-body-subtle", "ms-1.5", "text-xs") }) { Text(row.note) }
                        }
                    }
                    Div(attrs = { classes("h-2", "rounded-full", "overflow-hidden"); style { property("background", "var(--chart-track)") } }) {
                        Div(attrs = {
                            classes("bar-fill", "h-full", "rounded-full")
                            style {
                                property("width", "${((row.value / top) * 100).coerceIn(2.0, 100.0)}%")
                                property("background", color)
                            }
                        })
                    }
                }
            }
        }
    }
    ChartTable(caption, listOf(tr("Item"), tr("Value")), rows.map { listOf(it.label, it.display) })
}

/** Vertical columns for a short ordered scale (e.g. 1–5 stars), counts on top of each column. */
@Composable
fun ColumnChart(rows: List<ChartBar>, color: String = ChartColor.C2, height: Int = 150, caption: String) {
    val top = rows.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
    key(rows) {
        Div(attrs = {
            classes("flex", "items-end", "gap-3")
            style { property("height", "${height}px") }
            attr("aria-hidden", "true")
            ref { el ->
                var tw: dynamic = null
                var stop: () -> Unit = {}
                if (Motion.enabled) {
                    tw = Motion.gsap.from(el.querySelectorAll(".col-fill"), obj(
                        "scaleY" to 0, "transformOrigin" to "center bottom", "duration" to 0.8, "stagger" to 0.07, "ease" to "back.out(1.4)", "paused" to true
                    ))
                    stop = whenVisible(el) { tw.play() }
                }
                onDispose { stop(); tw?.revert() }
            }
        }) {
            rows.forEach { row ->
                Div(attrs = { classes("flex-1", "flex", "flex-col", "items-center", "justify-end", "h-full", "gap-1"); attr("title", "${row.label}: ${row.display}") }) {
                    Span(attrs = { classes("text-xs", "font-semibold", "text-heading", "tnum") }) { Text(row.display) }
                    Div(attrs = {
                        classes("col-fill", "w-full", "max-w-[44px]")
                        style {
                            property("height", "${((row.value / top) * (height - 44)).coerceAtLeast(3.0)}px")
                            property("background", color)
                            property("border-radius", "4px 4px 0 0")
                        }
                    })
                    Span(attrs = { classes("text-xs", "text-body-subtle", "whitespace-nowrap") }) { Text(row.label) }
                }
            }
        }
    }
    ChartTable(caption, listOf(tr("Group"), tr("Count")), rows.map { listOf(it.label, it.display) })
}

/** One stacked bar for a split of a whole (e.g. accounts by role), with 2px gaps and a counted legend. */
@Composable
fun SegmentBar(slices: List<ChartSlice>, caption: String) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    key(slices) {
        Div(attrs = {
            classes("flex", "h-4", "rounded-full", "overflow-hidden", "gap-[2px]")
            style { property("background", "var(--chart-track)") }
            attr("aria-hidden", "true")
            ref { el ->
                var tw: dynamic = null
                if (Motion.enabled) tw = Motion.gsap.from(el.children, obj("scaleX" to 0, "transformOrigin" to (if (I18n.isRtl) "right center" else "left center"), "duration" to 0.9, "stagger" to 0.1))
                onDispose { tw?.revert() }
            }
        }) {
            slices.filter { it.value > 0 }.forEach { s ->
                Div(attrs = {
                    attr("title", "${s.label}: ${s.value}")
                    style { property("width", "${s.value * 100.0 / total}%"); property("background", s.color) }
                })
            }
        }
    }
    Div(attrs = { classes("mt-3", "legend") }) {
        slices.forEach { s ->
            Span {
                Span(attrs = { classes("swatch"); style { property("background", s.color) } })
                Text(s.label)
                B(attrs = { classes("text-heading", "tnum", "ms-1") }) { Text(s.value.toString()) }
            }
        }
    }
    ChartTable(caption, listOf(tr("Group"), tr("Count")), slices.map { listOf(it.label, it.value.toString()) })
}

/** A labelled rate (0–100%) with a thin meter: for funnel conversion and health ratios. */
@Composable
fun RateMeter(label: String, percent: Int, detail: String, color: String = ChartColor.C3) {
    Div {
        Div(attrs = { classes("flex", "justify-between", "items-baseline", "mb-1.5") }) {
            Span(attrs = { classes("text-sm", "text-body") }) { Text(label) }
            Span(attrs = { classes("font-display", "text-2xl", "font-bold", "text-heading", "tnum", "leading-none") }) {
                CountUp(percent.toDouble(), suffix = "%")
            }
        }
        Div(attrs = {
            classes("h-1.5", "rounded-full", "overflow-hidden")
            style { property("background", "var(--chart-track)") }
            attr("role", "meter"); attr("aria-valuemin", "0"); attr("aria-valuemax", "100"); attr("aria-valuenow", percent.toString()); attr("aria-label", label)
        }) {
            Div(attrs = {
                classes("bar-fill", "h-full", "rounded-full")
                style { property("width", "${percent.coerceIn(0, 100)}%"); property("background", color) }
                ref { el ->
                    var tw: dynamic = null
                    if (Motion.enabled) tw = Motion.gsap.from(el, obj("scaleX" to 0, "transformOrigin" to (if (I18n.isRtl) "right center" else "left center"), "duration" to 1.2, "ease" to "power3.out"))
                    onDispose { tw?.revert() }
                }
            })
        }
        P(attrs = { classes("text-xs", "text-body-subtle", "mt-1.5") }) { Text(detail) }
    }
}
