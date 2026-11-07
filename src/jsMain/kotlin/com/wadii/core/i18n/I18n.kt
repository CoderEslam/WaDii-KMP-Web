package com.wadii.core.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.core.i18n.ar.arabicStrings
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.browser.window

/** The languages the app ships. [dir] is the HTML text direction, [code] the BCP 47 tag sent to the server. */
enum class AppLanguage(val code: String, val dir: String, val nativeName: String) {
    EN("en", "ltr", "English"),
    AR("ar", "rtl", "العربية");

    val isRtl: Boolean get() = dir == "rtl"
}

/**
 * The UI language. English text is the source and the lookup key: screens write `tr("My orders")` and
 * Arabic comes from the dictionaries in `core/i18n/ar`. A missing translation falls back to the English text
 * (and is logged once), so a new string never shows a blank.
 *
 * [language] is Compose state: composables that call [tr] re-render when it changes. Text a ViewModel already
 * stored (a toast, an error) keeps the language it was made in until it is produced again.
 */
object I18n {
    private const val STORAGE_KEY = "language"

    var language by mutableStateOf(initialLanguage())
        private set

    val isRtl: Boolean get() = language.isRtl

    fun select(lang: AppLanguage) {
        language = lang
        try { localStorage.setItem(STORAGE_KEY, lang.code) } catch (_: Throwable) {}
        applyToDocument()
    }

    fun toggle() = select(if (language == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR)

    /** `<html lang dir>` drive the RTL layout, the Arabic font and screen readers. */
    fun applyToDocument() {
        val root = document.documentElement ?: return
        root.setAttribute("lang", language.code)
        root.setAttribute("dir", language.dir)
    }

    internal fun lookup(en: String): String {
        if (language == AppLanguage.EN) return en
        val ar = arabicStrings[en]
        if (ar == null && reported.add(en)) console.warn("[i18n] missing Arabic for: \"$en\"")
        return ar ?: en
    }

    private val reported = mutableSetOf<String>()

    private fun initialLanguage(): AppLanguage {
        val saved = try { localStorage.getItem(STORAGE_KEY) } catch (_: Throwable) { null }
        AppLanguage.entries.firstOrNull { it.code == saved }?.let { return it }
        val browser = (window.navigator.language).lowercase()
        return if (browser.startsWith("ar")) AppLanguage.AR else AppLanguage.EN
    }
}

/** [en] in the current UI language. */
fun tr(en: String): String = I18n.lookup(en)

/**
 * [en] in the current UI language with `{0}`, `{1}`, ... replaced by [args]:
 * `tr("{0} is typing", name)`. Keep the whole sentence in one key so Arabic can reorder the parts.
 */
fun tr(en: String, vararg args: Any?): String {
    var out = I18n.lookup(en)
    args.forEachIndexed { i, a -> out = out.replace("{$i}", a?.toString() ?: "") }
    return out
}

/** Count phrases: [one] for 1, [other] otherwise, both with `{0}` for the number. */
fun trCount(n: Number, one: String, other: String): String = tr(if (n.toDouble() == 1.0) one else other, n)
