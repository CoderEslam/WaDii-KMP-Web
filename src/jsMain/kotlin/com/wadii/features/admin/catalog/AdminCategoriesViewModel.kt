package com.wadii.features.admin.catalog

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.shared.Category
import com.wadii.ui.parseIntOrNull
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CategoryForm(
    val category: Category,
    val nameEn: String,
    val nameAr: String,
    val vehicleRequired: Boolean,
    val active: Boolean,
    val sortOrder: String,
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

data class AdminCategoriesState(
    val categories: RequestState<List<Category>> = RequestState.Idle,
    val form: CategoryForm? = null
)

sealed interface AdminCategoriesEvent {
    data object Refresh : AdminCategoriesEvent
    data class Edit(val category: Category) : AdminCategoriesEvent
    data class FormChanged(val form: CategoryForm) : AdminCategoriesEvent
    data object Save : AdminCategoriesEvent
    data object Close : AdminCategoriesEvent
}

class AdminCategoriesViewModel(private val repo: AdminRepository, private val catalog: CatalogRepository) :
    BaseViewModel<AdminCategoriesState, AdminCategoriesEvent>() {
    override val initialState: AdminCategoriesState get() = AdminCategoriesState()
    override val state: StateFlow<AdminCategoriesState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: AdminCategoriesEvent) {
        when (event) {
            AdminCategoriesEvent.Refresh -> load()
            is AdminCategoriesEvent.Edit -> event.category.let { c ->
                updateState { it.copy(form = CategoryForm(c, c.nameEn, c.nameAr, c.vehicleRequired, c.active, c.sortOrder.toString())) }
            }
            is AdminCategoriesEvent.FormChanged -> updateState { it.copy(form = event.form) }
            AdminCategoriesEvent.Save -> save()
            AdminCategoriesEvent.Close -> updateState { it.copy(form = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(categories = RequestState.Loading) }
        val r = repo.categories()
        updateState { it.copy(categories = r) }
    }

    private fun save() {
        val f = _state.value.form ?: return
        val sort = parseIntOrNull(f.sortOrder)
        val errors = buildMap {
            if (f.nameEn.isBlank()) put("nameEn", tr("Enter the English name."))
            if (f.nameAr.isBlank()) put("nameAr", tr("Enter the Arabic name."))
            if (sort == null || sort < 0) put("sortOrder", tr("Enter a whole number, 0 or more."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(form = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(form = f.copy(saving = true, errors = emptyMap()))
            when (val r = repo.updateCategory(f.category.id, f.nameEn.trim(), f.nameAr.trim(), f.vehicleRequired, f.active, sort!!)) {
                is RequestState.Success -> {
                    // The public catalog is cached for the session: drop it so every screen picks up the change.
                    catalog.refresh()
                    catalog.categories()
                    com.wadii.state.AppState.toast(tr("Category saved"))
                    _state.value = _state.value.copy(form = null)
                    load()
                }
                is RequestState.Error -> _state.value = _state.value.copy(form = f.copy(saving = false, errors = r.details.ifEmpty { mapOf("form" to r.message) }))
                else -> {}
            }
        }
    }
}
