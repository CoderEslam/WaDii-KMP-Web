// In-process stand-in for the API_V1 backend. Every documented route answers with a contract-shaped body; anything
// else is recorded in `unknown` so a test fails when the client calls a path the contract doesn't have.
import * as f from "./fixtures.mjs";

const PNG = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", "base64");
const envelope = (data, statusCode = 200) => ({ success: true, message: "OK", data, statusCode, timestamp: f.at });
export const failure = (statusCode, code, message, details) => ({ status: statusCode, body: { success: false, code, message, statusCode, timestamp: f.at, ...(details ? { details } : {}) } });

/** Path with numeric ids replaced, for coverage bookkeeping. */
export const normalizePath = (path) => path.replace(/\/\d+(?=\/|$)/g, "/{id}");

const admin = (role) => ["SUPER", "SUPPORT", "FINANCE", "CONTENT"].includes(role);

/** Returns `{data}`, `{status, body}`, `{file}`, or undefined when the route is not in the contract. */
function respond(method, p, role, query, body) {
  const is = (m, re) => m === method && re.test(p);
  const myRole = role === "PROVIDER" ? "PROVIDER" : admin(role) ? "ADMIN" : "CUSTOMER";

  // §1 auth & account
  if (is("POST", /^\/auth\/(login|register)$/)) return { data: { token: `mock-${role}`, expiresInSeconds: 86400, user: f.me(role) }, status: p.endsWith("register") ? 201 : 200 };
  if (is("POST", /^\/auth\/logout-all$/)) return { data: null };
  if (is("GET", /^\/me$/) || is("PATCH", /^\/me$/)) return { data: { ...f.me(role), ...(body ?? {}) } };
  if (is("POST", /^\/me\/password$/)) return { data: { token: `mock-${role}-2`, expiresInSeconds: 86400, user: f.me(role) } };
  if (is("PUT", /^\/me\/push-token$/)) return { data: null };

  // §2 catalog
  if (is("GET", /^\/catalog\/categories$/)) return { data: f.categories };
  if (is("GET", /^\/catalog\/areas$/)) return { data: f.areas };
  if (is("GET", /^\/config\/public$/)) return { data: f.publicConfig };

  // §3 vehicles
  if (is("GET", /^\/vehicles$/)) return { data: f.vehicles };
  if (is("POST", /^\/vehicles$/)) return { data: { id: 5, ...body, label: `${body.make} ${body.model} ${body.year}`, createdAt: f.at }, status: 201 };
  if (is("PUT", /^\/vehicles\/\d+$/)) return { data: { ...f.vehicles[0], ...body } };
  if (is("DELETE", /^\/vehicles\/\d+$/)) return { data: null };

  // §4 files
  if (is("POST", /^\/files$/)) return { data: { key: "upload1.jpg", contentType: "image/jpeg", size: 1234, public: false }, status: 201 };
  if (is("GET", /^\/files\/(public\/)?[^/]+$/)) return { file: PNG };

  // §5 provider application & profile
  if (is("GET", /^\/provider\/application$/)) return role === "PROVIDER" ? { data: f.application() } : role === "APPLICANT" ? { data: f.application("DRAFT", { providerId: 9, documents: [] }) } : failure(404, "PROVIDER_NOT_FOUND", "No application");
  if (is("PUT", /^\/provider\/application$/)) return { data: f.application("DRAFT", body) };
  if (is("POST", /^\/provider\/application\/documents$/)) return { data: { id: 2, ...body, contentType: "image/jpeg", uploadedAt: f.at }, status: 201 };
  if (is("DELETE", /^\/provider\/application\/documents\/\d+$/)) return { data: null };
  if (is("POST", /^\/provider\/application\/submit$/)) return { data: f.application("SUBMITTED") };
  if (is("GET", /^\/provider\/profile$/) || is("PATCH", /^\/provider\/profile$/) || is("PUT", /^\/provider\/services$/)) return { data: f.application() };
  if (is("GET", /^\/provider\/branches$/)) return { data: [f.branch] };
  if (is("POST", /^\/provider\/branches$/)) return { data: { ...f.branch, ...body, id: 5 }, status: 201 };
  if (is("PUT", /^\/provider\/branches\/\d+(\/hours)?$/)) return { data: { ...f.branch, ...body } };
  if (is("GET", /^\/provider\/vehicle-support$/)) return { data: [{ id: 1, make: "Kia" }, { id: 2, make: "Chevrolet", model: "Lanos", yearFrom: 2010, yearTo: 2020 }] };
  if (is("PUT", /^\/provider\/vehicle-support$/)) return { data: (body?.items ?? []).map((x, i) => ({ id: i + 1, ...x })) };
  if (is("GET", /^\/provider\/policy$/) || is("PUT", /^\/provider\/policy$/)) return { data: { version: 3, cancellationTerms: "Free before start", noShowTerms: "30 minutes", serviceConditions: "-", returnTerms: "7 days", createdAt: f.at, ...(body ?? {}) } };
  if (is("GET", /^\/providers\/\d+$/)) return { data: { id: 7, businessName: "Fast Garage", description: "Batteries and oil", areaId: 1, categories: f.categories.slice(1, 3), ratingAverage: 4.6, ratingCount: 12, completedOrders: 40, branches: [{ id: 4, name: "Nasr City branch", areaId: 1, address: "Abbas El Akkad", phone: "0222222222" }], memberSince: f.at } };
  if (is("GET", /^\/providers\/\d+\/ratings$/)) return { data: f.page([{ id: 1, orderId: 12, stars: 5, comment: "Fast and honest", customerName: "Mona A.", createdAt: f.at }]) };

  // §6 requests
  if (is("POST", /^\/requests$/)) return { data: { ...f.requestDetail, id: 21, status: "MATCHING", editable: true, items: f.requestDetail.items.map((i) => ({ ...i, offers: [] })) }, status: 201 };
  if (is("GET", /^\/requests$/)) return { data: f.page([f.requestSummary]) };
  if (is("GET", /^\/requests\/\d+$/) || is("PUT", /^\/requests\/\d+$/)) return { data: f.requestDetail };
  if (is("POST", /^\/requests\/\d+\/(cancel|items\/\d+\/cancel|lines\/\d+\/decline)$/)) return { data: f.requestDetail };
  if (is("POST", /^\/requests\/\d+\/items\/\d+\/accept$/)) return { data: f.orderDetail("CUSTOMER", { status: "ACCEPTED", cashStatus: "NOT_DUE", actions: ["CANCEL", "RESCHEDULE"] }), status: 201 };

  // §7 provider inbox & offers
  if (is("GET", /^\/provider\/requests$/)) return { data: f.page([f.providerRequestSummary]) };
  if (is("GET", /^\/provider\/requests\/\d+$/)) return { data: f.providerRequestView };
  if (is("POST", /^\/provider\/requests\/\d+\/decline$/)) return { data: null };
  if (is("POST", /^\/provider\/requests\/\d+\/offer$/)) return { data: f.providerOffer, status: 201 };
  if (is("PUT", /^\/provider\/offers\/\d+$/) || is("POST", /^\/provider\/offers\/\d+\/withdraw$/)) return { data: f.providerOffer };
  if (is("GET", /^\/provider\/offers$/)) return { data: f.page([f.providerOffer]) };

  // §8 orders
  if (is("GET", /^\/orders$/)) return { data: f.page([f.orderSummary(), f.orderSummary({ id: 13, status: "COMPLETED", cashStatus: "CONFIRMED" })]) };
  if (is("GET", /^\/orders\/\d+$/)) return { data: f.orderDetail(myRole) };
  if (is("GET", /^\/orders\/\d+\/events$/)) return { data: f.orderEvents };
  if (is("POST", /^\/orders\/\d+\/(complain|dispute-interruption|cash\/dispute)$/)) return { data: f.dispute, status: 201 };
  if (is("POST", /^\/orders\/\d+\/charges$/)) return { data: { id: 6, ...body, status: "PENDING", createdAt: f.at }, status: 201 };
  if (is("POST", /^\/orders\/\d+\/rating$/)) return { data: { id: 2, orderId: 12, ...body, customerName: "Mona A.", createdAt: f.at }, status: 201 };
  if (is("POST", /^\/orders\/\d+\/(start|mark-completed|confirm-completion|cancel|reschedule|report-no-show|request-interruption|interruption-statement|accept-interruption|cash\/report|cash\/confirm|charges\/\d+\/(approve|reject))$/)) return { data: f.orderDetail(myRole, { status: "COMPLETED", actions: [] }) };

  // §9 warranty
  if (is("GET", /^\/warranties$/)) return { data: [f.warrantyView] };
  if (is("POST", /^\/warranties\/\d+\/claims$/)) return { data: f.warrantyClaim, status: 201 };
  if (is("GET", /^\/warranty-claims$/)) return { data: f.page([f.warrantyClaim]) };
  if (is("POST", /^\/warranty-claims\/\d+\/(respond|resolve)$/)) return { data: { ...f.warrantyClaim, status: "ACCEPTED" } };
  if (is("POST", /^\/warranty-claims\/\d+\/escalate$/)) return { data: f.dispute, status: 201 };

  // §10 disputes
  if (is("GET", /^\/disputes$/)) return { data: f.page([f.dispute]) };
  if (is("GET", /^\/disputes\/\d+$/) || is("POST", /^\/disputes\/\d+\/evidence$/)) return { data: f.dispute };
  if (is("POST", /^\/disputes$/)) return { data: { ...f.dispute, id: 41, type: body?.type ?? "OTHER", status: "OPEN" }, status: 201 };

  // §11 listings
  if (is("GET", /^\/listings$/)) return { data: f.page([f.listing(), f.listing({ id: 51, title: "Michelin tyre 195/65", category: "TIRES", price: 900, photoKeys: [] })]) };
  if (is("GET", /^\/listings\/\d+$/)) return { data: f.listing({ mine: role === "SELLER" }) };
  if (is("GET", /^\/me\/listings$/)) return { data: f.page([f.listing({ mine: true }), f.listing({ id: 52, title: "Floor mats", status: "DRAFT", mine: true })]) };
  if (is("GET", /^\/me\/seller$/)) return { data: { activeListings: 1, maxActiveListings: 3, feesDue: 20, fees: [f.ledgerEntry({ id: 61, type: "SELLER_FEE", amount: 20, listingId: 50, payerUserId: 1, providerId: undefined, orderId: undefined, ruleDescription: "Fixed fee on publish" })] } };
  if (is("POST", /^\/listings$/)) return { data: f.listing({ ...body, id: 53, status: "DRAFT", mine: true }), status: 201 };
  if (is("PUT", /^\/listings\/\d+$/) || is("POST", /^\/listings\/\d+\/(submit|mark-sold|close)$/)) return { data: f.listing({ mine: true }) };
  if (is("POST", /^\/(me|provider)\/ledger\/\d+\/report-paid$/)) return { data: f.ledgerEntry({ status: "REPORTED_PAID", ...body }) };

  // §12 communication
  if (is("GET", /^\/conversations\/unread-count$/)) return { data: { count: 1 } };
  if (is("GET", /^\/conversations$/)) return { data: f.page([f.conversation]) };
  if (is("POST", /^\/conversations$/)) return { data: f.conversation };
  if (is("GET", /^\/conversations\/\d+\/messages$/)) return { data: query.get("afterId") ? [] : f.messages };
  if (is("POST", /^\/conversations\/\d+\/messages$/)) return { data: { id: 3, senderId: 1, mine: true, ...body, createdAt: f.at }, status: 201 };
  if (is("GET", /^\/notifications$/)) return { data: f.page([f.notification]) };
  if (is("GET", /^\/notifications\/unread-count$/)) return { data: { count: 3 } };
  if (is("POST", /^\/notifications\/(\d+\/read|read-all)$/)) return { data: null };

  // §13 provider dashboard & finance
  if (is("GET", /^\/provider\/dashboard$/)) return { data: { ...f.dashboard, windowDays: Number(query.get("days") ?? 30) } };
  if (is("GET", /^\/provider\/subscription$/)) return { data: f.subscription };
  if (is("GET", /^\/provider\/ledger$/)) return { data: f.page([f.ledgerEntry(), f.ledgerEntry({ id: 62, type: "SUBSCRIPTION", amount: 300, status: "SETTLED", orderId: undefined, ruleDescription: "November subscription" })]) };

  // §14 admin
  if (p.startsWith("/admin/") && !admin(role)) return failure(403, "ACCESS_DENIED", "Admins only");
  if (is("GET", /^\/admin\/users$/)) return { data: f.page([f.adminUser, { ...f.adminUser, id: 90, fullName: "Sara Super", admin: true, adminRoles: ["SUPER_ADMIN"] }]) };
  if (is("POST", /^\/admin\/users\/\d+\/(suspend|ban|reactivate)$/)) return { data: f.adminUser };
  if (is("POST", /^\/admin\/admins$/)) return { data: { ...f.adminUser, id: 94, admin: true, adminRoles: body?.roles ?? [] }, status: 201 };
  if (is("PUT", /^\/admin\/admins\/\d+\/roles$/)) return { data: { ...f.adminUser, admin: true, adminRoles: body?.roles ?? [] } };
  if (is("GET", /^\/admin\/provider-applications$/)) return { data: f.page([f.application("SUBMITTED")]) };
  if (is("GET", /^\/admin\/provider-applications\/\d+$/)) return { data: f.application("SUBMITTED") };
  if (is("POST", /^\/admin\/provider-applications\/\d+\/(start-review|approve|reject)$/)) return { data: f.application("UNDER_REVIEW") };
  if (is("GET", /^\/admin\/providers$/)) return { data: f.page([{ id: 7, businessName: "Fast Garage", applicationStatus: "VERIFIED", providerStatus: "ACTIVE", areaId: 1, ratingAverage: 4.6, completedOrders: 40, createdAt: f.at }]) };
  if (is("POST", /^\/admin\/providers\/\d+\/(suspend|reactivate)$/)) return { data: null };
  if (is("GET", /^\/admin\/categories$/)) return { data: [...f.categories, { id: 8, code: "OLD", nameEn: "Old", nameAr: "قديم", vehicleRequired: false, active: false, sortOrder: 9 }] };
  if (is("PUT", /^\/admin\/categories\/\d+$/)) return { data: { ...f.categories[0], ...body } };
  if (is("GET", /^\/admin\/config\/[A-Z]+$/)) { const key = p.split("/").pop(); return { data: { current: f.configVersion(key), history: [f.configVersion(key), { ...f.configVersion(key), id: 1, reason: "Initial" }] } }; }
  if (is("POST", /^\/admin\/config\/[A-Z]+$/)) return { data: { ...f.configVersion(p.split("/").pop()), id: 4, ...body }, status: 201 };
  if (is("GET", /^\/admin\/requests$/)) return { data: f.page([f.requestSummary]) };
  if (is("GET", /^\/admin\/orders$/)) return { data: f.page([f.orderSummary()]) };
  if (is("POST", /^\/admin\/orders\/\d+\/cancel$/)) return { data: f.orderDetail("ADMIN", { status: "CANCELED" }) };
  if (is("GET", /^\/admin\/disputes$/)) return { data: f.page([f.dispute]) };
  if (is("GET", /^\/admin\/disputes\/\d+$/)) return { data: f.dispute };
  if (is("POST", /^\/admin\/disputes\/\d+\/(assign|resolve|reject)$/)) return { data: f.dispute };
  if (is("GET", /^\/admin\/warranty-claims$/)) return { data: f.page([f.warrantyClaim]) };
  if (is("GET", /^\/admin\/subscriptions$/)) return { data: f.page([{ providerId: 7, businessName: "Fast Garage", ...f.subscription }]) };
  if (is("POST", /^\/admin\/subscriptions\/\d+\/(payments|exemptions)$/)) return { data: { providerId: 7, businessName: "Fast Garage", ...f.subscription }, status: 201 };
  if (is("GET", /^\/admin\/ledger$/)) return { data: f.page([f.ledgerEntry(), f.ledgerEntry({ id: 63, status: "REPORTED_PAID", method: "CASH" })]) };
  if (is("POST", /^\/admin\/ledger\/\d+\/(settle|waive)$/)) return { data: f.ledgerEntry({ status: "SETTLED" }) };
  if (is("POST", /^\/admin\/ledger\/adjustments$/)) return { data: f.ledgerEntry({ id: 64, type: "ADJUSTMENT", ...body }), status: 201 };
  if (is("GET", /^\/admin\/listings$/)) return { data: f.page([f.listing({ status: "PENDING_REVIEW" })]) };
  if (is("POST", /^\/admin\/listings\/\d+\/(approve|reject)$/)) return { data: f.listing() };
  if (is("GET", /^\/admin\/ratings$/)) return { data: f.page([{ id: 1, orderId: 12, stars: 2, comment: "Late", customerName: "Mona A.", createdAt: f.at, hidden: false }]) };
  if (is("POST", /^\/admin\/ratings\/\d+\/(hide|unhide)$/)) return { data: null };
  if (is("GET", /^\/admin\/fraud-flags$/)) return { data: f.page([{ id: 1, subjectUserId: 2, note: "Cash disputed twice", status: "OPEN", createdAt: f.at }]) };
  if (is("POST", /^\/admin\/fraud-flags(\/\d+\/(dismiss|action))?$/)) return { data: { id: 1, subjectUserId: 2, note: body?.note, status: "OPEN", createdAt: f.at } };
  if (is("GET", /^\/admin\/reports\/summary$/)) return { data: f.summary };
  if (is("GET", /^\/admin\/audit$/)) return { data: f.page([{ id: 1, actorUserId: 90, action: "CONFIG_CHANGED", entityType: "CONFIG", entityId: 3, createdAt: f.at }]) };
  return undefined;
}

/**
 * Routes `/api/v1/**` of [page] to the mock. `overrides(method, path, body)` may return a response first (to force
 * errors or other states). Every handled call is pushed to `requests`; undocumented ones to `unknown`.
 */
export async function mockApi(page, { role, overrides, requests = [], unknown = [], seen = new Set() }) {
  await page.route("**/api/v1/**", async (route) => {
    const req = route.request();
    const url = new URL(req.url());
    const p = url.pathname.replace(/^\/api\/v1/, "");
    let body = null;
    try { body = req.postDataJSON(); } catch { body = null; }
    const entry = { method: req.method(), path: p, query: Object.fromEntries(url.searchParams), body };
    requests.push(entry);
    seen.add(`${req.method()} ${normalizePath(p)}`);
    const r = overrides?.(req.method(), p, body, url.searchParams) ?? respond(req.method(), p, role, url.searchParams, body);
    if (r === undefined) {
      unknown.push(`${req.method()} ${p}`);
      return route.fulfill({ status: 404, contentType: "application/json", body: JSON.stringify(failure(404, "NOT_FOUND", "No such route in API_V1").body) });
    }
    if (r.file) return route.fulfill({ status: 200, contentType: "image/png", body: r.file });
    if (r.body) return route.fulfill({ status: r.status, contentType: "application/json", body: JSON.stringify(r.body) });
    return route.fulfill({ status: r.status ?? 200, contentType: "application/json", body: JSON.stringify(envelope(r.data, r.status ?? 200)) });
  });
  return { requests, unknown };
}
