package com.wadii.data.orders

import com.wadii.core.wireEnum
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.PartDto
import com.wadii.data.shared.PricingDto
import com.wadii.data.shared.RatingDto
import com.wadii.data.shared.VehicleSnapshotDto
import com.wadii.data.shared.WarrantyDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.orders.Cancellation
import com.wadii.domain.orders.CancellationKind
import com.wadii.domain.orders.Charge
import com.wadii.domain.orders.ChargeStatus
import com.wadii.domain.orders.Interruption
import com.wadii.domain.orders.InterruptionOutcome
import com.wadii.domain.orders.OrderAction
import com.wadii.domain.orders.OrderBranch
import com.wadii.domain.orders.OrderCustomer
import com.wadii.domain.orders.OrderDetail
import com.wadii.domain.orders.OrderEvent
import com.wadii.domain.orders.OrderProvider
import com.wadii.domain.orders.OrderRole
import com.wadii.domain.orders.PolicyCommission
import com.wadii.domain.orders.PolicySnapshot
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.CommissionMode
import com.wadii.domain.shared.CommissionPayer
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.PartyRole
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/* Wire shapes of API_V1 §8, field names exactly as the contract. Optional fields default (null fields are omitted). */

@Serializable
data class OrderCustomerDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("fullName") val fullName: String = "",
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class OrderProviderDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("businessName") val businessName: String = "",
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class OrderBranchDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("address") val address: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null
)

@Serializable
data class CancellationDto(
    @SerialName("kind") val kind: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("byUserId") val byUserId: Long? = null
)

@Serializable
data class InterruptionDto(
    @SerialName("requestedAt") val requestedAt: String? = null,
    @SerialName("reason") val reason: String = "",
    @SerialName("workDone") val workDone: String? = null,
    @SerialName("laborCost") val laborCost: Double? = null,
    @SerialName("partsCost") val partsCost: Double? = null,
    @SerialName("proposedAmount") val proposedAmount: Double? = null,
    @SerialName("evidenceKeys") val evidenceKeys: List<String> = emptyList(),
    @SerialName("statementAt") val statementAt: String? = null,
    @SerialName("outcome") val outcome: String? = null,
    @SerialName("finalAmount") val finalAmount: Double? = null
)

@Serializable
data class ChargeDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("description") val description: String = "",
    @SerialName("amount") val amount: Double = 0.0,
    @SerialName("status") val status: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("decidedAt") val decidedAt: String? = null
)

@Serializable
data class PolicyCommissionDto(
    @SerialName("mode") val mode: String? = null,
    @SerialName("value") val value: Double = 0.0,
    @SerialName("payer") val payer: String? = null,
    @SerialName("base") val base: Double? = null,
    @SerialName("amount") val amount: Double = 0.0
)

@Serializable
data class PolicySnapshotDto(
    /** An integer on the backend; kept as raw JSON so a string version also decodes. */
    @SerialName("providerPolicyVersion") val providerPolicyVersion: JsonElement? = null,
    @SerialName("cancellationTerms") val cancellationTerms: String? = null,
    @SerialName("noShowTerms") val noShowTerms: String? = null,
    @SerialName("serviceConditions") val serviceConditions: String? = null,
    @SerialName("returnTerms") val returnTerms: String? = null,
    @SerialName("platformRules") val platformRules: List<String> = emptyList(),
    @SerialName("warranty") val warranty: WarrantyDto? = null,
    @SerialName("commission") val commission: PolicyCommissionDto? = null
)

@Serializable
data class OrderDetailDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("requestId") val requestId: Long? = null,
    @SerialName("serviceItemId") val serviceItemId: Long? = null,
    @SerialName("category") val category: CategoryDto? = null,
    @SerialName("itemDescription") val itemDescription: String = "",
    @SerialName("status") val status: String? = null,
    @SerialName("cashStatus") val cashStatus: String? = null,
    @SerialName("myRole") val myRole: String? = null,
    @SerialName("customer") val customer: OrderCustomerDto? = null,
    @SerialName("provider") val provider: OrderProviderDto? = null,
    @SerialName("branch") val branch: OrderBranchDto? = null,
    @SerialName("vehicle") val vehicle: VehicleSnapshotDto? = null,
    @SerialName("pricing") val pricing: PricingDto = PricingDto(),
    @SerialName("parts") val parts: List<PartDto> = emptyList(),
    @SerialName("approvedChargesTotal") val approvedChargesTotal: Double = 0.0,
    @SerialName("amountDue") val amountDue: Double = 0.0,
    @SerialName("cashReportedAmount") val cashReportedAmount: Double? = null,
    @SerialName("cashReportedAt") val cashReportedAt: String? = null,
    @SerialName("cashConfirmedAt") val cashConfirmedAt: String? = null,
    @SerialName("warranty") val warranty: WarrantyDto = WarrantyDto(),
    @SerialName("warrantyId") val warrantyId: Long? = null,
    @SerialName("warrantyEndsAt") val warrantyEndsAt: String? = null,
    @SerialName("appointmentStart") val appointmentStart: String? = null,
    @SerialName("appointmentEnd") val appointmentEnd: String? = null,
    @SerialName("startedAt") val startedAt: String? = null,
    @SerialName("providerCompletedAt") val providerCompletedAt: String? = null,
    @SerialName("completedAt") val completedAt: String? = null,
    @SerialName("canceledAt") val canceledAt: String? = null,
    @SerialName("cancellation") val cancellation: CancellationDto? = null,
    @SerialName("interruption") val interruption: InterruptionDto? = null,
    @SerialName("charges") val charges: List<ChargeDto> = emptyList(),
    @SerialName("policySnapshot") val policySnapshot: PolicySnapshotDto? = null,
    @SerialName("invoiceNumber") val invoiceNumber: String? = null,
    @SerialName("rating") val rating: RatingDto? = null,
    @SerialName("canRate") val canRate: Boolean = false,
    @SerialName("openDisputeId") val openDisputeId: Long? = null,
    @SerialName("actions") val actions: List<String> = emptyList(),
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class OrderEventDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String = "",
    @SerialName("actorRole") val actorRole: String? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

// ── Bodies ─────────────────────────────────────────────────────────────────────────────────────────
@Serializable data class OptionalNoteBody(@SerialName("note") val note: String? = null)
@Serializable data class DescriptionEvidenceBody(@SerialName("description") val description: String, @SerialName("evidenceKeys") val evidenceKeys: List<String>? = null)
@Serializable data class DescriptionBody(@SerialName("description") val description: String)
@Serializable data class RescheduleBody(@SerialName("appointmentStart") val appointmentStart: String, @SerialName("reason") val reason: String? = null)
@Serializable data class AmountBody(@SerialName("amount") val amount: Double)
@Serializable data class ChargeBody(@SerialName("description") val description: String, @SerialName("amount") val amount: Double)
@Serializable data class RatingBody(@SerialName("stars") val stars: Int, @SerialName("comment") val comment: String? = null)

@Serializable
data class InterruptionStatementBody(
    @SerialName("workDone") val workDone: String,
    @SerialName("laborCost") val laborCost: Double,
    @SerialName("partsCost") val partsCost: Double,
    @SerialName("proposedAmount") val proposedAmount: Double,
    @SerialName("evidenceKeys") val evidenceKeys: List<String>? = null
)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────
fun CancellationDto.toDomain() = Cancellation(wireEnum(kind, CancellationKind.UNKNOWN), reason, byUserId)

fun InterruptionDto.toDomain() = Interruption(
    requestedAt, reason, workDone, laborCost, partsCost, proposedAmount, evidenceKeys, statementAt,
    outcome?.let { wireEnum(it, InterruptionOutcome.UNKNOWN) }, finalAmount
)

fun ChargeDto.toDomain() = Charge(id, description, amount, wireEnum(status, ChargeStatus.UNKNOWN), createdAt, decidedAt)

fun PolicyCommissionDto.toDomain() = PolicyCommission(
    wireEnum(mode, CommissionMode.UNKNOWN), value, wireEnum(payer, CommissionPayer.UNKNOWN), base, amount
)

fun PolicySnapshotDto.toDomain() = PolicySnapshot(
    (providerPolicyVersion as? JsonPrimitive)?.content, cancellationTerms, noShowTerms, serviceConditions, returnTerms,
    platformRules, warranty?.toDomain(), commission?.toDomain()
)

fun OrderDetailDto.toDomain() = OrderDetail(
    id = id,
    requestId = requestId,
    serviceItemId = serviceItemId,
    category = category?.toDomain(),
    itemDescription = itemDescription,
    status = wireEnum(status, OrderStatus.UNKNOWN),
    cashStatus = wireEnum(cashStatus, CashStatus.UNKNOWN),
    myRole = wireEnum(myRole, OrderRole.UNKNOWN),
    customer = customer?.let { OrderCustomer(it.id, it.fullName, it.phone) },
    provider = provider?.let { OrderProvider(it.id, it.businessName, it.phone) },
    branch = branch?.let { OrderBranch(it.id, it.name, it.address, it.phone, it.latitude, it.longitude) },
    vehicle = vehicle?.toDomain(),
    pricing = pricing.toDomain(),
    parts = parts.map { it.toDomain() },
    approvedChargesTotal = approvedChargesTotal,
    amountDue = amountDue,
    cashReportedAmount = cashReportedAmount,
    cashReportedAt = cashReportedAt,
    cashConfirmedAt = cashConfirmedAt,
    warranty = warranty.toDomain(),
    warrantyId = warrantyId,
    warrantyEndsAt = warrantyEndsAt,
    appointmentStart = appointmentStart,
    appointmentEnd = appointmentEnd,
    startedAt = startedAt,
    providerCompletedAt = providerCompletedAt,
    completedAt = completedAt,
    canceledAt = canceledAt,
    cancellation = cancellation?.toDomain(),
    interruption = interruption?.toDomain(),
    charges = charges.map { it.toDomain() },
    policySnapshot = policySnapshot?.toDomain(),
    invoiceNumber = invoiceNumber,
    rating = rating?.toDomain(),
    canRate = canRate,
    openDisputeId = openDisputeId,
    actions = actions.map { OrderAction.of(it) }.filter { it != OrderAction.UNKNOWN }.distinct(),
    createdAt = createdAt
)

fun OrderEventDto.toDomain() = OrderEvent(id, type, wireEnum(actorRole, PartyRole.UNKNOWN), note, createdAt)

