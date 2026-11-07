package com.wadii.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wadii.core.i18n.AppLanguage
import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.core.network.Page
import com.wadii.utils.RequestState
import kotlinx.coroutines.delay
import kotlin.js.Date
import kotlin.math.abs
import kotlin.math.roundToLong

// ── Enums from the wire ────────────────────────────────────────────────────────────────────────────
/**
 * Backend enums arrive as strings. Map them with a fallback so a new server value never crashes the app
 * (frontend brief §47). Every status enum in the app has an `UNKNOWN` entry used as [fallback].
 */
inline fun <reified E : Enum<E>> wireEnum(value: String?, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == value } ?: fallback

// ── Paging ─────────────────────────────────────────────────────────────────────────────────────────
/**
 * One paginated list in a ViewModel state (§1.4: `?page=0&size=20`). Start with `Paged()`, call [startLoading]
 * before a request, then [loaded] / [failed]. `page == -1` means nothing loaded yet.
 */
data class Paged<T>(
    val items: List<T> = emptyList(),
    val page: Int = -1,
    val totalPages: Int = 0,
    val totalItems: Long = 0,
    val loading: Boolean = false,
    val error: RequestState.Error? = null
) {
    val loadedOnce: Boolean get() = page >= 0
    val endReached: Boolean get() = loadedOnce && page + 1 >= totalPages
    val initialLoading: Boolean get() = loading && !loadedOnce
    val loadingMore: Boolean get() = loading && loadedOnce
    val isEmpty: Boolean get() = loadedOnce && !loading && error == null && items.isEmpty()
    val nextPage: Int get() = if (loadedOnce) page + 1 else 0

    fun startLoading(): Paged<T> = copy(loading = true, error = null)

    /** [reset] = this was page 0 of a refresh, so drop what was there. */
    fun loaded(p: Page<T>, reset: Boolean = p.page == 0): Paged<T> = copy(
        items = if (reset) p.items else items + p.items,
        page = p.page, totalPages = p.totalPages, totalItems = p.totalItems, loading = false, error = null
    )

    fun failed(e: RequestState.Error): Paged<T> = copy(loading = false, error = e)

    /** Replace one row after a mutation, matched by [same]. */
    fun replace(item: T, same: (T, T) -> Boolean): Paged<T> = copy(items = items.map { if (same(it, item)) item else it })
}

// ── Money ──────────────────────────────────────────────────────────────────────────────────────────
/** Two-decimal amount as the server validates it (`@Digits(fraction = 2)`). */
fun roundMoney(v: Double): Double = kotlin.math.round(v * 100) / 100

/** True for an amount the server would refuse for having too many decimals. */
fun hasMoreThanTwoDecimals(v: Double): Boolean = abs(v * 100 - kotlin.math.round(v * 100)) > 1e-6

/** Amounts are 2-decimal values in EGP (API header). Formatting only; the client never computes totals the server gives. */
fun formatMoney(amount: Double?, currency: String? = "EGP"): String {
    val v = amount ?: 0.0
    val cents = (abs(v) * 100).roundToLong()
    val whole = (cents / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val frac = (cents % 100).toString().padStart(2, '0')
    val sign = if (v < 0) "-" else ""
    val cur = currency ?: "EGP"
    // Arabic puts the currency after the number: `1,200.00 ج.م`.
    return if (I18n.language == AppLanguage.AR) "$sign$whole.$frac ${if (cur == "EGP") "ج.م" else cur}" else "$cur $sign$whole.$frac"
}

// ── Time ───────────────────────────────────────────────────────────────────────────────────────────
private val monthsEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val monthsAr = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
private val months: List<String> get() = if (I18n.language == AppLanguage.AR) monthsAr else monthsEn
private fun two(n: Int) = n.toString().padStart(2, '0')

/** Epoch millis of an ISO-8601 instant or date, or null. */
fun epochOf(iso: String?): Double? {
    if (iso.isNullOrBlank()) return null
    val t = Date(iso).getTime()
    return if (t.isNaN()) null else t
}

/** `29 Oct 2026` (local time zone). */
fun formatDate(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    // Plain dates (`2026-11-01`) are calendar days, not instants: don't shift them through UTC.
    if (iso.length == 10) {
        val m = iso.substring(5, 7).toIntOrNull() ?: return iso
        return "${iso.substring(8, 10).trimStart('0')} ${months[(m - 1).coerceIn(0, 11)]} ${iso.substring(0, 4)}"
    }
    val ms = epochOf(iso) ?: return iso
    val d = Date(ms)
    return "${d.getDate()} ${months[d.getMonth()]} ${d.getFullYear()}"
}

/** `29 Oct 2026, 14:05` (local time zone). */
fun formatDateTime(iso: String?): String {
    val ms = epochOf(iso) ?: return iso.orEmpty()
    val d = Date(ms)
    return "${d.getDate()} ${months[d.getMonth()]} ${d.getFullYear()}, ${two(d.getHours())}:${two(d.getMinutes())}"
}

/** `5 min ago`, `3 h ago`, `2 d ago`, then the date. */
fun timeAgo(iso: String?, now: Double = Date.now()): String {
    val ms = epochOf(iso) ?: return ""
    val mins = ((now - ms) / 60_000).toLong()
    return when {
        mins < 1 -> tr("just now")
        mins < 60 -> tr("{0} min ago", mins)
        mins < 24 * 60 -> tr("{0} h ago", mins / 60)
        mins < 7 * 24 * 60 -> tr("{0} d ago", mins / (24 * 60))
        else -> formatDate(iso)
    }
}

/** `3h 25m`, `2d 4h`, `12m`. */
fun formatDuration(ms: Double): String {
    val totalMin = (ms / 60_000).toLong().coerceAtLeast(0)
    val d = totalMin / (24 * 60)
    val h = (totalMin % (24 * 60)) / 60
    val m = totalMin % 60
    return when {
        d > 0 -> tr("{0}d {1}h", d, h)
        h > 0 -> tr("{0}h {1}m", h, m)
        else -> tr("{0}m", m)
    }
}

/**
 * Expiry of an offer / deadline: `Expires in 3h 25m` or `Expired`. Display only; the server decides.
 * [verb] is an English key with `{0}` for the duration, e.g. `"Offers close in {0}"`.
 */
fun expiryLabel(expiresAt: String?, now: Double = Date.now(), verb: String = "Expires in {0}"): String {
    val end = epochOf(expiresAt) ?: return ""
    return if (end <= now) tr("Expired") else tr(verb, formatDuration(end - now))
}

fun isPast(iso: String?, now: Double = Date.now()): Boolean = (epochOf(iso) ?: Double.MAX_VALUE) <= now

/** The current time, re-read every [everyMs], for live countdowns. */
@Composable
fun rememberNow(everyMs: Long = 30_000): Double {
    var now by remember { mutableStateOf(Date.now()) }
    LaunchedEffect(everyMs) {
        while (true) {
            delay(everyMs)
            now = Date.now()
        }
    }
    return now
}

/** `yyyy-MM-dd` of today in the local zone. */
fun todayDate(): String {
    val d = Date()
    return "${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}"
}

/** A local `datetime-local` input value (`2026-10-31T08:00`) to an ISO instant in UTC. */
fun localInputToInstant(value: String): String? {
    if (value.isBlank()) return null
    val ms = Date(value).getTime()
    return if (ms.isNaN()) null else Date(ms).toISOString()
}

/** An ISO instant to a `datetime-local` input value in the local zone. */
fun instantToLocalInput(iso: String?): String {
    val ms = epochOf(iso) ?: return ""
    val d = Date(ms)
    return "${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}T${two(d.getHours())}:${two(d.getMinutes())}"
}
