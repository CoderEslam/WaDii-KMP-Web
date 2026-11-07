// Money flows driven through the UI: payments, charges, refunds, disputes, warranty claims and returns.
import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { charge, claim, dispute, financials, order, page as pageOf, payment, refund, returnRequest, warranty } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { acceptOf, field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const at = "2026-10-29T12:00:00Z";
const IMAGE = { name: "transfer.png", mimeType: "image/png", buffer: Buffer.from("iVBORw0KGgo=", "base64") };

const ok = (data) => ({ data });
const fail = (status, code, message) => ({ status, body: failure(status, code, message) });
const posts = (requests, path) => requests.filter((r) => r.normalized === `POST /api/v1${path}`);
const gets = (requests, path) => requests.filter((r) => r.normalized === `GET /api/v1${path}`);

async function posted(requests, path) {
  await until(() => posts(requests, path).length > 0, `nothing was sent to ${path}`);
  return posts(requests, path).at(-1);
}
const jsonPosted = async (requests, path) => JSON.parse((await posted(requests, path)).body);
const seesText = (page, text) => page.getByText(text).first().waitFor();

/** A multipart text part: the part's name followed by its value. */
const part = (name, value) => new RegExp(`name="?${name}"?[\\s\\S]*?\\r?\\n\\r?\\n${value}\\r?\\n`);

async function pick(page, action, file = IMAGE) {
  const [chooser] = await Promise.all([page.waitForEvent("filechooser"), action()]);
  await chooser.setFiles(file);
}

async function orderTab(role, tab, overrides) {
  const session = await app.open(role, { overrides });
  const { page } = session;
  await openNav(page, role === "PROVIDER" ? /Invited orders/ : /My orders/);
  const main = page.getByRole("main");
  await main.getByText("Toyota Corolla 2018").first().click();
  await main.getByRole("button", { name: tab }).click();
  return { ...session, main, dialog: page.getByRole("dialog") };
}

const paymentsTab = (role, overrides) => orderTab(role, "Payments", overrides);
const withPayments = (payments, more = {}) => ok({ ...financials, payments, ...more });
const financialsOf = (...args) => ({ "GET /api/v1/orders/{id}/financials": withPayments(...args) });

// ── Payments ─────────────────────────────────────────────────────────────────────────────────────────

test("a customer finds their payment in the list and opens it", async () => {
  const { page, requests } = await app.open("USER");
  await openNav(page, /Payments/);
  const main = page.getByRole("main");
  await main.getByText("What you paid or still owe on your orders.").waitFor();
  const row = main.getByText("Order #10 · Vodafone Cash");
  await row.waitFor();
  assert.equal(gets(requests, "/payments/mine")[0].query.get("page"), "0");
  await row.click();
  await main.getByRole("heading", { name: "Payment #80" }).waitFor();
  assert.ok(gets(requests, "/payments/{id}").some((r) => r.path.endsWith("/payments/80")));
});

test("a provider's payment list speaks about money received", async () => {
  const { page } = await app.open("PROVIDER");
  await openNav(page, /Payments/);
  await seesText(page, "Payments customers sent you. Confirm only what arrived in your account.");
  await seesText(page, "Order #10 · Vodafone Cash");
});

test("no payments yet is explained", async () => {
  const { page } = await app.open("USER", { overrides: { "GET /api/v1/payments/mine": ok(pageOf([])) } });
  await openNav(page, /Payments/);
  await seesText(page, "No payments yet");
});

test("a payment list that fails to load can be retried", async () => {
  const { page, live } = await app.open("USER", { overrides: { "GET /api/v1/payments/mine": fail(500, "INTERNAL_ERROR", "Broken") } });
  await openNav(page, /Payments/);
  const main = page.getByRole("main");
  await main.getByText("The server had a problem. Please try again in a moment.").first().waitFor();
  delete live.overrides["GET /api/v1/payments/mine"];
  await main.getByRole("button", { name: /Try again|Retry/ }).first().click();
  await main.getByText("Order #10 · Vodafone Cash").waitFor();
});

test("choosing how to pay sends the method and shows where to send the money", async () => {
  let method = null;
  const { main, page, requests } = await paymentsTab("USER", {
    "GET /api/v1/orders/{id}/financials": () => withPayments([payment({ status: "PENDING", method, proofs: [] })]),
    "POST /api/v1/payments/{id}/method": (req) => { method = JSON.parse(req.postData()).method; return ok(payment({ status: "PENDING", method, proofs: [] })); }
  });
  await main.getByText("Choose a payment method to see how to pay.").waitFor();
  await main.getByRole("button", { name: "InstaPay" }).click();
  assert.deepEqual(await jsonPosted(requests, "/payments/{id}/method"), { method: "INSTAPAY" });
  await seesText(page, "InstaPay selected");
  await main.getByText("Payment #80 · InstaPay").waitFor();
  await main.getByText("InstaPay address").waitFor();
});

test("changing the method after a proof asks first, and Back sends nothing", async () => {
  const { main, dialog, requests } = await paymentsTab("USER");
  await main.getByRole("button", { name: "Cash", exact: true }).click();
  await dialog.getByText("Change the payment method?").waitFor();
  await dialog.getByRole("button", { name: "Back" }).click();
  await dialog.waitFor({ state: "detached" });
  assert.equal(posts(requests, "/payments/{id}/method").length, 0);

  await main.getByRole("button", { name: "Cash", exact: true }).click();
  await dialog.getByRole("button", { name: "Change method" }).click();
  assert.deepEqual(await jsonPosted(requests, "/payments/{id}/method"), { method: "CASH" });
});

test("a method the provider can't take shows why", async () => {
  const { main, page } = await paymentsTab("USER", {
    ...financialsOf([payment({ status: "PENDING", method: null, proofs: [] })]),
    "POST /api/v1/payments/{id}/method": fail(409, "PAYMENT_ACCOUNT_MISSING", "No account")
  });
  await main.getByRole("button", { name: "Vodafone Cash" }).click();
  await seesText(page, "The provider hasn't set up this payment method yet. Pick another one.");
  await main.getByText("Choose a payment method to see how to pay.").waitFor();
});

test("the payment page moves to the new payment when a method change opens one", async () => {
  const { page, requests } = await app.open("USER", { overrides: { "POST /api/v1/payments/{id}/method": ok(payment({ id: 85, method: "INSTAPAY", status: "PENDING", proofs: [] })) } });
  await openNav(page, /Payments/);
  const main = page.getByRole("main");
  await main.getByText("Order #10 · Vodafone Cash").click();
  await main.getByRole("heading", { name: "Payment #80" }).waitFor();
  await main.getByRole("button", { name: "InstaPay" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Change method" }).click();
  await main.getByRole("heading", { name: "Payment #85" }).waitFor();
  await until(() => requests.some((r) => r.method === "GET" && r.path.endsWith("/payments/85")), "the new payment was never read");
});

test("uploading a proof sends the image with what the customer typed", async () => {
  const { main, page, requests } = await paymentsTab("USER", financialsOf([payment({ status: "PENDING", proofs: [] })]));
  await field(main, /^Transaction reference/).fill("TX-777");
  await field(main, /^Sent from number/).fill("01012345678");
  await field(main, /^Note/).fill("Sent at noon");
  await pick(page, () => main.getByRole("button", { name: "Choose screenshot and upload" }).click());
  const { body } = await posted(requests, "/payments/{id}/proofs");
  assert.match(body, part("transactionReference", "TX-777"));
  assert.match(body, part("senderIdentifier", "01012345678"));
  assert.match(body, part("note", "Sent at noon"));
  assert.match(body, /name="?file"?/);
  assert.match(body, /filename="?upload_\d+\.png"?/);
  assert.match(body, /Content-Type: image\/png/i);
  await seesText(page, "Proof uploaded. Waiting for the provider to confirm.");
  await main.getByText("Uploaded", { exact: true }).waitFor();
});

test("proof upload accepts only images and PDF, and leaves out empty optional fields", async () => {
  const { main, page, requests } = await paymentsTab("USER", financialsOf([payment({ status: "PENDING", proofs: [] })]));
  const button = main.getByRole("button", { name: "Choose screenshot and upload" });
  assert.equal(await acceptOf(page, () => button.click()), ".jpg,.jpeg,.png,.webp,.pdf");
  await pick(page, () => button.click());
  const { body } = await posted(requests, "/payments/{id}/proofs");
  assert.doesNotMatch(body, /transactionReference|senderIdentifier|name="?note"?/);
});

test("a refused proof says why and the upload reads as failed", async () => {
  const { main, page } = await paymentsTab("USER", {
    "POST /api/v1/payments/{id}/proofs": fail(422, "PAYMENT_PROOF_LIMIT", "At most 5 proofs per payment")
  });
  await pick(page, () => main.getByRole("button", { name: "Upload another proof" }).click());
  await seesText(page, "At most 5 proofs per payment");
  await main.getByText("Upload failed. Try again.").waitFor();
});

test("a submitted proof is shown from its private file", async () => {
  const { main, requests } = await paymentsTab("USER");
  await main.getByRole("img", { name: "Proof #81" }).waitFor();
  assert.equal(gets(requests, "/payment-proofs/{id}/file")[0].path, "/api/v1/payment-proofs/81/file");
  assert.match(await main.getByRole("img", { name: "Proof #81" }).getAttribute("src"), /^blob:/);
});

test("a proof file that can't be read says so", async () => {
  const { main } = await paymentsTab("USER", { "GET /api/v1/payment-proofs/{id}/file": fail(403, "ACCESS_DENIED", "No") });
  await main.getByText("Can't open this file").waitFor();
});

// ── Additional charges ───────────────────────────────────────────────────────────────────────────────

test("approving a charge tells the customer what they'll owe, then shows it approved", async () => {
  let status = "REQUESTED";
  const { main, dialog, page, requests } = await paymentsTab("USER", {
    "GET /api/v1/orders/{id}/charges": () => ok([{ ...charge, status }]),
    "POST /api/v1/charges/{id}/decision": () => { status = "APPROVED"; return ok({ ...charge, status }); }
  });
  await main.getByText("Extra filter needed").waitFor();
  await main.getByRole("button", { name: "Approve", exact: true }).click();
  await dialog.getByText(/You'll owe .*75.* more/).waitFor();
  await dialog.getByRole("button", { name: "Approve charge" }).click();
  assert.deepEqual(await jsonPosted(requests, "/charges/{id}/decision"), { approve: true });
  await seesText(page, "Charge approved. A payment for it is open.");
  await main.getByText("Approved", { exact: true }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Approve", exact: true }).count(), 0);
});

test("rejecting a charge sends a rejection", async () => {
  const { main, dialog, page, requests } = await paymentsTab("USER");
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByRole("button", { name: "Reject charge" }).click();
  assert.deepEqual(await jsonPosted(requests, "/charges/{id}/decision"), { approve: false });
  await seesText(page, "Charge rejected");
});

test("a charge already decided elsewhere says so and reloads", async () => {
  const { main, dialog, page, requests } = await paymentsTab("USER", { "POST /api/v1/charges/{id}/decision": fail(409, "CHARGE_INVALID_STATE", "Decided") });
  await main.getByRole("button", { name: "Approve", exact: true }).click();
  const before = gets(requests, "/orders/{id}/charges").length;
  await dialog.getByRole("button", { name: "Approve charge" }).click();
  await seesText(page, "That charge was already decided.");
  await until(() => gets(requests, "/orders/{id}/charges").length > before, "the charges were not read again");
});

// ── Refunds ──────────────────────────────────────────────────────────────────────────────────────────

const confirmedPayment = payment({ status: "PROVIDER_CONFIRMED", amountPaid: 300, remainingAmount: 0, confirmedAt: at });

test("a customer requests a refund within what they paid", async () => {
  const { main, dialog, page, requests } = await paymentsTab("USER", financialsOf([confirmedPayment], { refunds: [] }));
  await main.getByRole("button", { name: "Request a refund" }).click();

  await dialog.getByRole("button", { name: "Request refund" }).click();
  await dialog.getByText("Enter an amount above 0.").waitFor();
  await dialog.getByText("Tell the provider why.").waitFor();

  await field(dialog, /^Amount/).fill("500");
  await field(dialog, /^Reason/).fill("Part not used");
  await dialog.getByRole("button", { name: "Request refund" }).click();
  await dialog.getByText("That's more than you paid on this payment.").waitFor();
  assert.equal(posts(requests, "/orders/{id}/refunds").length, 0);

  await field(dialog, /^Amount/).fill("120.5");
  await dialog.getByRole("button", { name: "Request refund" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/refunds"), { paymentId: 80, amount: 120.5, reason: "Part not used" });
  await seesText(page, "Refund requested. The provider reviews it.");
  await dialog.waitFor({ state: "detached" });
});

test("a refund above the server's limit keeps the form open with the server's sentence", async () => {
  const { main, dialog, page } = await paymentsTab("USER", {
    ...financialsOf([confirmedPayment], { refunds: [] }),
    "POST /api/v1/orders/{id}/refunds": fail(422, "REFUND_AMOUNT_INVALID", "At most 80.00 can be refunded")
  });
  await main.getByRole("button", { name: "Request a refund" }).click();
  await field(dialog, /^Amount/).fill("100");
  await field(dialog, /^Reason/).fill("Part not used");
  await dialog.getByRole("button", { name: "Request refund" }).click();
  await seesText(page, "At most 80.00 can be refunded");
  await dialog.getByRole("button", { name: "Request refund" }).waitFor();
});

test("no refund is offered when nothing was confirmed", async () => {
  const { main } = await paymentsTab("USER");
  await main.getByText(/Refund #95/).first().waitFor();
  assert.equal(await main.getByRole("button", { name: "Request a refund" }).count(), 0);
});

test("a customer opens a refund and can only read it", async () => {
  const { main, requests } = await paymentsTab("USER");
  await main.getByRole("button", { name: "Details" }).click();
  await main.getByRole("heading", { name: "Refund #95" }).waitFor();
  await main.getByText("Your refund request was sent. The provider approves or rejects it; then the money is sent back.").waitFor();
  assert.equal(gets(requests, "/refunds/{id}")[0].path, "/api/v1/refunds/95");
  await main.getByRole("button", { name: "Open order #10" }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Approve", exact: true }).count(), 0);
});

test("a refund that can't be loaded shows the reason", async () => {
  const { main } = await (async () => {
    const session = await paymentsTab("USER", { "GET /api/v1/refunds/{id}": fail(404, "REFUND_NOT_FOUND", "Gone") });
    await session.main.getByRole("button", { name: "Details" }).click();
    return session;
  })();
  await main.getByText("That refund doesn't exist.").first().waitFor();
});

test("the provider approves a refund with a note", async () => {
  const { main, dialog, page, requests } = await paymentsTab("PROVIDER");
  await main.getByRole("button", { name: "Approve", exact: true }).click();
  await field(dialog, /^Note to the customer/).fill("Sending today");
  await dialog.getByRole("button", { name: "Approve refund" }).click();
  assert.deepEqual(await jsonPosted(requests, "/refunds/{id}/decision"), { approve: true, note: "Sending today" });
  await seesText(page, "Refund approved. Send the money, then mark it as sent.");
});

test("the provider rejects a refund with no note", async () => {
  const { main, dialog, page, requests } = await paymentsTab("PROVIDER");
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByRole("button", { name: "Reject refund" }).click();
  assert.deepEqual(await jsonPosted(requests, "/refunds/{id}/decision"), { approve: false });
  await seesText(page, "Refund rejected");
});

test("the provider marks an approved refund as sent", async () => {
  let status = "APPROVED";
  const { main, dialog, page, requests } = await paymentsTab("PROVIDER", {
    "GET /api/v1/orders/{id}/financials": () => withPayments([confirmedPayment], { refunds: [{ ...refund, status }] }),
    "POST /api/v1/refunds/{id}/complete": () => { status = "COMPLETED"; return ok({ ...refund, status }); }
  });
  await main.getByRole("button", { name: "Mark as sent" }).click();
  await dialog.getByText(/Only do this after .*100.* has actually been sent/).waitFor();
  await dialog.getByRole("button", { name: "Yes, it was sent" }).click();
  await posted(requests, "/refunds/{id}/complete");
  await seesText(page, "Refund marked as sent");
  await main.getByText("Sent", { exact: true }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Mark as sent" }).count(), 0);
});

test("marking a refund sent can fail and says why", async () => {
  const { main, dialog, page } = await paymentsTab("PROVIDER", {
    ...financialsOf([confirmedPayment], { refunds: [{ ...refund, status: "APPROVED" }] }),
    "POST /api/v1/refunds/{id}/complete": fail(409, "REFUND_INVALID_STATE", "No")
  });
  await main.getByRole("button", { name: "Mark as sent" }).click();
  await dialog.getByRole("button", { name: "Yes, it was sent" }).click();
  await seesText(page, "A refund isn't possible right now.");
  await main.getByRole("button", { name: "Mark as sent" }).waitFor();
});

async function financeRefund(status, overrides = {}) {
  const session = await app.open("FINANCE", {
    overrides: { "GET /api/v1/refunds/{id}": ok({ ...refund, status }), "GET /api/v1/admin/refunds": ok(pageOf([{ ...refund, status }])), ...overrides }
  });
  await openNav(session.page, /Refunds/);
  const main = session.page.getByRole("main");
  await main.getByText(/Refund #95/).first().click();
  await main.getByRole("heading", { name: "Refund #95" }).waitFor();
  return { ...session, main, dialog: session.page.getByRole("dialog") };
}

test("finance rejects a refund from the refund page", async () => {
  const { main, dialog, page, requests } = await financeRefund("REQUESTED");
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await field(dialog, /^Note to the customer/).fill("Outside the window");
  await dialog.getByRole("button", { name: "Reject refund" }).click();
  assert.deepEqual(await jsonPosted(requests, "/refunds/{id}/decision"), { approve: false, note: "Outside the window" });
  await seesText(page, "Refund rejected");
});

test("finance marks a refund sent from the refund page", async () => {
  const { main, dialog, page, requests } = await financeRefund("APPROVED");
  await main.getByRole("button", { name: "Mark as sent" }).click();
  await dialog.getByRole("button", { name: "Yes, it was sent" }).click();
  await posted(requests, "/refunds/{id}/complete");
  await seesText(page, "Refund marked as sent");
});

test("a refund decided by someone else says so on the refund page", async () => {
  const { main, dialog, page } = await financeRefund("REQUESTED", { "POST /api/v1/refunds/{id}/decision": fail(409, "REFUND_INVALID_STATE", "No") });
  await main.getByRole("button", { name: "Approve", exact: true }).click();
  await dialog.getByRole("button", { name: "Approve refund" }).click();
  await seesText(page, "A refund isn't possible right now.");
});

// ── Opening disputes ─────────────────────────────────────────────────────────────────────────────────

const disputesTab = (role, overrides) => orderTab(role, "Disputes", overrides);

test("a customer opens a service dispute from the order", async () => {
  const { main, dialog, page, requests } = await disputesTab("USER", { "GET /api/v1/disputes/mine": ok(pageOf([])) });
  await main.getByText(/^No disputes\./).waitFor();
  await main.getByRole("button", { name: "Open a dispute" }).click();

  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  await dialog.getByText("Say in a few words what went wrong.").waitFor();
  assert.equal(posts(requests, "/orders/{id}/disputes").length, 0);

  await field(dialog, /^Type/).selectOption({ label: "Service quality" });
  await field(dialog, /^Reason/).fill("Noise is still there");
  await field(dialog, /^Description/).fill("It came back after a day");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/disputes"), { type: "SERVICE_DISPUTE", reason: "Noise is still there", description: "It came back after a day" });
  await seesText(page, "Dispute opened. WaDii support will review it.");
  await dialog.waitFor({ state: "detached" });
});

test("the provider can open a dispute too", async () => {
  const { main, dialog, requests } = await disputesTab("PROVIDER");
  await main.getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog, /^Reason/).fill("The customer didn't come");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/disputes"), { type: "ORDER_DISPUTE", reason: "The customer didn't come" });
});

test("a payment dispute names the payment", async () => {
  const { main, dialog, requests } = await disputesTab("USER");
  await until(() => gets(requests, "/orders/{id}/financials").length > 0, "payments were not read");
  await main.getByText(/Transfer not recognised/).first().waitFor();
  await main.getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog, /^Type/).selectOption({ label: "Payment" });
  await field(dialog, /^Payment/).waitFor();
  await field(dialog, /^Reason/).fill("Money left my wallet");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/disputes"), { type: "PAYMENT_DISPUTE", reason: "Money left my wallet", paymentId: 80 });
});

test("with no disputable payment, a payment dispute explains and isn't sent", async () => {
  const { main, dialog, requests } = await disputesTab("USER", financialsOf([payment({ status: "PENDING", proofs: [] })]));
  await until(() => gets(requests, "/orders/{id}/financials").length > 0, "payments were not read");
  await main.getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog, /^Type/).selectOption({ label: "Payment" });
  await dialog.getByText("A payment dispute is possible only on a payment with a submitted proof or one the provider rejected.").waitFor();
  await field(dialog, /^Reason/).fill("Money left my wallet");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  await main.page().waitForTimeout(300);
  assert.equal(posts(requests, "/orders/{id}/disputes").length, 0);
});

test("the payment's own dispute button is preset to that payment", async () => {
  const { main, dialog, page, requests } = await paymentsTab("USER");
  await main.getByRole("button", { name: "Open a payment dispute" }).click();
  await field(dialog, /^Reason/).fill("Provider denies the transfer");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/disputes"), { type: "PAYMENT_DISPUTE", reason: "Provider denies the transfer", paymentId: 80 });
  await seesText(page, "Dispute opened. WaDii support will review it.");
});

test("a second open dispute of a type is refused and the form stays", async () => {
  const { main, dialog, page } = await disputesTab("USER", { "POST /api/v1/orders/{id}/disputes": fail(409, "DISPUTE_ALREADY_OPEN", "Already open") });
  await main.getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog, /^Reason/).fill("Again");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  await seesText(page, "There's already an open dispute of this type on the order.");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).waitFor();
});

test("the order's dispute list leaves out other orders and opens a dispute", async () => {
  const { main } = await disputesTab("USER", {
    "GET /api/v1/disputes/mine": ok(pageOf([dispute(), dispute({ id: 105, orderId: 99, reason: "Another order's problem" })]))
  });
  await main.getByText("Payment dispute · Transfer not recognised").click();
  await main.getByRole("heading", { name: "Dispute #100" }).waitFor();
  assert.equal(await main.getByText("Another order's problem").count(), 0);
});

// ── Evidence and canceling ───────────────────────────────────────────────────────────────────────────

/** Opens one dispute from the list. `state` is read on every fetch, so a POST override can move it on. */
async function disputeScreen(role, state = {}, overrides = {}) {
  const list = role === "USER" || role === "PROVIDER" ? "GET /api/v1/disputes/mine" : "GET /api/v1/admin/disputes";
  const session = await app.open(role, {
    overrides: { [list]: () => ok(pageOf([dispute(state)])), "GET /api/v1/disputes/{id}": () => ok(dispute(state)), ...overrides }
  });
  await openNav(session.page, /Disputes/);
  const main = session.page.getByRole("main");
  await main.getByRole("button", { name: new RegExp(dispute(state).reason) }).first().click();
  await main.getByRole("heading", { name: `Dispute #${dispute(state).id}` }).waitFor();
  return { ...session, main, dialog: session.page.getByRole("dialog") };
}

async function evidenceDialog(role, state, overrides) {
  const session = await disputeScreen(role, state, overrides);
  await session.main.getByRole("button", { name: "Add evidence" }).click();
  return session;
}

test("a written statement needs text, then is sent as evidence", async () => {
  const { dialog, page, requests } = await evidenceDialog("USER");
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  await dialog.getByText("Add a file, a reference or a note.").waitFor();
  assert.equal(posts(requests, "/disputes/{id}/evidence").length, 0);

  await field(dialog, /^Note/).fill("I sent it at noon");
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  const { body } = await posted(requests, "/disputes/{id}/evidence");
  assert.match(body, part("kind", "TEXT"));
  assert.match(body, part("note", "I sent it at noon"));
  assert.doesNotMatch(body, /name="?file"?/);
  await seesText(page, "Evidence added");
  await dialog.waitFor({ state: "detached" });
});

test("an image goes up with the evidence, only once it is added", async () => {
  const { dialog, page, requests } = await evidenceDialog("USER");
  await field(dialog, /^Kind/).selectOption({ label: "Image" });
  await pick(page, () => dialog.getByRole("button", { name: "Choose file" }).click());
  await dialog.getByText(/^Selected: transfer\.png/).waitFor();
  assert.equal(posts(requests, "/disputes/{id}/evidence").length, 0);
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  const { body } = await posted(requests, "/disputes/{id}/evidence");
  assert.match(body, part("kind", "IMAGE"));
  assert.match(body, /filename="?upload_\d+\.png"?/);
  await seesText(page, "Evidence added");
});

test("a payment proof can be referenced as evidence", async () => {
  const { dialog, requests } = await evidenceDialog("USER");
  await field(dialog, /^Kind/).selectOption({ label: "Payment proof" });
  await field(dialog, /^Payment proof/).waitFor();
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  const { body } = await posted(requests, "/disputes/{id}/evidence");
  assert.match(body, part("kind", "PAYMENT_PROOF"));
  assert.match(body, part("paymentProofId", "81"));
});

test("refused evidence keeps the form open and says why", async () => {
  const { dialog, page } = await evidenceDialog("USER", {}, { "POST /api/v1/disputes/{id}/evidence": fail(422, "FILE_TYPE_NOT_ALLOWED", "No") });
  await field(dialog, /^Note/).fill("Statement");
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  await seesText(page, "That file type isn't allowed here.");
  await dialog.getByRole("button", { name: "Add evidence" }).waitFor();
});

test("evidence files are shown from their private file, with referenced proofs", async () => {
  const evidence = [
    { id: 102, kind: "IMAGE", hasFile: true, contentType: "image/png", submittedBy: 1, createdAt: at },
    { id: 104, kind: "PAYMENT_PROOF", paymentProofId: 81, submittedBy: 1, createdAt: at },
    { id: 106, kind: "TEXT", note: "Sent at noon", submittedBy: 2, createdAt: at }
  ];
  const { main, requests } = await disputeScreen("USER", { evidence });
  await main.getByRole("img", { name: "Evidence #102" }).waitFor();
  await main.getByRole("img", { name: "Payment proof #81" }).waitFor();
  await main.getByText("Sent at noon").waitFor();
  assert.equal(gets(requests, "/dispute-evidence/{id}/file")[0].path, "/api/v1/dispute-evidence/102/file");
  assert.ok(gets(requests, "/payment-proofs/{id}/file").some((r) => r.path.endsWith("/payment-proofs/81/file")));
});

test("whoever opened a dispute can cancel it", async () => {
  const state = {};
  const { main, dialog, page, requests } = await disputeScreen("USER", state, {
    "POST /api/v1/disputes/{id}/cancel": () => { state.status = "CANCELED"; return ok(dispute(state)); }
  });
  await main.getByRole("button", { name: "Cancel dispute" }).click();
  await dialog.getByText("Support stops reviewing it and the payment goes back to its previous status.").waitFor();
  await dialog.getByRole("button", { name: "Cancel dispute" }).click();
  await posted(requests, "/disputes/{id}/cancel");
  await seesText(page, "Dispute canceled");
  await main.getByText("Canceled", { exact: true }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Cancel dispute" }).count(), 0);
  assert.equal(await main.getByRole("button", { name: "Add evidence" }).count(), 0);
});

test("a dispute that moved on can't be canceled, and says so", async () => {
  const { main, dialog, page } = await disputeScreen("USER", {}, { "POST /api/v1/disputes/{id}/cancel": fail(409, "DISPUTE_INVALID_STATE", "No") });
  await main.getByRole("button", { name: "Cancel dispute" }).click();
  await dialog.getByRole("button", { name: "Cancel dispute" }).click();
  await seesText(page, "This dispute can't change right now.");
});

test("the other party isn't offered canceling", async () => {
  const { main } = await disputeScreen("USER", { openedBy: 2 });
  await main.getByRole("button", { name: "Add evidence" }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Cancel dispute" }).count(), 0);
});

// ── Handling disputes ────────────────────────────────────────────────────────────────────────────────

const serviceDispute = { type: "SERVICE_DISPUTE", paymentId: null, reason: "Noise is still there" };

test("finance moves a payment dispute along with a note", async () => {
  const state = {};
  const { main, dialog, page, requests } = await disputeScreen("FINANCE", state, {
    "POST /api/v1/admin/disputes/{id}/status": (req) => { state.status = JSON.parse(req.postData()).status; return ok(dispute(state)); }
  });
  await main.getByRole("button", { name: "Change status" }).click();
  await field(dialog, /^Status/).selectOption({ label: "Waiting for the customer" });
  await field(dialog, /^Note to both parties/).fill("Please send the receipt");
  await dialog.getByRole("button", { name: "Save" }).click();
  assert.deepEqual(await jsonPosted(requests, "/admin/disputes/{id}/status"), { status: "WAITING_CUSTOMER", note: "Please send the receipt" });
  await seesText(page, "Dispute updated");
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Waiting for the customer", { exact: true }).waitFor();
});

test("finance resolves with a refund, and the decision shows", async () => {
  const state = {};
  const { main, dialog, page, requests } = await disputeScreen("FINANCE", state, {
    "POST /api/v1/admin/disputes/{id}/resolve": (req) => {
      const b = JSON.parse(req.postData());
      Object.assign(state, { status: "RESOLVED", resolutionOutcome: b.outcome, resolution: b.resolution });
      return ok(dispute(state));
    }
  });
  await main.getByRole("button", { name: "Resolve", exact: true }).click();
  await field(dialog, /^Outcome/).selectOption({ label: "Refund the customer" });
  await dialog.getByRole("button", { name: "Resolve" }).click();
  await dialog.getByText("Explain the decision to both parties.").waitFor();
  await dialog.getByText("Enter the refund amount.").waitFor();
  assert.equal(posts(requests, "/admin/disputes/{id}/resolve").length, 0);

  await field(dialog, /^Refund amount/).fill("120");
  await field(dialog, /^Resolution/).fill("The transfer was short");
  await dialog.getByRole("button", { name: "Resolve" }).click();
  assert.deepEqual(await jsonPosted(requests, "/admin/disputes/{id}/resolve"), { outcome: "REFUND_CUSTOMER", resolution: "The transfer was short", refundAmount: 120 });
  await seesText(page, "Dispute resolved");
  await main.getByText("The transfer was short").waitFor();
  await main.getByText("Refund the customer").waitFor();
  assert.equal(await main.getByRole("button", { name: "Change status" }).count(), 0);
});

test("finance confirms a disputed payment", async () => {
  const { main, dialog, requests } = await disputeScreen("FINANCE");
  await main.getByRole("button", { name: "Resolve", exact: true }).click();
  await dialog.getByText("The disputed payment becomes confirmed as if the provider confirmed it. Only choose this if the transfer is proven.").waitFor();
  await field(dialog, /^Resolution/).fill("Transfer proven");
  await dialog.getByRole("button", { name: "Resolve" }).click();
  assert.deepEqual(await jsonPosted(requests, "/admin/disputes/{id}/resolve"), { outcome: "PAYMENT_CONFIRMED", resolution: "Transfer proven" });
});

test("resolving can be refused, and the form stays with the reason", async () => {
  const { main, dialog, page } = await disputeScreen("FINANCE", {}, { "POST /api/v1/admin/disputes/{id}/resolve": fail(409, "DISPUTE_INVALID_STATE", "No") });
  await main.getByRole("button", { name: "Resolve", exact: true }).click();
  await field(dialog, /^Resolution/).fill("Transfer proven");
  await dialog.getByRole("button", { name: "Resolve" }).click();
  await seesText(page, "This dispute can't change right now.");
  await dialog.getByRole("button", { name: "Resolve" }).waitFor();
});

test("finance rejects a dispute, sending the resolution as a query parameter", async () => {
  const { main, dialog, page, requests } = await disputeScreen("FINANCE");
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByText("The claim is dismissed and the disputed payment goes back to rejected.").waitFor();
  await dialog.getByRole("button", { name: "Reject dispute" }).click();
  await dialog.getByText("Please write a short reason.").waitFor();
  assert.equal(posts(requests, "/admin/disputes/{id}/reject").length, 0);

  await field(dialog, /^Resolution/).fill("No transfer was made");
  await dialog.getByRole("button", { name: "Reject dispute" }).click();
  const sent = await posted(requests, "/admin/disputes/{id}/reject");
  assert.equal(sent.query.get("resolution"), "No transfer was made");
  await seesText(page, "Dispute rejected");
});

test("support resolves a service dispute without money outcomes", async () => {
  const { main, dialog, page, requests } = await disputeScreen("SUPPORT", serviceDispute);
  await main.getByRole("button", { name: "Resolve", exact: true }).click();
  await dialog.getByText("Payment and refund outcomes need a finance admin.").waitFor();
  const outcome = field(dialog, /^Outcome/);
  assert.deepEqual(await outcome.locator("option").allInnerTexts(), ["In favour of the provider", "In favour of the customer, no refund", "No action"]);
  await outcome.selectOption({ label: "In favour of the customer, no refund" });
  await field(dialog, /^Resolution/).fill("Provider will redo the work");
  await dialog.getByRole("button", { name: "Resolve" }).click();
  assert.deepEqual(await jsonPosted(requests, "/admin/disputes/{id}/resolve"), { outcome: "IN_FAVOUR_OF_CUSTOMER", resolution: "Provider will redo the work" });
  await seesText(page, "Dispute resolved");
});

test("support changes the status of a service dispute and rejects it", async () => {
  const { main, dialog, page, requests } = await disputeScreen("SUPPORT", serviceDispute);
  await main.getByRole("button", { name: "Change status" }).click();
  await dialog.getByRole("button", { name: "Save" }).click();
  assert.deepEqual(await jsonPosted(requests, "/admin/disputes/{id}/status"), { status: "UNDER_REVIEW" });
  await dialog.waitFor({ state: "detached" });

  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByText("The claim is dismissed with no action.").waitFor();
  await field(dialog, /^Resolution/).fill("Nothing to act on");
  await dialog.getByRole("button", { name: "Reject dispute" }).click();
  assert.equal((await posted(requests, "/admin/disputes/{id}/reject")).query.get("resolution"), "Nothing to act on");
  await seesText(page, "Dispute rejected");
});

test("a payment dispute is read-only for support and a service dispute for finance", async () => {
  const support = await disputeScreen("SUPPORT");
  await support.main.getByText("The WaDii finance team handles this dispute.").waitFor();
  assert.equal(await support.main.getByText("Handle this dispute").count(), 0);

  const finance = await disputeScreen("FINANCE", serviceDispute);
  await finance.main.getByText("WaDii support handles this dispute.").waitFor();
  assert.equal(await finance.main.getByText("Handle this dispute").count(), 0);
});

// ── Warranty ─────────────────────────────────────────────────────────────────────────────────────────

const validWarranty = { ...warranty, validToday: true, terms: "Twelve months on parts" };
const completed = (relation) => ({ "GET /api/v1/orders/{id}": ok(order(relation, { status: "COMPLETED", completedAt: at })) });

function aftercare(role, { claims = [], returns = [], warranty: w = ok(validWarranty), overrides = {} } = {}) {
  return orderTab(role, "Warranty & returns", {
    ...completed(role === "PROVIDER" ? "ACCEPTED_PROVIDER" : "CUSTOMER"),
    "GET /api/v1/orders/{id}/warranty": w,
    "GET /api/v1/orders/{id}/warranty/claims": typeof claims === "function" ? claims : ok(claims),
    "GET /api/v1/orders/{id}/returns": typeof returns === "function" ? returns : ok(returns),
    ...overrides
  });
}

const submittedClaim = { ...claim, status: "SUBMITTED" };

test("the warranty tab appears only on a completed order", async () => {
  const { page } = await orderTab("USER", "Payments");
  await page.getByRole("main").getByText("Amount due").waitFor();
  assert.equal(await page.getByRole("main").getByRole("button", { name: "Warranty & returns" }).count(), 0);
});

test("a customer reads the warranty and files a claim, which then lists", async () => {
  const filed = [];
  const { main, dialog, page, requests } = await aftercare("USER", {
    claims: () => ok(filed),
    overrides: { "POST /api/v1/orders/{id}/warranty/claims": (req) => { filed.push({ ...submittedClaim, description: JSON.parse(req.postData()).description }); return ok(filed[0]); } }
  });
  await main.getByText("Twelve months on parts").waitFor();
  assert.ok(gets(requests, "/orders/{id}/warranty").length > 0);
  await until(() => gets(requests, "/orders/{id}/warranty/claims").length > 0, "claims were not read");

  await main.getByRole("button", { name: "File a claim" }).click();
  await dialog.getByRole("button", { name: "Send claim" }).click();
  await dialog.getByText("Please describe it.").waitFor();
  await field(dialog, /^What's wrong/).fill("Noise came back");
  await dialog.getByRole("button", { name: "Send claim" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/warranty/claims"), { description: "Noise came back" });
  await seesText(page, "Warranty claim sent to the provider");
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Noise came back").waitFor();
  await main.getByText("Waiting for the provider").waitFor();
});

test("a refused claim keeps the form with the reason", async () => {
  const { main, dialog, page } = await aftercare("USER", { overrides: { "POST /api/v1/orders/{id}/warranty/claims": fail(422, "WARRANTY_EXPIRED", "Expired") } });
  await main.getByRole("button", { name: "File a claim" }).click();
  await field(dialog, /^What's wrong/).fill("Noise came back");
  await dialog.getByRole("button", { name: "Send claim" }).click();
  await seesText(page, "The warranty has expired.");
  await dialog.getByRole("button", { name: "Send claim" }).waitFor();
});

test("an expired warranty takes no claims", async () => {
  const { main } = await aftercare("USER", { warranty: ok({ ...warranty, status: "EXPIRED", validToday: false }) });
  await main.getByText("Claims can't be filed any more on this warranty.").waitFor();
  assert.equal(await main.getByRole("button", { name: "File a claim" }).count(), 0);
});

test("an order with no warranty says so rather than erroring", async () => {
  const { main } = await aftercare("USER", { warranty: fail(404, "WARRANTY_NOT_FOUND", "None") });
  await main.getByText("This order has no warranty: the provider's warranty policy didn't include one.").waitFor();
  assert.equal(await main.getByRole("button", { name: "File a claim" }).count(), 0);
});

test("the provider accepts a claim with a response", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { claims: [submittedClaim] });
  await main.getByRole("button", { name: "Accept", exact: true }).click();
  await field(dialog, /^Response to the customer/).fill("Bring it Sunday");
  await dialog.getByRole("button", { name: "Accept claim" }).click();
  assert.deepEqual(await jsonPosted(requests, "/warranty-claims/{id}/decision"), { accept: true, response: "Bring it Sunday" });
  await seesText(page, "Claim accepted");
});

test("rejecting a claim needs a response", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { claims: [submittedClaim] });
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByRole("button", { name: "Reject claim" }).click();
  await dialog.getByText("Please write a short reason.").waitFor();
  assert.equal(posts(requests, "/warranty-claims/{id}/decision").length, 0);
  await field(dialog, /^Response to the customer/).fill("Not covered");
  await dialog.getByRole("button", { name: "Reject claim" }).click();
  assert.deepEqual(await jsonPosted(requests, "/warranty-claims/{id}/decision"), { accept: false, response: "Not covered" });
  await seesText(page, "Claim rejected");
});

test("a claim decided elsewhere says so", async () => {
  const { main, dialog, page } = await aftercare("PROVIDER", { claims: [submittedClaim], overrides: { "POST /api/v1/warranty-claims/{id}/decision": fail(409, "WARRANTY_CLAIM_INVALID_STATE", "No") } });
  await main.getByRole("button", { name: "Accept", exact: true }).click();
  await dialog.getByRole("button", { name: "Accept claim" }).click();
  await seesText(page, "This claim can't change right now.");
});

test("the provider marks an accepted claim resolved", async () => {
  let status = "ACCEPTED";
  const { main, dialog, page, requests } = await aftercare("PROVIDER", {
    claims: () => ok([{ ...claim, status }]),
    overrides: { "POST /api/v1/warranty-claims/{id}/resolve": () => { status = "RESOLVED"; return ok({ ...claim, status }); } }
  });
  await main.getByRole("button", { name: "Mark as resolved" }).click();
  await dialog.getByRole("button", { name: "Mark resolved" }).click();
  await posted(requests, "/warranty-claims/{id}/resolve");
  await seesText(page, "Claim marked as resolved");
  await main.getByText("Resolved", { exact: true }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Mark as resolved" }).count(), 0);
});

test("a customer escalates a rejected claim and follows it to the dispute", async () => {
  let current = { ...claim, status: "REJECTED", providerResponse: "Not covered" };
  const { main, dialog, page, requests } = await aftercare("USER", {
    claims: () => ok([current]),
    overrides: { "POST /api/v1/warranty-claims/{id}/escalate": () => { current = { ...current, status: "ESCALATED", disputeId: 100 }; return ok(current); } }
  });
  await main.getByText("Provider: Not covered").waitFor();
  await main.getByRole("button", { name: "Escalate to a dispute" }).click();
  await dialog.getByRole("button", { name: "Escalate" }).click();
  await posted(requests, "/warranty-claims/{id}/escalate");
  await seesText(page, "Claim escalated. WaDii support opened a warranty dispute.");
  await main.getByRole("button", { name: "Open dispute #100" }).click();
  await main.getByRole("heading", { name: "Dispute #100" }).waitFor();
});

test("escalating can be refused and says why", async () => {
  const { main, dialog, page } = await aftercare("USER", { claims: [submittedClaim], overrides: { "POST /api/v1/warranty-claims/{id}/escalate": fail(409, "DISPUTE_ALREADY_OPEN", "Open") } });
  await main.getByRole("button", { name: "Escalate to a dispute" }).click();
  await dialog.getByRole("button", { name: "Escalate" }).click();
  await seesText(page, "There's already an open dispute of this type on the order.");
});

// ── Returns ──────────────────────────────────────────────────────────────────────────────────────────

test("a customer requests a return, which then lists", async () => {
  const requested = [];
  const { main, dialog, page, requests } = await aftercare("USER", {
    returns: () => ok(requested),
    overrides: { "POST /api/v1/orders/{id}/returns": (req) => { requested.push({ ...returnRequest, description: JSON.parse(req.postData()).description }); return ok(requested[0]); } }
  });
  await main.getByText(/^Need to send parts back\?/).waitFor();
  assert.ok(gets(requests, "/orders/{id}/returns").length > 0);
  await main.getByRole("button", { name: "Request a return" }).click();
  await field(dialog, /^Items and reason/).fill("Wrong brake pads");
  await dialog.getByRole("button", { name: "Request return" }).click();
  assert.deepEqual(await jsonPosted(requests, "/orders/{id}/returns"), { description: "Wrong brake pads" });
  await seesText(page, "Return requested. The provider reviews it.");
  await main.getByText("Wrong brake pads").waitFor();
});

test("a return after the window is refused and says so", async () => {
  const { main, dialog, page } = await aftercare("USER", { overrides: { "POST /api/v1/orders/{id}/returns": fail(422, "RETURN_WINDOW_CLOSED", "Closed") } });
  await main.getByRole("button", { name: "Request a return" }).click();
  await field(dialog, /^Items and reason/).fill("Wrong brake pads");
  await dialog.getByRole("button", { name: "Request return" }).click();
  await seesText(page, "The return window has closed.");
  await dialog.getByRole("button", { name: "Request return" }).waitFor();
});

test("the provider approves a return with a note", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { returns: [returnRequest] });
  await main.getByRole("button", { name: "Approve", exact: true }).click();
  await field(dialog, /^Note to the customer/).fill("Send them to Maadi");
  await dialog.getByRole("button", { name: "Approve return" }).click();
  assert.deepEqual(await jsonPosted(requests, "/returns/{id}/decision"), { approve: true, note: "Send them to Maadi" });
  await seesText(page, "Return approved");
});

test("the provider rejects a return with no note", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { returns: [returnRequest] });
  await main.getByRole("button", { name: "Reject", exact: true }).click();
  await dialog.getByRole("button", { name: "Reject return" }).click();
  assert.deepEqual(await jsonPosted(requests, "/returns/{id}/decision"), { approve: false });
  await seesText(page, "Return rejected");
});

test("items received with no refund sends no amount", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { returns: [{ ...returnRequest, status: "APPROVED" }] });
  await main.getByRole("button", { name: "Items received" }).click();
  await dialog.getByRole("button", { name: "Confirm received" }).click();
  assert.deepEqual(await jsonPosted(requests, "/returns/{id}/received"), {});
  await seesText(page, "Return received");
});

test("items received with a refund needs and sends the amount", async () => {
  const { main, dialog, page, requests } = await aftercare("PROVIDER", { returns: [{ ...returnRequest, status: "APPROVED" }] });
  await main.getByRole("button", { name: "Items received" }).click();
  await dialog.getByText("Refund money for this return").click();
  await dialog.getByRole("button", { name: "Confirm received" }).click();
  await dialog.getByText("Enter an amount above 0.").waitFor();
  assert.equal(posts(requests, "/returns/{id}/received").length, 0);
  await field(dialog, /^Refund amount/).fill("40");
  await dialog.getByRole("button", { name: "Confirm received" }).click();
  assert.deepEqual(await jsonPosted(requests, "/returns/{id}/received"), { refundAmount: 40 });
  await seesText(page, "Return received. The refund was created.");
});

test("a return that moved on can't be received, and says so", async () => {
  const { main, dialog, page } = await aftercare("PROVIDER", { returns: [{ ...returnRequest, status: "APPROVED" }], overrides: { "POST /api/v1/returns/{id}/received": fail(409, "RETURN_INVALID_STATE", "No") } });
  await main.getByRole("button", { name: "Items received" }).click();
  await dialog.getByRole("button", { name: "Confirm received" }).click();
  await seesText(page, "This return can't change right now.");
  await dialog.getByRole("button", { name: "Confirm received" }).waitFor();
});

test("the provider closes a received return, and it reads as closed", async () => {
  let status = "RECEIVED";
  const { main, dialog, page, requests } = await aftercare("PROVIDER", {
    returns: () => ok([{ ...returnRequest, status }]),
    overrides: { "POST /api/v1/returns/{id}/close": () => { status = "CLOSED"; return ok({ ...returnRequest, status }); } }
  });
  await main.getByRole("button", { name: "Close", exact: true }).click();
  await dialog.getByRole("button", { name: "Close return" }).click();
  await posted(requests, "/returns/{id}/close");
  await seesText(page, "Return closed");
  await main.getByText("Closed", { exact: true }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Close", exact: true }).count(), 0);
});

test("a return's refund link opens the refund", async () => {
  const { main, requests } = await aftercare("USER", { returns: [{ ...returnRequest, status: "RECEIVED", refundId: 95 }] });
  await main.getByRole("button", { name: "Refund #95" }).click();
  await main.getByRole("heading", { name: "Refund #95" }).waitFor();
  assert.equal(gets(requests, "/refunds/{id}")[0].path, "/api/v1/refunds/95");
});

test("a payment dispute opened before the payments load still names the payment", async () => {
  let release;
  const held = new Promise((resolve) => { release = resolve; });
  const { main, dialog, requests } = await disputesTab("USER", {
    "GET /api/v1/orders/{id}/financials": async () => { await held; return { data: { ...financials, payments: [payment()] } }; }
  });
  await main.getByRole("button", { name: "Open a dispute" }).click();
  await field(dialog, /^Type/).selectOption({ label: "Payment" });
  release();
  await field(dialog, /^Payment/).waitFor();
  await field(dialog, /^Reason/).fill("Money left my wallet");
  await dialog.getByRole("button", { name: "Send to WaDii support" }).click();
  await dialog.waitFor({ state: "detached" });
  assert.equal((await jsonPosted(requests, "/orders/{id}/disputes")).paymentId, 80);
});
