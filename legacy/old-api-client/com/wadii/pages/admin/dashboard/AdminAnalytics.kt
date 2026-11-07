package com.wadii.pages.admin.dashboard

import com.wadii.domain.model.admin.AdminNotification
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.stage
import kotlin.js.Date
import kotlin.math.roundToInt

/**
 * Everything the admin overview shows, derived from the oversight lists in [AdminState]. Pure functions so
 * the screen only lays out numbers. Days are the browser's local calendar days; server timestamps are local
 * date-times without a zone (API_REFERENCE "Shared entity shapes"), so their first 10 chars are the day.
 */
object AdminAnalytics {

    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun two(n: Int) = n.toString().padStart(2, '0')

    /** The last [count] days as `yyyy-MM-dd`, oldest first, ending today. */
    fun lastDays(count: Int): List<String> {
        val now = Date.now()
        return (count - 1 downTo 0).map { back ->
            val d = Date(now - back * 86_400_000.0)
            "${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}"
        }
    }

    /** `2026-10-21` → `Oct 21`. */
    fun shortDay(iso: String): String {
        val m = iso.substring(5, 7).toIntOrNull() ?: return iso
        return "${months[(m - 1).coerceIn(0, 11)]} ${iso.substring(8, 10).trimStart('0')}"
    }

    private fun dayOf(ts: String) = ts.take(10)

    private fun countByDay(days: List<String>, stamps: List<String>): List<Int> {
        val counts = stamps.groupingBy { dayOf(it) }.eachCount()
        return days.map { counts[it] ?: 0 }
    }

    /** Daily platform activity, one series per step of the order flow. */
    data class Trend(
        val days: List<String>,
        val newOrders: List<Int>,
        val proposals: List<Int>,
        val accepted: List<Int>,
        val completed: List<Int>
    ) {
        val total get() = newOrders.sum() + proposals.sum() + accepted.sum() + completed.sum()
    }

    fun trend(s: AdminState, count: Int = 30): Trend {
        val days = lastDays(count)
        fun ofType(type: String) = s.notifications.filter { it.type == type }
        // NEW_ORDER goes to every invited provider: count each order once.
        val orderStamps = ofType("NEW_ORDER").distinctBy { it.orderId ?: -it.id }.map { it.createdAt }
        return Trend(
            days = days,
            newOrders = countByDay(days, orderStamps),
            proposals = countByDay(days, s.responses.map { it.createdAt }),
            accepted = countByDay(days, ofType("RESPONSE_ACCEPTED").map { it.createdAt }),
            completed = countByDay(days, ofType("ORDER_COMPLETED").map { it.createdAt })
        )
    }

    /** Every system event per day (inbox rows + proposals), for the 3D pulse. */
    fun pulse(s: AdminState, count: Int = 14): List<Int> {
        val days = lastDays(count)
        val stamps = s.notifications.map { it.createdAt } + s.responses.map { it.createdAt } +
            s.requests.map { it.requestedAt }
        return countByDay(days, stamps.filter { it.isNotBlank() })
    }

    data class StageCount(val label: String, val count: Int)

    fun orderStages(s: AdminState): List<StageCount> = listOf(
        StageCount("Waiting for proposals", s.orders.count { it.stage() == OrderStage.Waiting }),
        StageCount("Proposals received", s.orders.count { it.stage() == OrderStage.HasProposals }),
        StageCount("Accepted", s.orders.count { it.stage() == OrderStage.Accepted }),
        StageCount("In progress", s.orders.count { it.stage() == OrderStage.InProgress }),
        StageCount("Completed", s.orders.count { it.stage() == OrderStage.Completed }),
        StageCount("Cancelled", s.orders.count { it.stage() == OrderStage.Cancelled })
    )

    /** Funnel health as whole percentages with the counts behind them. */
    data class Health(
        val coverage: Int, val coverageDetail: String,
        val acceptance: Int, val acceptanceDetail: String,
        val completion: Int, val completionDetail: String,
        val cancellation: Int, val cancellationDetail: String
    )

    private fun pct(part: Int, whole: Int) = if (whole == 0) 0 else (part * 100.0 / whole).roundToInt()

    fun health(s: AdminState): Health {
        val stages = s.orders.map { it.stage() }
        val total = stages.size
        val live = stages.count { it != OrderStage.Cancelled }
        val won = stages.count { it == OrderStage.Accepted || it == OrderStage.InProgress || it == OrderStage.Completed }
        val withProposals = won + stages.count { it == OrderStage.HasProposals }
        val done = stages.count { it == OrderStage.Completed }
        val cancelled = stages.count { it == OrderStage.Cancelled }
        return Health(
            coverage = pct(withProposals, live), coverageDetail = "$withProposals of $live open or closed orders got a proposal",
            acceptance = pct(won, withProposals), acceptanceDetail = "$won of $withProposals orders with proposals picked a seller",
            completion = pct(done, won), completionDetail = "$done of $won accepted jobs are finished",
            cancellation = pct(cancelled, total), cancellationDetail = "$cancelled of $total orders were cancelled"
        )
    }

    data class Ranked(val label: String, val value: Double, val note: String? = null)

    fun topServices(s: AdminState, limit: Int = 6): List<Ranked> =
        s.orders.flatMap { o -> o.services.map { it.name } }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(limit)
            .map { Ranked(it.key, it.value.toDouble()) }

    fun topCities(s: AdminState, limit: Int = 6): List<Ranked> =
        s.users.mapNotNull { it.city.name.takeIf { n -> n.isNotBlank() } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(limit)
            .map { Ranked(it.key, it.value.toDouble()) }

    /** Sellers ranked by proposals that won, with how many they sent. */
    fun topSellers(s: AdminState, limit: Int = 6): List<Ranked> =
        s.responses.filter { it.provider.name.isNotBlank() }.groupBy { it.provider.id }.values
            .map { rs ->
                val won = rs.count { it.state == "ACCEPTED" }
                Ranked(rs.first().provider.name, won.toDouble(), "of ${rs.size} sent")
            }
            .filter { it.value > 0 }.sortedByDescending { it.value }.take(limit)

    fun ratingSpread(s: AdminState): List<Int> = (1..5).map { star -> s.rates.count { it.rate.roundToInt().coerceIn(1, 5) == star } }

    fun averageRating(s: AdminState): Double = if (s.rates.isEmpty()) 0.0 else s.rates.sumOf { it.rate } / s.rates.size

    /** Mean quote of every proposal that has priced parts. */
    fun averageQuote(s: AdminState): Double {
        val priced = s.responses.filter { it.totalPrice > 0 }
        return if (priced.isEmpty()) 0.0 else priced.sumOf { it.totalPrice } / priced.size
    }

    /** Sum of the accepted proposals: the value of work the marketplace closed. */
    fun closedValue(s: AdminState): Double = s.responses.filter { it.state == "ACCEPTED" }.sumOf { it.totalPrice }

    data class AdPerf(val title: String, val impressions: Int, val clicks: Int, val status: String) {
        val ctr: Double get() = if (impressions == 0) 0.0 else clicks * 100.0 / impressions
    }

    fun adPerformance(s: AdminState, limit: Int = 5): List<AdPerf> =
        s.ads.map { AdPerf(it.title.ifBlank { "Untitled ad" }, it.impressions, it.clicks, it.status) }
            .sortedByDescending { it.impressions }.take(limit)

    fun adTotals(s: AdminState): Pair<Int, Int> = s.ads.sumOf { it.impressions } to s.ads.sumOf { it.clicks }

    fun roles(s: AdminState): Triple<Int, Int, Int> =
        Triple(s.users.count { it.role == "USER" }, s.users.count { it.role == "PROVIDER" }, s.users.count { it.role == "ADMIN" })

    /** Newest events first, admin-wide. */
    fun recentActivity(s: AdminState, limit: Int = 8): List<AdminNotification> =
        s.notifications.sortedByDescending { it.createdAt }.take(limit)

    /** "5 min ago", "3 h ago", "Oct 21". */
    fun ago(ts: String): String {
        if (ts.isBlank()) return ""
        val then = Date(ts).getTime()
        if (then.isNaN()) return shortDay(ts)
        val mins = ((Date.now() - then) / 60_000).toInt()
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 24 * 60 -> "${mins / 60} h ago"
            mins < 7 * 24 * 60 -> "${mins / (24 * 60)} d ago"
            else -> shortDay(ts)
        }
    }

    /** Plain-language name of a notification type for the activity feed. */
    fun describe(type: String?): String = when (type) {
        "NEW_ORDER" -> "New order sent to sellers"
        "NEW_RESPONSE" -> "Seller sent a proposal"
        "RESPONSE_ACCEPTED" -> "Proposal accepted"
        "RESPONSE_DECLINED" -> "Proposal declined (another won)"
        "RESPONSE_REJECTED" -> "Proposal turned down"
        "ORDER_CANCELED" -> "Order cancelled"
        "ORDER_STARTED" -> "Job started"
        "ORDER_COMPLETED" -> "Job completed"
        "PROVIDER_ACCEPTED" -> "Seller application approved"
        "PROVIDER_REJECTED" -> "Seller application rejected"
        else -> "Notification"
    }
}
