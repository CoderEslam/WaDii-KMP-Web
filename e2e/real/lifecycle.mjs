// Drives the full order lifecycle through the UI against a real WaDii-Spring backend. See README.md in this folder.
// Run: REAL_API=http://localhost:8081 node real/lifecycle.mjs
import assert from "node:assert/strict";
import { chromium } from "playwright-core";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { startServer } from "../lib/server.mjs";
import { field } from "../lib/session.mjs";

const REAL_API = process.env.REAL_API;
const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? "e2e-admin@example.com";
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? "E2e-admin-password-1";
const PASSWORD = "E2e-user-password-1";
const run = Date.now().toString(36);
const here = dirname(fileURLToPath(import.meta.url));
const PNG = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", "base64");

if (!REAL_API) throw new Error("Set REAL_API to the backend started as README.md describes.");

async function api(method, path, { token, body } = {}) {
  const res = await fetch(`${REAL_API}/api/v1${path}`, {
    method,
    headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body ? { "Content-Type": "application/json" } : {}) },
    body: body ? JSON.stringify(body) : undefined
  });
  const json = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${json.code ?? ""} ${json.message ?? ""}`);
  return json.data;
}

/** Refuses anything but this source's backend: the catalog is public here, and some other service answers on port 8080. */
async function assertRightBackend() {
  const res = await fetch(`${REAL_API}/api/v1/catalog/countries`);
  if (res.status !== 200) throw new Error(`${REAL_API} answered ${res.status} on a public route, so it isn't this WaDii-Spring source.`);
}

const signIn = async (email, password = PASSWORD) => {
  const a = await api("POST", "/auth/login", { body: { email, password } });
  return { token: a.token, user: a.user, providerId: a.providerId ?? null, email };
};

async function createWorld() {
  const superAdmin = await signIn(ADMIN_EMAIL, ADMIN_PASSWORD);
  const admin = async (role, name) => {
    const email = `${name}-${run}@example.com`;
    await api("POST", "/admin/users/admins", { token: superAdmin.token, body: { firstName: name, lastName: "E2e", email, password: `${PASSWORD}-long`, adminRoles: [role] } });
    return signIn(email, `${PASSWORD}-long`);
  };
  const support = await admin("SUPPORT_ADMIN", "support");
  const content = await admin("CONTENT_ADMIN", "content");
  const finance = await admin("FINANCE_ADMIN", "finance");

  const customerEmail = `customer-${run}@example.com`;
  await api("POST", "/auth/register", { body: { firstName: "Mona", lastName: "E2e", email: customerEmail, password: PASSWORD, phone: "+201000000000", userType: 0 } });
  const customer = await signIn(customerEmail);

  const providerEmail = `provider-${run}@example.com`;
  const providerName = `Garage ${run}`;
  await api("POST", "/auth/register", { body: { firstName: "Omar", lastName: "E2e", email: providerEmail, password: PASSWORD, phone: "+201000000001", userType: 1, providerName } });
  const provider = await signIn(providerEmail);

  const service = (await api("GET", "/catalog/services"))[0];
  const carType = (await api("GET", "/catalog/car-types"))[0];
  await api("PUT", "/providers/me/services", { token: provider.token, body: { serviceIds: [service.id] } });
  const workingHours = [1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({ dayOfWeek, opensAt: "00:00", closesAt: "23:59" }));
  const branch = await api("POST", "/providers/me/branches", { token: provider.token, body: { name: `Branch ${run}`, address: "Nasr City", latitude: 30.05, longitude: 31.33, phone: "+20222222222", workingHours } });
  await api("PUT", "/providers/me/payment-accounts/VODAFONE_CASH", { token: provider.token, body: { accountName: providerName, accountIdentifier: "01000000000" } });
  await api("POST", `/admin/providers/${provider.providerId}/verification`, { token: support.token, body: { decision: "VERIFIED" } });
  await api("PUT", "/providers/me/availability", { token: provider.token, body: { acceptingOrders: true } });
  return { superAdmin, support, content, finance, customer, provider, providerName, service, carType, branch };
}

function chromePath() {
  const base = join(process.env.LOCALAPPDATA ?? "", "ms-playwright");
  return ["chromium-1248", "chromium-1228"].map((v) => join(base, v, "chrome-win64", "chrome.exe")).find(existsSync);
}

const server = await startServer();
const browser = await chromium.launch({ executablePath: chromePath(), headless: process.env.HEADED !== "1", args: ["--use-angle=swiftshader"] });
const tailwindFile = join(here, "..", ".artifacts", "tailwind-cdn.js");
const contractFailures = [];

/** A page signed in as `who`. The build's API host is rewritten to REAL_API, so the production host is never reached. */
async function pageFor(who) {
  const context = await browser.newContext({ viewport: { width: 1280, height: 900 } });
  const page = await context.newPage();
  page.setDefaultTimeout(20_000);
  await page.route(/^https?:\/\/(?!127\.0\.0\.1)/, (route) => {
    if (route.request().url().includes("cdn.tailwindcss.com") && existsSync(tailwindFile)) return route.fulfill({ contentType: "text/javascript", body: readFileSync(tailwindFile) });
    return route.abort();
  });
  const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*", "Access-Control-Allow-Methods": "*" };
  await page.route(/\/api\/v1\//, async (route) => {
    const req = route.request();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const url = new URL(req.url());
    const path = url.pathname.slice(url.pathname.indexOf("/api/v1")) + url.search;
    const res = await route.fetch({ url: REAL_API + path });
    if (res.status() >= 400 && res.status() !== 404) contractFailures.push(`${who.email}: ${req.method()} ${url.pathname} -> ${res.status()} ${(await res.text()).slice(0, 200)}`);
    return route.fulfill({ response: res, headers: { ...res.headers(), ...cors } });
  });
  // Bridge STOMP to the real backend through this process, since the build's host can't be rewritten any other way.
  await page.routeWebSocket(/\/ws-native/, (ws) => {
    const upstream = new WebSocket(`${REAL_API.replace(/^http/, "ws")}/ws-native`);
    const queued = [];
    upstream.onopen = () => { queued.splice(0).forEach((m) => upstream.send(m)); };
    upstream.onmessage = (e) => ws.send(e.data);
    upstream.onclose = () => ws.close();
    ws.onMessage((m) => (upstream.readyState === WebSocket.OPEN ? upstream.send(m) : queued.push(m)));
    ws.onClose(() => upstream.close());
  });
  const stored = JSON.stringify({ token: who.token, user: who.user, providerId: who.providerId });
  await context.addInitScript((s) => localStorage.setItem("wadii.session.v1", s), stored);
  await page.goto(server.url);
  return page;
}

const main = (page) => page.getByRole("main");
const nav = (page, name) => page.getByRole("button", { name }).first().click();
const tab = (page, name) => main(page).getByRole("button", { name, exact: true }).click();
const dialog = (page) => page.getByRole("dialog");

let failed = false;
async function step(name, fn) {
  if (failed) { console.log(`- skipped: ${name}`); return; }
  try {
    await fn();
    console.log(`PASS ${name}`);
  } catch (e) {
    failed = true;
    console.log(`FAIL ${name}\n  ${String(e.message ?? e).split("\n").slice(0, 6).join("\n  ")}`);
  }
}

async function createOrder(w, page, description) {
  await nav(page, /^Providers/);
  await main(page).getByText(w.providerName).first().click();
  await main(page).getByRole("button", { name: /Request a quote/ }).click();
  await field(main(page), /^Car type/).selectOption({ label: w.carType.name });
  await field(main(page), /^Car description/).fill(description);
  await main(page).getByRole("button", { name: w.service.name }).click();
  await field(main(page), /^Preferred day/).fill("2030-03-04");
  await field(main(page), /^Address/).fill("Nasr City");
  await main(page).getByRole("button", { name: "Send order", exact: true }).click();
  await main(page).getByRole("heading", { name: /Order #\d+/ }).waitFor();
  return Number((await main(page).getByRole("heading", { name: /Order #\d+/ }).innerText()).match(/\d+/)[0]);
}

async function sendOffer(page, description) {
  await nav(page, /Invited orders/);
  await main(page).getByText(description).first().click();
  await tab(page, "Your offer");
  await field(main(page), /^What you'll do/).fill("Replace the brake pads");
  await field(main(page), /^Labor/).fill("300");
  await main(page).getByRole("button", { name: /Send offer/ }).click();
  await page.getByText("Offer sent to the customer.").first().waitFor();
}

async function acceptOffer(page) {
  await page.reload();
  await nav(page, /My orders/);
}

async function openOrderRow(page, navName, description) {
  await nav(page, navName);
  await main(page).getByText(description).first().click();
}

async function acceptFromOrder(page, description) {
  await acceptOffer(page);
  await main(page).getByText(description).first().click();
  await tab(page, "Offers");
  await main(page).getByRole("button", { name: "Accept offer" }).click();
  await dialog(page).getByRole("button", { name: "Accept offer" }).click();
  await page.getByText("Offer accepted. Payment is now open on this order.").first().waitFor();
}

async function payByVodafone(page) {
  await tab(page, "Payments");
  await main(page).getByRole("button", { name: /Vodafone Cash/ }).first().click();
  const upload = main(page).getByRole("button", { name: /proof/i }).first();
  await upload.waitFor();
  const [chooser] = await Promise.all([page.waitForEvent("filechooser"), upload.click()]);
  await chooser.setFiles({ name: "proof.png", mimeType: "image/png", buffer: PNG });
  await page.getByText("Proof uploaded. Waiting for the provider to confirm.").first().waitFor();
}

const descA = `Toyota A ${run}`;
const descB = `Toyota B ${run}`;
let world, customerPage, providerPage;

await step("this is the right backend", assertRightBackend);
await step("accounts, provider setup and verification through the API", async () => { world = await createWorld(); });
await step("customer and provider open the app", async () => {
  customerPage = await pageFor(world.customer);
  providerPage = await pageFor(world.provider);
  await customerPage.getByRole("button", { name: /My orders/ }).first().waitFor();
  await providerPage.getByRole("button", { name: /Invited orders/ }).first().waitFor();
});
await step("a wrong current password keeps the session", async () => {
  await nav(customerPage, /Profile/);
  await field(customerPage, /^Current password/).fill("not-the-password");
  await field(customerPage, /^New password/).fill("new-password-1");
  await field(customerPage, /^Repeat new password/).fill("new-password-1");
  await customerPage.getByRole("button", { name: "Change password" }).click();
  await customerPage.getByText("The current password is wrong.").waitFor();
  contractFailures.length = 0; // This 401 is the expected answer.
});
await step("the customer creates an order for the provider", async () => { await createOrder(world, customerPage, descA); });
await step("the provider sends an offer and sees it under sent offers", async () => {
  await sendOffer(providerPage, descA);
  await nav(providerPage, /Sent offers/);
  await main(providerPage).getByText("EGP 300.00").first().waitFor();
});
await step("the customer sees it under received offers and accepts it", async () => {
  await nav(customerPage, /Offers received/);
  await main(customerPage).getByText(world.providerName).first().waitFor();
  await acceptFromOrder(customerPage, descA);
});
await step("the customer schedules at a chosen branch", async () => {
  await tab(customerPage, "Appointment");
  await main(customerPage).getByRole("button", { name: /Set appointment|Reschedule/ }).first().click();
  await field(dialog(customerPage), /^Branch/).selectOption({ label: world.branch.name });
  await field(dialog(customerPage), /^Date and time/).fill("2030-03-04T10:00");
  await field(dialog(customerPage), /Note|Reason/).fill("Morning suits me");
  await dialog(customerPage).getByRole("button", { name: /Save appointment|Move appointment/ }).click();
  await dialog(customerPage).waitFor({ state: "detached" });
});
await step("the customer pays and the provider confirms", async () => {
  await payByVodafone(customerPage);
  await providerPage.reload();
  await openOrderRow(providerPage, /Invited orders/, descA);
  await tab(providerPage, "Payments");
  await main(providerPage).getByRole("button", { name: "Confirm money received" }).first().click();
  await dialog(providerPage).getByRole("button", { name: "Yes, the money arrived" }).click();
  await providerPage.getByText("Payment confirmed").first().waitFor();
});
await step("the job runs to completion and the invoice issues", async () => {
  await providerPage.reload();
  await openOrderRow(providerPage, /Invited orders/, descA);
  await main(providerPage).getByRole("button", { name: "Start work" }).click();
  await dialog(providerPage).getByRole("button", { name: "Start work" }).click();
  await main(providerPage).getByRole("button", { name: "Mark as done" }).click();
  await dialog(providerPage).getByRole("button", { name: "Mark as done" }).click();
  await dialog(providerPage).waitFor({ state: "detached" });
  await customerPage.reload();
  await openOrderRow(customerPage, /My orders/, descA);
  await main(customerPage).getByRole("button", { name: "Confirm completion" }).first().click();
  await dialog(customerPage).getByRole("button", { name: "Confirm completion" }).click();
  await main(customerPage).getByRole("button", { name: "Rate the provider" }).first().waitFor();
  await tab(customerPage, "Payments");
  await main(customerPage).getByText(/WD-\d+-\d+/).first().waitFor();
});
await step("the customer rates, deletes and re-rates", async () => {
  const rate = async (stars, comment) => {
    await tab(customerPage, "Overview");
    await main(customerPage).getByRole("button", { name: "Rate the provider" }).first().click();
    await dialog(customerPage).getByRole("button", { name: `${stars} stars` }).click();
    await field(dialog(customerPage), /^Comment/).fill(comment);
    await dialog(customerPage).getByRole("button", { name: "Send rating" }).click();
    await main(customerPage).getByText(comment).waitFor();
  };
  await rate(4, `Good ${run}`);
  await main(customerPage).getByRole("button", { name: "Delete" }).click();
  await dialog(customerPage).getByRole("button", { name: "Delete rating" }).click();
  await main(customerPage).getByRole("button", { name: "Rate the provider" }).first().waitFor();
  await rate(5, `Great ${run}`);
});
await step("a content admin removes the review from the provider's page", async () => {
  const page = await pageFor(world.content);
  await nav(page, /Provider reviews/);
  await main(page).getByText(world.providerName).first().click();
  await main(page).getByText(`Great ${run}`).waitFor();
  await main(page).getByRole("button", { name: "Delete" }).first().click();
  await dialog(page).getByRole("button", { name: "Delete review" }).click();
  await main(page).getByText(`Great ${run}`).waitFor({ state: "detached" });
  await page.context().close();
});
await step("support reads the order's chat without writing", async () => {
  const page = await pageFor(world.support);
  await nav(page, /^Orders/);
  await main(page).getByText(descA).first().click();
  await main(page).getByRole("button", { name: /Open chat/ }).click();
  await page.getByText("Read-only").waitFor();
  await page.context().close();
});
await step("a second order reaches a payment dispute", async () => {
  await createOrder(world, customerPage, descB);
  await providerPage.reload();
  await sendOffer(providerPage, descB);
  await acceptFromOrder(customerPage, descB);
  await payByVodafone(customerPage);
  await tab(customerPage, "Disputes");
  await main(customerPage).getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog(customerPage), /^Type/).selectOption({ label: "Payment" });
  await field(dialog(customerPage), /^Reason/).fill("Transfer not recognised");
  await dialog(customerPage).getByRole("button", { name: "Send to WaDii support" }).click();
  await dialog(customerPage).waitFor({ state: "detached" });
});
await step("finance resolves it and reads the order's money view", async () => {
  const page = await pageFor(world.finance);
  await nav(page, /^Disputes/);
  await main(page).getByText(/Transfer not recognised|Payment dispute/).first().click();
  await main(page).getByRole("button", { name: "Open order" }).waitFor();
  await main(page).getByRole("button", { name: "Resolve", exact: true }).click();
  await field(dialog(page), /^Outcome/).selectOption({ label: "Payment confirmed" });
  await field(dialog(page), /Resolution|Decision|Explain/).fill("The transfer arrived.");
  await dialog(page).getByRole("button", { name: "Resolve" }).click();
  await dialog(page).waitFor({ state: "detached" });
  await main(page).getByRole("button", { name: "Open order" }).click();
  await main(page).getByText("Amount due").waitFor();
  await page.context().close();
});

console.log(`\nUnexpected 4xx/5xx answers during the run: ${contractFailures.length}`);
for (const line of contractFailures) console.log(`  ${line}`);
await browser.close();
await server.close();
assert.equal(failed, false, "A lifecycle step failed");
assert.equal(contractFailures.length, 0, "The backend refused requests the UI made");
