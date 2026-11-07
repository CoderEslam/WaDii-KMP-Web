// In-process stand-in for the backend. It enforces the access rules that shape navigation, so a link the UI should not
// offer shows up as a 403 instead of passing unnoticed. Rules follow WaDii-Spring: OrderAccess, ConversationService.
import * as f from "./fixtures.mjs";

const PNG = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", "base64");
const envelope = (data, statusCode = 200) => ({ success: true, message: "OK", data, statusCode, timestamp: "2026-10-29T10:00:00Z" });
const failure = (statusCode, code, message, details) => ({ success: false, code, message, statusCode, timestamp: "2026-10-29T10:00:00Z", ...(details ? { details } : {}) });
const denied = { status: 403, body: failure(403, "ACCESS_DENIED", "You are not allowed to do this") };

export const normalizePath = (path) => path
  .replace(/\/(VODAFONE_CASH|INSTAPAY|CASH)(?=\/|$)/, "/{method}")
  .replace(/\/policies\/(RETURN|REFUND|CANCELLATION|WARRANTY|PAYMENT|SERVICE|NO_SHOW)(?=\/|$)/, "/policies/{type}")
  .replace(/\/status\/(ACTIVE|INACTIVE|EXPIRED)$/, "/status/{adStatus}")
  .replace(/\/\d+(?=\/|$)/g, "/{id}");

const reads = (role) => ["SUPPORT", "SUPER"].includes(role);
const party = (role) => ["USER", "PROVIDER", "SUPPORT", "SUPER", "FINANCE"].includes(role);
const relationOf = (role) => ({ USER: "CUSTOMER", PROVIDER: "ACCEPTED_PROVIDER" })[role] ?? "ADMIN";

/** Returns `{data}`, `{status, body}`, `{file: true}`, or undefined when the route is unknown. */
function respond(method, path, role, query) {
  const p = path.replace(/^\/api\/v1/, "");
  const is = (m, re) => m === method && re.test(p);

  // Auth and current user
  if (is("POST", /^\/auth\/(login|register)$/)) return { data: { token: `mock-${role ?? "USER"}`, tokenType: "Bearer", expiresIn: 86400, user: f.userView(role ?? "USER"), providerId: f.ROLES[role ?? "USER"].providerId } };
  if (is("POST", /^\/auth\/(change-password|logout-all)$/)) return { data: null };
  if (is("GET", /^\/users\/me$/) || is("PATCH", /^\/users\/me$/) || is("POST", /^\/users\/me\/(image|background-image)$/)) return { data: f.userView(role) };
  if (is("GET", /^\/users\/me\/following$/)) return { data: f.page([f.providerPublic]) };
  if (is("GET", /^\/users\/me\/saved-offers$/)) return { data: f.page([f.promo({ saved: true })]) };

  // Catalog
  if (is("GET", /^\/catalog\/countries$/)) return { data: [f.named(1, "Egypt")] };
  if (is("GET", /^\/catalog\/countries\/\d+\/provinces$/)) return { data: [f.named(2, "Cairo")] };
  if (is("GET", /^\/catalog\/provinces\/\d+\/cities$/)) return { data: [f.named(3, "Nasr City")] };
  if (is("GET", /^\/catalog\/services$/)) return { data: [f.service(1, "Oil change"), f.service(2, "Brakes"), ...(query.get("includeInactive") === "true" ? [f.service(3, "Retired service", false)] : [])] };
  if (is("GET", /^\/catalog\/car-types$/)) return { data: [f.named(1, "Toyota")] };
  if (is("GET", /^\/catalog\/spare-parts$/)) return { data: [f.named(33, "Brake pads")] };
  if (is("GET", /^\/catalog\/cancellation-reasons$/)) return { data: [f.reason] };
  if (is("POST", /^\/catalog\/services$/) || is("PUT", /^\/catalog\/services\/\d+$/)) return { data: f.service(9, "New service") };
  if (is("POST", /^\/catalog\/cancellation-reasons$/)) return { data: f.reason };
  if (is("POST", /^\/catalog\//)) return { data: f.named(9, "New entry") };

  // Provider workspace
  if (is("POST", /^\/providers\/apply$/)) return { data: { ...f.providerOwn, verificationStatus: "PENDING", eligibleForOrders: false } };
  if (is("GET", /^\/providers\/me$/) || is("PATCH", /^\/providers\/me$/) || is("PUT", /^\/providers\/me\/(services|availability|links)$/)) return { data: f.providerOwn };
  if (is("POST", /^\/providers\/me\/branches$/) || is("PATCH", /^\/providers\/me\/branches\/\d+$/)) return { data: f.branch() };
  if (is("DELETE", /^\/providers\/me\/branches\/\d+$/)) return { data: f.branch(4, "Nasr City branch", false) };
  if (is("GET", /^\/providers\/me\/payment-accounts$/)) return { data: [f.paymentAccount] };
  if (is("PUT", /^\/providers\/me\/payment-accounts\//)) return { data: f.paymentAccount };
  if (is("DELETE", /^\/providers\/me\/payment-accounts\//)) return { data: { ...f.paymentAccount, active: false } };
  if (is("GET", /^\/providers\/me\/documents$/)) return { data: [f.document] };
  if (is("POST", /^\/providers\/me\/documents$/)) return { data: f.document };
  if (is("GET", /^\/providers\/me\/stats$/)) return { data: f.stats };
  if (is("GET", /^\/providers\/me\/orders$/)) return { data: f.page([f.order("ACCEPTED_PROVIDER")]) };
  if (is("GET", /^\/providers\/me\/policies$/)) return { data: f.policies };
  if (is("GET", /^\/providers\/me\/policies\/[A-Z_]+\/versions$/)) return { data: [f.policy("RETURN", { source: "PROVIDER", versionId: 1, versionNo: 1 })] };
  if (is("POST", /^\/providers\/me\/policies\/[A-Z_]+\/versions$/)) return { data: f.policy("RETURN", { source: "PROVIDER", versionId: 2, versionNo: 2 }) };
  if (is("POST", /^\/providers\/me\/offers$/) || is("PATCH", /^\/providers\/me\/offers\/\d+$/)) return { data: f.promo() };
  if (is("DELETE", /^\/providers\/me\/offers\/\d+$/)) return { data: null };
  if (is("GET", /^\/providers\/documents\/\d+\/file$/)) return { file: true };

  // Provider browse
  if (is("GET", /^\/providers$/)) return { data: f.page([f.providerPublic]) };
  if (is("GET", /^\/providers\/\d+$/)) return { data: f.providerPublic };
  if (is("GET", /^\/providers\/\d+\/policies$/)) return { data: f.policies };
  if (is("GET", /^\/providers\/\d+\/ratings$/)) return { data: f.page([f.rating(), f.rating({ id: 121, customerId: 7, score: 2, comment: "Rude staff", customerName: "Other C." })]) };
  if (is("POST", /^\/providers\/\d+\/follow$/) || is("DELETE", /^\/providers\/\d+\/follow$/)) return { data: null };

  // Admin providers
  if (is("GET", /^\/admin\/providers$/)) return { data: f.page([f.providerOwn]) };
  if (is("GET", /^\/admin\/providers\/\d+$/) || is("POST", /^\/admin\/providers\/\d+\/verification$/)) return { data: f.providerOwn };
  if (is("GET", /^\/admin\/providers\/\d+\/documents$/)) return { data: [f.document] };
  if (is("POST", /^\/admin\/providers\/\d+\/status$/)) return { data: { provider: f.providerOwn, withdrawnOffers: 1, assignedOrdersNeedingAction: 0 } };

  // Orders: FINANCE and CONTENT cannot open an order (OrderAccess.java:49).
  if (is("GET", /^\/orders\/mine$/)) return { data: f.page([f.order("CUSTOMER")]) };
  if (is("GET", /^\/admin\/orders$/)) return { data: f.page([f.order("ADMIN")]) };
  if (is("POST", /^\/orders$/)) return { data: f.order("CUSTOMER", { id: 11, status: "QUOTING" }) };
  if (is("GET", /^\/orders\/\d+$/) || is("PATCH", /^\/orders\/\d+$/)) return ["USER", "PROVIDER", "SUPPORT", "SUPER"].includes(role) ? { data: f.order(relationOf(role)) } : denied;
  if (is("POST", /^\/orders\/\d+\/(start|mark-done|confirm-completion)$/)) return { data: f.order(relationOf(role)) };
  if (is("POST", /^\/orders\/\d+\/cancel$/)) return { data: { order: f.order(relationOf(role), { status: "CANCELED" }), refundIds: [95] } };
  if (is("GET", /^\/orders\/\d+\/cancellation$/)) return { data: f.cancellation };
  if (is("POST", /^\/orders\/\d+\/decline-invitation$/)) return { data: null };
  if (is("GET", /^\/orders\/\d+\/timeline$/)) return { data: f.page([f.timelineEntry]) };
  if (is("GET", /^\/orders\/\d+\/policies$/)) return { data: f.policies };
  if (is("GET", /^\/orders\/\d+\/attachments$/)) return { data: [f.attachment] };
  if (is("POST", /^\/orders\/\d+\/attachments$/)) return { data: f.attachment };
  if (is("GET", /^\/orders\/\d+\/attachments\/\d+\/file$/)) return { file: true };

  // Offers
  if (is("GET", /^\/orders\/\d+\/responses$/)) return { data: f.page([f.offer()]) };
  if (is("GET", /^\/orders\/\d+\/my-response$/)) return { data: f.offer() };
  if (is("GET", /^\/responses\/mine$/)) return { data: f.page([f.offer({ status: "PENDING" })]) };
  if (is("GET", /^\/responses\/\d+$/) || is("POST", /^\/responses$/) || is("PATCH", /^\/responses\/\d+$/) || is("POST", /^\/responses\/\d+\/(withdraw|decline)$/)) return { data: f.offer() };
  if (is("POST", /^\/responses\/\d+\/accept$/)) return { data: { accepted: f.offer(), orderId: 10, paymentId: 80, conversationId: 200 } };

  // Appointments, money
  if (is("GET", /^\/orders\/\d+\/appointment$/) || is("PUT", /^\/orders\/\d+\/appointment$/) || is("POST", /^\/orders\/\d+\/appointment\/no-show$/)) return party(role) ? { data: f.appointment } : denied;
  if (is("GET", /^\/orders\/\d+\/financials$/)) return party(role) ? { data: f.financials } : denied;
  if (is("GET", /^\/orders\/\d+\/invoice$/)) return party(role) ? { data: f.invoice } : denied;
  if (is("GET", /^\/orders\/\d+\/charges$/)) return party(role) ? { data: [f.charge] } : denied;
  if (is("POST", /^\/orders\/\d+\/charges$/) || is("POST", /^\/charges\/\d+\/(decision|cancel)$/)) return { data: f.charge };
  if (is("GET", /^\/payments\/mine$/) || is("GET", /^\/admin\/payments$/)) return { data: f.page([f.payment()]) };
  if (is("GET", /^\/payments\/\d+$/) || is("POST", /^\/payments\/\d+\/(method|proofs|confirm|reject)$/)) return { data: f.payment() };
  if (is("GET", /^\/payment-proofs\/\d+\/file$/)) return { file: true };
  if (is("POST", /^\/orders\/\d+\/refunds$/) || is("GET", /^\/refunds\/\d+$/) || is("POST", /^\/refunds\/\d+\/(decision|complete)$/)) return { data: f.refund };
  if (is("GET", /^\/admin\/refunds$/)) return { data: f.page([f.refund]) };
  if (is("GET", /^\/policies\/platform$/)) return { data: f.policies };

  // Disputes, aftercare
  if (is("POST", /^\/orders\/\d+\/disputes$/) || is("GET", /^\/disputes\/\d+$/) || is("POST", /^\/disputes\/\d+\/(evidence|cancel)$/) || is("POST", /^\/admin\/disputes\/\d+\/(status|resolve|reject)$/)) return { data: f.dispute() };
  if (is("GET", /^\/disputes\/mine$/) || is("GET", /^\/admin\/disputes$/)) return { data: f.page([f.dispute()]) };
  if (is("GET", /^\/dispute-evidence\/\d+\/file$/)) return { file: true };
  if (is("GET", /^\/orders\/\d+\/warranty$/)) return { data: f.warranty };
  if (is("GET", /^\/orders\/\d+\/warranty\/claims$/)) return { data: [f.claim] };
  if (is("POST", /^\/orders\/\d+\/warranty\/claims$/) || is("POST", /^\/warranty-claims\/\d+\/(decision|resolve|escalate)$/)) return { data: f.claim };
  if (is("GET", /^\/orders\/\d+\/returns$/)) return { data: [f.returnRequest] };
  if (is("POST", /^\/orders\/\d+\/returns$/) || is("POST", /^\/returns\/\d+\/(decision|received|close)$/)) return { data: f.returnRequest };

  // Ratings
  if (is("GET", /^\/orders\/\d+\/rating$/) || is("POST", /^\/orders\/\d+\/rating$/) || is("PATCH", /^\/ratings\/\d+$/)) return { data: f.rating() };
  if (is("DELETE", /^\/ratings\/\d+$/)) return { data: null };

  // Chat and calls: participants and support only (ConversationService.requireReader).
  const chatReader = ["USER", "PROVIDER", "SUPPORT", "SUPER"].includes(role);
  if (is("GET", /^\/conversations\/unread-count$/)) return { data: { count: 1 } };
  if (is("GET", /^\/conversations$/)) return { data: f.page([f.conversation]) };
  if (is("GET", /^\/orders\/\d+\/conversation$/)) return chatReader ? { data: f.conversation } : denied;
  if (is("GET", /^\/conversations\/\d+\/messages$/)) return chatReader ? { data: f.page([f.message(), f.message({ id: 202, senderId: 1, text: "Thanks", readAt: "2026-10-29T10:05:00Z" }), f.message({ id: 203, type: "IMAGE", text: null, hasFile: true, contentType: "image/png" })]) } : denied;
  if (is("POST", /^\/conversations\/\d+\/(messages|media)$/)) return { data: f.message({ id: 204, senderId: f.ROLES[role].id, text: "Sent" }) };
  if (is("POST", /^\/conversations\/\d+\/read$/)) return { data: { count: 1 } };
  if (is("GET", /^\/messages\/\d+\/file$/)) return chatReader ? { file: true } : denied;
  if (is("POST", /^\/conversations\/\d+\/calls$/) || is("POST", /^\/calls\/\d+\/accept$/)) return { data: f.callSession };
  if (is("POST", /^\/calls\/\d+\/token$/)) return { data: f.callSession.token };
  if (is("POST", /^\/calls\/\d+\/(reject|end)$/)) return { data: f.call };

  // Notifications, promotions, ads
  if (is("GET", /^\/notifications$/)) return { data: f.page([f.notification()]) };
  if (is("GET", /^\/notifications\/unread-count$/)) return { data: { count: 1 } };
  if (is("POST", /^\/notifications\/\d+\/read$/)) return { data: f.notification({ read: true }) };
  if (is("POST", /^\/notifications\/read-all$/)) return { data: { updated: 1 } };
  if (is("GET", /^\/offers$/)) return { data: f.page([f.promo()]) };
  if (is("POST", /^\/offers\/\d+\/save$/) || is("DELETE", /^\/offers\/\d+\/save$/)) return { data: null };
  if (is("GET", /^\/advertisements\/live$/)) return { data: f.page([f.ad()]) };
  if (is("POST", /^\/advertisements\/\d+\/(impression|click)$/)) return { data: null };
  if (is("GET", /^\/admin\/advertisements$/)) return { data: f.page([f.ad(), f.ad({ id: 601, title: "Old sale", status: "EXPIRED", endAt: "2026-01-01T00:00:00Z" })]) };
  if (is("GET", /^\/admin\/advertisements\/\d+\/stats$/)) return { data: f.adStats };
  if (is("POST", /^\/admin\/advertisements$/) || is("PUT", /^\/admin\/advertisements\/\d+(\/status\/[A-Z]+)?$/)) return { data: f.ad() };
  if (is("DELETE", /^\/admin\/advertisements\/\d+$/)) return { data: null };

  // Admin accounts, audit, fraud
  if (is("GET", /^\/admin\/users$/)) return { data: f.page([f.userView("USER"), f.userView("SUPPORT")]) };
  if (is("GET", /^\/admin\/users\/\d+$/) || is("POST", /^\/admin\/users\/admins$/) || is("PUT", /^\/admin\/users\/\d+\/(admin-roles|status)$/)) return { data: f.userView("SUPPORT") };
  if (is("GET", /^\/admin\/audit-logs$/)) return { data: f.page([f.auditLog]) };
  if (is("GET", /^\/admin\/fraud-flags$/)) return { data: f.page([f.fraudFlag]) };
  if (is("POST", /^\/admin\/fraud-flags\/\d+\/review$/)) return { data: { ...f.fraudFlag, status: "REVIEWED" } };

  return undefined;
}

const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*", "Access-Control-Allow-Methods": "*" };

/**
 * Serves every `/api/v1/**` request of one page. `overrides` maps `"METHOD /normalized/path"` to `{status, body}`, or to
 * `{data}` for a success body, or to a function of the request returning either. `requests` lists everything received.
 */
export async function mockApi(page, { role, overrides = {}, seen, requests, unknown }) {
  const live = { overrides };
  // Matches any origin: the API host is a build constant, and no test may ever reach a real server through it.
  await page.route(/\/api\/v1\//, async (route) => {
    const req = route.request();
    const method = req.method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: cors });

    const url = new URL(req.url());
    // The host may carry its own prefix (for example /api/api/v1), so paths are taken from /api/v1 onward.
    const path = url.pathname.slice(url.pathname.indexOf("/api/v1"));
    const normalized = `${method} ${normalizePath(path)}`;
    const token = req.headers().authorization?.replace(/^Bearer mock-/, "");
    seen.add(normalized);
    requests.push({ method, path, query: url.searchParams, normalized, body: req.postDataBuffer()?.toString("utf8") ?? null });

    const override = live.overrides[normalized];
    const result = (typeof override === "function" ? await override(req) : override) ?? respond(method, path, token ?? role, url.searchParams);
    if (!result) {
      unknown.push(normalized);
      return route.fulfill({ status: 404, headers: cors, contentType: "application/json", body: JSON.stringify(failure(404, "NOT_FOUND", `No mock for ${normalized}`)) });
    }
    if (result.file) return route.fulfill({ status: 200, headers: cors, contentType: "image/png", body: PNG });
    const status = result.status ?? 200;
    const body = "data" in result ? envelope(result.data, status) : result.body;
    return route.fulfill({ status, headers: cors, contentType: "application/json", body: JSON.stringify(body) });
  });
  // STOMP handshake only: tests assert REST behaviour, and pushed frames are sent explicitly when a test needs one.
  await page.routeWebSocket(/\/ws-native/, (ws) => {
    ws.onMessage((frame) => {
      if (String(frame).startsWith("CONNECT")) ws.send("CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0");
    });
  });
  return live;
}

export { failure };
