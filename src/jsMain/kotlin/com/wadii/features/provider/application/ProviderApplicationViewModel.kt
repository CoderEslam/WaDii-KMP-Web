package com.wadii.features.provider.application

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.core.session.Session
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.provider.ApplicationInput
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.shared.DocumentType
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.ProviderDocument
import com.wadii.features.provider.components.refreshSessionUser
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Step 1 of the wizard: business details (`PUT /provider/application`). */
data class ApplicationForm(
    val businessName: String = "",
    val description: String = "",
    val phone: String = "",
    val areaId: String = "",
    val address: String = "",
    val categoryIds: Set<Long> = emptySet(),
    val errors: Map<String, String> = emptyMap()
)

enum class ApplicationStep { DETAILS, DOCUMENTS, REVIEW }

data class ProviderApplicationState(
    /** Success(null) = the user never started an application (404 PROVIDER_NOT_FOUND): show an empty draft. */
    val application: RequestState<ProviderApplication?> = RequestState.Idle,
    val step: ApplicationStep = ApplicationStep.DETAILS,
    val form: ApplicationForm = ApplicationForm(),
    val savingDetails: Boolean = false,
    val docType: DocumentType = DocumentType.COMMERCIAL_REGISTER,
    val addingDocument: Boolean = false,
    val deleting: ProviderDocument? = null,
    val deleteBusy: Boolean = false,
    val confirmSubmit: Boolean = false,
    val submitting: Boolean = false,
    val submitErrors: List<String> = emptyList()
)

sealed interface ProviderApplicationEvent {
    data object Refresh : ProviderApplicationEvent
    data class GoTo(val step: ApplicationStep) : ProviderApplicationEvent
    data class FormChanged(val form: ApplicationForm) : ProviderApplicationEvent
    data class ToggleCategory(val id: Long, val on: Boolean) : ProviderApplicationEvent
    data object SaveDetails : ProviderApplicationEvent
    data class DocTypeChanged(val type: DocumentType) : ProviderApplicationEvent
    data class DocumentUploaded(val fileKey: String) : ProviderApplicationEvent
    data class AskDelete(val document: ProviderDocument?) : ProviderApplicationEvent
    data object ConfirmDelete : ProviderApplicationEvent
    data class AskSubmit(val show: Boolean) : ProviderApplicationEvent
    data object Submit : ProviderApplicationEvent
}

class ProviderApplicationViewModel(
    private val repo: ProviderBusinessRepository,
    private val account: AccountRepository
) : BaseViewModel<ProviderApplicationState, ProviderApplicationEvent>() {
    override val initialState: ProviderApplicationState get() = ProviderApplicationState()
    override val state: StateFlow<ProviderApplicationState> = _state.asStateFlow()

    init { load(fillForm = true) }

    override fun onEvent(event: ProviderApplicationEvent) {
        when (event) {
            ProviderApplicationEvent.Refresh -> load(fillForm = true)
            is ProviderApplicationEvent.GoTo -> goTo(event.step)
            is ProviderApplicationEvent.FormChanged -> updateState { it.copy(form = event.form) }
            is ProviderApplicationEvent.ToggleCategory -> updateState { s ->
                val ids = if (event.on) s.form.categoryIds + event.id else s.form.categoryIds - event.id
                s.copy(form = s.form.copy(categoryIds = ids, errors = s.form.errors - "categoryIds"))
            }
            ProviderApplicationEvent.SaveDetails -> saveDetails()
            is ProviderApplicationEvent.DocTypeChanged -> updateState { it.copy(docType = event.type) }
            is ProviderApplicationEvent.DocumentUploaded -> addDocument(event.fileKey)
            is ProviderApplicationEvent.AskDelete -> updateState { it.copy(deleting = event.document) }
            ProviderApplicationEvent.ConfirmDelete -> deleteDocument()
            is ProviderApplicationEvent.AskSubmit -> askSubmit(event.show)
            ProviderApplicationEvent.Submit -> submit()
        }
    }

    private fun load(fillForm: Boolean) = screenModelScope.launch {
        if (_state.value.application !is RequestState.Success) updateState { it.copy(application = RequestState.Loading) }
        val r: RequestState<ProviderApplication?> = when (val res = repo.application()) {
            is RequestState.Error -> if (res.apiCode == ErrorCodes.PROVIDER_NOT_FOUND) RequestState.Success(null) else res
            else -> res
        }
        val app = r.getSuccessDataOrNull()
        updateState { s ->
            s.copy(
                application = r,
                form = if (fillForm && r is RequestState.Success) formOf(app) else s.form,
                step = if (fillForm && r is RequestState.Success) firstStep(app) else s.step
            )
        }
        // Keep the session's capabilities in line with what the server says now (mode switch availability).
        val known = Session.user?.capabilities?.provider
        if (app != null && (known == null || known.applicationStatus != app.applicationStatus.name || known.providerStatus != app.providerStatus.name)) {
            refreshSessionUser(account)
        }
    }

    private fun formOf(app: ProviderApplication?): ApplicationForm =
        if (app == null) ApplicationForm(phone = Session.user?.phone.orEmpty())
        else ApplicationForm(
            businessName = app.businessName, description = app.description.orEmpty(), phone = app.phone.orEmpty(),
            areaId = app.areaId?.toString().orEmpty(), address = app.address.orEmpty(), categoryIds = app.categories.map { it.id }.toSet()
        )

    /** Draft with details already saved → continue at documents; with documents too → review. */
    private fun firstStep(app: ProviderApplication?): ApplicationStep = when {
        app == null -> ApplicationStep.DETAILS
        app.documents.isNotEmpty() && app.categories.isNotEmpty() -> ApplicationStep.REVIEW
        app.businessName.isNotBlank() -> ApplicationStep.DOCUMENTS
        else -> ApplicationStep.DETAILS
    }

    private fun goTo(step: ApplicationStep) {
        val app = _state.value.application.getSuccessDataOrNull()
        // Documents attach to an existing application, so step 1 must be saved first.
        if (step != ApplicationStep.DETAILS && app == null) {
            AppState.toast(tr("Save your business details first."), isError = true)
            return
        }
        updateState { it.copy(step = step, submitErrors = emptyList()) }
    }

    private fun saveDetails() {
        val form = _state.value.form
        val errors = validateApplication(form)
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        screenModelScope.launch {
            updateState { it.copy(savingDetails = true) }
            val input = ApplicationInput(
                form.businessName.trim(), form.description.trim().ifBlank { null }, form.phone.trim(),
                form.areaId.toLong(), form.address.trim(), form.categoryIds.toList()
            )
            when (val r = repo.saveApplication(input)) {
                is RequestState.Success -> {
                    AppState.toast(tr("Business details saved"))
                    updateState { it.copy(savingDetails = false, application = RequestState.Success(r.data), step = ApplicationStep.DOCUMENTS) }
                    load(fillForm = false)
                    if (Session.user?.capabilities?.provider == null) refreshSessionUser(account)
                }
                is RequestState.Error -> {
                    updateState { it.copy(savingDetails = false, form = form.copy(errors = r.details.ifEmpty { mapOf("form" to r.message) })) }
                    if (r.apiCode in ErrorCodes.staleState) load(fillForm = true)
                }
                else -> updateState { it.copy(savingDetails = false) }
            }
        }
    }

    private fun addDocument(fileKey: String) {
        val type = _state.value.docType
        screenModelScope.launch {
            updateState { it.copy(addingDocument = true) }
            when (val r = repo.addDocument(type, fileKey)) {
                is RequestState.Success -> AppState.toast(tr("Document added"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(addingDocument = false) }
            load(fillForm = false)
        }
    }

    private fun deleteDocument() {
        val doc = _state.value.deleting ?: return
        screenModelScope.launch {
            updateState { it.copy(deleteBusy = true) }
            when (val r = repo.deleteDocument(doc.id)) {
                is RequestState.Success -> AppState.toast(tr("Document removed"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(deleting = null, deleteBusy = false) }
            load(fillForm = false)
        }
    }

    private fun askSubmit(show: Boolean) {
        if (!show) { updateState { it.copy(confirmSubmit = false) }; return }
        val app = _state.value.application.getSuccessDataOrNull()
        val problems = buildList {
            if (app == null) add(tr("Save your business details first."))
            else {
                if (app.categories.isEmpty()) add(tr("Pick at least one service in step 1."))
                if (app.documents.isEmpty()) add(tr("Add at least one document in step 2."))
            }
        }
        updateState { it.copy(submitErrors = problems, confirmSubmit = problems.isEmpty()) }
    }

    private fun submit() = screenModelScope.launch {
        updateState { it.copy(submitting = true) }
        when (val r = repo.submitApplication()) {
            is RequestState.Success -> AppState.toast(tr("Application submitted"))
            is RequestState.Error -> {
                AppState.toast(r.message, isError = true)
                if (r.apiCode == "APPLICATION_INCOMPLETE") updateState { it.copy(submitErrors = listOf(r.message)) }
            }
            else -> {}
        }
        updateState { it.copy(submitting = false, confirmSubmit = false) }
        load(fillForm = true)
        refreshSessionUser(account)
    }
}

/** Mirrors the server rules of `PUT /provider/application`; the server stays the authority. */
fun validateApplication(f: ApplicationForm): Map<String, String> = buildMap {
    if (f.businessName.trim().length < 2) put("businessName", tr("Enter your business name."))
    if (f.phone.trim().length < 7) put("phone", tr("Enter a phone number customers and WaDii can reach."))
    if (f.areaId.toLongOrNull() == null) put("areaId", tr("Pick the governorate you work in."))
    if (f.address.trim().length < 3) put("address", tr("Enter the workshop address."))
    if (f.categoryIds.isEmpty()) put("categoryIds", tr("Pick at least one service you offer."))
}
