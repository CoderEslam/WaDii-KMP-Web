package com.wadii.features.provider.components

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.LocalNavigator
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.provider.OfferLine
import com.wadii.domain.provider.ProviderOffer
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.PartsTable
import com.wadii.ui.PriceBreakdown
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tag
import com.wadii.ui.WarrantyBlock
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr

/** Compact table of an offer's lines: service, status and what the customer pays per line (server numbers, not summed). */
@Composable
fun OfferLinesTable(offer: ProviderOffer) {
    Div(attrs = { cls("table-wrap") }) {
        Table(attrs = { cls("table") }) {
            Thead { Tr { Th { Text(tr("Service")) }; Th { Text(tr("Status")) }; Th(attrs = { cls("n") }) { Text(tr("Customer pays")) } } }
            Tbody {
                offer.lines.forEach { l ->
                    Tr {
                        Td { Text(Catalog.categoryName(l.categoryCode)) }
                        Td { Tag(l.status.label, l.status.tone) }
                        Td(attrs = { cls("n") }) { Text(if (l.available) formatMoney(l.pricing.customerTotal) else "—") }
                    }
                }
            }
        }
    }
}

/** One line of my offer in full: server Pricing (with what WaDii deducts), parts, timing, warranty and the order link. */
@Composable
fun OfferLineDetail(line: OfferLine) {
    val navigator = LocalNavigator.current
    Div(attrs = { cls("offer", "stack-sm") }) {
        Div(attrs = { cls("offer-head") }) {
            Span(attrs = { cls("strong") }) { Text(Catalog.categoryName(line.categoryCode)) }
            Tag(line.status.label, line.status.tone)
        }
        if (!line.available) {
            Muted(tr("You marked this service as not available."))
            line.notes?.let { Muted(it) }
            return@Div
        }
        PriceBreakdown(line.pricing, forProvider = true)
        PartsTable(line.parts)
        KeyValues(listOf(
            tr("Estimated time") to line.estimatedMinutes?.let { tr("{0} min", it) },
            tr("Proposed start") to line.proposedStart?.let { formatDateTime(it) },
            tr("Notes") to line.notes
        ))
        WarrantyBlock(line.warranty)
        if (line.orderId != null && navigator != null) Div {
            SecondaryButton(tr("Open order #{0}", line.orderId), icon = Icons.WRENCH, small = true) { navigator.push(OrderDetailScreen(line.orderId)) }
        }
    }
}
