// Response bodies shaped like API_REFERENCE.md, built around one accepted order (#10) with provider #12.

export const ROLES = {
  USER: { id: 1, role: "USER", userType: 0, adminRoles: [], firstName: "Mona", lastName: "Ali" },
  PROVIDER: { id: 2, role: "PROVIDER", userType: 1, adminRoles: [], firstName: "Omar", lastName: "Hassan", providerId: 12 },
  SUPER: { id: 3, role: "ADMIN", userType: 2, adminRoles: ["SUPER_ADMIN"], firstName: "Sara", lastName: "Super" },
  SUPPORT: { id: 4, role: "ADMIN", userType: 2, adminRoles: ["SUPPORT_ADMIN"], firstName: "Sam", lastName: "Support" },
  CONTENT: { id: 5, role: "ADMIN", userType: 2, adminRoles: ["CONTENT_ADMIN"], firstName: "Carl", lastName: "Content" },
  FINANCE: { id: 6, role: "ADMIN", userType: 2, adminRoles: ["FINANCE_ADMIN"], firstName: "Fay", lastName: "Finance" }
};

const at = "2026-10-29T10:00:00Z";
const future = "2027-01-15T10:00:00Z";

export const userView = (key) => {
  const { providerId, ...u } = ROLES[key];
  return { ...u, email: `${key.toLowerCase()}@example.com`, phone: "+201000000000", cityId: 3, cityName: "Nasr City", status: "ACTIVE", createdAt: at };
};

export const page = (items, p = 0, size = 20) => ({ items, page: p, size, totalItems: items.length, totalPages: items.length ? 1 : 0 });

export const hours = [1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({ dayOfWeek, opensAt: "09:00:00", closesAt: "17:00:00" }));
export const branch = (id = 4, name = "Nasr City branch", active = true) => ({ id, name, address: "Abbas El Akkad", latitude: 30.05, longitude: 31.33, phone: "+20222222222", active, workingHours: hours });

export const providerPublic = {
  id: 12, name: "Fast Garage", description: "Brakes and oil", verified: true, ratingAvg: 4.5, ratingCount: 2, followersCount: 7,
  acceptingOrders: true, services: [{ id: 1, name: "Oil change" }], branches: [branch(), branch(5, "Maadi branch")], links: ["https://example.com/fast"]
};

export const providerOwn = {
  ...providerPublic, userId: 2, status: "ACTIVE", verificationStatus: "VERIFIED", statusReason: null, eligibleForOrders: true,
  serviceRadiusKm: 50, verifiedAt: at, createdAt: at, branches: [branch(), branch(5, "Maadi branch"), branch(6, "Closed branch", false)]
};

const customer = { userId: 1, firstName: "Mona", lastName: "Ali", phone: "+201000000000" };

export const order = (relation, over = {}) => ({
  id: 10, status: "ACCEPTED", carTypeId: 1, carTypeName: "Toyota", carDescription: "Toyota Corolla 2018", requestedDate: "2027-01-15",
  address: "Nasr City", latitude: 30.05, longitude: 31.33, comment: "Noise when braking", services: [{ id: 1, name: "Oil change" }],
  spareParts: [{ id: 33, name: "Brake pads" }], acceptedProviderId: 12, acceptedResponseId: 50, currency: "EGP", responseDeadline: future,
  createdAt: at, acceptedAt: at, relation, customer, ...over
});

export const offer = (over = {}) => ({
  id: 50, orderId: 10, provider: { id: 12, name: "Fast Garage", ratingAvg: 4.5, ratingCount: 2, verified: true },
  branch: { id: 4, name: "Nasr City branch", address: "Abbas El Akkad", distanceKm: 2.5 }, laborCost: 200, partsCost: 150, discount: 50, price: 300,
  currency: "EGP", description: "Replace the brake pads", estimatedDurationMinutes: 90, proposedAppointmentAt: future, expiresAt: future,
  status: "ACCEPTED", statusChangedAt: at, partPrices: [{ sparePartId: 33, name: "Brake pads", price: 150 }], createdAt: at, updatedAt: at, ...over
});

export const appointment = { id: 70, orderId: 10, branchId: 4, branchName: "Nasr City branch", scheduledStart: future, scheduledEnd: "2027-01-15T11:30:00Z", status: "SCHEDULED", history: [] };

export const payment = (over = {}) => ({
  id: 80, orderId: 10, method: "VODAFONE_CASH", status: "PROOF_SUBMITTED", amount: 300, currency: "EGP", amountPaid: 0, amountRefunded: 0, remainingAmount: 300,
  payee: { accountName: "Fast Garage", accountIdentifier: "01000000000" }, createdAt: at, methodSelectedAt: at, submittedAt: at,
  proofs: [{ id: 81, status: "SUBMITTED", contentType: "image/png", transactionReference: "TX1", uploadedAt: at }], ...over
});

export const charge = { id: 90, orderId: 10, amount: 75, currency: "EGP", reason: "Extra filter needed", status: "REQUESTED", requestedBy: 2, createdAt: at };
export const refund = { id: 95, orderId: 10, paymentId: 80, amount: 100, currency: "EGP", reason: "Part not used", status: "REQUESTED", source: "CUSTOMER", requestedBy: 1, createdAt: at };

export const financials = {
  orderId: 10, currency: "EGP", acceptedPrice: 300, approvedCharges: 0, amountDue: 300, paid: 0, refunded: 0, outstanding: 300,
  payments: [payment()], charges: [charge], refunds: [refund]
};

export const invoice = {
  id: 130,
  invoiceNumber: "WD-20261029-10", orderId: 10, currency: "EGP", subtotal: 350, discount: 50, additionalCharges: 0, refunds: 0, total: 300, paid: 300, remaining: 0,
  platformFee: 0, providerNet: 300, issuedAt: at
};

export const policy = (type, over = {}) => ({ type, source: "PLATFORM", terms: `${type} terms apply`, periodDays: 14, feePercent: 10, freeCancellationHours: 24, ...over });
export const policies = ["RETURN", "REFUND", "CANCELLATION", "WARRANTY", "PAYMENT", "SERVICE", "NO_SHOW"].map((t) => policy(t));

export const dispute = (over = {}) => ({
  id: 100, orderId: 10, type: "PAYMENT_DISPUTE", status: "OPEN", reason: "Transfer not recognised", description: "Please check", paymentId: 80, openedBy: 1, createdAt: at,
  evidence: [{ id: 101, kind: "TEXT", note: "Sent at noon", uploadedBy: 1, createdAt: at }, { id: 102, kind: "IMAGE", contentType: "image/png", uploadedBy: 1, createdAt: at }, { id: 103, kind: "MESSAGE", messageId: 201, uploadedBy: 1, createdAt: at }], ...over
});

export const warranty = { id: 110, orderId: 10, startDate: "2026-10-29", endDate: "2027-10-29", status: "ACTIVE" };
export const claim = { id: 111, orderId: 10, warrantyId: 110, description: "Noise returned", status: "OPEN", createdAt: at };
export const returnRequest = { id: 112, orderId: 10, description: "Wrong part", status: "REQUESTED", createdAt: at };

export const rating = (over = {}) => ({ id: 120, orderId: 10, customerId: 1, providerId: 12, score: 4, comment: "Good and fast", customerName: "Mona A.", createdAt: at, updatedAt: at, ...over });

export const conversation = { id: 200, orderId: 10, customerId: 1, providerId: 12, providerUserId: 2, customerName: "Mona Ali", providerName: "Fast Garage", otherPartyName: "Fast Garage", lastMessage: "See you tomorrow", lastMessageAt: at, unreadCount: 1, createdAt: at };
export const message = (over = {}) => ({ id: 201, conversationId: 200, senderId: 2, type: "TEXT", text: "See you tomorrow", hasFile: false, createdAt: at, ...over });
export const call = { id: 300, conversationId: 200, callerId: 1, calleeId: 2, callType: "AUDIO", status: "RINGING", channelName: "conv_200", startedAt: at };
export const callSession = { call, token: { vendor: "LIVEKIT", token: "t", channelName: "conv_200", uid: "1", url: "ws://127.0.0.1:1" } };

export const notification = (over = {}) => ({ id: 400, type: "ORDER_CREATED", title: "Order update", body: "Something changed", orderId: 10, read: false, createdAt: at, ...over });

export const promo = (over = {}) => ({ id: 500, providerId: 12, providerName: "Fast Garage", title: "Winter oil deal", description: "20% off", endDate: "2027-02-01", services: [{ id: 1, name: "Oil change" }], saved: false, active: true, createdAt: at, ...over });

export const ad = (over = {}) => ({ id: 600, title: "Tyre week", description: "New tyres", advertiserName: "Tyres Co", priority: 1, status: "ACTIVE", startAt: at, endAt: future, impressions: 10, clicks: 2, createdAt: at, ...over });
export const adStats = [{ day: "2026-10-28", impressions: 5, clicks: 1 }, { day: "2026-10-29", impressions: 5, clicks: 1 }];

export const paymentAccount = { id: 60, method: "VODAFONE_CASH", accountName: "Fast Garage", accountIdentifier: "01000000000", instructions: "Send and upload proof", active: true };
export const document = { id: 700, type: "NATIONAL_ID_FRONT", contentType: "image/png", status: "PENDING", createdAt: at };
export const stats = { completedOrders: 5, canceledOrders: 1, responseRate: 0.9, acceptanceRate: 0.5, avgResponseMinutes: 30, reliabilityScore: 88 };
export const auditLog = { id: 800, action: "LOGIN", actorUserId: 1, actorRole: "USER", entityType: "USER", entityId: 1, details: "signed in", ip: "127.0.0.1", at, createdAt: at };
export const fraudFlag = { id: 810, type: "REPEATED_PAYMENT_PROOFS", status: "OPEN", userId: 1, entityType: "PAYMENT", entityId: 80, details: "3 proofs", createdAt: at };
export const timelineEntry = { event: "ORDER_CREATED", actorRole: "CUSTOMER", actorUserId: 1, details: "created", at };
export const attachment = { id: 900, contentType: "image/png", sizeBytes: 1000, uploadedBy: 1, createdAt: at };
export const cancellation = { actorRole: "CUSTOMER", canceledBy: 1, reasonText: "Changed my mind", orderStatusAtCancel: "ACCEPTED", at };
export const named = (id, name) => ({ id, name });
export const service = (id, name, active = true) => ({ id, name, description: `${name} service`, active });
export const reason = { id: 1, text: "Changed my mind", appliesTo: "ANY", active: true };
