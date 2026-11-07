package com.wadii.domain.shared

import com.wadii.core.i18n.tr
import com.wadii.core.network.Page
import com.wadii.core.wireEnum
import com.wadii.ui.Tone
import com.wadii.utils.RequestState

// ── Advertisements (§21) ───────────────────────────────────────────────────────────────────────────
enum class AdStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.Success), INACTIVE("Inactive", Tone.Neutral), EXPIRED("Expired", Tone.Warning), UNKNOWN("Unknown", Tone.Neutral);
    val label: String get() = tr(en)
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class Advertisement(
    val id: Long,
    val title: String,
    val description: String,
    val imageUrl: String?,
    val targetUrl: String?,
    val advertiserName: String?,
    val status: AdStatus,
    val priority: Int,
    val impressions: Long,
    val clicks: Long,
    val startAt: String?,
    val endAt: String?,
    val createdAt: String?
)

/** Body of create / update. Instants are ISO-8601 UTC. */
data class AdDraft(
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val targetUrl: String? = null,
    val advertiserName: String? = null,
    val priority: Int? = null,
    val startAt: String? = null,
    val endAt: String? = null
)

data class AdDailyStat(val day: String, val impressions: Long, val clicks: Long)

interface AdsRepository {
    /** Public: ACTIVE ads inside their window, by priority. */
    suspend fun live(page: Int = 0, size: Int = 10): RequestState<Page<Advertisement>>
    suspend fun trackImpression(id: Long): RequestState<Unit>
    suspend fun trackClick(id: Long): RequestState<Unit>

    // CONTENT_ADMIN
    suspend fun adminList(status: AdStatus?, page: Int, size: Int = 20): RequestState<Page<Advertisement>>
    suspend fun create(draft: AdDraft): RequestState<Advertisement>
    suspend fun update(id: Long, draft: AdDraft): RequestState<Advertisement>
    suspend fun setStatus(id: Long, status: AdStatus): RequestState<Advertisement>
    suspend fun delete(id: Long): RequestState<Unit>
    suspend fun stats(id: Long, days: Int = 30): RequestState<List<AdDailyStat>>
}

// ── Ratings (§16) ──────────────────────────────────────────────────────────────────────────────────
data class Rating(
    val id: Long,
    val orderId: Long?,
    val providerId: Long?,
    val customerId: Long?,
    val score: Int,
    val comment: String,
    val createdAt: String?,
    val updatedAt: String?
)

interface RatingsRepository {
    /** Customer of a COMPLETED order, once (409 RATING_ALREADY_EXISTS / RATING_NOT_ALLOWED). */
    suspend fun rateOrder(orderId: Long, score: Int, comment: String?): RequestState<Rating>
    /** The order's rating; a 404 means "not rated yet". */
    suspend fun orderRating(orderId: Long): RequestState<Rating>
    suspend fun update(id: Long, score: Int, comment: String?): RequestState<Rating>
    /** Author, CONTENT or SUPPORT admin. */
    suspend fun delete(id: Long): RequestState<Unit>
    suspend fun providerRatings(providerId: Long, page: Int, size: Int = 20): RequestState<Page<Rating>>
}

// ── Policies (§13) ─────────────────────────────────────────────────────────────────────────────────
enum class PolicyType(private val en: String, private val enDescribes: String) {
    RETURN("Return", "Returning parts after the job"),
    REFUND("Refund", "Getting money back"),
    CANCELLATION("Cancellation", "Canceling after an offer is accepted"),
    WARRANTY("Warranty", "Guarantee on the work"),
    PAYMENT("Payment", "How payment works"),
    SERVICE("Service", "How the job is done"),
    NO_SHOW("No-show", "Missing an appointment"),
    UNKNOWN("Policy", "");
    val label: String get() = tr(en)
    val describes: String get() = if (enDescribes.isEmpty()) "" else tr(enDescribes)
    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val editable = entries.filter { it != UNKNOWN }
    }
}

enum class PolicySource { PLATFORM, PROVIDER, UNKNOWN;
    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/**
 * One policy's terms. For a provider/platform this is the current version (`PolicyTerms`); for an order it is
 * the immutable snapshot taken at acceptance (`SnapshotView`), which old orders must always show.
 */
data class Policy(
    val type: PolicyType,
    val source: PolicySource,
    val versionId: Long?,
    val versionNo: Int?,
    val terms: String,
    /** Return / refund window or warranty length. */
    val periodDays: Int?,
    /** Cancellation or no-show fee. */
    val feePercent: Double?,
    /** Free cancellation until N hours before the appointment. */
    val freeCancellationHours: Int?,
    /** Snapshots only. */
    val createdAt: String? = null
) {
    /** One-line summary of the numbers. */
    val numbers: String
        get() = listOfNotNull(
            periodDays?.let { if (type == PolicyType.WARRANTY) tr("{0}-day warranty", it) else tr("{0}-day window", it) },
            feePercent?.let { tr("{0}% fee", if (it == kotlin.math.floor(it)) it.toInt().toString() else it.toString()) },
            freeCancellationHours?.let { tr("free until {0}h before", it) }
        ).joinToString(tr(", "))
}

data class PolicyDraft(val terms: String, val periodDays: Int? = null, val feePercent: Double? = null, val freeCancellationHours: Int? = null)

interface PoliciesRepository {
    suspend fun platform(): RequestState<List<Policy>>
    /** Effective policies of a provider (their version or the platform default). */
    suspend fun providerPolicies(providerId: Long): RequestState<List<Policy>>
    /** PROVIDER: own effective policies. */
    suspend fun myPolicies(): RequestState<List<Policy>>
    suspend fun myVersions(type: PolicyType): RequestState<List<Policy>>
    /** 422 POLICY_VIOLATES_PLATFORM_RULES when weaker than the platform. */
    suspend fun publish(type: PolicyType, draft: PolicyDraft): RequestState<Policy>
    /** The snapshots taken when the order's offer was accepted. */
    suspend fun orderSnapshots(orderId: Long): RequestState<List<Policy>>
}
