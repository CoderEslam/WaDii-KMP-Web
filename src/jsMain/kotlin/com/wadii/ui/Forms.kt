package com.wadii.ui

import org.jetbrains.compose.web.attributes.disabled
import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.attributes.selected
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Input
import org.jetbrains.compose.web.dom.Label
import org.jetbrains.compose.web.dom.Option
import org.jetbrains.compose.web.dom.Select
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.TextArea

/*
 * Form fields. Every field renders a visible <label for>, an optional hint and an error linked with
 * aria-describedby / aria-invalid. Values are Strings; parse numbers in the ViewModel (see [parseMoney]).
 */

@Composable
private fun FieldFrame(id: String, label: String, hint: String?, error: String?, required: Boolean, content: @Composable (describedBy: String?) -> Unit) {
    val hintId = "$id-hint"
    val errId = "$id-err"
    val describedBy = listOfNotNull(hint?.let { hintId }, error?.let { errId }).joinToString(" ").ifBlank { null }
    Div(attrs = { cls("field") }) {
        Label(forId = id) {
            Text(label)
            if (required) Span(attrs = { attr("aria-hidden", "true"); cls("muted") }) { Text(" *") }
        }
        content(describedBy)
        if (hint != null) Span(attrs = { cls("hint"); id(hintId) }) { Text(hint) }
        if (error != null) Span(attrs = { cls("err"); id(errId) }) { Text(error) }
    }
}

/**
 * Single-line text input. [type]: "text", "email", "tel", "password", "search", "date", "time", "datetime-local".
 * [inputMode] "decimal" / "numeric" gives phones the number pad without the quirks of type=number.
 */
@Composable
fun TextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    type: String = "text",
    hint: String? = null,
    error: String? = null,
    placeholder: String? = null,
    required: Boolean = false,
    inputMode: String? = null,
    autocomplete: String? = null,
    maxLength: Int? = null,
    enabled: Boolean = true,
    min: String? = null,
    max: String? = null
) {
    val id = rememberDomId("in")
    FieldFrame(id, label, hint, error, required) { describedBy ->
        val inputType: InputType<String> = when (type) {
            "email" -> InputType.Email
            "tel" -> InputType.Tel
            "password" -> InputType.Password
            "search" -> InputType.Search
            "date" -> InputType.Date
            "time" -> InputType.Time
            "datetime-local" -> InputType.DateTimeLocal
            "url" -> InputType.Url
            else -> InputType.Text
        }
        Input(inputType) {
            id(id); cls("input")
            value(value)
            onInput { onChange(it.value) }
            if (placeholder != null) attr("placeholder", placeholder)
            if (required) attr("required", "")
            if (inputMode != null) attr("inputmode", inputMode)
            if (autocomplete != null) attr("autocomplete", autocomplete)
            if (maxLength != null) attr("maxlength", maxLength.toString())
            if (min != null) attr("min", min)
            if (max != null) attr("max", max)
            if (!enabled) disabled()
            if (error != null) attr("aria-invalid", "true")
            if (describedBy != null) attr("aria-describedby", describedBy)
        }
    }
}

/** Money / number input as text with the decimal keypad. Parse with [parseMoney] / [parseIntOrNull]. */
@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, hint: String? = null, error: String? = null, required: Boolean = false, integer: Boolean = false, enabled: Boolean = true) =
    TextField(label, value, { v -> onChange(v.filter { it.isDigit() || (!integer && (it == '.' || it == ',')) }.replace(',', '.')) },
        hint = hint, error = error, required = required, inputMode = if (integer) "numeric" else "decimal", enabled = enabled)

@Composable
fun TextAreaField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    rows: Int = 4,
    maxLength: Int? = null,
    placeholder: String? = null
) {
    val id = rememberDomId("ta")
    FieldFrame(id, label, hint, error, required) { describedBy ->
        TextArea(value = value, attrs = {
            id(id); cls("textarea"); attr("rows", rows.toString())
            onInput { onChange(it.value) }
            if (maxLength != null) attr("maxlength", maxLength.toString())
            if (placeholder != null) attr("placeholder", placeholder)
            if (error != null) attr("aria-invalid", "true")
            if (describedBy != null) attr("aria-describedby", describedBy)
        })
    }
}

/** Native select (best on phones). [options] are value → label; [emptyLabel] adds a "" option first. */
@Composable
fun SelectField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onChange: (String) -> Unit,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    emptyLabel: String? = null,
    enabled: Boolean = true
) {
    val id = rememberDomId("sel")
    FieldFrame(id, label, hint, error, required) { describedBy ->
        Select(attrs = {
            id(id); cls("select")
            onChange { e -> onChange(e.value ?: "") }
            if (!enabled) disabled()
            if (error != null) attr("aria-invalid", "true")
            if (describedBy != null) attr("aria-describedby", describedBy)
        }) {
            if (emptyLabel != null) Option("", attrs = { if (value.isEmpty()) selected() }) { Text(emptyLabel) }
            options.forEach { (v, l) -> Option(v, attrs = { if (v == value) selected() }) { Text(l) } }
        }
    }
}

/** Checkbox with its label as the click target (≥44px tall). */
@Composable
fun CheckField(label: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null, enabled: Boolean = true) {
    val id = rememberDomId("cb")
    Label(forId = id, attrs = { cls("check") }) {
        Input(InputType.Checkbox) {
            id(id); checked(checked)
            onChange { onChange(it.value) }
            if (!enabled) disabled()
        }
        Span(attrs = { cls("stack-sm") }) {
            Span { Text(label) }
            if (hint != null) Span(attrs = { cls("muted", "small") }) { Text(hint) }
        }
    }
}

/** "1,250.5" → 1250.5; null when blank or not a number. */
fun parseMoney(text: String): Double? = text.trim().replace(",", "").takeIf { it.isNotEmpty() }?.toDoubleOrNull()

fun parseIntOrNull(text: String): Int? = text.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()

/** Money as an input string without trailing ".0". */
fun moneyInput(v: Double?): String = when {
    v == null -> ""
    v == kotlin.math.floor(v) -> v.toLong().toString()
    else -> v.toString()
}
