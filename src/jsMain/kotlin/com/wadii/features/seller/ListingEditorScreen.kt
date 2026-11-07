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
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.shared.ContactMethod
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.ListingVocabulary
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.PhotoKeysEditor
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** New listing ([listingId] null) or edit of a DRAFT / REJECTED one (API_V1 §11). */
data class ListingEditorScreen(val listingId: Long? = null) : Screen {
    override val key: ScreenKey get() = "ListingEditorScreen-$listingId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ListingEditorViewModel> { parametersOf(listingId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(state.doneId) {
            state.doneId?.let { navigator.replace(ListingDetailScreen(it)) }
        }

        Page(if (listingId == null) tr("New listing") else tr("Edit listing"), back = true) {
            StateView(state.original, onRetry = { vm.onEvent(ListingEditorEvent.Retry) }) { original ->
                if (original != null && (!original.mine || !ListingAction.canEdit(original.status))) {
                    AlertBox(tr("A listing can only be edited while it's a draft or after WaDii rejected it."), Tone.WARN, title = tr("This listing can't be edited")) {
                        Div { SecondaryButton(tr("Open listing"), small = true) { navigator.replace(ListingDetailScreen(original.id)) } }
                    }
                } else {
                    val reason = original?.rejectionReason
                    if (reason != null && original.status == ListingStatus.REJECTED) {
                        AlertBox(reason, Tone.BAD, title = tr("WaDii rejected this listing"))
                    }
                    EditorForm(state, vm)
                }
            }
        }
    }
}

@Composable
private fun EditorForm(state: ListingEditorState, vm: ListingEditorViewModel) {
    val f = state.form
    val e = f.errors
    fun change(next: ListingForm) = vm.onEvent(ListingEditorEvent.Changed(next))
    val busy = state.saving || state.submitting

    Div(attrs = { cls("stack-lg") }) {
        Sheet(tr("The item")) {
            Div(attrs = { cls("stack") }) {
                TextField(tr("Title"), f.title, { change(f.copy(title = it, errors = e - "title")) }, error = e["title"], required = true,
                    maxLength = 120, placeholder = tr("e.g. Varta battery 70A, 6 months old"))
                Div(attrs = { cls("grid-2") }) {
                    SelectField(tr("Category"), f.category, Catalog.config.listingCategories.map { it to ListingVocabulary.category(it) },
                        { change(f.copy(category = it, errors = e - "category")) }, error = e["category"], required = true, emptyLabel = tr("Choose a category"))
                    SelectField(tr("Condition"), f.condition, Catalog.config.listingConditions.map { it to ListingVocabulary.condition(it) },
                        { change(f.copy(condition = it, errors = e - "condition")) }, error = e["condition"], required = true, emptyLabel = tr("Choose the condition"))
                }
                TextAreaField(tr("Description"), f.description, { change(f.copy(description = it, errors = e - "description")) },
                    error = e["description"], required = true, rows = 6, maxLength = 4000,
                    hint = tr("{0} of 4000 characters. Say which cars it fits, its state and what's included.", f.description.length))
                NumberField(tr("Price (EGP)"), f.price, { change(f.copy(price = it, errors = e - "price")) }, error = e["price"], required = true)
            }
        }
        Sheet(tr("Photos")) {
            PhotoKeysEditor(tr("Listing photos"), f.photoKeys, FilePurpose.LISTING_PHOTO, max = 8,
                onChange = { change(f.copy(photoKeys = it, errors = e - "photoKeys")) }, public = true)
            e["photoKeys"]?.let { Span(attrs = { cls("small", "t-bad") }) { Text(it) } }
            Span(attrs = { cls("small", "muted") }) { Text(tr("Photos are public: anyone browsing the marketplace can see them. The first photo is the cover.")) }
        }
        Sheet(tr("Where and how")) {
            Div(attrs = { cls("stack") }) {
                Div(attrs = { cls("grid-2") }) {
                    SelectField(tr("Area"), f.areaId, Catalog.areas.map { it.id.toString() to it.name },
                        { change(f.copy(areaId = it, errors = e - "areaId")) }, error = e["areaId"], required = true, emptyLabel = tr("Choose an area"))
                    TextField(tr("Location (optional)"), f.locationText, { change(f.copy(locationText = it, errors = e - "locationText")) },
                        error = e["locationText"], placeholder = tr("e.g. Nasr City, near Abbas El Akkad"))
                }
                SelectField(tr("How buyers contact you"), f.contactMethod.name,
                    listOf(ContactMethod.CHAT, ContactMethod.PHONE).map { it.name to it.label },
                    { v -> change(f.copy(contactMethod = if (v == ContactMethod.PHONE.name) ContactMethod.PHONE else ContactMethod.CHAT, errors = e - "contactMethod")) },
                    error = e["contactMethod"], required = true,
                    hint = if (f.contactMethod == ContactMethod.PHONE) tr("Buyers see the phone number on your account while the listing is active.")
                    else tr("Buyers message you inside WaDii; your number stays private."))
            }
        }
        Sheet(tr("Before you submit")) {
            Div(attrs = { cls("stack-sm") }) {
                quotaNow(state.account)?.let { Span(attrs = { cls("strong") }) { Text(it) } }
                Span(attrs = { cls("small") }) { Text(quotaSentence()) }
                Span(attrs = { cls("small") }) { Text(sellerFeeSentence()) }
                Span(attrs = { cls("small", "muted") }) { Text(tr("WaDii reviews every listing before buyers can see it. You can save a draft and submit it later.")) }
            }
        }
        Div(attrs = { cls("form-actions") }) {
            Btn(tr("Save draft"), BtnKind.SECONDARY, loading = state.saving, enabled = !busy) { vm.onEvent(ListingEditorEvent.Save(submit = false)) }
            Btn(tr("Save and submit for review"), BtnKind.PRIMARY, loading = state.submitting, enabled = !busy) { vm.onEvent(ListingEditorEvent.Save(submit = true)) }
        }
    }
}

private fun quotaNow(account: RequestState<SellerAccount>): String? =
    (account as? RequestState.Success)?.data?.let {
        if (it.remaining == 0) tr("You're at your limit: {0} of {1} listings are active or waiting for review. Saving a draft still works.", it.activeListings, it.maxActiveListings)
        else tr("You have {0} of {1} listings active or waiting for review.", it.activeListings, it.maxActiveListings)
    }
