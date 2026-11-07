package com.wadii.features.seller

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.hasMoreThanTwoDecimals
import com.wadii.core.i18n.tr
import com.wadii.domain.seller.ListingInput
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.ContactMethod
import com.wadii.domain.shared.Listing
import com.wadii.state.AppState
import com.wadii.ui.moneyInput
import com.wadii.ui.parseMoney
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The listing form as typed. Keys of [errors] are the `ListingInput` field names (server details use them too). */
data class ListingForm(
    val title: String = "",
    val category: String = "",
    val condition: String = "",
    val description: String = "",
    val price: String = "",
    val areaId: String = "",
    val locationText: String = "",
    val contactMethod: ContactMethod = ContactMethod.CHAT,
    val photoKeys: List<String> = emptyList(),
    val errors: Map<String, String> = emptyMap()
)

data class ListingEditorState(
    /** Success(null) for a new listing; the loaded listing when editing. */
    val original: RequestState<Listing?> = RequestState.Idle,
    val form: ListingForm = ListingForm(),
    val account: RequestState<SellerAccount> = RequestState.Idle,
    val saving: Boolean = false,
    val submitting: Boolean = false,
    /** One-shot: saved listing id, the screen replaces itself with the listing detail. */
    val doneId: Long? = null
)

sealed interface ListingEditorEvent {
    data object Retry : ListingEditorEvent
    data class Changed(val form: ListingForm) : ListingEditorEvent
    /** [submit] = "Save and submit for review". */
    data class Save(val submit: Boolean) : ListingEditorEvent
}

/** Create (`POST /listings` → DRAFT) or edit (`PUT /listings/{id}`, DRAFT/REJECTED) a listing, then optionally submit. */
class ListingEditorViewModel(private val listingId: Long?, private val repo: SellerRepository) :
    BaseViewModel<ListingEditorState, ListingEditorEvent>() {
    override val initialState: ListingEditorState get() = ListingEditorState()
    override val state: StateFlow<ListingEditorState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ListingEditorEvent) {
        when (event) {
            ListingEditorEvent.Retry -> load()
            is ListingEditorEvent.Changed -> updateState { it.copy(form = event.form) }
            is ListingEditorEvent.Save -> save(event.submit)
        }
    }

    private fun load() {
        screenModelScope.launch {
            if (_state.value.account !is RequestState.Success) updateState { it.copy(account = RequestState.Loading) }
            val r = repo.account()
            updateState { it.copy(account = r) }
        }
        screenModelScope.launch {
            if (listingId == null) {
                updateState { it.copy(original = RequestState.Success(null)) }
                return@launch
            }
            updateState { it.copy(original = RequestState.Loading) }
            when (val r = repo.listing(listingId)) {
                is RequestState.Success -> {
                    val l = r.data
                    updateState {
                        it.copy(original = r, form = ListingForm(
                            title = l.title, category = l.category, condition = l.condition, description = l.description,
                            price = moneyInput(l.price), areaId = l.areaId?.toString().orEmpty(), locationText = l.locationText.orEmpty(),
                            contactMethod = if (l.contactMethod == ContactMethod.PHONE) ContactMethod.PHONE else ContactMethod.CHAT,
                            photoKeys = l.photoKeys
                        ))
                    }
                }
                is RequestState.Error -> updateState { it.copy(original = r) }
                else -> {}
            }
        }
    }

    private fun save(submit: Boolean) {
        val s = _state.value
        if (s.saving || s.submitting) return
        val form = s.form
        val errors = validateListing(form)
        if (errors.isNotEmpty()) {
            updateState { it.copy(form = form.copy(errors = errors)) }
            AppState.toast(tr("Some fields need fixing."), isError = true)
            return
        }
        val input = ListingInput(
            title = form.title.trim(), category = form.category, condition = form.condition, description = form.description.trim(),
            price = parseMoney(form.price)!!, areaId = form.areaId.toLong(), locationText = form.locationText.trim().ifBlank { null },
            contactMethod = form.contactMethod, photoKeys = form.photoKeys
        )
        screenModelScope.launch {
            updateState { it.copy(saving = !submit, submitting = submit) }
            val saved = if (listingId == null) repo.create(input) else repo.update(listingId, input)
            when (saved) {
                is RequestState.Success -> {
                    val id = saved.data.id
                    if (!submit) {
                        AppState.toast(tr("Draft saved"))
                        updateState { it.copy(saving = false, doneId = id) }
                        return@launch
                    }
                    when (val sub = repo.submit(id)) {
                        is RequestState.Success -> AppState.toast(tr("Saved and submitted for review"))
                        // The draft is saved either way; say why it wasn't submitted (e.g. LISTING_LIMIT_REACHED).
                        is RequestState.Error -> AppState.toast(tr("Draft saved, but not submitted: {0}", sub.message), isError = true)
                        else -> {}
                    }
                    updateState { it.copy(submitting = false, doneId = id) }
                }
                is RequestState.Error -> {
                    AppState.toast(saved.message, isError = true)
                    updateState { it.copy(saving = false, submitting = false, form = form.copy(errors = saved.details)) }
                }
                else -> {}
            }
        }
    }
}

/** API_V1 §11 `ListingInput` rules. */
fun validateListing(f: ListingForm): Map<String, String> = buildMap {
    if (f.title.trim().length !in 3..120) put("title", tr("Use 3 to 120 characters."))
    if (f.category.isBlank()) put("category", tr("Choose a category."))
    if (f.condition.isBlank()) put("condition", tr("Choose the condition."))
    if (f.description.isBlank()) put("description", tr("Describe the item: what it fits, its state, what's included."))
    else if (f.description.length > 4000) put("description", tr("Keep the description under 4000 characters."))
    val price = parseMoney(f.price)
    if (price == null || price <= 0.0) put("price", tr("Enter a price above zero."))
    else if (hasMoreThanTwoDecimals(price)) put("price", tr("Use at most two decimals."))
    if (f.areaId.toLongOrNull() == null) put("areaId", tr("Choose the area where the item is."))
    if (f.photoKeys.size > 8) put("photoKeys", tr("Up to 8 photos."))
}
