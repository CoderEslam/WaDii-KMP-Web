package com.wadii.features.seller

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.shared.LedgerStatus
import com.wadii.ui.AlertBox
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Metrics
import com.wadii.ui.Page
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr

/** Listing quota and seller fees (API_V1 §11 `GET /me/seller`, §13 `POST /me/ledger/{id}/report-paid`). */
class SellerAccountScreen : Screen {
    override val key: ScreenKey get() = "SellerAccountScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<SellerAccountViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(Unit) { vm.onEvent(SellerAccountEvent.Appear) }

        Page(tr("Limits and fees"), subtitle = tr("How many listings you can run at once, and what you owe WaDii.")) {
            StateView(state.account, onRetry = { vm.onEvent(SellerAccountEvent.Refresh) }) { acc ->
                Sheet(tr("Your listing limit")) {
                    Div(attrs = { cls("stack-sm") }) {
                        Metrics(listOf(
                            tr("Active or in review") to tr("{0} of {1}", acc.activeListings, acc.maxActiveListings),
                            tr("You can still submit") to acc.remaining.toString(),
                            tr("Fees due") to formatMoney(acc.feesDue)
                        ))
                        P(attrs = { cls("prose") }) {
                            Text(
                                if (acc.remaining == 0) tr("You have {0} of {1} listings active or waiting for review, so you can't submit another one now. Mark one sold or close it to free a place.", acc.activeListings, acc.maxActiveListings)
                                else tr("You have {0} of {1} listings active or waiting for review. You can submit {2} more.", acc.activeListings, acc.maxActiveListings, acc.remaining)
                            )
                        }
                        Span(attrs = { cls("small", "muted") }) { Text(quotaSentence()) }
                    }
                }

                Sheet(tr("Seller fees")) {
                    Div(attrs = { cls("stack") }) {
                        P(attrs = { cls("prose", "small") }) { Text(sellerFeeSentence()) }
                        if (acc.fees.any { it.status == LedgerStatus.DUE }) {
                            AlertBox(tr("Pay WaDii outside the app, then press \"Report as paid\". Reporting doesn't settle a fee: WaDii confirms the payment and marks it settled."), Tone.WARN)
                        }
                        if (acc.fees.isEmpty()) {
                            EmptyState(tr("No seller fees"), tr("Fees appear here when one of your listings is charged."), Icons.RECEIPT)
                        } else Div(attrs = { cls("table-wrap") }) {
                            Table(attrs = { cls("table") }) {
                                Thead {
                                    Tr {
                                        Th { Text(tr("Fee")) }
                                        Th { Text(tr("Listing")) }
                                        Th { Text(tr("Date")) }
                                        Th(attrs = { cls("n") }) { Text(tr("Amount")) }
                                        Th { Text(tr("Status")) }
                                        Th { Text(tr("Action")) }
                                    }
                                }
                                Tbody {
                                    acc.fees.forEach { fee ->
                                        Tr {
                                            Td {
                                                Div(attrs = { cls("stack-sm") }) {
                                                    Span { Text(fee.type.label) }
                                                    fee.ruleDescription?.let { Span(attrs = { cls("tiny", "muted") }) { Text(it) } }
                                                }
                                            }
                                            Td {
                                                val lid = fee.listingId
                                                if (lid != null) QuietButton(tr("Listing #{0}", lid), small = true) { navigator.push(ListingDetailScreen(lid)) }
                                                else Text("—")
                                            }
                                            Td {
                                                Div(attrs = { cls("stack-sm") }) {
                                                    Span { Text(formatDate(fee.createdAt)) }
                                                    fee.dueDate?.let { Span(attrs = { cls("tiny", "muted") }) { Text(tr("Due {0}", formatDate(it))) } }
                                                    fee.reportedAt?.let { Span(attrs = { cls("tiny", "muted") }) { Text(tr("Reported {0}", formatDate(it))) } }
                                                }
                                            }
                                            Td(attrs = { cls("n") }) { Text(formatMoney(fee.amount, fee.currency)) }
                                            Td { Tag(fee.status.label, fee.status.tone) }
                                            Td {
                                                if (fee.status == LedgerStatus.DUE) SecondaryButton(tr("Report as paid"), small = true) { vm.onEvent(SellerAccountEvent.ReportPaid(fee)) }
                                                else if (fee.status == LedgerStatus.REPORTED_PAID) Span(attrs = { cls("tiny", "muted") }) { Text(tr("Waiting for WaDii to confirm")) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        state.reporting?.let { form ->
            ReportPaidDialog(form, onChange = { vm.onEvent(SellerAccountEvent.ReportChanged(it)) },
                onSubmit = { vm.onEvent(SellerAccountEvent.SubmitReport) }, onClose = { vm.onEvent(SellerAccountEvent.CloseReport) })
        }
    }
}
