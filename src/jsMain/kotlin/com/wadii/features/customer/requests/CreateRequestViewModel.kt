package com.wadii.features.customer.requests

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.core.todayDate
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.requests.RequestDetail
import com.wadii.domain.requests.RequestInput
import com.wadii.domain.requests.RequestItemInput
import com.wadii.domain.requests.RequestsRepository
import com.wadii.domain.requests.VehicleChoice
import com.wadii.domain.shared.Area
import com.wadii.domain.shared.Category
import com.wadii.domain.vehicles.Vehicle
import com.wadii.domain.vehicles.VehiclesRepository
import com.wadii.features.customer.vehicles.validateVehicle
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.browser.window
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Constructor arguments of [CreateRequestScreen], passed to Koin as one object (several may be null). */
data class CreateRequestArgs(val providerId: Long?, val providerName: String?, val editRequestId: Long?)

/** Max distinct services in one request (API_V1 §6). */
const val MAX_SERVICES = 7

enum class VehicleMode { SAVED, OTHER, NONE }

data class ServiceDraft(val categoryId: Long, val description: String = "")

/** Everything the customer types; strings are parsed on submit. */
data class RequestForm(
    val services: List<ServiceDraft> = emptyList(),
    val vehicleMode: VehicleMode = VehicleMode.OTHER,
    val vehicleId: Long? = null,
    val make: String = "",
    val model: String = "",
    val year: String = "",
    val saveVehicle: Boolean = true,
    val areaId: String = "",
    val address: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val preferredDate: String = "",
    val timeFrom: String = "",
    val timeTo: String = "",
    val notes: String = "",
    val photoKeys: List<String> = emptyList()
)

/** Reference data the form needs before it can render. */
data class RequestSetup(val categories: List<Category>, val areas: List<Area>, val vehicles: List<Vehicle>)

data class CreateRequestState(
    val args: CreateRequestArgs = CreateRequestArgs(null, null, null),
    val setup: RequestState<RequestSetup> = RequestState.Idle,
    val form: RequestForm = RequestForm(),
    /** Edit mode only: why the request can't be edited (it already has offers). */
    val lockedReason: String? = null,
    /** Field key → message. Keys: services, desc:<categoryId>, vehicle, make, model, year, areaId, address, latitude,
     *  longitude, preferredDate, preferredTimeFrom, preferredTimeTo, notes, photoKeys, form. */
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val locating: Boolean = false,
    /** Set after a successful save; the screen navigates to the request and sends [CreateRequestEvent.NavigationHandled]. */
    val savedId: Long? = null
) {
    val editing: Boolean get() = args.editRequestId != null

    /** Categories picked that need a vehicle. */
    val vehicleNeededBy: List<Category>
        get() {
            val cats = (setup as? RequestState.Success)?.data?.categories.orEmpty()
            return form.services.mapNotNull { s -> cats.firstOrNull { it.id == s.categoryId } }.filter { it.vehicleRequired }
        }
}

sealed interface CreateRequestEvent {
    data object Retry : CreateRequestEvent
    data class FormChanged(val form: RequestForm, val clear: List<String> = emptyList()) : CreateRequestEvent
    data class ToggleService(val categoryId: Long) : CreateRequestEvent
    data class Description(val categoryId: Long, val text: String) : CreateRequestEvent
    data object UseMyLocation : CreateRequestEvent
    data object Submit : CreateRequestEvent
    data object NavigationHandled : CreateRequestEvent
}

class CreateRequestViewModel(
    private val args: CreateRequestArgs,
    private val repo: RequestsRepository,
    private val vehiclesRepo: VehiclesRepository,
    private val catalog: CatalogRepository
) : BaseViewModel<CreateRequestState, CreateRequestEvent>() {
    override val initialState: CreateRequestState get() = CreateRequestState(args = args)
    override val state: StateFlow<CreateRequestState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: CreateRequestEvent) {
        when (event) {
            CreateRequestEvent.Retry -> load()
            is CreateRequestEvent.FormChanged -> updateState { it.copy(form = event.form, errors = it.errors - event.clear.toSet()) }
            is CreateRequestEvent.ToggleService -> toggleService(event.categoryId)
            is CreateRequestEvent.Description -> updateState { s ->
                s.copy(form = s.form.copy(services = s.form.services.map { if (it.categoryId == event.categoryId) it.copy(description = event.text) else it }),
                    errors = s.errors - "desc:${event.categoryId}")
            }
            CreateRequestEvent.UseMyLocation -> locate()
            CreateRequestEvent.Submit -> submit()
            CreateRequestEvent.NavigationHandled -> updateState { it.copy(savedId = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(setup = RequestState.Loading) }
        val categories = catalog.categories()
        if (categories is RequestState.Error) { updateState { it.copy(setup = categories) }; return@launch }
        val areas = catalog.areas()
        if (areas is RequestState.Error) { updateState { it.copy(setup = areas) }; return@launch }
        val vehicles = vehiclesRepo.list()
        if (vehicles is RequestState.Error) { updateState { it.copy(setup = vehicles) }; return@launch }
        val setup = RequestSetup(
            categories.getSuccessData().filter { it.active }.sortedBy { it.sortOrder },
            areas.getSuccessData(),
            vehicles.getSuccessData()
        )
        val editId = args.editRequestId
        if (editId == null) {
            val first = setup.vehicles.firstOrNull()
            updateState {
                it.copy(setup = RequestState.Success(setup), form = it.form.copy(
                    vehicleMode = if (first != null) VehicleMode.SAVED else VehicleMode.OTHER, vehicleId = first?.id
                ))
            }
            return@launch
        }
        when (val r = repo.get(editId)) {
            is RequestState.Success -> updateState {
                it.copy(setup = RequestState.Success(setup), form = r.data.toForm(setup.vehicles),
                    lockedReason = if (r.data.editable) null else tr("This request already has offers, so it can't be edited."))
            }
            is RequestState.Error -> updateState { it.copy(setup = r) }
            else -> {}
        }
    }

    private fun toggleService(categoryId: Long) = updateState { s ->
        val picked = s.form.services.any { it.categoryId == categoryId }
        if (!picked && s.form.services.size >= MAX_SERVICES) {
            return@updateState s.copy(errors = s.errors + ("services" to tr("You can ask for up to {0} services in one request.", MAX_SERVICES)))
        }
        val services = if (picked) s.form.services.filterNot { it.categoryId == categoryId } else s.form.services + ServiceDraft(categoryId)
        s.copy(form = s.form.copy(services = services), errors = s.errors - "services" - "vehicle" - "desc:$categoryId")
    }

    /** Optional: fills latitude / longitude from the browser. Never required. */
    private fun locate() {
        val geo = window.navigator.asDynamic().geolocation
        if (geo == null || geo == undefined) { AppState.toast(tr("This browser can't share your location. Type the address instead."), isError = true); return }
        updateState { it.copy(locating = true) }
        val onOk: (dynamic) -> Unit = { pos ->
            val lat = (pos.coords.latitude as Double)
            val lng = (pos.coords.longitude as Double)
            updateState { it.copy(locating = false, form = it.form.copy(latitude = round6(lat), longitude = round6(lng)), errors = it.errors - "latitude" - "longitude") }
        }
        val onFail: (dynamic) -> Unit = {
            updateState { it.copy(locating = false) }
            AppState.toast(tr("We couldn't get your location. Type the address instead."), isError = true)
        }
        geo.getCurrentPosition(onOk, onFail, js("({ enableHighAccuracy: true, timeout: 15000 })"))
    }

    private fun submit() {
        val s = _state.value
        if (s.saving || s.lockedReason != null) return
        val setup = (s.setup as? RequestState.Success)?.data ?: return
        val errors = validate(s, setup)
        if (errors.isNotEmpty()) { updateState { it.copy(errors = errors) }; return }
        val f = s.form
        val input = RequestInput(
            vehicle = when (f.vehicleMode) {
                VehicleMode.SAVED -> VehicleChoice.Saved(f.vehicleId!!)
                VehicleMode.OTHER -> VehicleChoice.Other(f.make.trim(), f.model.trim(), f.year.trim().toInt(), f.saveVehicle)
                VehicleMode.NONE -> VehicleChoice.None
            },
            items = f.services.map { RequestItemInput(it.categoryId, it.description.trim()) },
            areaId = f.areaId.toLong(),
            address = f.address.trim(),
            latitude = f.latitude.trim().toDoubleOrNull(),
            longitude = f.longitude.trim().toDoubleOrNull(),
            preferredDate = f.preferredDate.ifBlank { null },
            preferredTimeFrom = f.timeFrom.ifBlank { null },
            preferredTimeTo = f.timeTo.ifBlank { null },
            notes = f.notes.trim().ifBlank { null },
            photoKeys = f.photoKeys,
            providerId = s.args.providerId
        )
        screenModelScope.launch {
            updateState { it.copy(saving = true, errors = emptyMap()) }
            val editId = s.args.editRequestId
            val r = if (editId == null) repo.create(input) else repo.update(editId, input)
            when (r) {
                is RequestState.Success -> {
                    AppState.toast(if (editId == null) tr("Request sent") else tr("Request updated"))
                    updateState { it.copy(saving = false, savedId = r.data.id) }
                }
                is RequestState.Error -> {
                    val mapped = mapServerErrors(r, f)
                    val locked = if (r.apiCode == "REQUEST_NOT_EDITABLE") r.message else null
                    if (locked != null || mapped.isEmpty()) AppState.toast(r.message, isError = true)
                    updateState { it.copy(saving = false, errors = mapped, lockedReason = locked ?: it.lockedReason) }
                }
                else -> updateState { it.copy(saving = false) }
            }
        }
    }

    /** Server field errors → form keys. `VEHICLE_REQUIRED` goes under the vehicle picker. */
    private fun mapServerErrors(e: RequestState.Error, f: RequestForm): Map<String, String> = buildMap {
        if (e.apiCode == ErrorCodes.VEHICLE_REQUIRED) put("vehicle", e.message)
        val itemRegex = Regex("""^items\[(\d+)]\.description$""")
        e.details.forEach { (k, v) ->
            val m = itemRegex.find(k)
            when {
                m != null -> f.services.getOrNull(m.groupValues[1].toInt())?.let { put("desc:${it.categoryId}", v) } ?: put("services", v)
                k.startsWith("items") -> put("services", v)
                k == "vehicle.make" -> put("make", v)
                k == "vehicle.model" -> put("model", v)
                k == "vehicle.year" -> put("year", v)
                k.startsWith("vehicle") -> put("vehicle", v)
                k in fieldKeys -> put(k, v)
                else -> put("form", v)
            }
        }
        if (isEmpty() && e.apiCode == ErrorCodes.VALIDATION_FAILED) put("form", e.message)
    }

    private val fieldKeys = setOf("areaId", "address", "latitude", "longitude", "preferredDate", "preferredTimeFrom", "preferredTimeTo", "notes", "photoKeys", "providerId")

    private fun validate(s: CreateRequestState, setup: RequestSetup): Map<String, String> = buildMap {
        val f = s.form
        if (f.services.isEmpty()) put("services", tr("Pick at least one service."))
        if (f.services.size > MAX_SERVICES) put("services", tr("You can ask for up to {0} services in one request.", MAX_SERVICES))
        if (f.services.map { it.categoryId }.toSet().size != f.services.size) put("services", tr("Each service can be picked once."))
        f.services.forEach { if (it.description.length > 1000) put("desc:${it.categoryId}", tr("Keep it under {0} characters.", 1000)) }
        val needs = s.vehicleNeededBy
        when (f.vehicleMode) {
            VehicleMode.NONE -> if (needs.isNotEmpty()) put("vehicle", tr("{0} needs your vehicle. Pick a car or add one.", needs.joinToString(", ") { it.name }))
            VehicleMode.SAVED -> if (f.vehicleId == null || setup.vehicles.none { it.id == f.vehicleId }) put("vehicle", tr("Pick one of your cars."))
            VehicleMode.OTHER -> putAll(validateVehicle(f.make, f.model, f.year))
        }
        if (f.areaId.toLongOrNull() == null) put("areaId", tr("Choose the area."))
        if (f.address.isBlank()) put("address", tr("Enter where the car is."))
        val lat = f.latitude.trim()
        val lng = f.longitude.trim()
        if (lat.isNotEmpty() || lng.isNotEmpty()) {
            val la = lat.toDoubleOrNull()
            val lo = lng.toDoubleOrNull()
            if (la == null || la !in -90.0..90.0) put("latitude", tr("Enter a latitude between -90 and 90, or leave both empty."))
            if (lo == null || lo !in -180.0..180.0) put("longitude", tr("Enter a longitude between -180 and 180, or leave both empty."))
        }
        if (f.preferredDate.isNotBlank() && f.preferredDate < todayDate()) put("preferredDate", tr("Pick today or a later date."))
        if (f.timeFrom.isNotBlank() && f.timeTo.isNotBlank() && f.timeFrom >= f.timeTo) put("preferredTimeTo", tr("The end time must be after the start time."))
        if (f.timeFrom.isBlank() != f.timeTo.isBlank()) put(if (f.timeFrom.isBlank()) "preferredTimeFrom" else "preferredTimeTo", tr("Give both times, or leave both empty."))
        if (f.notes.length > 2000) put("notes", tr("Keep it under {0} characters.", 2000))
    }

    private fun round6(v: Double): String = (kotlin.math.round(v * 1_000_000) / 1_000_000).toString()
}

/**
 * Edit prefill. The request keeps a vehicle snapshot, not the saved-vehicle id, so a saved car with the same
 * make / model / year is preselected; otherwise the snapshot is shown as "Another car" (not saved again).
 */
private fun RequestDetail.toForm(saved: List<Vehicle>): RequestForm {
    val v = vehicle
    val match = v?.let { snap -> saved.firstOrNull { it.make.equals(snap.make, true) && it.model.equals(snap.model, true) && it.year == snap.year } }
    return RequestForm(
        services = items.map { ServiceDraft(it.category.id, it.description) },
        vehicleMode = when {
            v == null -> VehicleMode.NONE
            match != null -> VehicleMode.SAVED
            else -> VehicleMode.OTHER
        },
        vehicleId = match?.id,
        make = if (match == null) v?.make.orEmpty() else "",
        model = if (match == null) v?.model.orEmpty() else "",
        year = if (match == null) v?.year?.toString().orEmpty() else "",
        saveVehicle = false,
        areaId = areaId?.toString().orEmpty(),
        address = address,
        latitude = latitude?.toString().orEmpty(),
        longitude = longitude?.toString().orEmpty(),
        preferredDate = preferredDate.orEmpty(),
        timeFrom = preferredTimeFrom.orEmpty().take(5),
        timeTo = preferredTimeTo.orEmpty().take(5),
        notes = notes.orEmpty(),
        photoKeys = photoKeys
    )
}

