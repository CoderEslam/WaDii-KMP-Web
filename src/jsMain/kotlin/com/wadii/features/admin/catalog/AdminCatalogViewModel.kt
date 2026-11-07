package com.wadii.features.admin.catalog

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.CancellationReason
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.catalog.ReasonAppliesTo
import com.wadii.domain.shared.NamedRef
import com.wadii.features.admin.common.AdminViewModel
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class CatalogTab(private val en: String) {
    SERVICES("Services"), LOCATIONS("Locations"), CAR_TYPES("Car types"), SPARE_PARTS("Spare parts"), REASONS("Cancellation reasons");

    val label: String get() = tr(en)
}

/** Which add / save is in flight, so only that button spins. */
enum class CatalogAction { COUNTRY, PROVINCE, CITY, SERVICE, SERVICE_EDIT, CAR_TYPE, SPARE_PART, REASON }

data class AdminCatalogState(
    val tab: CatalogTab = CatalogTab.SERVICES,
    val services: RequestState<List<CatalogService>> = RequestState.Idle,
    val showInactive: Boolean = true,
    val countries: RequestState<List<NamedRef>> = RequestState.Idle,
    val country: NamedRef? = null,
    val provinces: RequestState<List<NamedRef>> = RequestState.Idle,
    val province: NamedRef? = null,
    val cities: RequestState<List<NamedRef>> = RequestState.Idle,
    val carTypes: RequestState<List<NamedRef>> = RequestState.Idle,
    val spareParts: RequestState<List<NamedRef>> = RequestState.Idle,
    val reasons: RequestState<List<CancellationReason>> = RequestState.Idle,
    val busy: CatalogAction? = null,
    /** Errors by [CatalogAction] name. */
    val errors: Map<CatalogAction, String> = emptyMap(),
    /** A service whose edit form is open. */
    val editing: CatalogService? = null,
    /** Bumped after each successful add so forms can clear themselves. */
    val saved: Int = 0,
    /** The action behind the last [saved] bump. */
    val lastSaved: CatalogAction? = null
)

sealed interface AdminCatalogEvent {
    data class Tab(val tab: CatalogTab) : AdminCatalogEvent
    data object Reload : AdminCatalogEvent
    data class PickCountry(val country: NamedRef) : AdminCatalogEvent
    data class PickProvince(val province: NamedRef) : AdminCatalogEvent
    data class AddCountry(val name: String) : AdminCatalogEvent
    data class AddProvince(val name: String) : AdminCatalogEvent
    data class AddCity(val name: String) : AdminCatalogEvent
    data class AddService(val name: String, val description: String, val active: Boolean) : AdminCatalogEvent
    data class ShowInactive(val show: Boolean) : AdminCatalogEvent
    data class EditService(val service: CatalogService?) : AdminCatalogEvent
    data class SaveService(val service: CatalogService, val name: String, val description: String, val active: Boolean) : AdminCatalogEvent
    data class ToggleService(val service: CatalogService) : AdminCatalogEvent
    data class AddCarType(val name: String) : AdminCatalogEvent
    data class AddSparePart(val name: String) : AdminCatalogEvent
    data class AddReason(val text: String, val appliesTo: ReasonAppliesTo, val active: Boolean) : AdminCatalogEvent
}

/**
 * Catalog writes (§4) through the shared [CatalogRepository], which clears its cache after each write so the
 * re-fetch below returns server data. Services are deactivated, never deleted.
 */
class AdminCatalogViewModel(private val catalog: CatalogRepository) : AdminViewModel<AdminCatalogState, AdminCatalogEvent>() {
    override val initialState get() = AdminCatalogState()
    override val state: StateFlow<AdminCatalogState> = _state.asStateFlow()

    init { loadTab(CatalogTab.SERVICES) }

    override fun onEvent(event: AdminCatalogEvent) {
        when (event) {
            is AdminCatalogEvent.Tab -> { set { it.copy(tab = event.tab, errors = emptyMap()) }; loadTab(event.tab, onlyIfIdle = true) }
            AdminCatalogEvent.Reload -> loadTab(current.tab)
            is AdminCatalogEvent.PickCountry -> pickCountry(event.country)
            is AdminCatalogEvent.PickProvince -> pickProvince(event.province)
            is AdminCatalogEvent.AddCountry -> write(CatalogAction.COUNTRY, event.name, tr("Country added.")) {
                catalog.addCountry(it).also { r -> if (r is RequestState.Success) loadCountries() }
            }
            is AdminCatalogEvent.AddProvince -> {
                val c = current.country ?: return
                write(CatalogAction.PROVINCE, event.name, tr("Province added to {0}.", c.name)) {
                    catalog.addProvince(it, c.id).also { r -> if (r is RequestState.Success) loadProvinces(c) }
                }
            }
            is AdminCatalogEvent.AddCity -> {
                val p = current.province ?: return
                write(CatalogAction.CITY, event.name, tr("City added to {0}.", p.name)) {
                    catalog.addCity(it, p.id).also { r -> if (r is RequestState.Success) loadCities(p) }
                }
            }
            is AdminCatalogEvent.ShowInactive -> {
                set { it.copy(showInactive = event.show) }
                loadServices()
            }
            is AdminCatalogEvent.AddService -> write(CatalogAction.SERVICE, event.name, tr("Service added.")) {
                catalog.addService(it, event.description.trim().ifEmpty { null }, event.active).also { r -> if (r is RequestState.Success) loadServices() }
            }
            is AdminCatalogEvent.EditService -> set { it.copy(editing = event.service, errors = it.errors - CatalogAction.SERVICE_EDIT) }
            is AdminCatalogEvent.SaveService -> write(CatalogAction.SERVICE_EDIT, event.name, tr("Service saved.")) {
                catalog.updateService(event.service.id, it, event.description.trim().ifEmpty { null }, event.active).also { r ->
                    if (r is RequestState.Success) { set { s -> s.copy(editing = null) }; loadServices() }
                }
            }
            is AdminCatalogEvent.ToggleService -> {
                val s = event.service
                write(CatalogAction.SERVICE_EDIT, s.name, if (s.active) tr("{0} is hidden from customers.", s.name) else tr("{0} is available again.", s.name)) {
                    catalog.updateService(s.id, s.name, s.description.ifBlank { null }, !s.active).also { r -> if (r is RequestState.Success) loadServices() }
                }
            }
            is AdminCatalogEvent.AddCarType -> write(CatalogAction.CAR_TYPE, event.name, tr("Car type added.")) {
                catalog.addCarType(it).also { r -> if (r is RequestState.Success) loadCarTypes() }
            }
            is AdminCatalogEvent.AddSparePart -> write(CatalogAction.SPARE_PART, event.name, tr("Spare part added.")) {
                catalog.addSparePart(it).also { r -> if (r is RequestState.Success) loadSpareParts() }
            }
            is AdminCatalogEvent.AddReason -> {
                if (event.appliesTo == ReasonAppliesTo.UNKNOWN) { set { it.copy(errors = it.errors + (CatalogAction.REASON to tr("Choose who can use it."))) }; return }
                write(CatalogAction.REASON, event.text, tr("Cancellation reason added.")) {
                    catalog.addCancellationReason(it, event.appliesTo, event.active).also { r -> if (r is RequestState.Success) loadReasons() }
                }
            }
        }
    }

    /** Runs one write: local "required" check, spinner on [action], toast, error under the form. */
    private fun write(action: CatalogAction, name: String, success: String, call: suspend (String) -> RequestState<*>) {
        if (current.busy != null) return
        val value = name.trim()
        if (value.isEmpty()) { set { it.copy(errors = it.errors + (action to tr("This can't be empty."))) }; return }
        screenModelScope.launch {
            set { it.copy(busy = action, errors = it.errors - action) }
            when (val r = call(value)) {
                is RequestState.Success<*> -> { set { it.copy(busy = null, saved = it.saved + 1, lastSaved = action) }; AppState.toast(success) }
                is RequestState.Error -> set {
                    it.copy(busy = null, errors = it.errors + (action to (r.details.values.firstOrNull() ?: r.message)))
                }
                else -> set { it.copy(busy = null) }
            }
        }
    }

    private fun loadTab(tab: CatalogTab, onlyIfIdle: Boolean = false) {
        val s = current
        fun idle(r: RequestState<*>) = !onlyIfIdle || r is RequestState.Idle || r is RequestState.Error
        when (tab) {
            CatalogTab.SERVICES -> if (idle(s.services)) loadServices()
            CatalogTab.LOCATIONS -> if (idle(s.countries)) loadCountries()
            CatalogTab.CAR_TYPES -> if (idle(s.carTypes)) loadCarTypes()
            CatalogTab.SPARE_PARTS -> if (idle(s.spareParts)) loadSpareParts()
            CatalogTab.REASONS -> if (idle(s.reasons)) loadReasons()
        }
    }

    private fun loadServices() = screenModelScope.launch {
        set { it.copy(services = RequestState.Loading) }
        val r = catalog.services(includeInactive = current.showInactive)
        set { it.copy(services = r.map { l -> l.sortedWith(compareByDescending<CatalogService> { s -> s.active }.thenBy { s -> s.name.lowercase() }) }) }
    }

    private fun loadCountries() = screenModelScope.launch {
        set { it.copy(countries = RequestState.Loading) }
        val r = catalog.countries()
        set { it.copy(countries = r) }
        // Open the only / previously chosen country so the browser is never an empty first column.
        val list = (r as? RequestState.Success)?.data.orEmpty()
        val pick = list.firstOrNull { it.id == current.country?.id } ?: list.singleOrNull()
        if (pick != null && current.country?.id != pick.id) pickCountry(pick)
    }

    private fun pickCountry(c: NamedRef) {
        set { it.copy(country = c, province = null, cities = RequestState.Idle) }
        loadProvinces(c)
    }

    private fun loadProvinces(c: NamedRef) = screenModelScope.launch {
        set { it.copy(provinces = RequestState.Loading) }
        val r = catalog.provinces(c.id)
        set { s -> if (s.country?.id == c.id) s.copy(provinces = r) else s }
    }

    private fun pickProvince(p: NamedRef) {
        set { it.copy(province = p) }
        loadCities(p)
    }

    private fun loadCities(p: NamedRef) = screenModelScope.launch {
        set { it.copy(cities = RequestState.Loading) }
        val r = catalog.cities(p.id)
        set { s -> if (s.province?.id == p.id) s.copy(cities = r) else s }
    }

    private fun loadCarTypes() = screenModelScope.launch {
        set { it.copy(carTypes = RequestState.Loading) }
        val r = catalog.carTypes()
        set { it.copy(carTypes = r) }
    }

    private fun loadSpareParts() = screenModelScope.launch {
        set { it.copy(spareParts = RequestState.Loading) }
        val r = catalog.spareParts()
        set { it.copy(spareParts = r) }
    }

    private fun loadReasons() = screenModelScope.launch {
        set { it.copy(reasons = RequestState.Loading) }
        val r = catalog.cancellationReasons()
        set { it.copy(reasons = r) }
    }
}
