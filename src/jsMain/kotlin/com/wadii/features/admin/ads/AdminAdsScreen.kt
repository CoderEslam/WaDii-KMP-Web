package com.wadii.features.admin.ads

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.instantToLocalInput
import com.wadii.core.isPast
import com.wadii.core.rememberNow
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.admin.LoadAdminDashboard
import com.wadii.domain.shared.AdDailyStat
import com.wadii.domain.shared.AdStatus
import com.wadii.domain.shared.Advertisement
import com.wadii.features.admin.common.NoAccess
import com.wadii.features.admin.common.count
import com.wadii.features.admin.common.percent
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*

/** Advertisements (§21): create, edit, switch on and off, delete, and read daily impressions and clicks. */
class AdminAdsScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.MANAGE_ADS)) {
            PageHeader(tr("Advertisements"))
            NoAccess(tr("advertisements"), tr("Content and super admins"))
            return
        }
        val vm = koinScreenModel<AdminAdsViewModel>()
        val state by vm.state.collectAsState()
        val now = rememberNow()

        PageHeader(
            tr("Advertisements"),
            subtitle = tr("Ads show on the home screen while active and inside their dates, highest priority first."),
            actionLabel = tr("New ad"),
            actionIcon = Icons.PLUS,
            onAction = { vm.onEvent(AdminAdsEvent.New) }
        )

        Reveal(classes = "space-y-5") {
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                Chip(tr("All"), state.filter == null) { vm.onEvent(AdminAdsEvent.Filter(null)) }
                listOf(AdStatus.ACTIVE, AdStatus.INACTIVE, AdStatus.EXPIRED).forEach { s ->
                    Chip(s.label, state.filter == s) { vm.onEvent(AdminAdsEvent.Filter(s)) }
                }
            }
            Alert(
                AlertVariant.Brand,
                tr("Inactive ads stay off until you switch them on. Active ads past their end date expire automatically (checked every 15 minutes); to run one again, move its end date."),
            )
            PagedList(
                paged = state.ads,
                emptyIcon = Icons.MEGAPHONE,
                emptyTitle = when (state.filter) {
                    null -> tr("No ads yet")
                    AdStatus.ACTIVE -> tr("No active ads")
                    AdStatus.INACTIVE -> tr("No inactive ads")
                    AdStatus.EXPIRED -> tr("No expired ads")
                    else -> tr("No {0} ads", state.filter!!.label.lowercase())
                },
                emptyHint = if (state.filter == null) tr("Create one to promote a provider, an offer or a campaign on the home screen.") else null,
                onRetry = { vm.onEvent(AdminAdsEvent.Retry) },
                onLoadMore = { vm.onEvent(AdminAdsEvent.LoadMore) },
                containerClasses = "grid grid-cols-1 lg:grid-cols-2 gap-4",
                key = { it.id }
            ) { ad -> AdCard(ad, now) { vm.onEvent(it) } }
        }

        if (state.editorOpen) AdEditor(state) { vm.onEvent(it) }

        state.confirm?.let { c ->
            val (title, body, cta, danger) = when (c) {
                is AdConfirm.Delete -> Quad(tr("Delete \"{0}\"?", c.ad.title), tr("The ad and its daily statistics are removed for good. To pause it instead, deactivate it."), tr("Delete ad"), true)
                is AdConfirm.Status -> when (c.status) {
                    AdStatus.ACTIVE -> Quad(tr("Activate \"{0}\"?", c.ad.title), tr("It shows on the home screen whenever it's inside its dates."), tr("Activate"), false)
                    AdStatus.INACTIVE -> Quad(tr("Deactivate \"{0}\"?", c.ad.title), tr("It stops showing right away and stays off until you activate it again."), tr("Deactivate"), true)
                    else -> Quad(tr("Mark \"{0}\" as expired?", c.ad.title), tr("It stops showing. Expired ads come back if you edit them with a future end date."), tr("Mark expired"), true)
                }
            }
            ConfirmDialog(
                open = true, title = title, body = body, confirmLabel = cta, danger = danger, busy = state.busy,
                onConfirm = { vm.onEvent(AdminAdsEvent.Confirm) },
                onDismiss = { vm.onEvent(AdminAdsEvent.CancelConfirm) },
                extra = state.failure?.let { msg -> { Alert(AlertVariant.Danger, msg) } }
            )
        }

        state.stats?.let { (ad, stats) ->
            Modal(open = true, title = tr("Last {0} days", state.statsDays), onDismiss = { vm.onEvent(AdminAdsEvent.CloseStats) }) {
                P(attrs = { classes("font-semibold", "text-heading", "-mt-2") }) { Text(ad.title) }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    AdminAdsViewModel.STATS_PERIODS.forEach { days ->
                        Chip(tr("{0} days", days), state.statsDays == days) { vm.onEvent(AdminAdsEvent.StatsDays(days)) }
                    }
                }
                StateView(stats, skeleton = { LoadingSkeletons(1, "h-56") }) { rows -> AdStats(ad, rows, state.statsDays) }
            }
        }
    }
}

private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)

@Composable
private fun AdCard(ad: Advertisement, now: Double, onEvent: (AdminAdsEvent) -> Unit) {
    val ended = ad.endAt != null && isPast(ad.endAt, now)
    val upcoming = ad.startAt != null && !isPast(ad.startAt, now)
    Card(classes = "p-4 flex flex-col gap-3 h-full") {
        Div(attrs = { classes("flex", "gap-3") }) {
            Div(attrs = {
                classes("flex-shrink-0", "rounded-neu-default", "bg-surface-secondary", "overflow-hidden", "flex", "items-center", "justify-center", "text-body-subtle")
                style { property("width", "88px"); property("height", "88px") }
            }) {
                if (ad.imageUrl != null) Img(src = ad.imageUrl, alt = "", attrs = {
                    style { property("width", "100%"); property("height", "100%"); property("object-fit", "cover") }
                }) else Icon(Icons.IMAGE, 26)
            }
            Div(attrs = { classes("min-w-0", "flex-1") }) {
                Div(attrs = { classes("flex", "items-start", "justify-between", "gap-2") }) {
                    P(attrs = { classes("font-semibold", "text-heading", "break-words") }) { Text(ad.title) }
                    StatusPill(ad.status.label, ad.status.tone)
                }
                ad.advertiserName?.takeIf { it.isNotBlank() }?.let { P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) { Text(it) } }
                if (ad.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1", "line-clamp-2") }) { Text(ad.description) }
            }
        }
        Div(attrs = { classes("grid", "grid-cols-3", "gap-2", "text-center", "bg-surface-secondary", "rounded-neu-default", "py-2") }) {
            Metric(tr("Seen"), count(ad.impressions))
            Metric(tr("Clicks"), count(ad.clicks))
            Metric(tr("Click rate"), if (ad.impressions == 0L) "–" else percent(ad.clicks * 100.0 / ad.impressions))
        }
        P(attrs = { classes("text-xs", "text-body-subtle") }) {
            Text(listOf(
                tr("Priority {0}", ad.priority),
                when {
                    ad.startAt == null && ad.endAt == null -> tr("No date limits")
                    else -> tr("{0} to {1}", ad.startAt?.let { formatDate(it) } ?: tr("Now"), ad.endAt?.let { formatDate(it) } ?: tr("no end"))
                },
                when {
                    ad.status == AdStatus.ACTIVE && upcoming -> tr("starts later")
                    ad.status == AdStatus.ACTIVE && ended -> tr("ended, expires at the next check")
                    else -> null
                }
            ).filterNotNull().joinToString(" · "))
        }
        ad.targetUrl?.let { url ->
            A(href = url, attrs = { attr("target", "_blank"); attr("rel", "noopener noreferrer"); classes("text-sm", "text-fg-brand", "truncate", "inline-flex", "items-center", "gap-1") }) {
                Icon(Icons.EXTERNAL, 14); Text(url)
            }
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-auto", "pt-1") }) {
            SecondaryButton(tr("Edit"), icon = Icons.PENCIL) { onEvent(AdminAdsEvent.Edit(ad)) }
            if (ad.status == AdStatus.ACTIVE) {
                SecondaryButton(tr("Deactivate"), icon = Icons.PAUSE) { onEvent(AdminAdsEvent.Ask(AdConfirm.Status(ad, AdStatus.INACTIVE))) }
            } else if (!ended) {
                SuccessButton(tr("Activate"), icon = Icons.PLAY) { onEvent(AdminAdsEvent.Ask(AdConfirm.Status(ad, AdStatus.ACTIVE))) }
            }
            if (ad.status != AdStatus.EXPIRED) {
                GhostButton(tr("Mark expired"), icon = Icons.TIMER) { onEvent(AdminAdsEvent.Ask(AdConfirm.Status(ad, AdStatus.EXPIRED))) }
            }
            GhostButton(tr("Stats"), icon = Icons.BAR_CHART) { onEvent(AdminAdsEvent.Stats(ad)) }
            GhostButton(tr("Delete"), icon = Icons.TRASH) { onEvent(AdminAdsEvent.Ask(AdConfirm.Delete(ad))) }
        }
        if (ad.status != AdStatus.ACTIVE && ended) {
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Its end date has passed. Edit it with a later end date to run it again.")) }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Div {
        P(attrs = { classes("font-display", "text-lg", "font-bold", "text-heading", "tnum", "leading-tight") }) { Text(value) }
        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(label) }
    }
}

@Composable
private fun AdEditor(state: AdminAdsState, onEvent: (AdminAdsEvent) -> Unit) {
    val ad = state.editing
    var form by remember(ad) {
        mutableStateOf(
            if (ad == null) AdForm() else AdForm(
                title = ad.title, description = ad.description, imageUrl = ad.imageUrl.orEmpty(), targetUrl = ad.targetUrl.orEmpty(),
                advertiserName = ad.advertiserName.orEmpty(), priority = ad.priority.toString(),
                startAt = instantToLocalInput(ad.startAt), endAt = instantToLocalInput(ad.endAt)
            )
        )
    }
    val e = state.errors
    Modal(
        open = true,
        title = if (ad == null) tr("New ad") else tr("Edit ad"),
        variant = ModalVariant.Form,
        onDismiss = { onEvent(AdminAdsEvent.CloseEditor) },
        footer = {
            SecondaryButton(tr("Cancel"), disabled = state.busy) { onEvent(AdminAdsEvent.CloseEditor) }
            PrimaryButton(if (ad == null) tr("Create ad") else tr("Save changes"), loading = state.busy) { onEvent(AdminAdsEvent.Save(form)) }
        }
    ) {
        InputField(tr("Title"), form.title, required = true, error = e["title"]) { form = form.copy(title = it) }
        TextArea(tr("Description"), form.description, rows = 3, error = e["description"]) { form = form.copy(description = it) }
        InputField(tr("Advertiser"), form.advertiserName, placeholder = tr("Who the ad is for"), error = e["advertiserName"]) { form = form.copy(advertiserName = it) }
        InputField(tr("Image link"), form.imageUrl, placeholder = "https://", type = "url", error = e["imageUrl"], hint = tr("A public image address, shown as the banner.")) { form = form.copy(imageUrl = it) }
        if (form.imageUrl.startsWith("http")) {
            Img(src = form.imageUrl, alt = tr("Preview"), attrs = { classes("w-full", "h-32", "object-cover", "rounded-neu-default", "border", "border-default") })
        }
        InputField(tr("Link when clicked"), form.targetUrl, placeholder = "https://", type = "url", error = e["targetUrl"]) { form = form.copy(targetUrl = it) }
        InputField(tr("Priority"), form.priority, type = "number", error = e["priority"], hint = tr("Higher numbers show first.")) { form = form.copy(priority = it) }
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
            InputField(tr("Starts"), form.startAt, type = "datetime-local", error = e["startAt"], hint = tr("Empty: right away")) { form = form.copy(startAt = it) }
            InputField(tr("Ends"), form.endAt, type = "datetime-local", error = e["endAt"], hint = tr("Empty: no end")) { form = form.copy(endAt = it) }
        }
        if (ad?.status == AdStatus.EXPIRED) Note(tr("Saving with a future end date (or none) makes this ad active again."))
        state.failure?.let { Alert(AlertVariant.Danger, it) }
    }
}

@Composable
private fun Note(text: String) = com.wadii.features.admin.common.Note(text)

/** Daily impressions and clicks; days without traffic are zero (the server only returns days with events). */
@Composable
private fun AdStats(ad: Advertisement, rows: List<AdDailyStat>, period: Int) {
    val days = remember(period) { LoadAdminDashboard.lastDays(period) }
    val byDay = rows.associateBy { it.day.take(10) }
    val impressions = days.map { (byDay[it]?.impressions ?: 0L).toInt() }
    val clicks = days.map { (byDay[it]?.clicks ?: 0L).toInt() }
    val ti = impressions.sum().toLong()
    val tc = clicks.sum().toLong()
    Div(attrs = { classes("grid", "grid-cols-3", "gap-3") }) {
        Metric(tr("Seen"), count(ti))
        Metric(tr("Clicks"), count(tc))
        Metric(tr("Click rate"), if (ti == 0L) "–" else percent(tc * 100.0 / ti))
    }
    if (ti == 0L && tc == 0L) {
        EmptyState(Icons.BAR_CHART, tr("No traffic in this period"), tr("Impressions and clicks are counted when the ad shows on the home screen."))
    } else {
        TrendChart(
            days = days,
            dayLabels = days.map { formatDate(it).substringBeforeLast(' ') },
            series = listOf(ChartSeries(tr("Impressions"), ChartColor.C1, impressions), ChartSeries(tr("Clicks"), ChartColor.C2, clicks)),
            height = 220,
            caption = tr("Daily impressions and clicks of {0}", ad.title)
        )
    }
    P(attrs = { classes("text-xs", "text-body-subtle") }) {
        Text(tr("All time: {0} seen, {1} clicks. Created {2}.", count(ad.impressions), count(ad.clicks), formatDateTime(ad.createdAt)))
    }
}
