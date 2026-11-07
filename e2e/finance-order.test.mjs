import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { financials, notification, page as pageOf } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { openNav, setup } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const opened = (requests) => requests.filter((r) => r.normalized === "GET /api/v1/orders/{id}").length;

async function financeOrderFromPayment(overrides) {
  const session = await app.open("FINANCE", { overrides });
  await openNav(session.page, /Payments/);
  await session.page.getByText(/Order #10/).first().click();
  await session.page.getByRole("button", { name: /Open order/ }).click();
  return session;
}

test("finance reaches a working read-only order view from a payment", async () => {
  const { page, requests, errors } = await financeOrderFromPayment();
  await page.getByText("Amount due").waitFor();
  await page.getByText("Extra filter needed").waitFor();
  await page.getByText("Nasr City branch").waitFor();
  await page.getByText("WD-20261029-10").waitFor();
  assert.equal(opened(requests), 0);
  for (const action of ["Approve", "Request a charge", "Reschedule"]) assert.equal(await page.getByRole("button", { name: action }).count(), 0, action);
  assert.deepEqual(errors, []);
});

test("a finance dispute notification without ids opens the finance view", async () => {
  const { page, requests } = await app.open("FINANCE", {
    overrides: { "GET /api/v1/notifications": { data: pageOf([notification({ type: "PAYMENT_DISPUTED", title: "Payment disputed" })]) } }
  });
  await openNav(page, /Notifications/);
  await page.getByText("Payment disputed").first().click();
  await page.getByText("Amount due").waitFor();
  assert.equal(opened(requests), 0);
});

test("support keeps the full order screen", async () => {
  const { page, requests } = await app.open("SUPPORT");
  await openNav(page, /Disputes/);
  await page.getByText(/Transfer not recognised|Payment dispute/).first().click();
  await page.getByRole("button", { name: "Open order" }).click();
  await page.getByRole("button", { name: "Timeline" }).waitFor();
  assert.ok(opened(requests) > 0);
});

test("an invoice that doesn't exist yet reads as not issued, not an error", async () => {
  const { page } = await financeOrderFromPayment({ "GET /api/v1/orders/{id}/invoice": { status: 404, body: failure(404, "INVOICE_NOT_FOUND", "Not completed") } });
  await page.getByText("Issued when the order completes.").waitFor();
});

test("an order with no appointment says so", async () => {
  const { page } = await financeOrderFromPayment({ "GET /api/v1/orders/{id}/appointment": { status: 404, body: failure(404, "APPOINTMENT_NOT_FOUND", "None") } });
  await page.getByText("No appointment was set on this order.").waitFor();
});

test("one failing section leaves the others working", async () => {
  const { page } = await financeOrderFromPayment({ "GET /api/v1/orders/{id}/charges": { status: 500, body: failure(500, "INTERNAL_ERROR", "Broken") } });
  await page.getByText("Amount due").waitFor();
  await page.getByRole("button", { name: /Try again|Retry/ }).first().waitFor();
});

test("the customer's charge list comes from its own endpoint", async () => {
  const { page, requests } = await app.open("USER", { overrides: { "GET /api/v1/orders/{id}/financials": { data: { ...financials, charges: [] } } } });
  await openNav(page, /My orders/);
  await page.getByText("Toyota Corolla 2018").first().click();
  await page.getByRole("main").getByRole("button", { name: "Payments" }).click();
  await page.getByText("Extra filter needed").waitFor();
  assert.ok(requests.some((r) => r.normalized === "GET /api/v1/orders/{id}/charges"));
});

test("finance opens a refund and can decide it without touching the order", async () => {
  const { page, requests } = await app.open("FINANCE");
  await openNav(page, /Refunds/);
  await page.getByRole("main").getByText(/Refund #95|Part not used/).first().click();
  await page.getByRole("button", { name: /Open order/ }).waitFor();
  await page.getByRole("button", { name: /Approve/ }).first().waitFor();
  assert.equal(opened(requests), 0);
});
