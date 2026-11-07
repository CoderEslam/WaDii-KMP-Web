package com.wadii.domain.marketplace

import com.wadii.core.i18n.tr
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Session
import com.wadii.core.todayDate

/** Display rules of the marketplace. The server re-checks every one of them. */
object MarketplaceRules {
    private val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val linkPattern = Regex("^https?://[^\\s/$.?#][^\\s]*$", RegexOption.IGNORE_CASE)

    fun dayName(dayOfWeek: Int): String = dayNames.getOrNull(dayOfWeek - 1)?.let { tr(it) } ?: tr("Day {0}", dayOfWeek)

    /** Only plain http(s) links are ever rendered or opened (no `javascript:` / `data:`). */
    fun safeLink(url: String?): String? = url?.trim()?.takeIf { linkPattern.matches(it) }

    /** `HH:mm` of a server `LocalTime` (`09:00` or `09:00:00`). */
    fun hhmm(time: String): String = if (time.length >= 5) time.substring(0, 5) else time

    /** Seven rows Monday..Sunday; a day without a window is closed. Empty when the branch published no hours. */
    fun weekly(branch: Branch): List<Pair<String, String?>> {
        if (!branch.hasSchedule) return emptyList()
        return (1..7).map { day ->
            val windows = branch.workingHours.filter { it.dayOfWeek == day }.sortedBy { it.opensAt }
            dayName(day) to windows.takeIf { it.isNotEmpty() }?.joinToString(tr(", ")) { tr("{0} to {1}", hhmm(it.opensAt), hhmm(it.closesAt)) }
        }
    }

    /** The offer's last day has passed (display only; the server lists only current offers outside a provider page). */
    fun ended(offer: PromoOffer): Boolean = offer.endDate?.let { it.take(10) < todayDate() } ?: false

    fun isOwnProfile(providerId: Long): Boolean = Session.providerId == providerId

    fun canOrder(): Boolean = PermissionManager.can(Permission.PLACE_ORDERS)

    /** "Request a quote" is offered only to customers, for an eligible provider that isn't the caller's own profile. */
    fun canRequestQuote(p: PublicProvider): Boolean = p.acceptingOrders && canOrder() && !isOwnProfile(p.id)

    /** Great-circle distance in km. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = (lat2 - lat1) * kotlin.math.PI / 180
        val dLon = (lon2 - lon1) * kotlin.math.PI / 180
        val a = kotlin.math.sin(dLat / 2).let { it * it } +
            kotlin.math.cos(lat1 * kotlin.math.PI / 180) * kotlin.math.cos(lat2 * kotlin.math.PI / 180) * kotlin.math.sin(dLon / 2).let { it * it }
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }

    /**
     * The address to show on a provider card: with the caller's position, the nearest branch that has coordinates
     * (with its distance); otherwise the first branch. Null when the provider lists no branch.
     */
    fun branchLine(p: PublicProvider, lat: Double?, lon: Double?): String? {
        val branches = p.branches.filter { it.address.isNotBlank() || it.name.isNotBlank() }
        if (branches.isEmpty()) return null
        val label: (Branch) -> String = { it.address.ifBlank { it.name } }
        if (lat != null && lon != null) {
            val nearest = branches.filter { it.latitude != null && it.longitude != null }
                .minByOrNull { distanceKm(lat, lon, it.latitude!!, it.longitude!!) }
            if (nearest != null) {
                val km = distanceKm(lat, lon, nearest.latitude!!, nearest.longitude!!)
                val d = tr("{0} km", if (km < 10) (kotlin.math.round(km * 10) / 10).toString() else kotlin.math.round(km).toInt().toString())
                return "${label(nearest)} · $d"
            }
        }
        val more = branches.size - 1
        return if (more > 0) tr("{0} (+{1} more)", label(branches.first()), more) else label(branches.first())
    }

    fun ratingLabel(avg: Double): String {
        val r = kotlin.math.round(avg * 10) / 10
        return if (r == kotlin.math.floor(r)) "${r.toInt()}.0" else r.toString()
    }
}
