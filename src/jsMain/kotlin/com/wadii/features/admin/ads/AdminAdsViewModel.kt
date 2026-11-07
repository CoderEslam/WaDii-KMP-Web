package com.wadii.features.admin.ads

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.core.Paged
import com.wadii.core.epochOf
import com.wadii.core.i18n.tr
import com.wadii.core.localInputToInstant
import com.wadii.domain.shared.AdDailyStat
import com.wadii.domain.shared.AdDraft
import com.wadii.domain.shared.AdStatus
import com.wadii.domain.shared.Advertisement
import com.wadii.domain.shared.AdsRepository
import com.wadii.features.admin.common.AdminViewModel
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The ad form as typed (datetime-local values in the admin's zone). */
data class AdForm(
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val targetUrl: String = "",
    val advertiserName: String = "",
    val priority: String = "0",
    val startAt: String = "",
    val endAt: String = ""
)

sealed interface AdConfirm {
    data class Delete(val ad: Advertisement) : AdConfirm
    data class Status(val ad: Advertisement, val status: AdStatus) : AdConfirm
}

data class AdminAdsState(
    val filter: AdStatus? = null,
    val ads: Paged<Advertisement> = Paged(),
    /** Open editor: null = closed; `editing == null` inside = creating. */
    val editorOpen: Boolean = false,
    val editing: Advertisement? = null,
    val confirm: AdConfirm? = null,
    val stats: Pair<Advertisement, RequestState<List<AdDailyStat>>>? = null,
    val statsDays: Int = AdminAdsViewModel.DEFAULT_STATS_DAYS,
    val busy: Boolean = false,
    val errors: Map<String, String> = emptyMap(),
    val failure: String? = null
)

sealed interface AdminAdsEvent {
    data class Filter(val status: AdStatus?) : AdminAdsEvent
    data object Retry : AdminAdsEvent
    data object LoadMore : AdminAdsEvent
    data object New : AdminAdsEvent
    data class Edit(val ad: Advertisement) : AdminAdsEvent
    data object CloseEditor : AdminAdsEvent
    data class Save(val form: AdForm) : AdminAdsEvent
    data class Ask(val confirm: AdConfirm) : AdminAdsEvent
    data object CancelConfirm : AdminAdsEvent
    data class StatsDays(val days: Int) : AdminAdsEvent
    data object Confirm : AdminAdsEvent
    data class Stats(val ad: Advertisement) : AdminAdsEvent
    data object CloseStats : AdminAdsEvent
}

/** `/admin/advertisements` (§21) through the shared [AdsRepository]. CONTENT_ADMIN. */
class AdminAdsViewModel(private val ads: AdsRepository) : AdminViewModel<AdminAdsState, AdminAdsEvent>() {
    override val initialState get() = AdminAdsState()
    override val state: StateFlow<AdminAdsState> = _state.asStateFlow()
    private var job: Job? = null

    init { load(true) }

    override fun onEvent(event: AdminAdsEvent) {
        when (event) {
            is AdminAdsEvent.Filter -> { set { it.copy(filter = event.status) }; load(true) }
            AdminAdsEvent.Retry -> load(current.ads.items.isEmpty())
            AdminAdsEvent.LoadMore -> if (!current.ads.loading && !current.ads.endReached) load(false)
            AdminAdsEvent.New -> set { it.copy(editorOpen = true, editing = null, errors = emptyMap(), failure = null) }
            is AdminAdsEvent.Edit -> set { it.copy(editorOpen = true, editing = event.ad, errors = emptyMap(), failure = null) }
            AdminAdsEvent.CloseEditor -> if (!current.busy) set { it.copy(editorOpen = false, editing = null) }
            is AdminAdsEvent.Save -> save(event.form)
            is AdminAdsEvent.Ask -> set { it.copy(confirm = event.confirm, failure = null) }
            AdminAdsEvent.CancelConfirm -> if (!current.busy) set { it.copy(confirm = null, failure = null) }
            AdminAdsEvent.Confirm -> confirm()
            is AdminAdsEvent.Stats -> loadStats(event.ad, DEFAULT_STATS_DAYS)
            is AdminAdsEvent.StatsDays -> current.stats?.first?.let { loadStats(it, event.days) }
            AdminAdsEvent.CloseStats -> set { it.copy(stats = null) }
        }
    }

    private fun load(reset: Boolean) {
        job?.cancel()
        job = screenModelScope.launch {
            val s = current
            set { it.copy(ads = (if (reset) Paged() else it.ads).startLoading()) }
            when (val r = ads.adminList(s.filter, if (reset) 0 else s.ads.nextPage)) {
                is RequestState.Success -> set { it.copy(ads = it.ads.loaded(r.data, reset)) }
                is RequestState.Error -> set { it.copy(ads = it.ads.failed(r)) }
                else -> {}
            }
        }
    }

    private fun save(form: AdForm) = screenModelScope.launch {
        if (current.busy) return@launch
        val start = localInputToInstant(form.startAt)
        val end = localInputToInstant(form.endAt)
        val priority = form.priority.trim().ifEmpty { "0" }.toIntOrNull()
        val errors = buildMap {
            if (form.title.isBlank()) put("title", tr("Give the ad a title."))
            else if (form.title.trim().length > 200) put("title", tr("Keep it under {0} characters.", 200))
            if (form.description.length > 4000) put("description", tr("Keep it under {0} characters.", 4000))
            if (form.advertiserName.trim().length > 150) put("advertiserName", tr("Keep it under {0} characters.", 150))
            if (form.imageUrl.trim().length > 500) put("imageUrl", tr("Links can be up to {0} characters.", 500))
            if (form.targetUrl.trim().length > 500) put("targetUrl", tr("Links can be up to {0} characters.", 500))
            if (priority == null) put("priority", tr("Use a whole number."))
            listOf("imageUrl" to form.imageUrl, "targetUrl" to form.targetUrl).forEach { (k, v) ->
                if (v.isNotBlank() && !v.trim().startsWith("http://") && !v.trim().startsWith("https://")) put(k, tr("Use a full link starting with https://"))
            }
            if (start != null && end != null && (epochOf(end) ?: 0.0) <= (epochOf(start) ?: 0.0)) put("endAt", tr("The end must be after the start."))
        }
        if (errors.isNotEmpty()) { set { it.copy(errors = errors) }; return@launch }
        val draft = AdDraft(
            title = form.title.trim(),
            description = form.description.trim().ifEmpty { null },
            imageUrl = form.imageUrl.trim().ifEmpty { null },
            targetUrl = form.targetUrl.trim().ifEmpty { null },
            advertiserName = form.advertiserName.trim().ifEmpty { null },
            priority = priority,
            startAt = start,
            endAt = end
        )
        val editing = current.editing
        set { it.copy(busy = true, errors = emptyMap(), failure = null) }
        val r = if (editing == null) ads.create(draft) else ads.update(editing.id, draft)
        when (r) {
            is RequestState.Success -> {
                set { it.copy(busy = false, editorOpen = false, editing = null) }
                AppState.toast(if (editing == null) tr("Ad created. New ads start active and show inside their dates.") else tr("Ad saved."))
                load(true)
            }
            is RequestState.Error -> set { it.copy(busy = false, errors = r.details, failure = r.message.takeIf { r.details.isEmpty() }) }
            else -> {}
        }
    }

    private fun confirm() = screenModelScope.launch {
        val c = current.confirm ?: return@launch
        if (current.busy) return@launch
        set { it.copy(busy = true, failure = null) }
        val (r, message) = when (c) {
            is AdConfirm.Delete -> ads.delete(c.ad.id) to tr("Ad deleted.")
            is AdConfirm.Status -> ads.setStatus(c.ad.id, c.status) to when (c.status) {
                AdStatus.ACTIVE -> tr("Ad is now active.")
                AdStatus.INACTIVE -> tr("Ad is now inactive.")
                AdStatus.EXPIRED -> tr("Ad is now expired.")
                else -> tr("Ad is now {0}.", c.status.label.lowercase())
            }
        }
        when (r) {
            is RequestState.Success -> {
                set { it.copy(busy = false, confirm = null) }
                AppState.toast(message)
                load(true)
            }
            is RequestState.Error -> {
                set { it.copy(busy = false, failure = r.message) }
                load(true)
            }
            else -> {}
        }
    }

    private fun loadStats(ad: Advertisement, days: Int) = screenModelScope.launch {
        set { it.copy(stats = ad to RequestState.Loading, statsDays = days) }
        val r = ads.stats(ad.id, days)
        set { s -> if (s.stats?.first?.id == ad.id && s.statsDays == days) s.copy(stats = ad to r) else s }
    }

    companion object {
        const val DEFAULT_STATS_DAYS = 30
        val STATS_PERIODS = listOf(7, DEFAULT_STATS_DAYS, 90)
    }
}
