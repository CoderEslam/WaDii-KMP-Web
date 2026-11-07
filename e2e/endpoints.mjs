// Every REST endpoint of API_REFERENCE.md sections 2-22, normalized the way lib/mock-api.mjs records requests.

const API = "/api/v1";
const list = (method, ...paths) => paths.map((p) => `${method} ${API}${p}`);

export const ENDPOINTS = [
  // 2 Auth
  ...list("POST", "/auth/register", "/auth/login", "/auth/change-password", "/auth/logout-all"),
  // 3 Current user
  ...list("GET", "/users/me", "/users/me/following", "/users/me/saved-offers"),
  ...list("PATCH", "/users/me"),
  ...list("POST", "/users/me/image", "/users/me/background-image"),
  // 4 Catalog
  ...list("GET", "/catalog/countries", "/catalog/countries/{id}/provinces", "/catalog/provinces/{id}/cities", "/catalog/services",
    "/catalog/car-types", "/catalog/spare-parts", "/catalog/cancellation-reasons"),
  ...list("POST", "/catalog/countries", "/catalog/car-types", "/catalog/spare-parts", "/catalog/provinces", "/catalog/cities",
    "/catalog/services", "/catalog/cancellation-reasons"),
  ...list("PUT", "/catalog/services/{id}"),
  // 5 Providers
  ...list("GET", "/providers", "/providers/{id}", "/providers/{id}/policies", "/providers/{id}/ratings"),
  ...list("POST", "/providers/{id}/follow", "/providers/apply"),
  ...list("DELETE", "/providers/{id}/follow"),
  ...list("GET", "/providers/me", "/providers/me/payment-accounts", "/providers/me/documents", "/providers/documents/{id}/file",
    "/providers/me/stats", "/providers/me/orders", "/providers/me/policies", "/providers/me/policies/{type}/versions"),
  ...list("PATCH", "/providers/me", "/providers/me/branches/{id}", "/providers/me/offers/{id}"),
  ...list("PUT", "/providers/me/services", "/providers/me/availability", "/providers/me/links", "/providers/me/payment-accounts/{method}"),
  ...list("POST", "/providers/me/branches", "/providers/me/documents", "/providers/me/policies/{type}/versions", "/providers/me/offers"),
  ...list("DELETE", "/providers/me/branches/{id}", "/providers/me/payment-accounts/{method}", "/providers/me/offers/{id}"),
  ...list("GET", "/admin/providers", "/admin/providers/{id}", "/admin/providers/{id}/documents"),
  ...list("POST", "/admin/providers/{id}/verification", "/admin/providers/{id}/status"),
  // 6 Orders
  ...list("POST", "/orders", "/orders/{id}/cancel", "/orders/{id}/decline-invitation", "/orders/{id}/start", "/orders/{id}/mark-done",
    "/orders/{id}/confirm-completion", "/orders/{id}/attachments"),
  ...list("GET", "/orders/mine", "/orders/{id}", "/orders/{id}/cancellation", "/orders/{id}/timeline", "/orders/{id}/policies",
    "/orders/{id}/attachments", "/orders/{id}/attachments/{id}/file", "/admin/orders"),
  ...list("PATCH", "/orders/{id}"),
  // 7 Offers
  ...list("POST", "/responses", "/responses/{id}/withdraw", "/responses/{id}/accept", "/responses/{id}/decline"),
  ...list("PATCH", "/responses/{id}"),
  ...list("GET", "/responses/{id}", "/responses/mine", "/orders/{id}/responses", "/orders/{id}/my-response"),
  // 8 Appointments
  ...list("GET", "/orders/{id}/appointment"),
  ...list("PUT", "/orders/{id}/appointment"),
  ...list("POST", "/orders/{id}/appointment/no-show"),
  // 9 Payments
  ...list("GET", "/orders/{id}/financials", "/payments/{id}", "/payments/mine", "/payment-proofs/{id}/file", "/admin/payments"),
  ...list("POST", "/payments/{id}/method", "/payments/{id}/proofs", "/payments/{id}/confirm", "/payments/{id}/reject"),
  // 10 Charges
  ...list("GET", "/orders/{id}/charges"),
  ...list("POST", "/orders/{id}/charges", "/charges/{id}/decision", "/charges/{id}/cancel"),
  // 11 Refunds
  ...list("POST", "/orders/{id}/refunds", "/refunds/{id}/decision", "/refunds/{id}/complete"),
  ...list("GET", "/refunds/{id}", "/admin/refunds"),
  // 12 Invoices
  ...list("GET", "/orders/{id}/invoice"),
  // 13 Policies
  ...list("GET", "/policies/platform"),
  // 14 Disputes
  ...list("POST", "/orders/{id}/disputes", "/disputes/{id}/evidence", "/disputes/{id}/cancel", "/admin/disputes/{id}/status",
    "/admin/disputes/{id}/resolve", "/admin/disputes/{id}/reject"),
  ...list("GET", "/disputes/mine", "/disputes/{id}", "/dispute-evidence/{id}/file", "/admin/disputes"),
  // 15 Warranty and returns
  ...list("GET", "/orders/{id}/warranty", "/orders/{id}/warranty/claims", "/orders/{id}/returns"),
  ...list("POST", "/orders/{id}/warranty/claims", "/warranty-claims/{id}/decision", "/warranty-claims/{id}/resolve",
    "/warranty-claims/{id}/escalate", "/orders/{id}/returns", "/returns/{id}/decision", "/returns/{id}/received", "/returns/{id}/close"),
  // 16 Ratings
  ...list("POST", "/orders/{id}/rating"),
  ...list("GET", "/orders/{id}/rating"),
  ...list("PATCH", "/ratings/{id}"),
  ...list("DELETE", "/ratings/{id}"),
  // 17 Chat and calls
  ...list("GET", "/conversations", "/orders/{id}/conversation", "/conversations/{id}/messages", "/conversations/unread-count", "/messages/{id}/file"),
  ...list("POST", "/conversations/{id}/messages", "/conversations/{id}/media", "/conversations/{id}/read", "/conversations/{id}/calls",
    "/calls/{id}/accept", "/calls/{id}/reject", "/calls/{id}/end", "/calls/{id}/token"),
  // 19 Notifications
  ...list("GET", "/notifications", "/notifications/unread-count"),
  ...list("POST", "/notifications/{id}/read", "/notifications/read-all"),
  // 20 Promotional and saved offers
  ...list("GET", "/offers"),
  ...list("POST", "/offers/{id}/save"),
  ...list("DELETE", "/offers/{id}/save"),
  // 21 Advertisements
  ...list("GET", "/advertisements/live", "/admin/advertisements", "/admin/advertisements/{id}/stats"),
  ...list("POST", "/advertisements/{id}/impression", "/advertisements/{id}/click", "/admin/advertisements"),
  ...list("PUT", "/admin/advertisements/{id}", "/admin/advertisements/{id}/status/{adStatus}"),
  ...list("DELETE", "/admin/advertisements/{id}"),
  // 22 Admin accounts, audit, fraud
  ...list("GET", "/admin/users", "/admin/users/{id}", "/admin/audit-logs", "/admin/fraud-flags"),
  ...list("POST", "/admin/users/admins", "/admin/fraud-flags/{id}/review"),
  ...list("PUT", "/admin/users/{id}/admin-roles", "/admin/users/{id}/status")
];

/** Endpoints the check does not require, each with its reason. Add one only for a real reason, never to pass the check. */
export const EXCEPTIONS = {};
