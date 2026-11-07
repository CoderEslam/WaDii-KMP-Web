// Response bodies shaped exactly like API_V1.md, built around one world:
// customer Mona (user 1) with request #20 (two service items), provider Fast Garage (provider 7, user 2),
// order #12 for the battery item, admins with each sub-role.

export const at = "2026-11-07T10:00:00Z";
export const future = "2026-11-09T10:00:00Z";
const soon = new Date(Date.now() + 5 * 3600_000).toISOString();

const providerCap = { providerId: 7, applicationStatus: "VERIFIED", providerStatus: "ACTIVE", canOperate: true };

/** Accounts by test role. `mode` is the app mode the test starts in. */
export const ROLES = {
  CUSTOMER: { id: 1, fullName: "Mona Adel", admin: false, adminRoles: [], provider: null, mode: "CUSTOMER" },
  APPLICANT: { id: 3, fullName: "Karim Nabil", admin: false, adminRoles: [], provider: { providerId: 9, applicationStatus: "DRAFT", providerStatus: "ACTIVE", canOperate: false }, mode: "CUSTOMER" },
  PROVIDER: { id: 2, fullName: "Omar Hassan", admin: false, adminRoles: [], provider: providerCap, mode: "PROVIDER" },
  SELLER: { id: 1, fullName: "Mona Adel", admin: false, adminRoles: [], provider: null, mode: "SELLER" },
  SUPER: { id: 90, fullName: "Sara Super", admin: true, adminRoles: ["SUPER_ADMIN"], provider: null, mode: "ADMIN" },
  SUPPORT: { id: 91, fullName: "Sam Support", admin: true, adminRoles: ["SUPPORT_ADMIN"], provider: null, mode: "ADMIN" },
  FINANCE: { id: 92, fullName: "Fay Finance", admin: true, adminRoles: ["FINANCE_ADMIN"], provider: null, mode: "ADMIN" },
  CONTENT: { id: 93, fullName: "Carl Content", admin: true, adminRoles: ["CONTENT_ADMIN"], provider: null, mode: "ADMIN" }
};

export const me = (role) => {
  const r = ROLES[role];
  return {
    id: r.id, fullName: r.fullName, email: `${role.toLowerCase()}@example.com`, phone: "01001234567", status: "ACTIVE",
    admin: r.admin, adminRoles: r.adminRoles,
    capabilities: { customer: true, seller: true, ...(r.provider ? { provider: r.provider } : {}) }, createdAt: at
  };
};

export const page = (items, p = 0, size = 20) => ({ items, page: p, size, totalItems: items.length, totalPages: items.length ? 1 : 0 });

export const categories = [
  ["SPARE_PARTS", "Spare parts", "قطع غيار", false], ["BATTERIES", "Batteries", "بطاريات", true], ["TIRES", "Tires", "إطارات", true],
  ["OIL_CHANGE", "Oil change", "تغيير زيت", true], ["CAR_WASH", "Car wash", "غسيل سيارات", false], ["ACCESSORIES", "Accessories", "إكسسوارات", false],
  ["REPAIRS", "Repairs", "إصلاحات", true]
].map(([code, nameEn, nameAr, vehicleRequired], i) => ({ id: i + 1, code, nameEn, nameAr, vehicleRequired, active: true, sortOrder: i + 1 }));
const cat = (code) => categories.find((c) => c.code === code);

export const areas = [{ id: 1, nameEn: "Cairo", nameAr: "القاهرة" }, { id: 2, nameEn: "Giza", nameAr: "الجيزة" }, { id: 3, nameEn: "Alexandria", nameAr: "الإسكندرية" }];

export const publicConfig = {
  responseDeadlineHours: 48, offerValidityDefaultHours: 24, offerValidityMinHours: 1, offerValidityMaxHours: 48, noShowGraceMinutes: 30,
  commission: { mode: "PERCENT", value: 5, payer: "CUSTOMER" },
  seller: { maxActiveListings: 3, feeMode: "FIXED", feeValue: 20, feeTiming: "ON_PUBLISH", listingDurationDays: 30 },
  listingCategories: ["SPARE_PARTS", "BATTERIES", "TIRES", "ACCESSORIES", "TOOLS", "OTHER"],
  listingConditions: ["NEW", "LIKE_NEW", "GOOD", "FAIR", "FOR_PARTS"]
};

export const vehicles = [
  { id: 3, make: "Chevrolet", model: "Lanos", year: 2016, label: "Chevrolet Lanos 2016", lastUsedAt: at, createdAt: at },
  { id: 4, make: "Kia", model: "Cerato", year: 2019, label: "Kia Cerato 2019", createdAt: at }
];

export const pricing = (service = 300, labor = 100, parts = 2500, discount = 0) => {
  const providerTotal = service + labor + parts - discount;
  const commissionAmount = Math.round(providerTotal * 5) / 100;
  return { servicePrice: service, laborCost: labor, partsTotal: parts, discount, providerTotal, commissionAmount, commissionPayer: "CUSTOMER", customerTotal: providerTotal + commissionAmount };
};
const warranty = { provided: true, durationDays: 180, coverage: "PARTS", exclusions: "Physical damage", conditions: "Keep the invoice" };
const parts = [{ name: "Battery 70Ah", quantity: 1, unitPrice: 2500, total: 2500 }];

const line = (lineId, providerName, over = {}) => ({
  lineId, offerId: lineId + 100, status: "PENDING",
  provider: { id: 7, businessName: providerName, ratingAverage: 4.6, ratingCount: 12, completedOrders: 40 },
  branch: { id: 4, name: "Nasr City branch", address: "Abbas El Akkad", areaId: 1, latitude: 30.05, longitude: 31.34, distanceKm: 2.4 },
  pricing: pricing(), parts, estimatedMinutes: 45, proposedStart: future, notes: "Original battery", warranty, expiresAt: soon, submittedAt: at, ...over
});

export const requestDetail = {
  id: 20, status: "OFFERS_AVAILABLE", vehicle: { make: "Chevrolet", model: "Lanos", year: 2016, label: "Chevrolet Lanos 2016" },
  areaId: 1, address: "Nasr City, Abbas El Akkad", preferredDate: "2026-11-09", preferredTimeFrom: "10:00", preferredTimeTo: "14:00",
  notes: "Car won't start in the morning", photoKeys: ["req1.jpg"], responseDeadline: future, editable: false, invitedProviders: 5, createdAt: at,
  items: [
    { id: 10, category: cat("BATTERIES"), description: "Battery dead, 70Ah", status: "OFFERS_AVAILABLE",
      offers: [line(55, "Fast Garage"), line(56, "Volt Center", { pricing: pricing(250, 50, 2400, 100), warranty: { provided: false }, provider: { id: 8, businessName: "Volt Center", ratingAverage: 4.1, ratingCount: 3, completedOrders: 5 } })] },
    { id: 11, category: cat("OIL_CHANGE"), description: "", status: "MATCHING", offers: [] }
  ]
};

export const requestSummary = { id: 20, status: "OFFERS_AVAILABLE", vehicleLabel: "Chevrolet Lanos 2016", areaId: 1, itemCount: 2, categories: ["BATTERIES", "OIL_CHANGE"], offerCount: 2, acceptedCount: 0, responseDeadline: future, createdAt: at };

export const orderSummary = (over = {}) => ({ id: 12, requestId: 20, category: cat("BATTERIES"), status: "IN_PROGRESS", cashStatus: "NOT_DUE", counterpartName: "Fast Garage", customerTotal: 3045, appointmentStart: future, createdAt: at, ...over });

export const orderDetail = (myRole = "CUSTOMER", over = {}) => ({
  id: 12, requestId: 20, serviceItemId: 10, category: cat("BATTERIES"), itemDescription: "Battery dead, 70Ah",
  status: "PROVIDER_MARKED_COMPLETED", cashStatus: "REPORTED_COLLECTED", myRole,
  customer: { id: 1, fullName: "Mona Adel", phone: "01001234567" }, provider: { id: 7, businessName: "Fast Garage", phone: "0222222222" },
  branch: { id: 4, name: "Nasr City branch", address: "Abbas El Akkad", phone: "0222222222", latitude: 30.05, longitude: 31.34 },
  vehicle: { make: "Chevrolet", model: "Lanos", year: 2016, label: "Chevrolet Lanos 2016" },
  pricing: pricing(), parts, approvedChargesTotal: 0, amountDue: 3045, cashReportedAmount: 3045, cashReportedAt: at,
  warranty, appointmentStart: future, appointmentEnd: future, startedAt: at, providerCompletedAt: at,
  charges: [{ id: 5, description: "Terminal clamps", amount: 80, status: "PENDING", createdAt: at }],
  policySnapshot: { providerPolicyVersion: 3, cancellationTerms: "Free before start", noShowTerms: "30 minutes grace", serviceConditions: "Bring the car clean", returnTerms: "Parts returnable within 7 days", platformRules: ["Cash is paid directly to the provider"], warranty, commission: { mode: "PERCENT", value: 5, payer: "CUSTOMER", base: 2900, amount: 145 } },
  canRate: false,
  actions: myRole === "CUSTOMER" ? ["CONFIRM_COMPLETION", "COMPLAIN", "CONFIRM_CASH", "DISPUTE_CASH"] : myRole === "PROVIDER" ? ["REPORT_CASH"] : [],
  createdAt: at, ...over
});

export const orderEvents = [
  { id: 1, type: "ACCEPTED", actorRole: "CUSTOMER", createdAt: at },
  { id: 2, type: "STARTED", actorRole: "PROVIDER", createdAt: at },
  { id: 3, type: "MARKED_COMPLETED", actorRole: "PROVIDER", note: "Battery replaced", createdAt: at }
];

export const warrantyView = { id: 30, orderId: 12, category: cat("BATTERIES"), providerName: "Fast Garage", coverage: "PARTS", durationDays: 180, exclusions: "Physical damage", startsAt: at, endsAt: "2027-05-06T10:00:00Z", active: true };
export const warrantyClaim = { id: 31, warrantyId: 30, orderId: 12, status: "OPEN", description: "Battery drains overnight", evidenceKeys: ["ev1.jpg"], createdAt: at };

export const dispute = { id: 40, type: "SERVICE_QUALITY", status: "UNDER_REVIEW", orderId: 12, requestId: 20, openedByUserId: 1, openedByRole: "CUSTOMER", description: "Car still doesn't start", evidence: [{ id: 1, byUserId: 1, note: "Photo of dashboard", fileKey: "ev2.jpg", createdAt: at }], assignedAdminId: 91, createdAt: at };

export const listing = (over = {}) => ({ id: 50, sellerId: 1, sellerName: "Mona Adel", title: "Bosch battery 70Ah", category: "BATTERIES", condition: "LIKE_NEW", description: "Used 3 months", price: 1800, areaId: 1, locationText: "Nasr City", contactMethod: "CHAT", photoKeys: ["l1.jpg"], status: "ACTIVE", publishedAt: at, expiresAt: future, createdAt: at, mine: false, ...over });

export const ledgerEntry = (over = {}) => ({ id: 60, type: "COMMISSION", status: "DUE", amount: 145, currency: "EGP", payerUserId: 2, providerId: 7, orderId: 12, ruleDescription: "5% of 2,900.00", dueDate: "2026-11-30", createdAt: at, ...over });

export const subscription = { status: "ACTIVE", monthlyPrice: 300, currentPeriodStart: "2026-11-01", nextDueDate: "2026-12-01", lastPaidAt: at };

export const application = (status = "VERIFIED", over = {}) => ({
  providerId: 7, businessName: "Fast Garage", description: "Batteries and oil", phone: "0222222222", areaId: 1, address: "Abbas El Akkad",
  categories: [cat("BATTERIES"), cat("OIL_CHANGE")], documents: [{ id: 1, type: "COMMERCIAL_REGISTER", fileKey: "doc1.pdf", contentType: "application/pdf", uploadedAt: at }],
  applicationStatus: status, providerStatus: "ACTIVE", submittedAt: at, reviewedAt: at, acceptingOrders: true, ...over
});

export const branch = { id: 4, name: "Nasr City branch", areaId: 1, address: "Abbas El Akkad", latitude: 30.05, longitude: 31.34, phone: "0222222222", serviceRadiusKm: 20, slotMinutes: 60, maxBookingsPerSlot: 2, active: true, hours: [1, 2, 3, 4, 6, 7].map((d) => ({ dayOfWeek: d, opensAt: "09:00", closesAt: "18:00" })) };

export const providerRequestSummary = { requestId: 20, targetStatus: "VIEWED", requestStatus: "OFFERS_AVAILABLE", areaId: 1, vehicleLabel: "Chevrolet Lanos 2016", matchingCategories: ["BATTERIES"], responseDeadline: future, distanceKm: 2.4, invitedAt: at };
export const providerOffer = { id: 155, requestId: 20, status: "ACTIVE", branchId: 4, notes: "Can start today", expiresAt: soon, createdAt: at, lines: [{ lineId: 55, serviceItemId: 10, categoryCode: "BATTERIES", status: "PENDING", available: true, pricing: pricing(), parts, estimatedMinutes: 45, proposedStart: future, warranty }] };
export const providerRequestView = { requestId: 20, requestStatus: "OFFERS_AVAILABLE", targetStatus: "VIEWED", vehicle: requestDetail.vehicle, areaId: 1, address: "Nasr City", preferredDate: "2026-11-09", preferredTimeFrom: "10:00", preferredTimeTo: "14:00", notes: "Car won't start", photoKeys: ["req1.jpg"], responseDeadline: future, items: [{ id: 10, category: cat("BATTERIES"), description: "Battery dead, 70Ah", status: "OFFERS_AVAILABLE" }] };

export const dashboard = {
  windowDays: 30,
  operations: { invited: 40, viewed: 35, offersSubmitted: 28, responseRate: 0.7, avgResponseMinutes: 42, offersAccepted: 12, completedOrders: 10, providerCancellations: 1, customerCancellations: 2, noShows: 0, activeOrders: 3 },
  quality: { ratingAverage: 4.6, ratingCount: 12, recentRatingAverage: 4.8, disputes: 1, disputeRate: 0.08, warrantyClaims: 1, completionRate: 0.9 },
  finance: { grossAccepted: 36000, grossCompleted: 30000, cashReportedCollected: 28000, cashConfirmed: 25000, cashDisputed: 1000, commissionAccrued: 1500, commissionSettled: 1000, outstandingBalance: 500 },
  subscription
};

export const conversation = { id: 70, kind: "ORDER", refId: 12, title: "Order #12 Batteries", counterpartName: "Fast Garage", lastMessage: "On my way", lastMessageAt: at, unread: 2 };
export const messages = [{ id: 1, senderId: 2, mine: false, body: "On my way", createdAt: at }, { id: 2, senderId: 1, mine: true, body: "Thanks", createdAt: at }];
export const notification = { id: 80, type: "OFFER_RECEIVED", title: "New offer", body: "Fast Garage sent an offer", refType: "REQUEST", refId: 20, read: false, createdAt: at };

export const adminUser = { id: 1, fullName: "Mona Adel", email: "mona@x.com", phone: "01001234567", status: "ACTIVE", admin: false, adminRoles: [], createdAt: at };
export const configVersion = (key) => ({ id: 3, key, payload: key === "COMMISSION" ? { mode: "PERCENT", value: 5, payer: "CUSTOMER" } : { responseDeadlineHours: 48, offerValidityMaxHours: 48, matchingRadiusKm: 25 }, effectiveFrom: at, createdByUserId: 90, reason: "Launch values", createdAt: at });
export const summary = {
  from: "2026-10-08", to: "2026-11-07",
  requests: { total: 120, byStatus: { MATCHING: 10, OFFERS_AVAILABLE: 30, CLOSED: 70, CANCELED: 10 } },
  orders: { total: 80, byStatus: { COMPLETED: 60, IN_PROGRESS: 10, CANCELED: 10 }, byCategory: { BATTERIES: 30, OIL_CHANGE: 40, TIRES: 10 } },
  users: { total: 900, newInRange: 120, providersVerified: 45, pendingApplications: 6 },
  finance: { commissionAccrued: 4000, commissionSettled: 3000, subscriptionDue: 1200, subscriptionSettled: 9000, sellerFeesDue: 200, sellerFeesSettled: 800, overdueProviders: 3 },
  trust: { openDisputes: 4, openFraudFlags: 1, openWarrantyClaims: 2, cancellations: 12, noShows: 3 }
};
