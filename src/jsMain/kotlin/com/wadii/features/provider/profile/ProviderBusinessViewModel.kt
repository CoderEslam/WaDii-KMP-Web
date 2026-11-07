package com.wadii.features.provider.profile

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.UploadFile
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.provider.*
import com.wadii.state.AppState
import com.wadii.ui.UploadStatus
import com.wadii.utils.RequestState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProviderBusinessState(
    val tab: BusinessTab = BusinessTab.PROFILE,
    val profile: RequestState<ProviderProfile> = RequestState.Idle,
    /** Active catalog services (the only ones a provider may offer). */
    val catalog: RequestState<List<CatalogService>> = RequestState.Idle,
    val accounts: RequestState<List<PaymentAccount>> = RequestState.Idle,
    val documents: RequestState<List<ProviderDocument>> = RequestState.Idle,
    /** A save / delete is running; forms disable their buttons. */
    val saving: Boolean = false,
    /** Error of the last mutation, shown by the form that sent it. */
    val error: RequestState.Error? = null,
    val upload: UploadStatus = UploadStatus.Idle
)

enum class BusinessTab(private val en: String, val icon: String) {
    PROFILE("Profile", com.wadii.ui.Icons.USER),
    SERVICES("Services", com.wadii.ui.Icons.WRENCH),
    BRANCHES("Branches", com.wadii.ui.Icons.BUILDING),
    PAYMENTS("Payment accounts", com.wadii.ui.Icons.WALLET),
    LINKS("Links", com.wadii.ui.Icons.LINK),
    DOCUMENTS("Documents", com.wadii.ui.Icons.FILE);

    val label: String get() = tr(en)
}

sealed interface ProviderBusinessEvent {
    data object Refresh : ProviderBusinessEvent
    data class SelectTab(val tab: BusinessTab) : ProviderBusinessEvent
    data object ClearError : ProviderBusinessEvent
    data class SaveProfile(val name: String, val description: String, val radiusKm: Double?) : ProviderBusinessEvent
    data class SaveServices(val serviceIds: List<Long>) : ProviderBusinessEvent
    data class SaveLinks(val links: List<String>) : ProviderBusinessEvent
    /** [id] null = add. */
    data class SaveBranch(val id: Long?, val draft: BranchDraft, val onDone: () -> Unit) : ProviderBusinessEvent
    data class DeactivateBranch(val id: Long, val onDone: () -> Unit) : ProviderBusinessEvent
    data class SavePaymentAccount(
        val method: ReceivingMethod, val accountName: String, val accountIdentifier: String, val instructions: String,
        val onDone: () -> Unit
    ) : ProviderBusinessEvent
    data class DeactivatePaymentAccount(val method: ReceivingMethod, val onDone: () -> Unit) : ProviderBusinessEvent
    data class UploadDocument(val type: DocumentType, val file: UploadFile) : ProviderBusinessEvent
}

class ProviderBusinessViewModel(
    private val repo: ProviderWorkspaceRepository,
    private val catalogRepo: CatalogRepository
) : BaseViewModel<ProviderBusinessState, ProviderBusinessEvent>() {
    override val initialState get() = ProviderBusinessState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ProviderBusinessEvent) {
        when (event) {
            ProviderBusinessEvent.Refresh -> load()
            is ProviderBusinessEvent.SelectTab -> _state.update { it.copy(tab = event.tab, error = null, upload = UploadStatus.Idle) }
            ProviderBusinessEvent.ClearError -> _state.update { it.copy(error = null) }
            is ProviderBusinessEvent.SaveProfile -> mutate(tr("Profile saved."), call = {
                repo.update(event.name.trim(), event.description.trim(), event.radiusKm)
            }) { p -> _state.update { it.copy(profile = RequestState.Success(p)) } }
            is ProviderBusinessEvent.SaveServices -> mutate(tr("Services saved."), call = { repo.setServices(event.serviceIds) }) { p ->
                _state.update { it.copy(profile = RequestState.Success(p)) }
            }
            is ProviderBusinessEvent.SaveLinks -> mutate(tr("Links saved."), call = { repo.setLinks(event.links) }) { p ->
                _state.update { it.copy(profile = RequestState.Success(p)) }
            }
            is ProviderBusinessEvent.SaveBranch -> mutate(if (event.id == null) tr("Branch added.") else tr("Branch saved."), call = {
                if (event.id == null) repo.addBranch(event.draft) else repo.updateBranch(event.id, event.draft)
            }) { event.onDone(); reloadProfile() }
            is ProviderBusinessEvent.DeactivateBranch -> mutate(tr("Branch deactivated."), call = { repo.deactivateBranch(event.id) }) {
                event.onDone(); reloadProfile()
            }
            is ProviderBusinessEvent.SavePaymentAccount -> mutate(tr("Payment account saved."), call = {
                repo.savePaymentAccount(event.method, event.accountName, event.accountIdentifier, event.instructions)
            }) { event.onDone(); reloadAccounts() }
            is ProviderBusinessEvent.DeactivatePaymentAccount -> mutate(tr("Payment account turned off."), call = {
                repo.deactivatePaymentAccount(event.method)
            }) { event.onDone(); reloadAccounts() }
            is ProviderBusinessEvent.UploadDocument -> upload(event.type, event.file)
        }
    }

    private fun load() = screenModelScope.launch {
        _state.update {
            it.copy(profile = RequestState.Loading, catalog = RequestState.Loading, accounts = RequestState.Loading,
                documents = RequestState.Loading, error = null)
        }
        val profile = async { repo.me() }
        val catalog = async { catalogRepo.services() }
        val accounts = async { repo.paymentAccounts() }
        val documents = async { repo.documents() }
        val p = profile.await(); val c = catalog.await(); val a = accounts.await(); val d = documents.await()
        _state.update { it.copy(profile = p, catalog = c, accounts = a, documents = d) }
    }

    private fun reloadProfile() = screenModelScope.launch {
        val p = repo.me()
        if (p is RequestState.Success || _state.value.profile !is RequestState.Success) _state.update { it.copy(profile = p) }
    }

    private fun reloadAccounts() = screenModelScope.launch {
        val a = repo.paymentAccounts()
        _state.update { it.copy(accounts = a) }
    }

    private fun reloadDocuments() = screenModelScope.launch {
        val d = repo.documents()
        _state.update { it.copy(documents = d) }
    }

    /** Runs one mutation: disables forms, toasts the result, keeps the error for the form, re-fetches on stale state. */
    private fun <T> mutate(success: String, call: suspend () -> RequestState<T>, onOk: (T) -> Unit) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, error = null) }
        screenModelScope.launch {
            when (val r = call()) {
                is RequestState.Success -> {
                    _state.update { it.copy(saving = false) }
                    AppState.toast(success)
                    onOk(r.data)
                }
                is RequestState.Error -> {
                    _state.update { it.copy(saving = false, error = r) }
                    AppState.toast(r.message, true)
                    if (r.apiCode == com.wadii.core.network.ErrorCodes.CONCURRENT_MODIFICATION) reloadProfile()
                }
                else -> _state.update { it.copy(saving = false) }
            }
        }
    }

    private fun upload(type: DocumentType, file: UploadFile) {
        if (file.bytes.size > MAX_DOCUMENT_BYTES) {
            _state.update { it.copy(upload = UploadStatus.Failed(tr("That file is larger than 10 MB."))) }
            return
        }
        _state.update { it.copy(upload = UploadStatus.Uploading) }
        screenModelScope.launch {
            when (val r = repo.uploadDocument(type, file)) {
                is RequestState.Success -> {
                    _state.update { it.copy(upload = UploadStatus.Done) }
                    AppState.toast(tr("{0} uploaded. Support will review it.", type.label))
                    reloadDocuments()
                }
                is RequestState.Error -> _state.update { it.copy(upload = UploadStatus.Failed(r.message)) }
                else -> _state.update { it.copy(upload = UploadStatus.Idle) }
            }
        }
    }

    companion object {
        const val MAX_DOCUMENT_BYTES = 10 * 1024 * 1024
        const val DOCUMENT_ACCEPT = ".jpg,.jpeg,.png,.webp,.pdf,image/jpeg,image/png,image/webp,application/pdf"
    }
}
