package com.wadii.features.admin.config

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.localInputToInstant
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.ConfigHistory
import com.wadii.domain.admin.ConfigKey
import com.wadii.features.admin.common.reasonError
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** How one payload value is edited. */
enum class FieldKind { NUMBER, BOOLEAN, TEXT, CHOICE, JSON }

/** One top-level key of a config payload as an editable field. [wasNull] sends `null` back when left blank. */
data class PayloadField(
    val name: String,
    val kind: FieldKind,
    val value: String,
    val options: List<String> = emptyList(),
    val wasNull: Boolean = false,
    val error: String? = null
)

data class ConfigEditor(
    val fields: List<PayloadField> = emptyList(),
    val rawMode: Boolean = false,
    val raw: String = "{}",
    val rawError: String? = null,
    val effectiveFrom: String = "",
    val reason: String = "",
    val reasonError: String? = null,
    val formError: String? = null,
    val saving: Boolean = false
)

data class AdminConfigState(
    /** Keys this admin may read and edit: all four for a super admin, the financial ones for finance. */
    val keys: List<ConfigKey> = emptyList(),
    val key: ConfigKey? = null,
    val config: RequestState<ConfigHistory> = RequestState.Idle,
    val editor: ConfigEditor = ConfigEditor(),
    val expanded: Set<Long> = emptySet()
)

sealed interface AdminConfigEvent {
    data class KeyChanged(val key: ConfigKey) : AdminConfigEvent
    data object Refresh : AdminConfigEvent
    data class FieldChanged(val name: String, val value: String) : AdminConfigEvent
    data class RawMode(val on: Boolean) : AdminConfigEvent
    data class RawChanged(val raw: String) : AdminConfigEvent
    data class EffectiveFromChanged(val value: String) : AdminConfigEvent
    data class ReasonChanged(val value: String) : AdminConfigEvent
    data object Discard : AdminConfigEvent
    data object Publish : AdminConfigEvent
    data class TogglePayload(val versionId: Long) : AdminConfigEvent
}

class AdminConfigViewModel(private val repo: AdminRepository) : BaseViewModel<AdminConfigState, AdminConfigEvent>() {
    override val initialState: AdminConfigState get() = allowedKeys().let { AdminConfigState(keys = it, key = it.firstOrNull()) }
    override val state: StateFlow<AdminConfigState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: AdminConfigEvent) {
        when (event) {
            is AdminConfigEvent.KeyChanged -> { _state.value = _state.value.copy(key = event.key, expanded = emptySet()); load() }
            AdminConfigEvent.Refresh -> load()
            is AdminConfigEvent.FieldChanged -> editor { e ->
                e.copy(fields = e.fields.map { if (it.name == event.name) it.copy(value = event.value, error = null) else it }, formError = null)
            }
            is AdminConfigEvent.RawMode -> toggleRaw(event.on)
            is AdminConfigEvent.RawChanged -> editor { it.copy(raw = event.raw, rawError = null, formError = null) }
            is AdminConfigEvent.EffectiveFromChanged -> editor { it.copy(effectiveFrom = event.value) }
            is AdminConfigEvent.ReasonChanged -> editor { it.copy(reason = event.value, reasonError = null) }
            AdminConfigEvent.Discard -> resetEditor()
            AdminConfigEvent.Publish -> publish()
            is AdminConfigEvent.TogglePayload -> updateState { s ->
                s.copy(expanded = if (event.versionId in s.expanded) s.expanded - event.versionId else s.expanded + event.versionId)
            }
        }
    }

    private fun editor(change: (ConfigEditor) -> ConfigEditor) = updateState { it.copy(editor = change(it.editor)) }

    private fun load() {
        val key = _state.value.key ?: return
        screenModelScope.launch {
            updateState { it.copy(config = RequestState.Loading) }
            val r = repo.config(key)
            _state.value = _state.value.copy(config = r)
            resetEditor()
        }
    }

    /** Starts the editor from the current version's payload. */
    private fun resetEditor() {
        val payload = _state.value.config.getSuccessDataOrNull()?.current?.payload ?: JsonObject(emptyMap())
        _state.value = _state.value.copy(editor = ConfigEditor(fields = fieldsOf(payload), raw = pretty(payload), rawMode = payload.isEmpty()))
    }

    private fun toggleRaw(on: Boolean) {
        val e = _state.value.editor
        if (on == e.rawMode) return
        if (on) {
            val (payload, fields) = payloadOf(e.fields)
            _state.value = _state.value.copy(editor = if (payload != null) e.copy(rawMode = true, raw = pretty(payload), rawError = null) else e.copy(fields = fields))
        } else {
            val parsed = parseObject(e.raw)
            _state.value = _state.value.copy(editor = if (parsed != null) e.copy(rawMode = false, fields = fieldsOf(parsed), rawError = null)
            else e.copy(rawError = tr("This isn't a valid JSON object. Fix it before going back to the form.")))
        }
    }

    private fun publish() {
        val s = _state.value
        val key = s.key ?: return
        val e = s.editor
        val payload: JsonObject? = if (e.rawMode) parseObject(e.raw) else payloadOf(e.fields).first
        val reasonErr = reasonError(e.reason)
        if (payload == null || reasonErr != null) {
            _state.value = s.copy(editor = e.copy(
                reasonError = reasonErr,
                rawError = if (e.rawMode && payload == null) tr("This isn't a valid JSON object.") else null,
                fields = if (!e.rawMode) payloadOf(e.fields).second else e.fields
            ))
            return
        }
        val effectiveFrom = localInputToInstant(e.effectiveFrom)
        screenModelScope.launch {
            _state.value = _state.value.copy(editor = e.copy(saving = true, formError = null))
            when (val r = repo.publishConfig(key, payload, effectiveFrom, e.reason.trim())) {
                is RequestState.Success -> {
                    AppState.toast(tr("New version published"))
                    load()
                }
                is RequestState.Error -> _state.value = _state.value.copy(editor = e.copy(saving = false,
                    formError = listOf(r.message, r.details.entries.joinToString(" ") { (k, v) -> "$k: $v" }).filter { it.isNotBlank() }.joinToString(" ")))
                else -> {}
            }
        }
    }

    private fun allowedKeys(): List<ConfigKey> = when {
        Session.hasAdminRole(AdminRole.SUPER_ADMIN) -> ConfigKey.entries.toList()
        Session.hasAdminRole(AdminRole.FINANCE_ADMIN) -> ConfigKey.entries.filter { it.financial }
        else -> emptyList()
    }

    companion object {
        private val prettyJson = Json { prettyPrint = true }

        /** Known enum-like values, by payload field name (COMMISSION and SELLER payloads). */
        val choices: Map<String, List<String>> = mapOf(
            "mode" to listOf("NONE", "FIXED", "PERCENT"),
            "payer" to listOf("CUSTOMER", "PROVIDER"),
            "feeMode" to listOf("NONE", "FIXED", "PERCENT"),
            "feeTiming" to listOf("ON_PUBLISH", "ON_SOLD")
        )

        fun pretty(el: JsonElement): String = prettyJson.encodeToString(JsonElement.serializer(), el)

        fun parseObject(raw: String): JsonObject? = try { Json.parseToJsonElement(raw) as? JsonObject } catch (_: Throwable) { null }

        fun fieldsOf(payload: JsonObject): List<PayloadField> = payload.map { (name, v) ->
            when {
                v is JsonNull -> PayloadField(name, if (name in choices) FieldKind.CHOICE else FieldKind.TEXT, "", choices[name].orEmpty(), wasNull = true)
                v is JsonPrimitive && v.isString -> PayloadField(name, if (name in choices) FieldKind.CHOICE else FieldKind.TEXT, v.content, choices[name].orEmpty())
                v is JsonPrimitive && v.booleanOrNull != null -> PayloadField(name, FieldKind.BOOLEAN, v.content)
                v is JsonPrimitive -> PayloadField(name, FieldKind.NUMBER, v.content)
                v is JsonObject || v is JsonArray -> PayloadField(name, FieldKind.JSON, pretty(v))
                else -> PayloadField(name, FieldKind.TEXT, v.toString())
            }
        }

        /** The payload built from the form, or null with the fields carrying their errors. */
        fun payloadOf(fields: List<PayloadField>): Pair<JsonObject?, List<PayloadField>> {
            val checked = fields.map { f ->
                val error = when (f.kind) {
                    FieldKind.NUMBER -> if (f.value.trim().toDoubleOrNull() == null) tr("Enter a number.") else null
                    FieldKind.JSON -> if (runCatching { Json.parseToJsonElement(f.value) }.isFailure) tr("This isn't valid JSON.") else null
                    else -> null
                }
                f.copy(error = error)
            }
            if (checked.any { it.error != null }) return null to checked
            val payload = JsonObject(checked.associate { f ->
                f.name to when (f.kind) {
                    FieldKind.NUMBER -> f.value.trim().let { t -> t.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(t.toDouble()) }
                    FieldKind.BOOLEAN -> JsonPrimitive(f.value == "true")
                    FieldKind.JSON -> Json.parseToJsonElement(f.value)
                    FieldKind.TEXT, FieldKind.CHOICE -> if (f.value.isBlank() && f.wasNull) JsonNull else JsonPrimitive(f.value)
                }
            })
            return payload to checked
        }
    }
}
