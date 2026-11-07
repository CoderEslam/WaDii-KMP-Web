package com.wadii.domain.admin

import com.wadii.core.epochOf
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Permission
import com.wadii.core.session.Role
import com.wadii.domain.shared.AdStatus
import com.wadii.domain.shared.Advertisement
import com.wadii.domain.shared.AdsRepository
import com.wadii.domain.shared.OrderStatus
import com.wadii.ui.Tone
import com.wadii.utils.RequestState
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.js.Date

// ── Status buckets the dashboard counts ────────────────────────────────────────────────────────────
// Only the wire names, labels and tones needed to count and chart other modules' admin lists. The owning
// features keep their own models; these never describe a payment, refund or dispute themselves.

/** `PaymentStatus` (§9.1). */
enum class PaymentBucket(private val en: String, val tone: Tone) {
    PENDING("Waiting for payment", Tone.Neutral),
    PROOF_SUBMITTED("Proof to confirm", Tone.Warning),
    PROVIDER_CONFIRMED("Confirmed", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    DISPUTED("Disputed", Tone.Danger),
    EXPIRED("Expired", Tone.Neutral),
    CANCELED("Canceled", Tone.Neutral),
    REFUNDED("Refunded", Tone.Info);

    val label: String get() = tr(en)
}

/** `RefundStatus` (§11). PROCESSING / FAILED are reserved for gateways but still counted. */
enum class RefundBucket(private val en: String, val tone: Tone) {
    REQUESTED("Requested", Tone.Warning),
    APPROVED("Approved", Tone.Info),
    PROCESSING("Processing", Tone.Info),
    COMPLETED("Completed", Tone.Success),
    REJECTED("Rejected", Tone.Neutral),
    FAILED("Failed", Tone.Danger);

    val label: String get() = tr(en)
}

/** `DisputeStatus` (§14). */
enum class DisputeBucket(private val en: String, val tone: Tone, val open: Boolean) {
    OPEN("Open", Tone.Danger, true),
    UNDER_REVIEW("Under review", Tone.Warning, true),
    WAITING_CUSTOMER("Waiting for customer", Tone.Info, true),
    WAITING_PROVIDER("Waiting for provider", Tone.Info, true),
    RESOLVED("Resolved", Tone.Success, false),
    REJECTED("Rejected", Tone.Neutral, false),
    CANCELED("Canceled", Tone.Neutral, false);

    val label: String get() = tr(en)
}

// ── Snapshot ───────────────────────────────────────────────────────────────────────────────────────

/** Every count is null when the section is not visible to this admin or failed to load. */
data class DashboardSnapshot(
    val orders: Map<OrderStatus, Long>? = null,
    val payments: Map<PaymentBucket, Long>? = null,
    val refunds: Map<RefundBucket, Long>? = null,
    val disputes: Map<DisputeBucket, Long>? = null,
    val pendingProviders: Long? = null,
    val openFraudFlags: Long? = null,
    val users: Map<Role, Long>? = null,
    val ads: AdsSummary? = null,
    val activity: ActivitySeries? = null,
    /** English section name (translate with `tr` when drawn) -> reason it could not be loaded (403s included). */
    val problems: Map<String, String> = emptyMap()
) {
    val isEmpty: Boolean get() = orders == null && payments == null && refunds == null && disputes == null &&
        pendingProviders == null && openFraudFlags == null && users == null && ads == null && activity == null
}

data class AdsSummary(
    val byStatus: Map<AdStatus, Long>,
    val impressions: Long,
    val clicks: Long,
    /** Most seen ads first, up to 6. */
    val top: List<Advertisement>,
    /** True when there were more ads than were read for the totals. */
    val partial: Boolean
) {
    val ctrPercent: Double get() = if (impressions == 0L) 0.0 else clicks * 100.0 / impressions
}

/** Daily platform events grouped from the audit log (local days, oldest first). */
data class ActivitySeries(
    val days: List<String>,
    val total: List<Int>,
    val newOrders: List<Int>,
    val paymentsConfirmed: List<Int>,
    val recent: List<AuditEntry>,
    /** True when the page cap was reached before the start of the window, so the oldest days are undercounted. */
    val partial: Boolean
) {
    val sum: Int get() = total.sum()
}

/** Admins see sections according to the APP_GUIDE §3 table, so a CONTENT admin never triggers SUPPORT-only 403s. */
data class DashboardAccess(
    val orders: Boolean,
    val payments: Boolean,
    val disputes: Boolean,
    val providers: Boolean,
    val fraud: Boolean,
    val users: Boolean,
    val ads: Boolean,
    val audit: Boolean
) {
    companion object {
        fun of(p: Set<Permission>) = DashboardAccess(
            orders = Permission.VIEW_ALL_ORDERS in p,
            payments = Permission.VIEW_PAYMENTS in p,
            disputes = Permission.HANDLE_SUPPORT_DISPUTES in p || Permission.HANDLE_FINANCE_DISPUTES in p,
            providers = Permission.MANAGE_PROVIDERS in p,
            fraud = Permission.REVIEW_FRAUD_FLAGS in p,
            users = Permission.MANAGE_USERS in p,
            ads = Permission.MANAGE_ADS in p,
            audit = Permission.VIEW_AUDIT_LOGS in p
        )
    }
}

/**
 * Builds the dashboard from list endpoints: count-only pages for every status, the ad list for impression and
 * click totals, and a bounded walk of the audit log for the activity series and feed. Calls run in parallel.
 */
class LoadAdminDashboard(private val repo: AdminRepository, private val ads: AdsRepository) {

    suspend operator fun invoke(access: DashboardAccess, days: Int = ACTIVITY_DAYS): DashboardSnapshot = coroutineScope {
        val problems = mutableMapOf<String, String>()

        suspend fun <K> counts(section: String, keys: List<K>, count: suspend (K) -> RequestState<Long>): Map<K, Long>? {
            val results = keys.map { k -> async { k to count(k) } }.awaitAll()
            val error = results.firstNotNullOfOrNull { it.second as? RequestState.Error }
            if (error != null) { problems[section] = error.message; return null }
            return results.associate { (k, r) -> k to ((r as? RequestState.Success)?.data ?: 0L) }
        }

        suspend fun single(section: String, r: RequestState<Long>): Long? = when (r) {
            is RequestState.Success -> r.data
            is RequestState.Error -> { problems[section] = r.message; null }
            else -> null
        }

        val orders: Deferred<Map<OrderStatus, Long>?>? = if (access.orders) async {
            counts("Orders", OrderStatus.entries.filter { it != OrderStatus.UNKNOWN }) { repo.countOrders(it) }
        } else null
        val payments = if (access.payments) async { counts("Payments", PaymentBucket.entries) { repo.countPayments(it) } } else null
        val refunds = if (access.payments) async { counts("Refunds", RefundBucket.entries) { repo.countRefunds(it) } } else null
        val disputes = if (access.disputes) async { counts("Disputes", DisputeBucket.entries) { repo.countDisputes(it) } } else null
        val providers = if (access.providers) async { single("Provider verifications", repo.countPendingProviders()) } else null
        val fraud = if (access.fraud) async { single("Fraud flags", repo.countFraudFlags(FraudFlagStatus.OPEN)) } else null
        val users = if (access.users) async {
            counts("Accounts", listOf(Role.USER, Role.PROVIDER, Role.ADMIN)) { repo.countUsers(it) }
        } else null
        val adSummary = if (access.ads) async { loadAds(problems) } else null
        val activity = if (access.audit) async { loadActivity(days, problems) } else null

        val snapshot = DashboardSnapshot(
            orders = orders?.await(),
            payments = payments?.await(),
            refunds = refunds?.await(),
            disputes = disputes?.await(),
            pendingProviders = providers?.await(),
            openFraudFlags = fraud?.await(),
            users = users?.await(),
            ads = adSummary?.await(),
            activity = activity?.await()
        )
        snapshot.copy(problems = problems.toMap())
    }

    private suspend fun loadAds(problems: MutableMap<String, String>): AdsSummary? = coroutineScope {
        val statuses = listOf(AdStatus.ACTIVE, AdStatus.INACTIVE, AdStatus.EXPIRED)
        val counts = statuses.map { s -> async { s to ads.adminList(s, 0, 1) } }
        val all = mutableListOf<Advertisement>()
        var partial = false
        var page = 0
        while (true) {
            when (val r = ads.adminList(null, page, 100)) {
                is RequestState.Success -> {
                    all += r.data.items
                    if (r.data.isLast) break
                    page++
                    if (page >= AD_PAGES) { partial = true; break }
                }
                is RequestState.Error -> { problems["Advertisements"] = r.message; return@coroutineScope null }
                else -> break
            }
        }
        val byStatus = mutableMapOf<AdStatus, Long>()
        for (d in counts) {
            val (s, r) = d.await()
            when (r) {
                is RequestState.Success -> byStatus[s] = r.data.totalItems
                is RequestState.Error -> { problems["Advertisements"] = r.message; return@coroutineScope null }
                else -> {}
            }
        }
        AdsSummary(
            byStatus = byStatus,
            impressions = all.sumOf { it.impressions },
            clicks = all.sumOf { it.clicks },
            top = all.sortedByDescending { it.impressions }.take(6),
            partial = partial
        )
    }

    private suspend fun loadActivity(days: Int, problems: MutableMap<String, String>): ActivitySeries? {
        val keys = lastDays(days)
        val start = epochOf(keys.first() + "T00:00:00") ?: 0.0
        val entries = mutableListOf<AuditEntry>()
        var partial = false
        var page = 0
        while (true) {
            when (val r = repo.auditLogs(AuditFilter(), page, 100)) {
                is RequestState.Success -> {
                    entries += r.data.items
                    val oldest = r.data.items.lastOrNull()?.createdAt?.let { epochOf(it) }
                    if (r.data.isLast || oldest == null || oldest < start) break
                    page++
                    if (page >= AUDIT_PAGES) { partial = true; break }
                }
                is RequestState.Error -> { problems["Activity"] = r.message; return null }
                else -> break
            }
        }
        val index = keys.withIndex().associate { it.value to it.index }
        val total = IntArray(keys.size)
        val orders = IntArray(keys.size)
        val paid = IntArray(keys.size)
        entries.forEach { e ->
            val i = epochOf(e.createdAt)?.let { index[localDay(it)] } ?: return@forEach
            total[i]++
            if (e.action == AuditAction.ORDER_CREATED) orders[i]++
            if (e.action == AuditAction.PAYMENT_CONFIRMED) paid[i]++
        }
        return ActivitySeries(keys, total.toList(), orders.toList(), paid.toList(), entries.take(12), partial)
    }

    companion object {
        const val ACTIVITY_DAYS = 14
        /** Bounded walk: at most 600 audit rows and 300 ads per dashboard load. */
        private const val AUDIT_PAGES = 6
        private const val AD_PAGES = 3

        private fun two(n: Int) = n.toString().padStart(2, '0')
        fun localDay(ms: Double): String { val d = Date(ms); return "${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}" }

        /** `yyyy-MM-dd` of the last [n] local days, oldest first, today last. */
        fun lastDays(n: Int): List<String> {
            val now = Date()
            val midnight = Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
            // Step by calendar day through noon so DST shifts never skip or repeat a date.
            return (n - 1 downTo 0).map { k -> localDay(midnight + 12 * 3_600_000.0 - k * 86_400_000.0) }
        }
    }
}

/** Admin roles in a fixed display order. */
val adminRoleOrder: List<AdminRole> = listOf(AdminRole.SUPER_ADMIN, AdminRole.SUPPORT_ADMIN, AdminRole.CONTENT_ADMIN, AdminRole.FINANCE_ADMIN)
