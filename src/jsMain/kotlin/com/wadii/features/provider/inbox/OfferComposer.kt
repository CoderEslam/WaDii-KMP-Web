package com.wadii.features.provider.inbox

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.LocalNavigator
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.ProviderRequestItem
import com.wadii.domain.shared.WarrantyCoverage
import com.wadii.features.provider.branches.ProviderBranchesScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.CheckField
import com.wadii.ui.Divider
import com.wadii.ui.Icons
import com.wadii.ui.IconButton
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PrimaryButton
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Segmented
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H3
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/**
 * The offer composer: one line per open service item, each with an "I can do this" switch, prices, parts, timing
 * and an explicit warranty choice. Prices shown here are a preview; the saved offer shows the server's Pricing.
 */
@Composable
fun OfferComposer(
    draft: OfferDraft,
    items: List<ProviderRequestItem>,
    branches: RequestState<List<Branch>>,
    sending: Boolean,
    onEvent: (ProviderRequestEvent) -> Unit
) {
    val cfg = Catalog.config
    val change: (OfferDraft) -> Unit = { onEvent(ProviderRequestEvent.DraftChanged(it)) }
    Sheet(if (draft.editingOfferId == null) tr("Write your offer") else tr("Edit your offer")) {
        Div(attrs = { cls("stack") }) {
            draft.errors["form"]?.let { msg ->
                AlertBox(msg, Tone.BAD, title = tr("The offer wasn't sent")) {
                    val other = draft.errors.filterKeys { it != "form" && !it.startsWith("line.") && it !in setOf("branchId", "validHours", "lines") }
                    other.forEach { (k, v) -> Span(attrs = { cls("small") }) { Text("$k: $v") } }
                }
            }
            when (branches) {
                is RequestState.Idle, is RequestState.Loading -> Skeleton(rows = 1, blocks = false)
                is RequestState.Error -> AlertBox(branches.message, Tone.BAD, title = tr("Your branches didn't load"))
                is RequestState.Success -> if (branches.data.isEmpty()) {
                    val navigator = LocalNavigator.current
                    AlertBox(tr("Offers are tied to a branch. Add an active branch with working hours first."), Tone.WARN, title = tr("No active branch")) {
                        if (navigator != null) Div { SecondaryButton(tr("Manage branches"), icon = Icons.MAP_PIN, small = true) { navigator.push(ProviderBranchesScreen()) } }
                    }
                } else Div(attrs = { cls("grid-2") }) {
                    SelectField(tr("Branch"), draft.branchId, branches.data.map { it.id.toString() to "${it.name} · ${Catalog.areaName(it.areaId)}" },
                        { change(draft.copy(branchId = it, errors = draft.errors - "branchId")) },
                        error = draft.errors["branchId"], required = true, emptyLabel = tr("Pick a branch"))
                    NumberField(tr("Offer valid for (hours)"), draft.validHours, { change(draft.copy(validHours = it, errors = draft.errors - "validHours")) },
                        hint = tr("Between {0} and {1} hours. The offer can't stay open past the request's response deadline.", cfg.offerValidityMinHours, cfg.offerValidityMaxHours),
                        error = draft.errors["validHours"], required = true, integer = true)
                }
            }
            TextAreaField(tr("Notes for the customer"), draft.notes, { change(draft.copy(notes = it)) }, rows = 2, maxLength = 1000,
                hint = tr("Optional. Shown with every line of this offer."))
            draft.errors["lines"]?.let { AlertBox(it, Tone.BAD) }
            draft.lines.forEach { line ->
                val item = items.firstOrNull { it.id == line.itemId }
                Divider()
                LineEditor(line, item, draft.errors) { onEvent(ProviderRequestEvent.LineChanged(it)) }
            }
            Divider()
            Div(attrs = { cls("form-actions") }) {
                SecondaryButton(tr("Cancel"), enabled = !sending) { onEvent(ProviderRequestEvent.CloseComposer) }
                PrimaryButton(if (draft.editingOfferId == null) tr("Send offer") else tr("Save offer changes"), icon = Icons.SEND, loading = sending,
                    enabled = branches is RequestState.Success && branches.data.isNotEmpty()) { onEvent(ProviderRequestEvent.SendOffer) }
            }
        }
    }
}

@Composable
private fun LineEditor(line: LineDraft, item: ProviderRequestItem?, errors: Map<String, String>, onChange: (LineDraft) -> Unit) {
    val p = "line.${line.itemId}."
    fun err(field: String) = errors["$p$field"]
    Div(attrs = { cls("stack") }) {
        Div(attrs = { cls("stack-sm") }) {
            H3(attrs = { cls("strong") }) { Text(item?.category?.name ?: tr("Service #{0}", line.itemId)) }
            item?.description?.takeIf { it.isNotBlank() }?.let { Muted(it, small = false) }
        }
        CheckField(tr("I can do this"), line.available, { onChange(line.copy(available = it)) },
            hint = if (line.available) null else tr("The customer sees that you can't take this service right now. No price needed."))
        if (!line.available) {
            TextField(tr("Reason (optional)"), line.notes, { onChange(line.copy(notes = it)) }, maxLength = 500)
            return@Div
        }
        Div(attrs = { cls("grid-3") }) {
            NumberField(tr("Service price"), line.servicePrice, { onChange(line.copy(servicePrice = it)) }, error = err("servicePrice"), required = true)
            NumberField(tr("Labour cost"), line.laborCost, { onChange(line.copy(laborCost = it)) }, error = err("laborCost"))
            NumberField(tr("Discount"), line.discount, { onChange(line.copy(discount = it)) }, error = err("discount"))
        }
        PartsEditor(line, err("parts"), onChange)
        Div(attrs = { cls("grid-2") }) {
            NumberField(tr("Estimated time (minutes)"), line.estimatedMinutes, { onChange(line.copy(estimatedMinutes = it)) }, error = err("estimatedMinutes"), integer = true)
            TextField(tr("Proposed start"), line.proposedStart, { onChange(line.copy(proposedStart = it)) }, type = "datetime-local",
                hint = tr("Optional. The customer can accept it as the appointment."), error = err("proposedStart"))
        }
        TextField(tr("Line notes"), line.notes, { onChange(line.copy(notes = it)) }, maxLength = 500)
        WarrantyEditor(line, err("warrantyDays"), onChange)
        line.previewSubtotal?.let { v ->
            Div(attrs = { cls("row-between") }) {
                Span(attrs = { cls("small", "muted") }) { Text(tr("Estimate before WaDii fees — the server calculates the final price")) }
                Span(attrs = { cls("num", "strong") }) { Text(formatMoney(v)) }
            }
        }
    }
}

@Composable
private fun PartsEditor(line: LineDraft, error: String?, onChange: (LineDraft) -> Unit) {
    Div(attrs = { cls("stack-sm") }) {
        Span(attrs = { cls("label") }) { Text(tr("Parts")) }
        if (line.parts.isEmpty()) Muted(tr("No parts on this line."))
        line.parts.forEachIndexed { i, row ->
            fun set(r: PartRow) = onChange(line.copy(parts = line.parts.mapIndexed { j, old -> if (j == i) r else old }))
            Div(attrs = { cls("row", "row-top") }) {
                Div(attrs = { cls("grow") }) { TextField(tr("Part {0} name", i + 1), row.name, { set(row.copy(name = it)) }, maxLength = 120) }
                Div(attrs = { style { property("width", "96px") } }) { NumberField(tr("Qty"), row.quantity, { set(row.copy(quantity = it)) }, integer = true) }
                Div(attrs = { style { property("width", "140px") } }) { NumberField(tr("Unit price"), row.unitPrice, { set(row.copy(unitPrice = it)) }) }
                IconButton(Icons.TRASH, tr("Remove part {0}", i + 1)) { onChange(line.copy(parts = line.parts.filterIndexed { j, _ -> j != i })) }
            }
        }
        if (error != null) Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(error) }
        Div { QuietButton(tr("Add part"), icon = Icons.PLUS, small = true) { onChange(line.copy(parts = line.parts + PartRow())) } }
    }
}

@Composable
private fun WarrantyEditor(line: LineDraft, daysError: String?, onChange: (LineDraft) -> Unit) {
    Div(attrs = { cls("stack-sm") }) {
        Span(attrs = { cls("label") }) { Text(tr("Warranty")) }
        Segmented(tr("Warranty"), listOf("no" to tr("No warranty"), "yes" to tr("Warranty")), if (line.warrantyProvided) "yes" else "no") {
            onChange(line.copy(warrantyProvided = it == "yes"))
        }
        if (line.warrantyProvided) {
            Div(attrs = { cls("grid-2") }) {
                NumberField(tr("Duration (days)"), line.warrantyDays, { onChange(line.copy(warrantyDays = it)) }, error = daysError, required = true, integer = true,
                    hint = tr("1 to 3650 days."))
                SelectField(tr("Covers"), line.coverage.name, coverages.map { it.name to it.label }, { v ->
                    coverages.firstOrNull { it.name == v }?.let { onChange(line.copy(coverage = it)) }
                }, required = true)
            }
            TextField(tr("Exclusions"), line.exclusions, { onChange(line.copy(exclusions = it)) }, maxLength = 500, hint = tr("Optional. What the warranty doesn't cover."))
            TextField(tr("Conditions"), line.conditions, { onChange(line.copy(conditions = it)) }, maxLength = 500, hint = tr("Optional. E.g. keep the receipt, no third-party repairs."))
        } else Muted(tr("The customer sees \"No warranty\" on this line."))
    }
}

private val coverages = listOf(WarrantyCoverage.PARTS, WarrantyCoverage.LABOR, WarrantyCoverage.PARTS_AND_LABOR)
