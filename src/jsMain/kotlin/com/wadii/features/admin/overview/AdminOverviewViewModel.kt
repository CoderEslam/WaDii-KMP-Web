package com.wadii.features.admin.overview

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.todayDate
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminSummary
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.js.Date

data class AdminOverviewState(
    val from: String = daysAgo(30),
    val to: String = todayDate(),
    val rangeError: String? = null,
    val summary: RequestState<AdminSummary> = RequestState.Idle
)

sealed interface AdminOverviewEvent {
    data class FromChanged(val value: String) : AdminOverviewEvent
    data class ToChanged(val value: String) : AdminOverviewEvent
    data class Preset(val days: Int) : AdminOverviewEvent
    data object Apply : AdminOverviewEvent
}

class AdminOverviewViewModel(private val repo: AdminRepository) : BaseViewModel<AdminOverviewState, AdminOverviewEvent>() {
    override val initialState: AdminOverviewState get() = AdminOverviewState()
    override val state: StateFlow<AdminOverviewState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: AdminOverviewEvent) {
        when (event) {
            is AdminOverviewEvent.FromChanged -> updateState { it.copy(from = event.value, rangeError = null) }
            is AdminOverviewEvent.ToChanged -> updateState { it.copy(to = event.value, rangeError = null) }
            is AdminOverviewEvent.Preset -> {
                _state.value = _state.value.copy(from = daysAgo(event.days), to = todayDate(), rangeError = null)
                load()
            }
            AdminOverviewEvent.Apply -> load()
        }
    }

    private fun load() {
        val s = _state.value
        if (s.from.isNotBlank() && s.to.isNotBlank() && s.from > s.to) {
            updateState { it.copy(rangeError = tr("The start date must be on or before the end date.")) }
            return
        }
        screenModelScope.launch {
            updateState { it.copy(summary = RequestState.Loading) }
            val r = repo.summary(s.from, s.to)
            updateState { it.copy(summary = r) }
        }
    }
}

/** `yyyy-MM-dd` of [n] days before today, local zone. */
fun daysAgo(n: Int): String {
    val d = Date(Date.now() - n * 86_400_000.0)
    return "${d.getFullYear()}-${(d.getMonth() + 1).toString().padStart(2, '0')}-${d.getDate().toString().padStart(2, '0')}"
}
