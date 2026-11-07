package com.wadii.features.marketplace.policies

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.shared.PoliciesRepository
import com.wadii.domain.shared.Policy
import com.wadii.features.marketplace.providers.PolicyCard
import com.wadii.ui.BackButton
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.ui.StateView
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div

data class PlatformPoliciesState(val policies: RequestState<List<Policy>> = RequestState.Idle)

sealed interface PlatformPoliciesEvent {
    data object Retry : PlatformPoliciesEvent
}

/** `GET /policies/platform`: the defaults that apply when a provider hasn't published their own terms. */
class PlatformPoliciesViewModel(private val repo: PoliciesRepository) : BaseViewModel<PlatformPoliciesState, PlatformPoliciesEvent>() {
    override val initialState get() = PlatformPoliciesState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: PlatformPoliciesEvent) {
        when (event) {
            PlatformPoliciesEvent.Retry -> load()
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(policies = RequestState.Loading) }
        val r = repo.platform()
        updateState { it.copy(policies = r) }
    }
}

class PlatformPoliciesScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<PlatformPoliciesViewModel>()
        val s by vm.state.collectAsState()
        Div(attrs = { classes("mb-4") }) { BackButton(tr("Back")) { navigator.pop() } }
        PageHeader(tr("Platform policies"), subtitle = tr("The terms that apply when a provider hasn't published their own."))
        StateView(s.policies, onRetry = { vm.onEvent(PlatformPoliciesEvent.Retry) }, skeleton = { LoadingSkeletons(3, "h-24") }) { list ->
            if (list.isEmpty()) EmptyState(Icons.FILE, tr("No platform policies published"))
            else Div(attrs = { classes("space-y-3", "max-w-3xl") }) { list.forEach { PolicyCard(it) } }
        }
    }
}
