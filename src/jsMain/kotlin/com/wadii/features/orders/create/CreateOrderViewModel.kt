package com.wadii.features.orders.create

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.UploadFile
import com.wadii.core.todayDate
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.orders.OrderDraft
import com.wadii.domain.orders.OrdersRepository
import com.wadii.domain.shared.NamedRef
import com.wadii.utils.RequestState
import com.wadii.utils.getCurrentLocation
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Limits from the backend (`CreateOrderRequest` validation, order attachment rules §1.8). */
object OrderLimits {
    const val CAR_DESCRIPTION = 200
    const val ADDRESS = 500
    const val COMMENT = 4000
    const val SERVICES = 20
    const val SPARE_PARTS = 30
    const val SPARE_PART_NAME = 150
    const val ATTACHMENTS = 10
    const val ATTACHMENT_BYTES = 10 * 1024 * 1024
    val attachmentTypes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "application/pdf")
    const val ATTACHMENT_ACCEPT = ".jpg,.jpeg,.png,.webp,.pdf"

    /** Null when [file] can be attached, else the reason. */
    fun attachmentProblem(file: UploadFile): String? = when {
        file.type.lowercase() !in attachmentTypes -> tr("{0}: only JPG, PNG, WEBP or PDF files.", file.name)
        file.bytes.size > ATTACHMENT_BYTES -> tr("{0} is larger than 10 MB.", file.name)
        file.bytes.isEmpty() -> tr("{0} couldn't be read.", file.name)
        else -> null
    }
}

data class CreateOrderState(
    val carTypes: RequestState<List<NamedRef>> = RequestState.Loading,
    val services: RequestState<List<CatalogService>> = RequestState.Loading,
    val partSuggestions: List<NamedRef> = emptyList(),
    val providerId: Long? = null,
    val carTypeId: Long? = null,
    val carDescription: String = "",
    val requestedDate: String = todayDate(),
    val address: String = "",
    val coordinates: Pair<Double, Double>? = null,
    val locating: Boolean = false,
    val locationProblem: String? = null,
    val serviceIds: Set<Long> = emptySet(),
    val spareParts: List<String> = emptyList(),
    val partInput: String = "",
    val comment: String = "",
    val files: List<UploadFile> = emptyList(),
    val errors: Map<String, String> = emptyMap(),
    val failure: RequestState.Error? = null,
    val submitting: Boolean = false,
    val progress: String? = null,
    /** Set once the order exists; the screen then replaces itself with the order screen. */
    val createdOrderId: Long? = null,
    val uploadProblems: List<String> = emptyList()
)

sealed interface CreateOrderEvent {
    data class SetCarType(val id: Long?) : CreateOrderEvent
    data class SetCarDescription(val v: String) : CreateOrderEvent
    data class SetDate(val v: String) : CreateOrderEvent
    data class SetAddress(val v: String) : CreateOrderEvent
    data object Locate : CreateOrderEvent
    data object ClearLocation : CreateOrderEvent
    data class ToggleService(val id: Long) : CreateOrderEvent
    data class SetPartInput(val v: String) : CreateOrderEvent
    data class AddPart(val name: String) : CreateOrderEvent
    data class RemovePart(val index: Int) : CreateOrderEvent
    data class SetComment(val v: String) : CreateOrderEvent
    data class AddFile(val file: UploadFile) : CreateOrderEvent
    data class RemoveFile(val index: Int) : CreateOrderEvent
    data object ClearProvider : CreateOrderEvent
    data object RetryCatalog : CreateOrderEvent
    data object Submit : CreateOrderEvent
}

/**
 * `POST /orders` then optional `POST /orders/{id}/attachments` (§6.3). The customer is the JWT caller. Input is kept
 * on failure; server field errors (`details`) are shown under the matching fields.
 */
class CreateOrderViewModel(
    providerId: Long?,
    preselectedServiceIds: List<Long>,
    private val orders: OrdersRepository,
    private val catalog: CatalogRepository
) : BaseViewModel<CreateOrderState, CreateOrderEvent>() {
    override val initialState get() = CreateOrderState()
    override val state: StateFlow<CreateOrderState> = _state.asStateFlow()

    private fun set(reducer: (CreateOrderState) -> CreateOrderState) { _state.value = reducer(_state.value) }

    init {
        set { it.copy(providerId = providerId, serviceIds = preselectedServiceIds.toSet()) }
        loadCatalog()
    }

    private fun loadCatalog() = screenModelScope.launch {
        set { it.copy(carTypes = RequestState.Loading, services = RequestState.Loading) }
        val cars = catalog.carTypes()
        val services = catalog.services()
        val parts = catalog.spareParts()
        set { s ->
            val active = (services as? RequestState.Success)?.data?.filter { it.active }
            s.copy(
                carTypes = cars,
                services = if (active != null) RequestState.Success(active) else services,
                partSuggestions = (parts as? RequestState.Success)?.data.orEmpty(),
                // Pre-selected services that don't exist (or are inactive) are dropped, never sent.
                serviceIds = if (active != null) s.serviceIds.filter { id -> active.any { it.id == id } }.toSet() else s.serviceIds
            )
        }
    }

    override fun onEvent(event: CreateOrderEvent) {
        when (event) {
            is CreateOrderEvent.SetCarType -> set { it.copy(carTypeId = event.id, errors = it.errors - "carTypeId") }
            is CreateOrderEvent.SetCarDescription -> set { it.copy(carDescription = event.v, errors = it.errors - "carDescription") }
            is CreateOrderEvent.SetDate -> set { it.copy(requestedDate = event.v, errors = it.errors - "requestedDate") }
            is CreateOrderEvent.SetAddress -> set { it.copy(address = event.v, errors = it.errors - "address") }
            CreateOrderEvent.Locate -> locate()
            CreateOrderEvent.ClearLocation -> set { it.copy(coordinates = null, locationProblem = null) }
            is CreateOrderEvent.ToggleService -> set {
                val ids = if (event.id in it.serviceIds) it.serviceIds - event.id else it.serviceIds + event.id
                it.copy(serviceIds = ids, errors = it.errors - "serviceIds")
            }
            is CreateOrderEvent.SetPartInput -> set { it.copy(partInput = event.v) }
            is CreateOrderEvent.AddPart -> addPart(event.name)
            is CreateOrderEvent.RemovePart -> set { it.copy(spareParts = it.spareParts.filterIndexed { i, _ -> i != event.index }, errors = it.errors - "spareParts") }
            is CreateOrderEvent.SetComment -> set { it.copy(comment = event.v, errors = it.errors - "comment") }
            is CreateOrderEvent.AddFile -> addFile(event.file)
            is CreateOrderEvent.RemoveFile -> set { it.copy(files = it.files.filterIndexed { i, _ -> i != event.index }, errors = it.errors - "files") }
            CreateOrderEvent.ClearProvider -> set { it.copy(providerId = null, failure = null) }
            CreateOrderEvent.RetryCatalog -> loadCatalog()
            CreateOrderEvent.Submit -> submit()
        }
    }

    private fun addPart(raw: String) {
        val name = raw.trim()
        val s = _state.value
        val error = when {
            name.isBlank() -> null
            name.length > OrderLimits.SPARE_PART_NAME -> tr("Keep each part name under {0} characters.", OrderLimits.SPARE_PART_NAME)
            s.spareParts.size >= OrderLimits.SPARE_PARTS -> tr("You can list up to {0} parts.", OrderLimits.SPARE_PARTS)
            s.spareParts.any { it.equals(name, ignoreCase = true) } -> tr("That part is already listed.")
            else -> null
        }
        if (error != null) { set { it.copy(errors = it.errors + ("spareParts" to error)) }; return }
        if (name.isBlank()) return
        set { it.copy(spareParts = it.spareParts + name, partInput = "", errors = it.errors - "spareParts") }
    }

    private fun addFile(file: UploadFile) {
        val s = _state.value
        val problem = OrderLimits.attachmentProblem(file)
            ?: if (s.files.size >= OrderLimits.ATTACHMENTS) tr("You can attach up to {0} files.", OrderLimits.ATTACHMENTS) else null
        if (problem != null) set { it.copy(errors = it.errors + ("files" to problem)) }
        else set { it.copy(files = it.files + file, errors = it.errors - "files") }
    }

    private fun locate() = screenModelScope.launch {
        set { it.copy(locating = true, locationProblem = null) }
        val position = try { getCurrentLocation() } catch (e: Throwable) { null }
        set {
            if (position == null) it.copy(locating = false, locationProblem = tr("We couldn't get your location. Allow location access in the browser, or skip it."))
            else it.copy(locating = false, coordinates = position)
        }
    }

    private fun validate(s: CreateOrderState): Map<String, String> = buildMap {
        if (s.carDescription.isBlank()) put("carDescription", tr("Describe the car, for example \"Toyota Corolla 2018\"."))
        else if (s.carDescription.trim().length > OrderLimits.CAR_DESCRIPTION) put("carDescription", tr("Keep it under {0} characters.", OrderLimits.CAR_DESCRIPTION))
        val date = s.requestedDate.trim()
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date)) put("requestedDate", tr("Pick the day you want the work done."))
        else if (date < todayDate()) put("requestedDate", tr("The date can't be in the past."))
        if (s.address.trim().length > OrderLimits.ADDRESS) put("address", tr("Keep the address under {0} characters.", OrderLimits.ADDRESS))
        if (s.serviceIds.isEmpty()) put("serviceIds", tr("Pick at least one service."))
        else if (s.serviceIds.size > OrderLimits.SERVICES) put("serviceIds", tr("Pick at most {0} services.", OrderLimits.SERVICES))
        if (s.comment.length > OrderLimits.COMMENT) put("comment", tr("Keep the note under {0} characters.", OrderLimits.COMMENT))
    }

    private fun submit() = screenModelScope.launch {
        val s = _state.value
        if (s.submitting || s.createdOrderId != null) return@launch
        // A part typed but not added yet is still meant to be sent.
        if (s.partInput.isNotBlank()) addPart(s.partInput)
        val cur = _state.value
        val errors = validate(cur) + cur.errors.filterKeys { it == "spareParts" || it == "files" }
        if (errors.isNotEmpty()) { set { it.copy(errors = errors, failure = null) }; return@launch }

        set { it.copy(submitting = true, failure = null, errors = emptyMap(), progress = tr("Creating your order")) }
        val draft = OrderDraft(
            carTypeId = cur.carTypeId,
            carDescription = cur.carDescription,
            requestedDate = cur.requestedDate.trim(),
            address = cur.address,
            latitude = cur.coordinates?.first,
            longitude = cur.coordinates?.second,
            comment = cur.comment,
            serviceIds = cur.serviceIds.toList(),
            spareParts = cur.spareParts,
            providerId = cur.providerId
        )
        when (val r = orders.create(draft)) {
            is RequestState.Success -> {
                val id = r.data.id
                val problems = mutableListOf<String>()
                cur.files.forEachIndexed { i, f ->
                    set { it.copy(progress = tr("Uploading file {0} of {1}", i + 1, cur.files.size)) }
                    val up = orders.addAttachment(id, f)
                    if (up is RequestState.Error) problems += "${f.name}: ${up.message}"
                }
                set { it.copy(submitting = false, progress = null, uploadProblems = problems, createdOrderId = id) }
            }
            is RequestState.Error -> set { it.copy(submitting = false, progress = null, failure = r, errors = r.details) }
            else -> set { it.copy(submitting = false, progress = null) }
        }
    }
}
