package com.wadii.features.provider.components

import androidx.compose.runtime.Composable
import com.wadii.core.i18n.tr
import com.wadii.core.session.Session
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.Category
import com.wadii.ui.CheckField
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import kotlin.math.round
import kotlin.math.roundToLong

/* Small helpers shared by the provider screens. */

/** Re-reads `GET /me` so `capabilities.provider` (and with it provider mode) follows the application status. */
suspend fun refreshSessionUser(account: AccountRepository) {
    val r = account.me()
    if (r is RequestState.Success) Session.updateUser(r.data)
}

/** A count that arrives as a JSON number. */
fun countText(v: Double?): String = v?.roundToLong()?.toString() ?: "—"

/** A 0..1 rate as a percentage with one decimal. */
fun percentText(rate: Double?): String {
    if (rate == null) return "—"
    val p = round(rate * 1000) / 10
    return if (p == kotlin.math.floor(p)) "${p.toLong()}%" else "$p%"
}

fun oneDecimal(v: Double?): String = v?.let { (round(it * 10) / 10).toString() } ?: "—"

/** dayOfWeek 1 = Monday … 7 = Sunday (API_V1 §5). */
fun dayLabel(dayOfWeek: Int): String = tr(
    when (dayOfWeek) {
        1 -> "Monday"; 2 -> "Tuesday"; 3 -> "Wednesday"; 4 -> "Thursday"; 5 -> "Friday"; 6 -> "Saturday"; 7 -> "Sunday"; else -> "Day {0}"
    }, dayOfWeek
)

/** Active catalog categories (fallback: whatever the provider already has, so a list never renders empty). */
fun selectableCategories(current: List<Category> = emptyList()): List<Category> =
    (Catalog.categories.filter { it.active } + current).distinctBy { it.id }.sortedBy { it.sortOrder }

/** Multi-select of service categories as checkboxes, with an error line under the group. */
@Composable
fun CategoryChecklist(label: String, categories: List<Category>, selected: Set<Long>, error: String?, onToggle: (Long, Boolean) -> Unit) {
    Div(attrs = { cls("stack-sm"); attr("role", "group"); attr("aria-label", label) }) {
        Span(attrs = { cls("label") }) { Text(label) }
        Div(attrs = { cls("grid-2") }) {
            categories.forEach { c -> CheckField(c.name, c.id in selected, { onToggle(c.id, it) }) }
        }
        if (error != null) Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(error) }
    }
}
