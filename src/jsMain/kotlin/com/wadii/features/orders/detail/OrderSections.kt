package com.wadii.features.orders.detail

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import com.wadii.core.epochOf
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.formatDateTime
import com.wadii.core.timeAgo
import com.wadii.domain.orders.Order
import com.wadii.domain.orders.OrderAttachment
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.PolicySource
import com.wadii.domain.shared.PolicyType
import com.wadii.features.orders.components.OrderSection
import com.wadii.features.orders.create.OrderLimits
import com.wadii.features.orders.create.sizeLabel
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

// ── Appointment (§8) ───────────────────────────────────────────────────────────────────────────────

@Composable
internal fun AppointmentTab(order: Order, s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit) {
    val party = order.relation == OrderRelation.CUSTOMER || order.relation == OrderRelation.ACCEPTED_PROVIDER
    val canSchedule = party && order.status == OrderStatus.ACCEPTED
    when (val a = s.appointment) {
        is RequestState.Success -> {
            val ap = a.data
            OrderSection(tr("Appointment"), Icons.CALENDAR, trailing = { StatusPill(ap.status.label, ap.status.tone) }) {
                Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
                    InfoRow(tr("Starts"), ap.scheduledStart?.let { formatDateTime(it) } ?: tr("Not set"), Icons.CALENDAR)
                    InfoRow(tr("Ends (estimate)"), ap.scheduledEnd?.let { formatDateTime(it) } ?: tr("Not set"), Icons.CLOCK)
                    ap.branchName?.let { InfoRow(tr("Branch"), it, Icons.MAP_PIN) }
                    ap.noShowReportedAt?.let { InfoRow(tr("No-show reported"), formatDateTime(it), Icons.FLAG) }
                }
                if (canSchedule && ap.status.isOpen) {
                    val start = epochOf(ap.scheduledStart)
                    val started = start != null && start <= now
                    Div(attrs = { classes("mt-4", "flex", "flex-wrap", "gap-2") }) {
                        SecondaryButton(tr("Reschedule"), icon = Icons.CALENDAR) { on(OrderDetailEvent.Open(OrderDialog.Schedule)) }
                        if (started) GhostButton(
                            if (order.relation == OrderRelation.CUSTOMER) tr("Provider didn't show up") else tr("Customer didn't show up"),
                            icon = Icons.FLAG
                        ) { on(OrderDetailEvent.Open(OrderDialog.NoShow)) }
                    }
                    P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) {
                        Text(tr("Rescheduling needs a reason and notifies the other party. A no-show can be reported 30 minutes after the start time."))
                    }
                }
            }
            if (ap.history.isNotEmpty()) {
                Div(attrs = { classes("mt-5") }) {
                    OrderSection(tr("Changes"), Icons.HISTORY) {
                        Ol(attrs = { classes("space-y-3") }) {
                            ap.history.reversed().forEach { c ->
                                Li(attrs = { classes("border-s-2", "border-default", "ps-3") }) {
                                    Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2") }) {
                                        StatusPill(c.newStatus.label, c.newStatus.tone)
                                        Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text(formatDateTime(c.at)) }
                                    }
                                    P(attrs = { classes("text-sm", "text-heading", "mt-1") }) {
                                        Text(when {
                                            c.oldStart != null && c.newStart != null && c.oldStart != c.newStart -> tr("{0} → {1}", formatDateTime(c.oldStart), formatDateTime(c.newStart))
                                            c.newStart != null -> formatDateTime(c.newStart)
                                            else -> ""
                                        })
                                    }
                                    c.reason?.takeIf { it.isNotBlank() }?.let { P(attrs = { classes("text-sm", "text-body") }) { Text(tr("Reason: {0}", it)) } }
                                }
                            }
                        }
                    }
                }
            }
        }
        is RequestState.Error -> {
            if (a.apiCode == "APPOINTMENT_NOT_FOUND") {
                EmptyState(
                    Icons.CALENDAR, tr("No appointment yet."),
                    if (canSchedule) tr("Pick a time that suits you both. It must fall inside the branch's working hours.") else tr("An appointment can be set while the order is accepted."),
                    actionLabel = if (canSchedule) tr("Set appointment") else null,
                    onAction = if (canSchedule) ({ on(OrderDetailEvent.Open(OrderDialog.Schedule)) }) else null
                )
            } else ErrorPanel(a) { on(OrderDetailEvent.RetryAppointment) }
        }
        else -> LoadingSkeletons(2, "h-24")
    }
}

// ── Policies (§13): always the order's snapshot, never the live provider policy ─────────────────────

@Composable
internal fun PoliciesTab(s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    P(attrs = { classes("text-sm", "text-body", "mb-4") }) {
        Text(tr("These terms were locked when the offer was accepted. Cancellation fees, no-shows, refunds, warranty and returns on this order follow them, even if the provider changes their policies later."))
    }
    StateView(s.policies, onRetry = { on(OrderDetailEvent.RetryPolicies) }) { list ->
        if (list.isEmpty()) {
            EmptyState(Icons.FILE, tr("No policies locked yet."), tr("They're copied onto the order the moment an offer is accepted."))
        } else {
            Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
                list.sortedBy { it.type.ordinal }.forEach { p ->
                    Card(classes = "p-4") {
                        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-2") }) {
                            Div {
                                P(attrs = { classes("font-semibold", "text-heading") }) { Text(tr("{0} policy", p.type.label)) }
                                if (p.type.describes.isNotBlank()) P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(p.type.describes) }
                            }
                            StatusPill(
                                when (p.source) { PolicySource.PROVIDER -> tr("Provider's"); PolicySource.PLATFORM -> tr("Platform default"); else -> tr("Unknown source") },
                                if (p.source == PolicySource.PROVIDER) Tone.Info else Tone.Neutral
                            )
                        }
                        if (p.numbers.isNotBlank()) P(attrs = { classes("text-sm", "font-medium", "text-heading", "mt-2") }) { Text(p.numbers.replaceFirstChar { it.uppercase() }) }
                        if (p.terms.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-2", "whitespace-pre-line", "break-words") }) { Text(p.terms) }
                        P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
                            Text(listOfNotNull(p.versionNo?.let { tr("Version {0}", it) }, p.createdAt?.let { tr("locked {0}", formatDateTime(it)) }).joinToString(" · ").ifBlank { tr("Snapshot") })
                        }
                    }
                }
            }
        }
    }
}

/** Explains the customer's cancellation cost from the CANCELLATION snapshot (server applies it). */
internal fun cancellationRule(s: OrderDetailState, order: Order): String? {
    if (order.status != OrderStatus.ACCEPTED) return null
    return when (order.relation) {
        OrderRelation.CUSTOMER -> {
            val policy = (s.policies as? RequestState.Success)?.data?.firstOrNull { it.type == PolicyType.CANCELLATION }
                ?: return tr("After acceptance the order's cancellation policy decides whether a fee is kept from your refund.")
            val fee = policy.feePercent ?: 0.0
            val pct = if (fee == kotlin.math.floor(fee)) fee.toInt().toString() else fee.toString()
            val hours = policy.freeCancellationHours ?: 0
            val appointment = (s.appointment as? RequestState.Success)?.data?.takeIf { it.status.isOpen }
            when {
                fee <= 0.0 -> tr("This order's cancellation policy has no fee: anything you paid is refunded in full.")
                appointment == null -> tr("No appointment is set, so canceling now refunds anything you paid in full. Once an appointment exists, canceling within {0} h of it keeps a {1}% fee.", hours, pct)
                else -> tr("Free until {0} h before the appointment ({1}). After that, {2}% of what you paid is kept as a fee; the rest is refunded. The refund is processed by the provider.", hours, formatDateTime(appointment.scheduledStart), pct)
            }
        }
        OrderRelation.ACCEPTED_PROVIDER -> tr("The customer gets a full refund of anything paid. A reason is required.")
        else -> null
    }
}

// ── Timeline ───────────────────────────────────────────────────────────────────────────────────────

@Composable
internal fun TimelineTab(s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    PagedList(
        paged = s.timeline,
        emptyIcon = Icons.HISTORY,
        emptyTitle = tr("Nothing recorded yet."),
        onRetry = { on(OrderDetailEvent.RetryTimeline) },
        onLoadMore = { on(OrderDetailEvent.MoreTimeline) },
        containerClasses = "relative space-y-0"
    ) { e ->
        Div(attrs = { classes("flex", "gap-3", "pb-5", "relative") }) {
            Div(attrs = { classes("flex", "flex-col", "items-center", "flex-shrink-0") }) {
                Span(attrs = {
                    classes("rounded-full", "mt-1.5", when (e.event.tone) {
                        Tone.Success -> "bg-success"; Tone.Danger -> "bg-danger"; Tone.Warning -> "bg-warning"; Tone.Brand -> "bg-brand"; else -> "bg-surface-quaternary"
                    })
                    style { property("width", "10px"); property("height", "10px") }
                })
                Span(attrs = { classes("flex-1", "bg-default", "mt-1"); style { property("width", "2px") } })
            }
            Div(attrs = { classes("min-w-0", "flex-1") }) {
                Div(attrs = { classes("flex", "flex-wrap", "items-baseline", "justify-between", "gap-x-3") }) {
                    P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) {
                        Text(if (e.event == com.wadii.domain.orders.TimelineEventType.UNKNOWN) e.wireEvent.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } else e.event.label)
                    }
                    Span(attrs = { classes("text-xs", "text-body-subtle", "tnum") }) { Text(formatDateTime(e.at)) }
                }
                P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("By {0}", e.actorRole.label.lowercase())) }
                e.details?.let { P(attrs = { classes("text-sm", "text-body", "mt-0.5", "break-words") }) { Text(it) } }
            }
        }
    }
}

// ── Attachments ────────────────────────────────────────────────────────────────────────────────────

@Composable
internal fun AttachmentsTab(order: Order, s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    val canAdd = order.relation == OrderRelation.CUSTOMER && !order.status.isTerminal
    val list = (s.attachments as? RequestState.Success)?.data
    OrderSection(tr("Photos and documents"), Icons.IMAGE, trailing = {
        if (list != null) Span(attrs = { classes("text-sm", "text-body-subtle", "tnum") }) { Text("${list.size} / ${OrderLimits.ATTACHMENTS}") }
    }) {
        P(attrs = { classes("text-sm", "text-body", "mb-3") }) {
            Text(tr("Visible to the customer, invited providers, the accepted provider and support only."))
        }
        if (canAdd && (list?.size ?: 0) < OrderLimits.ATTACHMENTS) {
            Div(attrs = { classes("mb-4") }) {
                FilePickerButton(tr("Add a file"), OrderLimits.ATTACHMENT_ACCEPT, s.upload) { on(OrderDetailEvent.Upload(it)) }
                P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) { Text(tr("JPG, PNG, WEBP or PDF, up to 10 MB.")) }
            }
        }
        StateView(s.attachments, onRetry = { on(OrderDetailEvent.RetryAttachments) }, skeleton = { LoadingSkeletons(1, "h-40") }) { files ->
            if (files.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("No files on this order.")) }
            else Div(attrs = { classes("grid", "grid-cols-2", "md:grid-cols-4", "gap-3") }) { files.forEach { AttachmentTile(it) } }
        }
    }
}

@Composable
private fun AttachmentTile(a: OrderAttachment) {
    Div(attrs = { classes("border", "border-default", "rounded-neu-default", "p-2", "flex", "flex-col", "gap-2") }) {
        if (a.isImage) PrivateFile(a.filePath, a.contentType, tr("Attachment {0}", a.id))
        else Div(attrs = { classes("h-40", "flex", "items-center", "justify-center", "bg-surface-secondary", "rounded-neu-default") }) {
            PrivateFile(a.filePath, a.contentType, "PDF")
        }
        P(attrs = { classes("text-xs", "text-body-subtle", "tnum") }) { Text(listOf(sizeLabel(a.sizeBytes), timeAgo(a.createdAt)).filter { it.isNotBlank() }.joinToString(" · ")) }
    }
}

// ── Cancellation and rating (overview) ─────────────────────────────────────────────────────────────

@Composable
internal fun CancellationCard(s: OrderDetailState) {
    when (val c = s.cancellation) {
        is RequestState.Success -> OrderSection(tr("Cancellation"), Icons.X_CIRCLE) {
            val x = c.data
            KeyValue(tr("Canceled by"), x.actorRole.label)
            KeyValue(tr("Status when canceled"), x.orderStatusAtCancel.label)
            x.at?.let { KeyValue(tr("When"), formatDateTime(it)) }
            P(attrs = { classes("text-sm", "text-heading", "mt-2") }) { Text(tr("Reason: {0}", x.reasonText?.takeIf { it.isNotBlank() } ?: tr("none given"))) }
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) { Text(tr("Any refunds created by the cancellation are listed under Payments.")) }
        }
        is RequestState.Loading -> LoadingSkeletons(1, "h-24")
        else -> {}
    }
}

@Composable
internal fun RatingCard(order: Order, s: OrderDetailState, on: (OrderDetailEvent) -> Unit) {
    val customer = order.relation == OrderRelation.CUSTOMER
    when (val r = s.rating) {
        is RequestState.Success -> OrderSection(if (customer) tr("Your rating") else tr("Customer rating"), Icons.STAR, trailing = {
            if (customer) GhostButton(tr("Edit"), icon = Icons.PENCIL) { on(OrderDetailEvent.Open(OrderDialog.Rate)) }
            if (customer || PermissionManager.can(Permission.MODERATE_RATINGS)) {
                GhostButton(tr("Delete"), icon = Icons.TRASH) { on(OrderDetailEvent.Open(OrderDialog.DeleteRating)) }
            }
        }) {
            Div(attrs = { classes("flex", "items-center", "gap-1", "text-fg-warning"); attr("aria-label", tr("{0} out of 5 stars", r.data.score)) }) {
                (1..5).forEach { n -> Span(attrs = { classes("text-2xl", "leading-none", if (n <= r.data.score) "text-fg-warning" else "text-fg-disabled") }) { Text("★") } }
            }
            if (r.data.comment.isNotBlank()) P(attrs = { classes("text-sm", "text-heading", "mt-2", "whitespace-pre-line", "break-words") }) { Text(r.data.comment) }
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) { Text(formatDateTime(r.data.updatedAt ?: r.data.createdAt)) }
        }
        is RequestState.Error -> if (r.code.code == 404 || r.apiCode == "NOT_FOUND" || r.apiCode == "RATING_NOT_FOUND") {
            if (customer) OrderSection(tr("Rate the provider"), Icons.STAR) {
                P(attrs = { classes("text-sm", "text-body", "mb-3") }) { Text(tr("How did it go? Your rating helps other customers choose. You can rate once and edit it later.")) }
                PrimaryButton(tr("Rate the provider"), icon = Icons.STAR) { on(OrderDetailEvent.Open(OrderDialog.Rate)) }
            }
        } else Alert(AlertVariant.Warning, tr("The rating couldn't load: {0}", r.message))

        is RequestState.Loading -> LoadingSkeletons(1, "h-20")
        else -> {}
    }
}
