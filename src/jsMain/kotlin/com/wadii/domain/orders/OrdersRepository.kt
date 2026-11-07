package com.wadii.domain.orders

import com.wadii.core.i18n.tr
import com.wadii.core.network.Page
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.CommissionMode
import com.wadii.domain.shared.CommissionPayer
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.OrderSummary
import com.wadii.domain.shared.Part
import com.wadii.domain.shared.PartyRole
import com.wadii.domain.shared.Pricing
import com.wadii.domain.shared.Rating
import com.wadii.domain.shared.VehicleSnapshot
import com.wadii.domain.shared.Warranty
import com.wadii.ui.Tone
import com.wadii.utils.RequestState

/*
 * Service orders (API_V1 §8). What the caller may do comes only from [OrderDetail.actions]; the client never derives
 * actions from the status.
 */

/** One entry of `OrderDetail.actions`. Unknown strings map to [UNKNOWN] and are ignored by the screen. */
enum class OrderAction(private val en: String, private val doneEn: String) {
    START("Start work", "Work started"),
    MARK_COMPLETED("Mark as completed", "Marked as completed"),
    CONFIRM_COMPLETION("Confirm completion", "Completion confirmed"),
    COMPLAIN("Report a problem", "Problem reported"),
    CANCEL("Cancel order", "Order canceled"),
    RESCHEDULE("Reschedule", "Appointment rescheduled"),
    REPORT_NO_SHOW("Report no-show", "No-show reported"),
    REQUEST_INTERRUPTION("Ask to stop the work", "Stop requested"),
    SUBMIT_INTERRUPTION_STATEMENT("Submit stop statement", "Stop statement submitted"),
    ACCEPT_INTERRUPTION("Accept statement", "Statement accepted"),
    DISPUTE_INTERRUPTION("Dispute statement", "Statement disputed"),
    REPORT_CASH("Report cash collected", "Cash reported as collected"),
    CONFIRM_CASH("Confirm cash paid", "Cash payment confirmed"),
    DISPUTE_CASH("Dispute cash", "Cash disputed"),
    PROPOSE_CHARGE("Propose extra charge", "Extra charge proposed"),
    RATE("Rate service", "Service rated"),
    UNKNOWN("Unknown", "Done");

    val label: String get() = tr(en)
    val doneMessage: String get() = tr(doneEn)

    companion object {
        fun of(wire: String): OrderAction = entries.firstOrNull { it.name == wire } ?: UNKNOWN
    }
}

/** The caller's side of the order (`myRole`). */
enum class OrderRole(private val en: String) {
    CUSTOMER("You are the customer"), PROVIDER("You are the provider"), ADMIN("Viewing as admin"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

enum class CancellationKind(private val en: String) {
    CUSTOMER_CANCELED("Canceled by the customer"),
    PROVIDER_CANCELED("Canceled by the provider"),
    CUSTOMER_NO_SHOW("Customer didn't show up"),
    PROVIDER_NO_SHOW("Provider didn't show up"),
    ADMIN_CANCELED("Canceled by WaDii"),
    UNKNOWN("Canceled");
    val label: String get() = tr(en)
}

data class Cancellation(val kind: CancellationKind, val reason: String?, val byUserId: Long?)

enum class InterruptionOutcome(private val en: String, val tone: Tone) {
    ACCEPTED("Accepted by the customer", Tone.OK), DISPUTED("Disputed", Tone.BAD), RESOLVED("Resolved by WaDii", Tone.OK),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class Interruption(
    val requestedAt: String?,
    val reason: String,
    val workDone: String?,
    val laborCost: Double?,
    val partsCost: Double?,
    val proposedAmount: Double?,
    val evidenceKeys: List<String>,
    val statementAt: String?,
    val outcome: InterruptionOutcome?,
    val finalAmount: Double?
)

enum class ChargeStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for customer", Tone.WARN), APPROVED("Approved", Tone.OK), REJECTED("Rejected", Tone.MUTED),
    UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
}

data class Charge(
    val id: Long,
    val description: String,
    val amount: Double,
    val status: ChargeStatus,
    val createdAt: String?,
    val decidedAt: String?
)

data class PolicyCommission(val mode: CommissionMode, val value: Double, val payer: CommissionPayer, val base: Double?, val amount: Double)

data class PolicySnapshot(
    val providerPolicyVersion: String?,
    val cancellationTerms: String?,
    val noShowTerms: String?,
    val serviceConditions: String?,
    val returnTerms: String?,
    val platformRules: List<String>,
    val warranty: Warranty?,
    val commission: PolicyCommission?
)

data class OrderCustomer(val id: Long, val fullName: String, val phone: String?)
data class OrderProvider(val id: Long, val businessName: String, val phone: String?)
data class OrderBranch(val id: Long, val name: String, val address: String?, val phone: String?, val latitude: Double?, val longitude: Double?)

data class OrderDetail(
    val id: Long,
    val requestId: Long?,
    val serviceItemId: Long?,
    val category: Category?,
    val itemDescription: String,
    val status: OrderStatus,
    val cashStatus: CashStatus,
    val myRole: OrderRole,
    val customer: OrderCustomer?,
    val provider: OrderProvider?,
    val branch: OrderBranch?,
    val vehicle: VehicleSnapshot?,
    val pricing: Pricing,
    val parts: List<Part>,
    val approvedChargesTotal: Double,
    val amountDue: Double,
    val cashReportedAmount: Double?,
    val cashReportedAt: String?,
    val cashConfirmedAt: String?,
    val warranty: Warranty,
    val warrantyId: Long?,
    val warrantyEndsAt: String?,
    val appointmentStart: String?,
    val appointmentEnd: String?,
    val startedAt: String?,
    val providerCompletedAt: String?,
    val completedAt: String?,
    val canceledAt: String?,
    val cancellation: Cancellation?,
    val interruption: Interruption?,
    val charges: List<Charge>,
    val policySnapshot: PolicySnapshot?,
    val invoiceNumber: String?,
    val rating: Rating?,
    val canRate: Boolean,
    val openDisputeId: Long?,
    /** Allowed now, as sent by the server; [OrderAction.UNKNOWN] entries are already dropped. */
    val actions: List<OrderAction>,
    val createdAt: String?
) {
    fun can(action: OrderAction): Boolean = action in actions
}

data class OrderEvent(val id: Long, val type: String, val actorRole: PartyRole, val note: String?, val createdAt: String?)

interface OrdersRepository {
    /** `GET /orders?as=customer|provider&status=&page=`. */
    suspend fun list(asProvider: Boolean, status: OrderStatus?, page: Int): RequestState<Page<OrderSummary>>
    suspend fun detail(id: Long): RequestState<OrderDetail>
    suspend fun events(id: Long): RequestState<List<OrderEvent>>

    suspend fun start(id: Long): RequestState<Unit>
    suspend fun markCompleted(id: Long, note: String?): RequestState<Unit>
    suspend fun confirmCompletion(id: Long): RequestState<Unit>
    /** 201 `Dispute` (SERVICE_QUALITY). */
    suspend fun complain(id: Long, description: String, evidenceKeys: List<String>): RequestState<Dispute>
    suspend fun cancel(id: Long, reason: String): RequestState<Unit>
    suspend fun reschedule(id: Long, appointmentStart: String, reason: String?): RequestState<Unit>
    suspend fun reportNoShow(id: Long): RequestState<Unit>
    suspend fun requestInterruption(id: Long, reason: String): RequestState<Unit>
    suspend fun submitInterruptionStatement(
        id: Long, workDone: String, laborCost: Double, partsCost: Double, proposedAmount: Double, evidenceKeys: List<String>
    ): RequestState<Unit>
    suspend fun acceptInterruption(id: Long): RequestState<Unit>
    /** 201 `Dispute` (INTERRUPTION). */
    suspend fun disputeInterruption(id: Long, description: String, evidenceKeys: List<String>): RequestState<Dispute>
    suspend fun reportCash(id: Long, amount: Double): RequestState<Unit>
    suspend fun confirmCash(id: Long): RequestState<Unit>
    /** 201 `Dispute` (CASH_COLLECTION). */
    suspend fun disputeCash(id: Long, description: String): RequestState<Dispute>
    suspend fun proposeCharge(id: Long, description: String, amount: Double): RequestState<Unit>
    suspend fun decideCharge(id: Long, chargeId: Long, approve: Boolean): RequestState<Unit>
    suspend fun rate(id: Long, stars: Int, comment: String?): RequestState<Unit>
}
