package com.wadii.data.shared

import com.wadii.core.wireEnum
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.Area
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.CommissionConfig
import com.wadii.domain.shared.CommissionMode
import com.wadii.domain.shared.CommissionPayer
import com.wadii.domain.shared.ContactMethod
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeEvidence
import com.wadii.domain.shared.DisputeStatus
import com.wadii.domain.shared.DisputeType
import com.wadii.domain.shared.DocumentType
import com.wadii.domain.shared.FeeTiming
import com.wadii.domain.shared.FileRef
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.OrderSummary
import com.wadii.domain.shared.Part
import com.wadii.domain.shared.PartyRole
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.Pricing
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.ProviderDocument
import com.wadii.domain.shared.ProviderStatus
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.domain.shared.PublicConfig
import com.wadii.domain.shared.Rating
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.domain.shared.SellerConfig
import com.wadii.domain.shared.SubscriptionStatus
import com.wadii.domain.shared.VehicleSnapshot
import com.wadii.domain.shared.Warranty
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.shared.WarrantyClaimStatus
import com.wadii.domain.shared.WarrantyCoverage

/** DTO → domain for the shared shapes. Feature mappers call these for nested objects. */

fun CategoryDto.toDomain() = Category(id, code, nameEn, nameAr, vehicleRequired, active, sortOrder)
fun AreaDto.toDomain() = Area(id, nameEn, nameAr)

fun PublicConfigDto.toDomain() = PublicConfig(
    responseDeadlineHours, offerValidityDefaultHours, offerValidityMinHours, offerValidityMaxHours, noShowGraceMinutes,
    CommissionConfig(wireEnum(commission.mode, CommissionMode.UNKNOWN), commission.value, wireEnum(commission.payer, CommissionPayer.UNKNOWN)),
    SellerConfig(seller.maxActiveListings, wireEnum(seller.feeMode, CommissionMode.UNKNOWN), seller.feeValue, wireEnum(seller.feeTiming, FeeTiming.UNKNOWN), seller.listingDurationDays),
    listingCategories.ifEmpty { PublicConfig.Defaults.listingCategories },
    listingConditions.ifEmpty { PublicConfig.Defaults.listingConditions }
)

fun FileRefDto.toDomain() = FileRef(key, contentType, size, public)

fun PartDto.toDomain() = Part(name, quantity, unitPrice, total)

fun PricingDto.toDomain() = Pricing(
    servicePrice, laborCost, partsTotal, discount, providerTotal, commissionAmount,
    wireEnum(commissionPayer, CommissionPayer.UNKNOWN), customerTotal
)

fun WarrantyDto.toDomain() = Warranty(provided, durationDays, coverage?.let { wireEnum(it, WarrantyCoverage.UNKNOWN) }, exclusions, conditions)

fun Warranty.toDto() = WarrantyDto(provided, durationDays.takeIf { provided }, coverage?.name.takeIf { provided }, exclusions?.takeIf { provided && it.isNotBlank() }, conditions?.takeIf { provided && it.isNotBlank() })

fun VehicleSnapshotDto.toDomain() = VehicleSnapshot(make, model, year, label.ifBlank { listOfNotNull(make, model, year?.toString()).joinToString(" ") })

fun RatingDto.toDomain() = Rating(id, orderId, stars, comment, customerName, createdAt, hidden)

fun RequestSummaryDto.toDomain() = RequestSummary(
    id, wireEnum(status, RequestStatus.UNKNOWN), vehicleLabel, areaId, itemCount, categories, offerCount, acceptedCount, responseDeadline, createdAt
)

fun OrderSummaryDto.toDomain() = OrderSummary(
    id, requestId, category?.toDomain(), wireEnum(status, OrderStatus.UNKNOWN), wireEnum(cashStatus, CashStatus.UNKNOWN),
    counterpartName, customerTotal, appointmentStart, createdAt
)

fun LedgerEntryDto.toDomain() = LedgerEntry(
    id, wireEnum(type, LedgerType.UNKNOWN), wireEnum(status, LedgerStatus.UNKNOWN), amount, currency, payerUserId, providerId,
    orderId, requestId, listingId, ruleDescription, configVersionId, dueDate, reportedAt, settledAt,
    method?.let { wireEnum(it, PaymentMethod.UNKNOWN) }, reference, note, createdAt
)

fun DisputeEvidenceDto.toDomain() = DisputeEvidence(id, byUserId, note, fileKey, createdAt)

fun DisputeDto.toDomain() = Dispute(
    id, wireEnum(type, DisputeType.UNKNOWN), wireEnum(status, DisputeStatus.UNKNOWN), orderId, requestId, listingId, warrantyClaimId,
    openedByUserId, wireEnum(openedByRole, PartyRole.UNKNOWN), description, evidence.map { it.toDomain() }, assignedAdminId,
    outcome, resolutionNote, finalAmount, createdAt, resolvedAt
)

fun WarrantyClaimDto.toDomain() = WarrantyClaim(
    id, warrantyId, orderId, wireEnum(status, WarrantyClaimStatus.UNKNOWN), description, evidenceKeys, providerNote, createdAt, respondedAt,
    disputeId
)

fun ProviderSubscriptionDto.toDomain() = ProviderSubscription(
    wireEnum(status, SubscriptionStatus.UNKNOWN), monthlyPrice, currentPeriodStart, nextDueDate, graceEndsOn, exemptUntil, lastPaidAt
)

fun ProviderDocumentDto.toDomain() = ProviderDocument(id, wireEnum(type, DocumentType.UNKNOWN), fileKey, contentType, uploadedAt)

fun ProviderApplicationDto.toDomain() = ProviderApplication(
    providerId, businessName, description, phone, areaId, address, categories.map { it.toDomain() }, documents.map { it.toDomain() },
    wireEnum(applicationStatus, ApplicationStatus.UNKNOWN), wireEnum(providerStatus, ProviderStatus.UNKNOWN), rejectionReason,
    submittedAt, reviewedAt, acceptingOrders
)

fun ListingDto.toDomain() = Listing(
    id, sellerId, sellerName, title, category, condition, description, price, areaId, locationText,
    wireEnum(contactMethod, ContactMethod.UNKNOWN), phone, photoKeys, wireEnum(status, ListingStatus.UNKNOWN), rejectionReason,
    publishedAt, expiresAt, createdAt, mine
)
