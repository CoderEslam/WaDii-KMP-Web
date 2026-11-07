package com.wadii.features.admin.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.Rating
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.ref
import com.wadii.features.admin.common.settle
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tag
import com.wadii.ui.Tone
import com.wadii.ui.cls
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

data class AdminRatingsState(
    val ratings: Paged<Rating> = Paged(),
    /** Rating ids with a hide / unhide call in flight. */
    val busy: Set<Long> = emptySet()
)

sealed interface AdminRatingsEvent {
    data object Refresh : AdminRatingsEvent
    data object More : AdminRatingsEvent
    data class Toggle(val rating: Rating) : AdminRatingsEvent
}

class AdminRatingsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminRatingsState, AdminRatingsEvent>() {
    override val initialState: AdminRatingsState get() = AdminRatingsState()
    override val state: StateFlow<AdminRatingsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminRatingsEvent) {
        when (event) {
            AdminRatingsEvent.Refresh -> load(reset = true)
            AdminRatingsEvent.More -> load(reset = false)
            is AdminRatingsEvent.Toggle -> toggle(event.rating)
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.ratings.loading || s.ratings.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.ratings
        _state.value = s.copy(ratings = current.startLoading())
        val r = repo.ratings(current.nextPage)
        if (g == generation) _state.value = _state.value.copy(ratings = current.after(r))
    }

    private fun toggle(rating: Rating) {
        if (rating.id in _state.value.busy) return
        screenModelScope.launch {
            _state.value = _state.value.copy(busy = _state.value.busy + rating.id)
            val err = if (rating.hidden) repo.unhideRating(rating.id).settle(tr("Rating shown again"))
            else repo.hideRating(rating.id).settle(tr("Rating hidden"))
            if (err != null) com.wadii.state.AppState.toast(err.message, isError = true)
            _state.value = _state.value.copy(busy = _state.value.busy - rating.id)
            load(reset = true)
        }
    }
}

/** Customer ratings of providers (API_V1 §14 Ratings): hide abusive ones. Content role. */
class AdminRatingsScreen : Screen {
    override val key: ScreenKey get() = "AdminRatingsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.CONTENT_ADMIN)) { NeedRole(tr("Ratings"), AdminRole.CONTENT_ADMIN); return }
        val vm = koinScreenModel<AdminRatingsViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Ratings"), subtitle = tr("Hide a rating only when it breaks the rules (insults, personal data, spam). Hidden ratings leave the public profile."),
            actions = { SecondaryButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(AdminRatingsEvent.Refresh) } }) {
            PagedView(state.ratings, onRetry = { vm.onEvent(AdminRatingsEvent.Refresh) }, onMore = { vm.onEvent(AdminRatingsEvent.More) },
                empty = { NoRows(tr("No ratings yet"), tr("Ratings appear here after customers rate completed orders.")) }
            ) { rows ->
                Muted(tr("{0} ratings", state.ratings.totalItems))
                AdminTable(listOf(Col(tr("Rating")), Col(tr("Stars")), Col(tr("Comment")), Col(tr("Customer")), Col(tr("Order")), Col(tr("Visibility")), Col(tr("Created")), Col(tr("Actions"))), tr("Ratings")) {
                    rows.forEach { r ->
                        Tr {
                            TextCell(ref(r.id), muted = true)
                            Td(attrs = { attr("aria-label", tr("{0} of 5", r.stars)) }) {
                                Span(attrs = { cls("stars"); attr("aria-hidden", "true") }) { Text("★".repeat(r.stars.coerceIn(0, 5))) }
                                Span(attrs = { cls("num", "small"); attr("aria-hidden", "true") }) { Text(" ${r.stars}/5") }
                            }
                            Td(attrs = { cls("prose") }) { Text(r.comment?.ifBlank { null } ?: "—") }
                            TextCell(r.customerName)
                            TextCell(r.orderId?.let { ref(it) })
                            Td { if (r.hidden) Tag(tr("Hidden"), Tone.MUTED) else Tag(tr("Public"), Tone.OK) }
                            TextCell(formatDateTime(r.createdAt), muted = true)
                            ActionsCell {
                                if (r.hidden) Btn(tr("Unhide"), BtnKind.SECONDARY, small = true, loading = r.id in state.busy) { vm.onEvent(AdminRatingsEvent.Toggle(r)) }
                                else Btn(tr("Hide"), BtnKind.DANGER, small = true, loading = r.id in state.busy) { vm.onEvent(AdminRatingsEvent.Toggle(r)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
