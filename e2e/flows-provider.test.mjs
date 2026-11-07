// The provider's workspace and order flows, driven through the UI with the API mocked.
import assert from "node:assert/strict";
import { after, afterEach, test } from "node:test";
import { fileURLToPath } from "node:url";
import { branch, charge, document as documentFixture, financials, offer, order, page as pageOf, payment, paymentAccount, policies, policy, promo, providerOwn } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

let current;
const open = async (overrides = {}) => {
  current = await app.open("PROVIDER", { overrides });
  return { ...current, main: current.page.getByRole("main"), dialog: current.page.getByRole("dialog") };
};
// Every flow must stay inside the mocked API and leave no uncaught browser error.
afterEach(() => {
  assert.deepEqual(current.unknown, []);
  assert.deepEqual(current.errors, []);
});

const refused = (status, code, message, details) => ({ status, body: failure(status, code, message, details) });
const matching = (requests, name) => requests.filter((r) => r.normalized === name);
async function sent(requests, name) {
  await until(() => matching(requests, name).length > 0, `${name} was never sent`);
  return matching(requests, name).at(-1);
}
const none = (requests, name) => assert.equal(matching(requests, name).length, 0, `${name} should not have been sent`);
const bodyOf = (request) => JSON.parse(request.body);

/** The innermost block holding both the text and the button: for branch rows and cards that have no role of their own. */
const blockOf = (main, text, button) => main.locator("div").filter({ hasText: text }).filter({ has: main.page().getByRole("button", { name: button }) }).last();
const headedBlock = (main, heading, button) => main.locator("div").filter({ has: main.page().getByRole("heading", { name: heading }) }).filter({ has: main.page().getByRole("button", { name: button }) }).last();

async function business(tab, overrides) {
  const session = await open(overrides);
  await openNav(session.page, /^Business profile/);
  await session.main.getByRole("button", { name: tab, exact: true }).click();
  return session;
}

// ── Availability ──────────────────────────────────────────────────────────────────────────────────

test("a provider pauses new orders from the overview", async () => {
  const { page, requests } = await open({
    "PUT /api/v1/providers/me/availability": (req) => ({ data: { ...providerOwn, acceptingOrders: JSON.parse(req.postData()).acceptingOrders } })
  });
  await openNav(page, /^Overview/);
  const toggle = page.locator("#accepting-orders");
  await toggle.waitFor({ state: "attached" });
  assert.equal(await toggle.isChecked(), true);
  await page.getByText("Accepting new orders").click();
  await page.getByText("New orders are paused.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "PUT /api/v1/providers/me/availability")), { acceptingOrders: false });
  assert.equal(await toggle.isChecked(), false);
});

test("if pausing fails the provider is told and stays available", async () => {
  const { page } = await open({ "PUT /api/v1/providers/me/availability": refused(422, "VALIDATION_FAILED", "Finish your open jobs first") });
  await openNav(page, /^Overview/);
  const toggle = page.locator("#accepting-orders");
  await toggle.waitFor({ state: "attached" });
  await page.getByText("Accepting new orders").click();
  await page.getByText("Finish your open jobs first").waitFor();
  assert.equal(await toggle.isChecked(), true);
});

// ── Business profile ──────────────────────────────────────────────────────────────────────────────

test("a provider edits the business name, description and radius", async () => {
  const { page, main, requests } = await business("Profile");
  await field(main, /^Business name/).fill("  Faster Garage ");
  await field(main, /^Description/).fill("Brakes, oil and tyres");
  await field(main, /^Service radius/).fill("75");
  await main.getByRole("button", { name: "Save profile" }).click();
  await page.getByText("Profile saved.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "PATCH /api/v1/providers/me")), { name: "Faster Garage", description: "Brakes, oil and tyres", serviceRadiusKm: 75 });
});

test("an out-of-range radius or blank name can't be saved", async () => {
  const { main, requests } = await business("Profile");
  const save = main.getByRole("button", { name: "Save profile" });
  await field(main, /^Service radius/).fill("900");
  await main.getByText("Between 1 and 500 km.").waitFor();
  assert.equal(await save.isDisabled(), true);
  await field(main, /^Service radius/).fill("50");
  await field(main, /^Business name/).fill("   ");
  await main.getByText("Your business needs a name.").waitFor();
  assert.equal(await save.isDisabled(), true);
  none(requests, "PATCH /api/v1/providers/me");
});

test("a refused profile shows the server's field errors in the form", async () => {
  const { main } = await business("Profile", {
    "PATCH /api/v1/providers/me": refused(422, "VALIDATION_FAILED", "Some fields are wrong", { name: "That name is taken" })
  });
  await field(main, /^Business name/).fill("Taken name");
  await main.getByRole("button", { name: "Save profile" }).click();
  await main.getByText(/name: That name is taken/).waitFor();
  assert.equal(await field(main, /^Business name/).inputValue(), "Taken name");
});

test("a provider adds a service to the ones offered", async () => {
  const { page, main, requests } = await business("Services");
  await main.getByText("1 selected").waitFor();
  assert.equal(await main.getByRole("button", { name: "Oil change" }).getAttribute("aria-pressed"), "true");
  await main.getByRole("button", { name: "Brakes" }).click();
  await main.getByText("2 selected").waitFor();
  await main.getByRole("button", { name: "Save services" }).click();
  await page.getByText("Services saved.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "PUT /api/v1/providers/me/services")).serviceIds.toSorted(), [1, 2]);
});

test("a service the catalog retired is flagged and dropped on save", async () => {
  const { page, main, requests } = await business("Services", {
    "GET /api/v1/providers/me": { data: { ...providerOwn, services: [{ id: 1, name: "Oil change" }, { id: 3, name: "Retired service" }] } }
  });
  await main.getByText(/No longer offered on WaDii and removed when you save: Retired service\./).waitFor();
  await main.getByRole("button", { name: "Save services" }).click();
  await page.getByText("Services saved.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "PUT /api/v1/providers/me/services")), { serviceIds: [1] });
});

test("a refused service list keeps the choice and shows why", async () => {
  const { main } = await business("Services", { "PUT /api/v1/providers/me/services": refused(409, "CONFLICT", "You have open orders for that service") });
  await main.getByRole("button", { name: "Oil change" }).click();
  await main.getByText("0 selected").waitFor();
  await main.getByRole("button", { name: "Save services" }).click();
  await main.getByText("You have open orders for that service").first().waitFor();
  await main.getByText("0 selected").waitFor();
});

test("a provider replaces the public links", async () => {
  const { page, main, requests } = await business("Links");
  const inputs = main.getByPlaceholder("https://");
  assert.equal(await inputs.first().inputValue(), "https://example.com/fast");
  await main.getByRole("button", { name: "Add link" }).click();
  await inputs.nth(1).fill("https://facebook.com/fastgarage");
  await main.getByRole("button", { name: "Remove link" }).first().click();
  await main.getByRole("button", { name: "Add link" }).click();
  await main.getByRole("button", { name: "Save links" }).click();
  await page.getByText("Links saved.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "PUT /api/v1/providers/me/links")), { links: ["https://facebook.com/fastgarage"] });
});

test("a link without a web scheme can't be saved", async () => {
  const { main, requests } = await business("Links");
  await main.getByPlaceholder("https://").first().fill("ftp://example.com");
  await main.getByText("Start with https:// or http://").waitFor();
  assert.equal(await main.getByRole("button", { name: "Save links" }).isDisabled(), true);
  none(requests, "PUT /api/v1/providers/me/links");
});

// ── Branches ──────────────────────────────────────────────────────────────────────────────────────

test("a provider adds a branch and sees it listed", async () => {
  let saved = false;
  const { page, main, dialog, requests } = await business("Branches", {
    "GET /api/v1/providers/me": () => ({ data: { ...providerOwn, branches: [...providerOwn.branches, ...(saved ? [branch(7, "Heliopolis branch")] : [])] } }),
    "POST /api/v1/providers/me/branches": () => { saved = true; return { data: branch(7, "Heliopolis branch") }; }
  });
  await main.getByRole("button", { name: "Add branch" }).click();
  await field(dialog, /^Name/).fill(" Heliopolis branch ");
  await field(dialog, /^Address/).fill("Merghany St");
  await field(dialog, /^Phone/).fill("+20233333333");
  await field(dialog, /^Latitude/).fill("30.09");
  await field(dialog, /^Longitude/).fill("31.32");
  await dialog.locator("#day-5").uncheck();
  await dialog.getByRole("button", { name: "Add branch" }).click();
  await page.getByText("Branch added.").waitFor();
  const body = bodyOf(await sent(requests, "POST /api/v1/providers/me/branches"));
  assert.equal(body.name, "Heliopolis branch");
  assert.equal(body.address, "Merghany St");
  assert.equal(body.phone, "+20233333333");
  assert.equal(body.latitude, 30.09);
  assert.equal(body.longitude, 31.32);
  assert.equal("active" in body, false);
  assert.deepEqual(body.workingHours.map((h) => h.dayOfWeek), [1, 2, 3, 4, 5]);
  assert.deepEqual([body.workingHours[0].opensAt, body.workingHours[0].closesAt], ["09:00", "18:00"]);
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Heliopolis branch").waitFor();
});

test("the branch form refuses half a location and backwards hours", async () => {
  const { main, dialog, requests } = await business("Branches");
  await main.getByRole("button", { name: "Add branch" }).click();
  const add = dialog.getByRole("button", { name: "Add branch" });
  await dialog.getByText("Give the branch a name.").waitFor();
  assert.equal(await add.isDisabled(), true);
  await field(dialog, /^Name/).fill("New");
  await dialog.getByText("Give the branch a name.").waitFor({ state: "detached" });
  assert.equal(await add.isEnabled(), true);
  await field(dialog, /^Latitude/).fill("30");
  await dialog.getByText("Enter both coordinates or neither.").waitFor();
  assert.equal(await add.isDisabled(), true);
  await field(dialog, /^Latitude/).fill("");
  await dialog.locator('input[type="time"]').nth(1).fill("08:00");
  await dialog.getByText("Closing time must be after opening time.").waitFor();
  assert.equal(await add.isDisabled(), true);
  none(requests, "POST /api/v1/providers/me/branches");
});

test("a refused new branch keeps the dialog open with the reason", async () => {
  const { main, dialog } = await business("Branches", { "POST /api/v1/providers/me/branches": refused(409, "CONFLICT", "You already have a branch with that name") });
  await main.getByRole("button", { name: "Add branch" }).click();
  await field(dialog, /^Name/).fill("Maadi branch");
  await dialog.getByRole("button", { name: "Add branch" }).click();
  await dialog.getByText("You already have a branch with that name").waitFor();
  assert.equal(await field(dialog, /^Name/).inputValue(), "Maadi branch");
});

test("a provider edits a branch, including turning it off", async () => {
  const { page, main, dialog, requests } = await business("Branches");
  await blockOf(main, "Maadi branch", "Edit").getByRole("button", { name: "Edit" }).click();
  assert.equal(await field(dialog, /^Name/).inputValue(), "Maadi branch");
  await field(dialog, /^Name/).fill("Maadi main");
  await dialog.getByText("Active (can receive orders)").click();
  await dialog.getByRole("button", { name: "Save branch" }).click();
  await page.getByText("Branch saved.").waitFor();
  const request = await sent(requests, "PATCH /api/v1/providers/me/branches/{id}");
  assert.match(request.path, /\/branches\/5$/);
  const body = bodyOf(request);
  assert.equal(body.name, "Maadi main");
  assert.equal(body.active, false);
  assert.equal(body.workingHours.length, 7);
  assert.deepEqual([body.workingHours[0].opensAt, body.workingHours[0].closesAt], ["09:00", "17:00"]);
});

test("a provider deactivates an active branch after confirming", async () => {
  let off = false;
  const withMaadiOff = () => providerOwn.branches.map((b) => (b.id === 5 && off ? { ...b, active: false } : b));
  const { page, main, dialog, requests } = await business("Branches", {
    "GET /api/v1/providers/me": () => ({ data: { ...providerOwn, branches: withMaadiOff() } }),
    "DELETE /api/v1/providers/me/branches/{id}": () => { off = true; return { data: branch(5, "Maadi branch", false) }; }
  });
  const row = blockOf(main, "Maadi branch", "Edit");
  assert.equal(await blockOf(main, "Closed branch", "Edit").getByRole("button", { name: "Deactivate" }).count(), 0);
  await row.getByRole("button", { name: "Deactivate" }).click();
  await dialog.getByRole("button", { name: "Deactivate" }).click();
  await page.getByText("Branch deactivated.").waitFor();
  assert.match((await sent(requests, "DELETE /api/v1/providers/me/branches/{id}")).path, /\/branches\/5$/);
  await dialog.waitFor({ state: "detached" });
  await row.getByText("Inactive").waitFor();
  assert.equal(await row.getByRole("button", { name: "Deactivate" }).count(), 0);
});

test("a refused branch deactivation is reported and changes nothing", async () => {
  const { page, main, dialog } = await business("Branches", { "DELETE /api/v1/providers/me/branches/{id}": refused(409, "CONFLICT", "That branch has appointments coming up") });
  const row = blockOf(main, "Maadi branch", "Edit");
  await row.getByRole("button", { name: "Deactivate" }).click();
  await dialog.getByRole("button", { name: "Deactivate" }).click();
  await page.getByText("That branch has appointments coming up").first().waitFor();
  await dialog.getByRole("button", { name: "Back" }).click();
  await row.getByText("Active", { exact: true }).waitFor();
});

// ── Payment accounts ──────────────────────────────────────────────────────────────────────────────

const vodafone = { id: 30, ...paymentAccount };
const accounts = (list = [vodafone]) => ({ "GET /api/v1/providers/me/payment-accounts": () => ({ data: list }) });

test("a provider sees saved accounts and adds the missing method", async () => {
  const instapay = { id: 31, method: "INSTAPAY", accountName: "Fast Garage LLC", accountIdentifier: "fast@instapay", instructions: "Add the order number", active: true };
  const list = [vodafone];
  const { page, main, requests } = await business("Payment accounts", {
    ...accounts(list),
    "PUT /api/v1/providers/me/payment-accounts/{method}": () => { list.push(instapay); return { data: instapay }; }
  });
  await sent(requests, "GET /api/v1/providers/me/payment-accounts");
  await main.getByText("01000000000").waitFor();
  await main.getByText("Customers can't pay you with InstaPay until you add an account.").waitFor();
  await headedBlock(main, "InstaPay", "Add account").getByRole("button", { name: "Add account" }).click();
  const save = main.getByRole("button", { name: "Save", exact: true });
  assert.equal(await save.isDisabled(), true);
  await field(main, /^Account name/).fill(" Fast Garage LLC ");
  await field(main, /^InstaPay address or phone/).fill("fast@instapay");
  await field(main, /^Instructions for customers/).fill("Add the order number");
  await save.click();
  await page.getByText("Payment account saved.").waitFor();
  const request = await sent(requests, "PUT /api/v1/providers/me/payment-accounts/{method}");
  assert.match(request.path, /\/payment-accounts\/INSTAPAY$/);
  assert.deepEqual(bodyOf(request), { accountName: "Fast Garage LLC", accountIdentifier: "fast@instapay", instructions: "Add the order number" });
  await main.getByText("fast@instapay").waitFor();
});

test("a provider turns a payment method off after confirming", async () => {
  let active = true;
  const { page, main, dialog, requests } = await business("Payment accounts", {
    "GET /api/v1/providers/me/payment-accounts": () => ({ data: [{ ...vodafone, active }] }),
    "DELETE /api/v1/providers/me/payment-accounts/{method}": () => { active = false; return { data: { ...vodafone, active: false } }; }
  });
  await headedBlock(main, "Vodafone Cash", "Turn off").getByRole("button", { name: "Turn off" }).click();
  await dialog.getByRole("button", { name: "Turn off" }).click();
  await page.getByText("Payment account turned off.").waitFor();
  assert.match((await sent(requests, "DELETE /api/v1/providers/me/payment-accounts/{method}")).path, /\/payment-accounts\/VODAFONE_CASH$/);
  await main.getByText("Turned off").waitFor();
  await main.getByRole("button", { name: "Edit and turn on" }).waitFor();
  assert.equal(await main.getByRole("button", { name: "Turn off" }).count(), 0);
});

test("a refused payment account stays in the form with the reason", async () => {
  const { main } = await business("Payment accounts", {
    ...accounts(),
    "PUT /api/v1/providers/me/payment-accounts/{method}": refused(422, "VALIDATION_FAILED", "That wallet number isn't valid")
  });
  await headedBlock(main, "Vodafone Cash", "Edit").getByRole("button", { name: "Edit" }).click();
  assert.equal(await field(main, /^Wallet phone number/).inputValue(), "01000000000");
  await field(main, /^Wallet phone number/).fill("123");
  await main.getByRole("button", { name: "Save", exact: true }).click();
  await main.getByText("That wallet number isn't valid").first().waitFor();
  assert.equal(await field(main, /^Wallet phone number/).inputValue(), "123");
});

// ── Documents ─────────────────────────────────────────────────────────────────────────────────────

const PNG = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", "base64");
const savedDocument = { ...documentFixture, uploadedAt: "2026-10-29T10:00:00Z" };

async function chooseFile(page, button, file) {
  const [chooser] = await Promise.all([page.waitForEvent("filechooser"), button.click()]);
  await chooser.setFiles(file);
}

test("a provider opens an uploaded document, fetched privately", async () => {
  const { main, requests } = await business("Documents", { "GET /api/v1/providers/me/documents": { data: [savedDocument] } });
  await main.getByRole("img", { name: "National ID (front)" }).waitFor();
  await sent(requests, "GET /api/v1/providers/me/documents");
  assert.match((await sent(requests, "GET /api/v1/providers/documents/{id}/file")).path, /\/documents\/700\/file$/);
});

test("a document whose file can't be read says so", async () => {
  const { main } = await business("Documents", {
    "GET /api/v1/providers/me/documents": { data: [savedDocument] },
    "GET /api/v1/providers/documents/{id}/file": refused(404, "NOT_FOUND", "Gone")
  });
  await main.getByText("Can't open this file").waitFor();
});

test("a provider uploads a document of the chosen type and sees it listed", async () => {
  const list = [savedDocument];
  const { page, main, requests } = await business("Documents", {
    "GET /api/v1/providers/me/documents": () => ({ data: list }),
    "POST /api/v1/providers/me/documents": () => {
      const added = { ...savedDocument, id: 701, type: "COMMERCIAL_REGISTER" };
      list.push(added);
      return { data: added };
    }
  });
  await field(main, /^Document type/).selectOption({ label: "Commercial register" });
  await chooseFile(page, main.getByRole("button", { name: "Choose file" }), { name: "register.png", mimeType: "image/png", buffer: PNG });
  await page.getByText("Commercial register uploaded. Support will review it.").waitFor();
  const request = await sent(requests, "POST /api/v1/providers/me/documents");
  assert.equal(request.query.get("type"), "COMMERCIAL_REGISTER");
  await main.getByRole("img", { name: "Commercial register" }).waitFor();
});

test("a refused upload shows why", async () => {
  const { page, main } = await business("Documents", { "POST /api/v1/providers/me/documents": refused(422, "FILE_TYPE_NOT_ALLOWED", "Nope") });
  await chooseFile(page, main.getByRole("button", { name: "Choose file" }), { name: "scan.png", mimeType: "image/png", buffer: PNG });
  await main.getByText("That file type isn't allowed here.").waitFor();
});

test("a document over 10 MB is refused before sending", async () => {
  const { page, main, requests } = await business("Documents");
  await chooseFile(page, main.getByRole("button", { name: "Choose file" }), { name: "big.png", mimeType: "image/png", buffer: Buffer.alloc(10 * 1024 * 1024 + 1) });
  await main.getByText("That file is larger than 10 MB.").waitFor();
  none(requests, "POST /api/v1/providers/me/documents");
});

// ── Policies ──────────────────────────────────────────────────────────────────────────────────────

async function policiesPage(overrides) {
  const session = await open(overrides);
  await openNav(session.page, /^Policies/);
  await session.main.getByRole("heading", { name: "Return policy" }).waitFor();
  return session;
}
const publishButton = (main, heading) => headedBlock(main, heading, "Publish new version").getByRole("button", { name: "Publish new version" });

test("a provider reads the current terms and a policy's version history", async () => {
  const warranty = policy("WARRANTY", { source: "PROVIDER", versionId: 3, versionNo: 3, terms: "Our own warranty", periodDays: 90 });
  const { main, requests } = await policiesPage({
    "GET /api/v1/providers/me/policies": { data: [warranty, ...policies.filter((p) => p.type !== "WARRANTY")] },
    "GET /api/v1/providers/me/policies/{type}/versions": { data: [policy("WARRANTY", { source: "PROVIDER", versionId: 2, versionNo: 2, terms: "Older warranty" }), warranty] }
  });
  await sent(requests, "GET /api/v1/providers/me/policies");
  const card = headedBlock(main, "Warranty policy", "Version history");
  await card.getByText("Your version 3").waitFor();
  await card.getByText("Platform default, for comparison").waitFor();
  await card.getByRole("button", { name: "Version history" }).click();
  await card.getByText("Version 3 (current)").waitFor();
  await card.getByText("Older warranty").waitFor();
  assert.match((await sent(requests, "GET /api/v1/providers/me/policies/{type}/versions")).path, /\/policies\/WARRANTY\/versions$/);
  await card.getByRole("button", { name: "Hide history" }).click();
  await card.getByText("Older warranty").waitFor({ state: "detached" });
});

test("a provider publishes a new cancellation version with its numbers only", async () => {
  const { page, main, dialog, requests } = await policiesPage();
  await publishButton(main, "Cancellation policy").click();
  assert.equal(await field(dialog, /^Fee/).inputValue(), "10");
  await field(dialog, /^Fee/).fill("15");
  await field(dialog, /^Free cancellation/).fill("12");
  await field(dialog, /^Terms/).fill(" Free until 12 hours before. ");
  await dialog.getByRole("button", { name: "Publish" }).click();
  await page.getByText("Cancellation policy version 2 published.").waitFor();
  const request = await sent(requests, "POST /api/v1/providers/me/policies/{type}/versions");
  assert.match(request.path, /\/policies\/CANCELLATION\/versions$/);
  assert.deepEqual(bodyOf(request), { terms: "Free until 12 hours before.", feePercent: 15, freeCancellationHours: 12 });
  await dialog.waitFor({ state: "detached" });
});

test("a warranty version sends its length and offers no fee fields", async () => {
  const { page, main, dialog, requests } = await policiesPage();
  await publishButton(main, "Warranty policy").click();
  assert.equal(await field(dialog, /^Fee/).count(), 0);
  await field(dialog, /^Warranty length/).fill("30");
  await dialog.getByRole("button", { name: "Publish" }).click();
  await page.getByText("Warranty policy version 2 published.").waitFor();
  const body = bodyOf(await sent(requests, "POST /api/v1/providers/me/policies/{type}/versions"));
  assert.deepEqual(body, { terms: "WARRANTY terms apply", periodDays: 30 });
});

test("blank terms or a fee over 100 can't be published", async () => {
  const { main, dialog, requests } = await policiesPage();
  await publishButton(main, "Cancellation policy").click();
  const publish = dialog.getByRole("button", { name: "Publish" });
  await field(dialog, /^Terms/).fill(" ");
  await dialog.getByText("Write the terms customers agree to.").waitFor();
  assert.equal(await publish.isDisabled(), true);
  await field(dialog, /^Terms/).fill("Fine");
  await field(dialog, /^Fee/).fill("101");
  await dialog.getByText("Between 0 and 100.").waitFor();
  assert.equal(await publish.isDisabled(), true);
  none(requests, "POST /api/v1/providers/me/policies/{type}/versions");
});

test("a version weaker than the platform rules is explained in the dialog", async () => {
  const { main, dialog } = await policiesPage({
    "POST /api/v1/providers/me/policies/{type}/versions": refused(422, "POLICY_VIOLATES_PLATFORM_RULES", "Fee is capped at 20%")
  });
  await publishButton(main, "Cancellation policy").click();
  await field(dialog, /^Fee/).fill("90");
  await dialog.getByRole("button", { name: "Publish" }).click();
  await dialog.getByText("Not allowed").waitFor();
  await dialog.getByText(/weaker than the platform rules allow/).waitFor();
  assert.equal(await field(dialog, /^Fee/).inputValue(), "90");
});

// ── Promotions ────────────────────────────────────────────────────────────────────────────────────

async function promotions(overrides) {
  const session = await open(overrides);
  await openNav(session.page, /^Promotions/);
  return session;
}

test("a provider publishes a promotion for chosen services and sees it listed", async () => {
  const added = promo({ id: 501, title: "Brake week", description: "Free check", endDate: "2030-01-31", services: [{ id: 2, name: "Brakes" }] });
  const list = [promo()];
  const { page, main, dialog, requests } = await promotions({
    "GET /api/v1/offers": () => ({ data: pageOf(list) }),
    "POST /api/v1/providers/me/offers": () => { list.push(added); return { data: added }; }
  });
  await main.getByText("Winter oil deal").waitFor();
  assert.equal((await sent(requests, "GET /api/v1/offers")).query.get("providerId"), "12");
  await main.getByRole("button", { name: "New promotion" }).click();
  await field(dialog, /^Title/).fill(" Brake week ");
  await field(dialog, /^Description/).fill(" Free check ");
  await field(dialog, /^Ends on/).fill("2030-01-31");
  await dialog.getByRole("button", { name: "Brakes" }).click();
  await dialog.getByRole("button", { name: "Publish" }).click();
  await page.getByText("Promotion published.").waitFor();
  assert.deepEqual(bodyOf(await sent(requests, "POST /api/v1/providers/me/offers")), { title: "Brake week", description: "Free check", endDate: "2030-01-31", serviceIds: [2] });
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Brake week").waitFor();
});

test("a promotion needs a title, a description and a date that hasn't passed", async () => {
  const { main, dialog, requests } = await promotions();
  await main.getByRole("button", { name: "New promotion" }).click();
  const publish = dialog.getByRole("button", { name: "Publish" });
  await dialog.getByText("Give the promotion a title.").waitFor();
  assert.equal(await publish.isDisabled(), true);
  await field(dialog, /^Title/).fill("Deal");
  await field(dialog, /^Description/).fill("Details");
  await field(dialog, /^Ends on/).fill("2020-01-01");
  await dialog.getByText("The end date can't be in the past.").waitFor();
  assert.equal(await publish.isDisabled(), true);
  none(requests, "POST /api/v1/providers/me/offers");
});

test("a refused promotion stays in the dialog with the reason", async () => {
  const { main, dialog } = await promotions({ "POST /api/v1/providers/me/offers": refused(422, "VALIDATION_FAILED", "Too many live promotions") });
  await main.getByRole("button", { name: "New promotion" }).click();
  await field(dialog, /^Title/).fill("Deal");
  await field(dialog, /^Description/).fill("Details");
  await field(dialog, /^Ends on/).fill("2030-01-01");
  await dialog.getByRole("button", { name: "Publish" }).click();
  await dialog.getByText("Too many live promotions").waitFor();
  assert.equal(await field(dialog, /^Title/).inputValue(), "Deal");
});

test("a provider edits a promotion and keeps its services", async () => {
  const { page, main, dialog, requests } = await promotions();
  await main.getByRole("button", { name: "Edit" }).click();
  assert.equal(await field(dialog, /^Title/).inputValue(), "Winter oil deal");
  await field(dialog, /^Title/).fill("Spring oil deal");
  await dialog.getByRole("button", { name: "Save" }).click();
  await page.getByText("Promotion saved.").waitFor();
  const request = await sent(requests, "PATCH /api/v1/providers/me/offers/{id}");
  assert.match(request.path, /\/offers\/500$/);
  assert.deepEqual(bodyOf(request), { title: "Spring oil deal", description: "20% off", endDate: "2027-02-01", serviceIds: [1] });
});

test("a provider deletes a promotion after confirming", async () => {
  let gone = false;
  const { page, main, dialog, requests } = await promotions({
    "GET /api/v1/offers": () => ({ data: pageOf(gone ? [] : [promo()]) }),
    "DELETE /api/v1/providers/me/offers/{id}": () => { gone = true; return { data: null }; }
  });
  await main.getByRole("button", { name: "Delete" }).click();
  await dialog.getByText(/"Winter oil deal" disappears/).waitFor();
  await dialog.getByRole("button", { name: "Delete" }).click();
  await page.getByText("Promotion deleted.").waitFor();
  assert.match((await sent(requests, "DELETE /api/v1/providers/me/offers/{id}")).path, /\/offers\/500$/);
  await main.getByText("No promotions yet").waitFor();
});

// ── Invitations and offers ────────────────────────────────────────────────────────────────────────

const invited = (over = {}) => order("TARGETED_PROVIDER", { status: "QUOTING", acceptedProviderId: null, acceptedResponseId: null, acceptedAt: null, myTargetStatus: "TARGETED", ...over });
const noOffer = refused(404, "RESPONSE_NOT_FOUND", "No offer");
const pendingOffer = offer({ status: "PENDING" });

async function yourOffer(overrides) {
  const session = await open({
    "GET /api/v1/providers/me/orders": { data: pageOf([invited()]) },
    "GET /api/v1/orders/{id}": { data: invited() },
    "GET /api/v1/orders/{id}/my-response": noOffer,
    ...overrides
  });
  await openNav(session.page, /^Invited orders/);
  await session.main.getByText("Toyota Corolla 2018").first().click();
  await session.main.getByRole("button", { name: "Your offer" }).first().click();
  return session;
}

test("a provider declines an invitation and can't quote afterwards", async () => {
  let declined = false;
  const current = () => ({ data: invited({ myTargetStatus: declined ? "DECLINED" : "TARGETED" }) });
  const { page, main, dialog, requests } = await yourOffer({
    "GET /api/v1/orders/{id}": current,
    "POST /api/v1/orders/{id}/decline-invitation": () => { declined = true; return { data: null }; }
  });
  await main.getByRole("button", { name: "Decline invitation" }).click();
  await dialog.getByRole("button", { name: "Decline" }).click();
  await page.getByText("Invitation declined.").waitFor();
  assert.match((await sent(requests, "POST /api/v1/orders/{id}/decline-invitation")).path, /\/orders\/10\/decline-invitation$/);
  await main.getByText("You declined this invitation.").waitFor();
  assert.equal(await main.getByRole("button", { name: /Send offer/ }).count(), 0);
  assert.equal(await main.getByRole("button", { name: "Decline invitation" }).count(), 0);
});

test("declining an invitation that ended reports it", async () => {
  const { page, main, dialog } = await yourOffer({ "POST /api/v1/orders/{id}/decline-invitation": refused(409, "RESPONSE_NOT_TARGETED", "Ended") });
  await main.getByRole("button", { name: "Decline invitation" }).click();
  await dialog.getByRole("button", { name: "Decline" }).click();
  await page.getByText("You weren't invited to this order, or the invitation ended.").first().waitFor();
});

test("a provider sends an offer priced per part and then sees it as sent", async () => {
  let offered = false;
  const { page, main, requests } = await yourOffer({
    "GET /api/v1/orders/{id}/my-response": () => (offered ? { data: pendingOffer } : noOffer),
    "POST /api/v1/responses": () => { offered = true; return { data: pendingOffer }; }
  });
  await field(main, /^What you'll do/).fill(" Replace the brake pads ");
  await field(main, /^Labor/).fill("200");
  await field(main, /^Brake pads/).fill("150");
  await field(main, /^Discount/).fill("50");
  await field(main, /^Estimated duration/).fill("90");
  await field(main, /^Branch/).selectOption({ label: "Maadi branch" });
  await main.getByText("Estimated price").locator("..").getByText(/300/).waitFor();
  await main.getByRole("button", { name: /Send offer/ }).click();
  await page.getByText("Offer sent to the customer.").waitFor();
  const body = bodyOf(await sent(requests, "POST /api/v1/responses"));
  assert.deepEqual(body, {
    orderId: 10, description: "Replace the brake pads", laborCost: 200, discount: 50,
    partPrices: [{ sparePartId: 33, price: 150 }], estimatedDurationMinutes: 90, branchId: 5
  });
  await main.getByRole("button", { name: "Edit offer" }).waitFor();
  assert.equal(await main.getByRole("button", { name: /Send offer/ }).count(), 0);
});

test("a discount above the total can't be sent", async () => {
  const { main, requests } = await yourOffer();
  await field(main, /^What you'll do/).fill("Work");
  await field(main, /^Labor/).fill("10");
  await field(main, /^Discount/).fill("50");
  await main.getByText("The discount can't be more than labor plus parts.").waitFor();
  assert.equal(await main.getByRole("button", { name: /Send offer/ }).isDisabled(), true);
  none(requests, "POST /api/v1/responses");
});

test("a refused offer keeps what was typed and shows the reason", async () => {
  const { main } = await yourOffer({ "POST /api/v1/responses": refused(422, "VALIDATION_FAILED", "That branch doesn't do oil changes") });
  await field(main, /^What you'll do/).fill("Work");
  await field(main, /^Labor/).fill("100");
  await main.getByRole("button", { name: /Send offer/ }).click();
  await main.getByText("That branch doesn't do oil changes").first().waitFor();
  assert.equal(await field(main, /^What you'll do/).inputValue(), "Work");
});

test("a provider edits a pending offer with its values filled in", async () => {
  const { page, main, requests } = await yourOffer({
    "GET /api/v1/orders/{id}/my-response": { data: pendingOffer },
    "PATCH /api/v1/responses/{id}": { data: { ...pendingOffer, laborCost: 250, price: 350 } }
  });
  await main.getByRole("button", { name: "Edit offer" }).click();
  assert.equal(await field(main, /^Labor/).inputValue(), "200");
  assert.equal(await field(main, /^Brake pads/).inputValue(), "150");
  assert.equal(await field(main, /^Discount/).inputValue(), "50");
  await field(main, /^Labor/).fill("250");
  await main.getByRole("button", { name: "Save changes" }).click();
  await page.getByText("Offer updated.").waitFor();
  const request = await sent(requests, "PATCH /api/v1/responses/{id}");
  assert.match(request.path, /\/responses\/50$/);
  const body = bodyOf(request);
  assert.equal(body.laborCost, 250);
  assert.equal(body.discount, 50);
  assert.deepEqual(body.partPrices, [{ sparePartId: 33, price: 150 }]);
  assert.equal(body.branchId, 4);
  assert.equal("partsCost" in body, false);
  assert.equal("expiresAt" in body, false);
  assert.equal(Date.parse(body.proposedAppointmentAt), Date.parse(pendingOffer.proposedAppointmentAt));
  await main.getByRole("button", { name: "Edit offer" }).waitFor();
});

test("a refused edit stays in the form with the reason", async () => {
  const { main } = await yourOffer({
    "GET /api/v1/orders/{id}/my-response": { data: pendingOffer },
    "PATCH /api/v1/responses/{id}": refused(422, "INVALID_EXPIRY", "Expiry must be before the deadline")
  });
  await main.getByRole("button", { name: "Edit offer" }).click();
  await main.getByRole("button", { name: "Save changes" }).click();
  await main.getByText("Expiry must be before the deadline").first().waitFor();
  await main.getByRole("button", { name: "Save changes" }).waitFor();
});

test("a provider withdraws a pending offer after confirming", async () => {
  let withdrawn = false;
  const current = () => ({ data: withdrawn ? offer({ status: "CANCELED" }) : pendingOffer });
  const { page, main, dialog, requests } = await yourOffer({
    "GET /api/v1/orders/{id}/my-response": current,
    "POST /api/v1/responses/{id}/withdraw": () => { withdrawn = true; return { data: offer({ status: "CANCELED" }) }; }
  });
  await main.getByRole("button", { name: "Withdraw" }).click();
  await dialog.getByRole("button", { name: "Withdraw offer" }).click();
  await page.getByText("Offer withdrawn.").waitFor();
  assert.match((await sent(requests, "POST /api/v1/responses/{id}/withdraw")).path, /\/responses\/50\/withdraw$/);
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Withdrawn").waitFor();
  assert.equal(await main.getByRole("button", { name: "Edit offer" }).count(), 0);
  assert.equal(await main.getByRole("button", { name: "Withdraw" }).count(), 0);
});

// ── Working the order ─────────────────────────────────────────────────────────────────────────────

const won = (over = {}) => order("ACCEPTED_PROVIDER", over);

async function wonOrder(overrides) {
  const session = await open(overrides);
  await openNav(session.page, /^Invited orders/);
  await session.main.getByText("Toyota Corolla 2018").first().click();
  await session.main.getByRole("heading", { name: "Order #10" }).waitFor();
  return session;
}

test("a provider starts the paid work and then marks it done", async () => {
  let state = won();
  const { page, main, dialog, requests } = await wonOrder({
    "GET /api/v1/orders/{id}": () => ({ data: state }),
    "POST /api/v1/orders/{id}/start": () => { state = won({ status: "IN_PROGRESS", startedAt: "2026-10-30T10:00:00Z" }); return { data: state }; },
    "POST /api/v1/orders/{id}/mark-done": () => { state = won({ status: "IN_PROGRESS", startedAt: "2026-10-30T10:00:00Z", providerCompletedAt: "2026-10-31T10:00:00Z" }); return { data: state }; }
  });
  await main.getByRole("button", { name: "Start work" }).click();
  await dialog.getByRole("button", { name: "Start work" }).click();
  await page.getByText("Work started. The customer was notified.").waitFor();
  assert.match((await sent(requests, "POST /api/v1/orders/{id}/start")).path, /\/orders\/10\/start$/);
  await main.getByText("Work is in progress.").waitFor();
  assert.equal(await main.getByRole("button", { name: "Start work" }).count(), 0);

  await main.getByRole("button", { name: "Mark as done" }).click();
  await dialog.getByRole("button", { name: "Mark as done" }).click();
  await page.getByText("Marked as done. Waiting for the customer to confirm.").waitFor();
  assert.match((await sent(requests, "POST /api/v1/orders/{id}/mark-done")).path, /\/orders\/10\/mark-done$/);
  await main.getByText("You marked the work as done. Waiting for the customer to confirm.").waitFor();
  assert.equal(await main.getByRole("button", { name: "Mark as done" }).count(), 0);
});

test("starting an unpaid order explains that payment comes first", async () => {
  const { main, dialog } = await wonOrder({ "POST /api/v1/orders/{id}/start": refused(409, "ORDER_NOT_FULLY_PAID", "Not paid") });
  await main.getByRole("button", { name: "Start work" }).click();
  await dialog.getByRole("button", { name: "Start work" }).click();
  await dialog.getByText("Not fully paid").waitFor();
  await dialog.getByText(/The customer hasn't paid everything due yet/).waitFor();
});

test("marking done on an order that moved on reports it and reloads", async () => {
  const { page, main, dialog, requests } = await wonOrder({
    "GET /api/v1/orders/{id}": { data: won({ status: "IN_PROGRESS" }) },
    "POST /api/v1/orders/{id}/mark-done": refused(409, "ORDER_INVALID_STATE", "Moved on")
  });
  const reads = () => matching(requests, "GET /api/v1/orders/{id}").length;
  await main.getByRole("button", { name: "Mark as done" }).click();
  const before = reads();
  await dialog.getByRole("button", { name: "Mark as done" }).click();
  await page.getByText("This order has moved on. We reloaded it.").waitFor();
  await dialog.waitFor({ state: "detached" });
  await until(() => reads() > before, "the order wasn't reloaded");
});

// ── Money on the order ────────────────────────────────────────────────────────────────────────────

async function moneyTab(overrides) {
  const session = await wonOrder(overrides);
  await session.main.getByRole("button", { name: "Payments" }).first().click();
  await session.main.getByText("Amount due").waitFor();
  return session;
}

test("a provider confirms that the money arrived", async () => {
  let confirmed = false;
  const paymentNow = () => (confirmed ? payment({ status: "PROVIDER_CONFIRMED", confirmedAt: "2026-10-30T10:00:00Z", amountPaid: 300, remainingAmount: 0 }) : payment());
  const { page, main, dialog, requests } = await moneyTab({
    "GET /api/v1/orders/{id}/financials": () => ({ data: { ...financials, payments: [paymentNow()] } }),
    "POST /api/v1/payments/{id}/confirm": () => { confirmed = true; return { data: paymentNow() }; }
  });
  await main.getByRole("button", { name: "Confirm money received" }).click();
  await dialog.getByRole("button", { name: "Yes, the money arrived" }).click();
  await page.getByText("Payment confirmed").first().waitFor();
  assert.match((await sent(requests, "POST /api/v1/payments/{id}/confirm")).path, /\/payments\/80\/confirm$/);
  await main.getByRole("button", { name: "Confirm money received" }).waitFor({ state: "detached" });
  assert.equal(await main.getByRole("button", { name: "Not received" }).count(), 0);
});

test("a refused confirmation is reported and can be tried again", async () => {
  const { page, main, dialog } = await moneyTab({ "POST /api/v1/payments/{id}/confirm": refused(409, "CONFLICT", "A dispute is open on this payment") });
  await main.getByRole("button", { name: "Confirm money received" }).click();
  await dialog.getByRole("button", { name: "Yes, the money arrived" }).click();
  await page.getByText("A dispute is open on this payment").waitFor();
  await main.getByRole("button", { name: "Confirm money received" }).waitFor();
});

test("a provider marks a payment as not received, with a required reason", async () => {
  let rejected = false;
  const paymentNow = () => (rejected ? payment({ status: "REJECTED", rejectionReason: "Nothing arrived" }) : payment());
  const { page, main, dialog, requests } = await moneyTab({
    "GET /api/v1/orders/{id}/financials": () => ({ data: { ...financials, payments: [paymentNow()] } }),
    "POST /api/v1/payments/{id}/reject": () => { rejected = true; return { data: paymentNow() }; }
  });
  await main.getByRole("button", { name: "Not received" }).click();
  await dialog.getByRole("button", { name: "Mark as not received" }).click();
  await dialog.getByText("Please write a short reason.").waitFor();
  none(requests, "POST /api/v1/payments/{id}/reject");
  await field(dialog, /^What's wrong/).fill(" Nothing arrived ");
  await dialog.getByRole("button", { name: "Mark as not received" }).click();
  await page.getByText("Payment marked as not received").waitFor();
  const request = await sent(requests, "POST /api/v1/payments/{id}/reject");
  assert.match(request.path, /\/payments\/80\/reject$/);
  assert.deepEqual(bodyOf(request), { reason: "Nothing arrived" });
  await main.getByText("The provider didn't receive this payment").waitFor();
});

test("a provider requests an additional charge and sees it waiting", async () => {
  const list = [];
  const added = { ...charge, id: 91, amount: 75.5, reason: "Discs also worn" };
  const { page, main, dialog, requests } = await moneyTab({
    "GET /api/v1/orders/{id}/charges": () => ({ data: list }),
    "POST /api/v1/orders/{id}/charges": () => { list.push(added); return { data: added }; }
  });
  await main.getByRole("button", { name: "Request a charge" }).click();
  await dialog.getByRole("button", { name: "Send to customer" }).click();
  await dialog.getByText("Enter an amount above 0.").waitFor();
  await dialog.getByText("Explain what the extra work or part is.").waitFor();
  none(requests, "POST /api/v1/orders/{id}/charges");
  await field(dialog, /^Amount/).fill("75.5");
  await field(dialog, /^Reason/).fill(" Discs also worn ");
  await dialog.getByRole("button", { name: "Send to customer" }).click();
  await page.getByText("Charge sent to the customer for approval").waitFor();
  const request = await sent(requests, "POST /api/v1/orders/{id}/charges");
  assert.match(request.path, /\/orders\/10\/charges$/);
  assert.deepEqual(bodyOf(request), { amount: 75.5, reason: "Discs also worn" });
  await dialog.waitFor({ state: "detached" });
  await main.getByText("Discs also worn").waitFor();
});

test("a refused charge keeps the form open with what was typed", async () => {
  const { page, main, dialog } = await moneyTab({ "POST /api/v1/orders/{id}/charges": refused(422, "VALIDATION_FAILED", "The amount is too high") });
  await main.getByRole("button", { name: "Request a charge" }).click();
  await field(dialog, /^Amount/).fill("9999");
  await field(dialog, /^Reason/).fill("Engine");
  await dialog.getByRole("button", { name: "Send to customer" }).click();
  await page.getByText("The amount is too high").waitFor();
  assert.equal(await field(dialog, /^Amount/).inputValue(), "9999");
});

test("a provider withdraws a charge the customer hasn't answered", async () => {
  let withdrawn = false;
  const { page, main, dialog, requests } = await moneyTab({
    "GET /api/v1/orders/{id}/charges": () => ({ data: [withdrawn ? { ...charge, status: "CANCELED" } : charge] }),
    "POST /api/v1/charges/{id}/cancel": () => { withdrawn = true; return { data: { ...charge, status: "CANCELED" } }; }
  });
  await main.getByRole("button", { name: "Withdraw" }).click();
  await dialog.getByRole("button", { name: "Withdraw" }).click();
  await page.getByText("Charge withdrawn").waitFor();
  assert.match((await sent(requests, "POST /api/v1/charges/{id}/cancel")).path, /\/charges\/90\/cancel$/);
  await main.getByText("Withdrawn").waitFor();
  assert.equal(await main.getByRole("button", { name: "Withdraw" }).count(), 0);
});

test("a completed order offers no new charge and no withdrawal", async () => {
  const { main } = await moneyTab({ "GET /api/v1/orders/{id}": { data: won({ status: "COMPLETED", completedAt: "2026-10-31T10:00:00Z" }) } });
  await main.getByText("Extra filter needed").waitFor();
  assert.equal(await main.getByRole("button", { name: "Request a charge" }).count(), 0);
  assert.equal(await main.getByRole("button", { name: "Withdraw" }).count(), 0);
});
