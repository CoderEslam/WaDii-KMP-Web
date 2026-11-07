// Admin console flows driven through the UI: catalog, providers, advertisements, accounts, audit log and fraud flags.
import assert from "node:assert/strict";
import { after, describe, test } from "node:test";
import { fileURLToPath } from "node:url";
import * as f from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const sent = (requests, normalized) => requests.filter((r) => r.normalized === normalized);
const lastSent = (requests, normalized) => sent(requests, normalized).at(-1);
const bodyOf = (requests, normalized) => JSON.parse(lastSent(requests, normalized).body);
const waitFor = (requests, normalized, atLeast = 1) => until(() => sent(requests, normalized).length >= atLeast, `${normalized} was not sent ${atLeast} time(s)`);
const conflict = (message) => ({ status: 409, body: failure(409, "CONFLICT", message) });
const invalid = (message, details) => ({ status: 422, body: failure(422, "VALIDATION_FAILED", message, details) });
const button = (scope, name) => scope.getByRole("button", { name, exact: true });
/** Gives in-flight requests a moment, so "nothing was sent" means something. */
const settle = (page) => page.waitForTimeout(400);

const COUNTRIES = "POST /api/v1/catalog/countries";
const PROVINCES = "POST /api/v1/catalog/provinces";
const CITIES = "POST /api/v1/catalog/cities";
const CAR_TYPES = "POST /api/v1/catalog/car-types";
const SPARE_PARTS = "POST /api/v1/catalog/spare-parts";
const SERVICE = "PUT /api/v1/catalog/services/{id}";
const PROVIDER_LIST = "GET /api/v1/admin/providers";
const PROVIDER = "GET /api/v1/admin/providers/{id}";
const DOCUMENTS = "GET /api/v1/admin/providers/{id}/documents";
const VERIFICATION = "POST /api/v1/admin/providers/{id}/verification";
const PROVIDER_STATUS = "POST /api/v1/admin/providers/{id}/status";
const AD_CREATE = "POST /api/v1/admin/advertisements";
const AD_UPDATE = "PUT /api/v1/admin/advertisements/{id}";
const AD_DELETE = "DELETE /api/v1/admin/advertisements/{id}";
const USER_LIST = "GET /api/v1/admin/users";
const USER = "GET /api/v1/admin/users/{id}";
const ADMIN_CREATE = "POST /api/v1/admin/users/admins";
const ADMIN_ROLES = "PUT /api/v1/admin/users/{id}/admin-roles";
const USER_STATUS = "PUT /api/v1/admin/users/{id}/status";
const AUDIT = "GET /api/v1/admin/audit-logs";
const FLAGS = "GET /api/v1/admin/fraud-flags";
const FLAG_REVIEW = "POST /api/v1/admin/fraud-flags/{id}/review";

/** The "Add" button that belongs to a one-line catalog form: the nearest ancestor of the input holding a button. */
const addButtonOf = (input) => input.locator("xpath=ancestor::div[.//button][1]").getByRole("button", { name: "Add", exact: true });

async function openLocations(role = "CONTENT", options) {
  const session = await app.open(role, options);
  await openNav(session.page, /Catalog/);
  const main = session.page.getByRole("main");
  await button(main, "Locations").click();
  return { ...session, main };
}

describe("navigation by role", () => {
  const nav = (page) => page.getByLabel("Main navigation");
  const expectations = {
    SUPER: { shown: ["Providers", "Users", "Catalog", "Advertisements", "Audit log", "Fraud flags"], hidden: [] },
    SUPPORT: { shown: ["Providers", "Users", "Audit log", "Fraud flags"], hidden: ["Catalog", "Advertisements"] },
    CONTENT: { shown: ["Catalog", "Advertisements"], hidden: ["Providers", "Users", "Audit log", "Fraud flags"] },
    FINANCE: { shown: ["Audit log", "Fraud flags"], hidden: ["Providers", "Users", "Catalog", "Advertisements"] }
  };
  for (const [role, { shown, hidden }] of Object.entries(expectations)) {
    test(`${role} sees only the admin pages its permissions allow`, async () => {
      const { page } = await app.open(role);
      for (const name of shown) await nav(page).getByRole("button", { name: new RegExp(`^${name}`) }).or(nav(page).getByRole("link", { name: new RegExp(`^${name}`) })).first().waitFor();
      for (const name of hidden) {
        const pattern = new RegExp(`^${name}`);
        assert.equal(await nav(page).getByRole("button", { name: pattern }).count() + await nav(page).getByRole("link", { name: pattern }).count(), 0, `${role} must not see ${name}`);
      }
    });
  }
});

describe("catalog", () => {
  test("a content admin adds a country and sees it in the refreshed list", async () => {
    const names = ["Egypt"];
    const { page, requests, main } = await openLocations("CONTENT", {
      overrides: {
        "GET /api/v1/catalog/countries": () => ({ data: names.map((name, i) => f.named(i + 1, name)) }),
        [COUNTRIES]: () => { names.push("Jordan"); return { data: f.named(2, "Jordan") }; }
      }
    });
    const input = field(main, /^New country/);
    await input.fill("Jordan");
    await addButtonOf(input).click();
    await waitFor(requests, COUNTRIES);
    assert.deepEqual(bodyOf(requests, COUNTRIES).name, "Jordan");
    await page.getByText("Country added.").first().waitFor();
    await button(main, "Jordan").waitFor();
    await page.waitForFunction((el) => el.value === "", await input.elementHandle());
  });

  test("a blank country name is refused without calling the server", async () => {
    const { requests, main, page } = await openLocations();
    await addButtonOf(field(main, /^New country/)).click();
    await main.getByText("This can't be empty.").waitFor();
    await settle(page);
    assert.equal(sent(requests, COUNTRIES).length, 0);
  });

  test("a duplicate country shows the server's message under the field", async () => {
    const { requests, main } = await openLocations("CONTENT", { overrides: { [COUNTRIES]: conflict("That country already exists") } });
    const input = field(main, /^New country/);
    await input.fill("Egypt");
    await addButtonOf(input).click();
    await main.getByText("That country already exists").waitFor();
    assert.equal(await input.inputValue(), "Egypt");
    assert.equal(sent(requests, COUNTRIES).length, 1);
  });

  test("a province is added to the country that is open", async () => {
    const { page, requests, main } = await openLocations();
    await main.getByText("Provinces of Egypt").waitFor();
    const input = field(main, /^New province/);
    await input.fill("Giza");
    await addButtonOf(input).click();
    await waitFor(requests, PROVINCES);
    assert.deepEqual({ ...bodyOf(requests, PROVINCES) }, { name: "Giza", parentId: 1 });
    await page.getByText("Province added to Egypt.").first().waitFor();
  });

  test("a city is added to the province that was picked", async () => {
    const { page, requests, main } = await openLocations();
    await main.getByText("Pick a province to see its cities.").waitFor();
    await button(main, "Cairo").click();
    await main.getByText("Cities of Cairo").waitFor();
    const input = field(main, /^New city/);
    await input.fill("Dokki");
    await addButtonOf(input).click();
    await waitFor(requests, CITIES);
    assert.deepEqual({ ...bodyOf(requests, CITIES) }, { name: "Dokki", parentId: 2 });
    await page.getByText("City added to Cairo.").first().waitFor();
  });

  test("a city rejected by the server keeps the form and shows why", async () => {
    const { main } = await openLocations("CONTENT", { overrides: { [CITIES]: invalid("Check the name", { name: "City names must be unique" }) } });
    await button(main, "Cairo").click();
    const input = field(main, /^New city/);
    await input.fill("Nasr City");
    await addButtonOf(input).click();
    await main.getByText("City names must be unique").waitFor();
    assert.equal(await input.inputValue(), "Nasr City");
  });

  test("a car type is added and listed", async () => {
    const names = ["Toyota"];
    const { page, requests } = await app.open("CONTENT", {
      overrides: {
        "GET /api/v1/catalog/car-types": () => ({ data: names.map((name, i) => f.named(i + 1, name)) }),
        [CAR_TYPES]: () => { names.push("Hyundai"); return { data: f.named(2, "Hyundai") }; }
      }
    });
    await openNav(page, /Catalog/);
    const main = page.getByRole("main");
    await button(main, "Car types").click();
    const input = field(main, /^New car type/);
    await input.fill("Hyundai");
    await addButtonOf(input).click();
    await waitFor(requests, CAR_TYPES);
    assert.equal(bodyOf(requests, CAR_TYPES).name, "Hyundai");
    await page.getByText("Car type added.").first().waitFor();
    await main.getByText("Hyundai", { exact: true }).waitFor();
  });

  test("a spare part suggestion is added and listed", async () => {
    const names = ["Brake pads"];
    const { page, requests } = await app.open("CONTENT", {
      overrides: {
        "GET /api/v1/catalog/spare-parts": () => ({ data: names.map((name, i) => f.named(i + 30, name)) }),
        [SPARE_PARTS]: () => { names.push("Oil filter"); return { data: f.named(40, "Oil filter") }; }
      }
    });
    await openNav(page, /Catalog/);
    const main = page.getByRole("main");
    await button(main, "Spare parts").click();
    const input = field(main, /^New suggestion/);
    await input.fill("Oil filter");
    await addButtonOf(input).click();
    await waitFor(requests, SPARE_PARTS);
    assert.equal(bodyOf(requests, SPARE_PARTS).name, "Oil filter");
    await page.getByText("Spare part added.").first().waitFor();
    await main.getByText("Oil filter", { exact: true }).waitFor();
  });

  const editOil = async (options) => {
    const session = await app.open("CONTENT", options);
    await openNav(session.page, /Catalog/);
    const main = session.page.getByRole("main");
    await main.getByRole("listitem").filter({ hasText: "Oil change" }).getByRole("button", { name: "Edit" }).click();
    return { ...session, dialog: session.page.getByRole("dialog") };
  };

  test("editing a service saves its new name, description and active state", async () => {
    const { page, requests, dialog } = await editOil();
    const name = field(dialog, /^Name/);
    assert.equal(await name.inputValue(), "Oil change");
    await name.fill("Full oil change");
    await field(dialog, /^Description/).fill("Oil and filter");
    await dialog.getByText("Active: customers can pick it").click();
    await dialog.getByText("Inactive: hidden from customers").waitFor();
    await button(dialog, "Save").click();
    await waitFor(requests, SERVICE);
    const put = lastSent(requests, SERVICE);
    assert.equal(put.path, "/api/v1/catalog/services/1");
    assert.deepEqual(JSON.parse(put.body), { name: "Full oil change", description: "Oil and filter", active: false });
    await page.getByText("Service saved.").first().waitFor();
    await dialog.waitFor({ state: "detached" });
  });

  test("a rejected service edit stays open with the server's message", async () => {
    const { dialog } = await editOil({ overrides: { [SERVICE]: conflict("A service with that name exists") } });
    await field(dialog, /^Name/).fill("Brakes");
    await button(dialog, "Save").click();
    await dialog.getByText("A service with that name exists").waitFor();
    assert.equal(await field(dialog, /^Name/).inputValue(), "Brakes");
  });

  test("a service can't be saved with an empty name", async () => {
    const { page, requests, dialog } = await editOil();
    await field(dialog, /^Name/).fill("   ");
    await button(dialog, "Save").click();
    await dialog.getByText("This can't be empty.").waitFor();
    await settle(page);
    assert.equal(sent(requests, SERVICE).length, 0);
  });

  test("the row switch brings an inactive service back", async () => {
    const { page, requests } = await app.open("CONTENT");
    await openNav(page, /Catalog/);
    const row = page.getByRole("main").getByRole("listitem").filter({ hasText: "Retired service" });
    await row.getByRole("checkbox", { name: "Off" }).click();
    await waitFor(requests, SERVICE);
    const put = lastSent(requests, SERVICE);
    assert.equal(put.path, "/api/v1/catalog/services/3");
    assert.deepEqual(JSON.parse(put.body), { name: "Retired service", description: "Retired service service", active: true });
    await page.getByText("Retired service is available again.").first().waitFor();
  });
});

describe("providers", () => {
  const document = { id: 700, type: "COMMERCIAL_REGISTER", contentType: "image/png", status: "PENDING", uploadedAt: "2026-10-29T10:00:00Z" };
  const chip = (main, group, name) => main.getByText(group, { exact: true }).locator("..").getByRole("button", { name, exact: true });

  /** Opens the provider row from the Providers page, with a provider whose state follows `state`. */
  async function openProvider(state, overrides = {}) {
    const session = await app.open("SUPPORT", {
      overrides: {
        [PROVIDER]: () => ({ data: { ...f.providerOwn, ...state } }),
        [DOCUMENTS]: { data: [document] },
        ...overrides
      }
    });
    await openNav(session.page, /^Providers/);
    const main = session.page.getByRole("main");
    await main.getByRole("button", { name: /Fast Garage/ }).click();
    await main.getByRole("heading", { name: "Fast Garage" }).first().waitFor();
    return { ...session, main, dialog: session.page.getByRole("dialog") };
  }

  test("the list starts on pending review and sends both filters", async () => {
    const { page, requests } = await app.open("SUPPORT", {
      overrides: {
        [PROVIDER_LIST]: (req) => {
          const q = new URL(req.url()).searchParams;
          return { data: f.page(q.get("verificationStatus") === "REJECTED" ? [] : [{ ...f.providerOwn, name: `${q.get("verificationStatus") ?? "Any"} ${q.get("status") ?? "any"} Garage` }]) };
        }
      }
    });
    await openNav(page, /^Providers/);
    const main = page.getByRole("main");
    const last = () => lastSent(requests, PROVIDER_LIST).query;
    await main.getByText("PENDING any Garage").waitFor();
    assert.equal(last().get("verificationStatus"), "PENDING");
    assert.equal(last().get("status"), null);

    await chip(main, "Verification", "Verified").click();
    await main.getByText("VERIFIED any Garage").waitFor();
    assert.equal(last().get("verificationStatus"), "VERIFIED");
    assert.equal(await chip(main, "Verification", "Verified").getAttribute("aria-pressed"), "true");

    await chip(main, "Account", "Suspended").click();
    await main.getByText("VERIFIED SUSPENDED Garage").waitFor();
    assert.equal(last().get("verificationStatus"), "VERIFIED");
    assert.equal(last().get("status"), "SUSPENDED");

    await chip(main, "Verification", "Any").click();
    await main.getByText("Any SUSPENDED Garage").waitFor();
    assert.equal(last().get("verificationStatus"), null);
    assert.equal(last().get("status"), "SUSPENDED");

    await chip(main, "Account", "Any").click();
    await main.getByText("Any any Garage").waitFor();
    assert.equal(last().get("status"), null);

    await chip(main, "Verification", "Rejected").click();
    await main.getByText("No providers match").waitFor();
  });

  test("opening a row loads the profile and its documents", async () => {
    const { requests, main } = await openProvider({ verificationStatus: "PENDING" });
    await waitFor(requests, PROVIDER);
    await waitFor(requests, DOCUMENTS);
    assert.equal(lastSent(requests, PROVIDER).path, "/api/v1/admin/providers/12");
    assert.equal(lastSent(requests, DOCUMENTS).path, "/api/v1/admin/providers/12/documents");
    await main.getByText("Provider #12", { exact: false }).first().waitFor();
    await main.getByText("Commercial register").first().waitFor();
    await main.getByText("Maadi branch").waitFor();
  });

  test("a provider with no documents says so", async () => {
    const { main } = await openProvider({}, { [DOCUMENTS]: { data: [] } });
    await main.getByText("No documents uploaded yet.").waitFor();
  });

  test("support verifies a pending provider with a note", async () => {
    const state = { verificationStatus: "PENDING" };
    const { page, requests, main, dialog } = await openProvider(state, {
      [VERIFICATION]: () => { state.verificationStatus = "VERIFIED"; return { data: { ...f.providerOwn, ...state } }; }
    });
    await button(main, "Verify").click();
    await field(dialog, /^Reason/).fill("Documents checked");
    await button(dialog, "Verify").click();
    await waitFor(requests, VERIFICATION);
    assert.deepEqual(bodyOf(requests, VERIFICATION), { decision: "VERIFIED", reason: "Documents checked" });
    await page.getByText("Verify: done.").first().waitFor();
    await dialog.waitFor({ state: "detached" });
    await button(main, "Verify").waitFor({ state: "detached" });
  });

  test("support rejects a provider, and the note shows after the reload", async () => {
    const state = { verificationStatus: "PENDING" };
    const { requests, main, dialog } = await openProvider(state, {
      [VERIFICATION]: () => { Object.assign(state, { verificationStatus: "REJECTED", statusReason: "ID is blurred" }); return { data: { ...f.providerOwn, ...state } }; }
    });
    await button(main, "Reject").click();
    await field(dialog, /^Reason/).fill("ID is blurred");
    await button(dialog, "Reject").click();
    await waitFor(requests, VERIFICATION);
    assert.deepEqual(bodyOf(requests, VERIFICATION), { decision: "REJECTED", reason: "ID is blurred" });
    await main.getByText("Last note: ID is blurred").waitFor();
    await button(main, "Reject").waitFor({ state: "detached" });
  });

  test("a refused verification shows the message and keeps the dialog open", async () => {
    const { page, main, dialog } = await openProvider({ verificationStatus: "PENDING" }, { [VERIFICATION]: conflict("Upload all documents first") });
    await button(main, "Verify").click();
    await button(dialog, "Verify").click();
    await page.getByText("Upload all documents first").first().waitFor();
    await button(dialog, "Verify").waitFor();
  });

  test("suspending reports withdrawn offers and won orders that need handling", async () => {
    const state = {};
    const { requests, main, dialog } = await openProvider(state, {
      [PROVIDER_STATUS]: () => {
        Object.assign(state, { status: "SUSPENDED", verificationStatus: "SUSPENDED" });
        return { data: { provider: { ...f.providerOwn, ...state }, withdrawnOffers: 2, assignedOrdersNeedingAction: 3 } };
      }
    });
    await button(main, "Suspend").click();
    await field(dialog, /^Reason/).fill("Repeated no-shows");
    await button(dialog, "Suspend").click();
    await waitFor(requests, PROVIDER_STATUS);
    assert.deepEqual(bodyOf(requests, PROVIDER_STATUS), { status: "SUSPENDED", reason: "Repeated no-shows" });
    await main.getByText("Account is now suspended. 2 pending offer(s) were withdrawn.", { exact: false }).waitFor();
    await main.getByText("3 accepted or in-progress order(s) still need handling", { exact: false }).waitFor();
    await button(main, "Reactivate").waitFor();
    await button(main, "Suspend").waitFor({ state: "detached" });
    await main.getByText("Verification is suspended with the account.", { exact: false }).waitFor();
  });

  test("banning sends BANNED and a suspended provider can be reactivated", async () => {
    const state = { status: "SUSPENDED", verificationStatus: "SUSPENDED" };
    const { requests, main, dialog } = await openProvider(state, {
      [PROVIDER_STATUS]: (req) => {
        const { status } = JSON.parse(req.postData());
        Object.assign(state, { status, verificationStatus: status === "ACTIVE" ? "VERIFIED" : "SUSPENDED" });
        return { data: { provider: { ...f.providerOwn, ...state }, withdrawnOffers: 0, assignedOrdersNeedingAction: 0 } };
      }
    });
    await button(main, "Ban").click();
    await button(dialog, "Ban").click();
    await waitFor(requests, PROVIDER_STATUS);
    assert.equal(bodyOf(requests, PROVIDER_STATUS).status, "BANNED");
    await dialog.waitFor({ state: "detached" });
    await button(main, "Ban").waitFor({ state: "detached" });
    await main.getByText("No won orders need action.", { exact: false }).waitFor();

    await button(main, "Reactivate").click();
    await button(dialog, "Reactivate").click();
    await waitFor(requests, PROVIDER_STATUS, 2);
    assert.equal(bodyOf(requests, PROVIDER_STATUS).status, "ACTIVE");
    await button(main, "Suspend").waitFor();
  });

  test("a refused status change shows the message", async () => {
    const { page, main, dialog } = await openProvider({}, { [PROVIDER_STATUS]: conflict("Provider has a hearing open") });
    await button(main, "Suspend").click();
    await button(dialog, "Suspend").click();
    await page.getByText("Provider has a hearing open").first().waitFor();
    await button(dialog, "Suspend").waitFor();
  });
});

describe("advertisements", () => {
  const openAds = async (options) => {
    const session = await app.open("CONTENT", options);
    await openNav(session.page, /Advertisements/);
    const main = session.page.getByRole("main");
    await main.getByText("Tyre week").first().waitFor();
    return { ...session, main, dialog: session.page.getByRole("dialog") };
  };
  const cardOf = (main, title) => main.locator("div").filter({ has: main.page().getByText(title, { exact: true }) }).filter({ has: main.page().getByRole("button", { name: "Delete", exact: true }) }).last();

  test("a new ad sends every field the form collects", async () => {
    const { page, requests, main, dialog } = await openAds();
    await button(main, "New ad").click();
    await field(dialog, /^Title/).fill("  Spring sale ");
    await field(dialog, /^Description/).fill("Everything half price");
    await field(dialog, /^Advertiser/).fill("Tyres Co");
    await field(dialog, /^Image link/).fill("https://example.com/a.png");
    await field(dialog, /^Link when clicked/).fill("https://example.com/sale");
    await field(dialog, /^Priority/).fill("5");
    await field(dialog, /^Starts/).fill("2027-03-01T10:00");
    await field(dialog, /^Ends/).fill("2027-03-08T10:00");
    await button(dialog, "Create ad").click();
    await waitFor(requests, AD_CREATE);
    const body = bodyOf(requests, AD_CREATE);
    assert.deepEqual(body, {
      title: "Spring sale", description: "Everything half price", imageUrl: "https://example.com/a.png", targetUrl: "https://example.com/sale",
      advertiserName: "Tyres Co", priority: 5, startAt: new Date("2027-03-01T10:00").toISOString(), endAt: new Date("2027-03-08T10:00").toISOString()
    });
    await page.getByText("Ad created.", { exact: false }).first().waitFor();
    await dialog.waitFor({ state: "detached" });
  });

  test("the ad form refuses bad input before calling the server", async () => {
    const { page, requests, main, dialog } = await openAds();
    await button(main, "New ad").click();
    await field(dialog, /^Link when clicked/).fill("example.com/sale");
    await field(dialog, /^Starts/).fill("2027-03-08T10:00");
    await field(dialog, /^Ends/).fill("2027-03-01T10:00");
    await button(dialog, "Create ad").click();
    await dialog.getByText("Give the ad a title.").waitFor();
    await dialog.getByText("Use a full link starting with https://").waitFor();
    await dialog.getByText("The end must be after the start.").waitFor();
    await settle(page);
    assert.equal(sent(requests, AD_CREATE).length, 0);
  });

  test("the server's field errors land on their fields", async () => {
    const { main, dialog } = await openAds({ overrides: { [AD_CREATE]: invalid("Some fields need fixing.", { title: "That title is taken" }) } });
    await button(main, "New ad").click();
    await field(dialog, /^Title/).fill("Spring sale");
    await button(dialog, "Create ad").click();
    await dialog.getByText("That title is taken").waitFor();
    assert.equal(await field(dialog, /^Title/).inputValue(), "Spring sale");
  });

  test("a create refused without field errors shows the message in the form", async () => {
    const { main, dialog } = await openAds({ overrides: { [AD_CREATE]: conflict("Too many active ads") } });
    await button(main, "New ad").click();
    await field(dialog, /^Title/).fill("Spring sale");
    await button(dialog, "Create ad").click();
    await dialog.getByText("Too many active ads").waitFor();
  });

  test("editing an ad starts from its values and saves to that ad", async () => {
    const { page, requests, main, dialog } = await openAds();
    await button(cardOf(main, "Tyre week"), "Edit").click();
    const title = field(dialog, /^Title/);
    assert.equal(await title.inputValue(), "Tyre week");
    assert.equal(await field(dialog, /^Advertiser/).inputValue(), "Tyres Co");
    assert.equal(await field(dialog, /^Priority/).inputValue(), "1");
    await title.fill("Tyre month");
    await field(dialog, /^Priority/).fill("9");
    await button(dialog, "Save changes").click();
    await waitFor(requests, AD_UPDATE);
    const put = lastSent(requests, AD_UPDATE);
    assert.equal(put.path, "/api/v1/admin/advertisements/600");
    const body = JSON.parse(put.body);
    assert.equal(body.title, "Tyre month");
    assert.equal(body.priority, 9);
    assert.equal(body.advertiserName, "Tyres Co");
    assert.equal(body.description, "New tyres");
    await page.getByText("Ad saved.").first().waitFor();
    await dialog.waitFor({ state: "detached" });
  });

  test("a refused edit keeps the form open with the message", async () => {
    const { main, dialog } = await openAds({ overrides: { [AD_UPDATE]: conflict("The ad changed, reload it") } });
    await button(cardOf(main, "Tyre week"), "Edit").click();
    await button(dialog, "Save changes").click();
    await dialog.getByText("The ad changed, reload it").waitFor();
  });

  test("deleting asks first, then removes that ad", async () => {
    const ads = [f.ad(), f.ad({ id: 601, title: "Old sale", status: "EXPIRED", endAt: "2026-01-01T00:00:00Z" })];
    const { page, requests, main, dialog } = await openAds({
      overrides: {
        "GET /api/v1/admin/advertisements": () => ({ data: f.page(ads) }),
        [AD_DELETE]: () => { ads.pop(); return { data: null }; }
      }
    });
    await button(cardOf(main, "Old sale"), "Delete").click();
    await dialog.getByText('Delete "Old sale"?').waitFor();
    await settle(page);
    assert.equal(sent(requests, AD_DELETE).length, 0, "nothing is deleted before confirming");
    await button(dialog, "Delete ad").click();
    await waitFor(requests, AD_DELETE);
    assert.equal(lastSent(requests, AD_DELETE).path, "/api/v1/admin/advertisements/601");
    await page.getByText("Ad deleted.").first().waitFor();
    await main.getByText("Old sale").waitFor({ state: "detached" });
  });

  test("backing out of a delete sends nothing", async () => {
    const { page, requests, main, dialog } = await openAds();
    await button(cardOf(main, "Tyre week"), "Delete").click();
    await button(dialog, "Back").click();
    await dialog.waitFor({ state: "detached" });
    await settle(page);
    assert.equal(sent(requests, AD_DELETE).length, 0);
  });

  test("a refused delete shows the message in the dialog", async () => {
    const { main, dialog } = await openAds({ overrides: { [AD_DELETE]: conflict("This ad is locked") } });
    await button(cardOf(main, "Tyre week"), "Delete").click();
    await button(dialog, "Delete ad").click();
    await dialog.getByText("This ad is locked").waitFor();
    await main.getByText("Tyre week").first().waitFor();
  });
});

describe("accounts", () => {
  const customer = f.userView("USER");
  const supportAdmin = f.userView("SUPPORT");
  const self = f.userView("SUPER");
  const byId = { 1: customer, 3: self, 4: supportAdmin };
  /** Answers the account detail by the id in the URL, so opening a row shows that person. */
  const accounts = (extra = {}) => ({
    [USER_LIST]: { data: f.page([customer, self, supportAdmin]) },
    [USER]: (req) => ({ data: byId[Number(new URL(req.url()).pathname.split("/").pop())] }),
    ...extra
  });

  const openUsers = async (role, extra) => {
    const session = await app.open(role, { overrides: accounts(extra) });
    await openNav(session.page, /^Users/);
    const main = session.page.getByRole("main");
    await main.getByRole("button", { name: "Open Mona Ali" }).waitFor();
    return { ...session, main, dialog: session.page.getByRole("dialog") };
  };
  const openAccount = async (session, name) => {
    await session.main.getByRole("button", { name: `Open ${name}` }).click();
    await session.dialog.getByText("Account status", { exact: true }).waitFor();
  };

  test("opening a row loads that account", async () => {
    const session = await openUsers("SUPPORT");
    await openAccount(session, "Mona Ali");
    assert.equal(lastSent(session.requests, USER).path, "/api/v1/admin/users/1");
    await session.dialog.getByText("user@example.com").waitFor();
    await session.dialog.getByText("#1", { exact: true }).waitFor();
    await session.dialog.getByText("Nasr City").waitFor();
  });

  test("support suspends a customer with a reason, then reactivates them", async () => {
    let status = "ACTIVE";
    const session = await openUsers("SUPPORT", {
      [USER_STATUS]: (req) => { status = JSON.parse(req.postData()).status; return { data: { ...customer, status } }; }
    });
    const { page, requests, dialog } = session;
    await openAccount(session, "Mona Ali");
    await button(dialog, "Suspend").click();
    await dialog.getByText("Suspend Mona Ali?").waitFor();
    await field(dialog, /^Reason/).fill("Abusive messages");
    await button(dialog, "Suspend account").click();
    await waitFor(requests, USER_STATUS);
    const put = lastSent(requests, USER_STATUS);
    assert.equal(put.path, "/api/v1/admin/users/1/status");
    assert.deepEqual(JSON.parse(put.body), { status: "SUSPENDED", reason: "Abusive messages" });
    await page.getByText("Mona Ali is now suspended.").first().waitFor();

    await button(dialog, "Reactivate").click();
    await button(dialog, "Reactivate").click();
    await waitFor(requests, USER_STATUS, 2);
    assert.equal(bodyOf(requests, USER_STATUS).status, "ACTIVE");
    await page.getByText("Mona Ali is now active.").first().waitFor();
  });

  test("banning without a reason sends only the status", async () => {
    const session = await openUsers("SUPPORT", { [USER_STATUS]: { data: { ...customer, status: "BANNED" } } });
    await openAccount(session, "Mona Ali");
    await button(session.dialog, "Ban").click();
    await button(session.dialog, "Ban account").click();
    await waitFor(session.requests, USER_STATUS);
    const body = bodyOf(session.requests, USER_STATUS);
    assert.equal(body.status, "BANNED");
    assert.equal(body.reason ?? null, null);
    await session.page.getByText("Mona Ali is now banned.").first().waitFor();
  });

  test("a status conflict shows the message and refetches the account", async () => {
    const session = await openUsers("SUPPORT", { [USER_STATUS]: conflict("This account changed") });
    await openAccount(session, "Mona Ali");
    const before = sent(session.requests, USER).length;
    await button(session.dialog, "Suspend").click();
    await button(session.dialog, "Suspend account").click();
    await session.dialog.getByText("This account changed").waitFor();
    await waitFor(session.requests, USER, before + 1);
  });

  test("support can't create admins, change permissions or touch an admin's status", async () => {
    const session = await openUsers("SUPPORT");
    const { main, dialog } = session;
    assert.equal(await button(main, "New admin").count(), 0);
    // Not Sam Support: that is the signed-in SUPPORT user, whose own account shows the "your own status" note instead.
    await openAccount(session, "Sara Super");
    await dialog.getByText("Admin permissions").waitFor();
    await dialog.getByText("Only a super admin can change an admin account.").waitFor();
    for (const name of ["Change permissions", "Suspend", "Ban", "Reactivate"]) assert.equal(await button(dialog, name).count(), 0, `${name} must be hidden`);
  });

  test("a super admin creates an admin", async () => {
    const session = await openUsers("SUPER", { [ADMIN_CREATE]: { data: { ...supportAdmin, id: 44, email: "new.admin@example.com" } } });
    const { page, requests, main, dialog } = session;
    const listsBefore = sent(requests, USER_LIST).length;
    await button(main, "New admin").click();
    await field(dialog, /^First name/).fill(" Nour ");
    await field(dialog, /^Last name/).fill("Adel");
    await field(dialog, /^Email/).fill("new.admin@example.com");
    await field(dialog, /^Temporary password/).fill("a-long-password-1");
    await dialog.getByRole("checkbox", { name: "Support", exact: true }).click();
    await dialog.getByRole("checkbox", { name: "Finance", exact: true }).click();
    await button(dialog, "Create admin").click();
    await waitFor(requests, ADMIN_CREATE);
    const body = bodyOf(requests, ADMIN_CREATE);
    assert.deepEqual([...body.adminRoles].sort(), ["FINANCE_ADMIN", "SUPPORT_ADMIN"]);
    delete body.adminRoles;
    assert.deepEqual(body, { firstName: "Nour", lastName: "Adel", email: "new.admin@example.com", password: "a-long-password-1" });
    await page.getByText("Admin account created for new.admin@example.com.").first().waitFor();
    await dialog.waitFor({ state: "detached" });
    await waitFor(requests, USER_LIST, listsBefore + 1);
  });

  test("the new admin form refuses bad input before calling the server", async () => {
    const session = await openUsers("SUPER");
    const { page, requests, main, dialog } = session;
    await button(main, "New admin").click();
    await field(dialog, /^Email/).fill("not-an-email");
    await field(dialog, /^Temporary password/).fill("short");
    await button(dialog, "Create admin").click();
    await dialog.getByText("Enter a first name.").waitFor();
    await dialog.getByText("Enter a valid email address.").waitFor();
    await dialog.getByText("Use at least 12 characters.").waitFor();
    await dialog.getByText("Pick at least one permission.").waitFor();
    await settle(page);
    assert.equal(sent(requests, ADMIN_CREATE).length, 0);
  });

  test("an email already in use is shown on the email field", async () => {
    const session = await openUsers("SUPER", { [ADMIN_CREATE]: { status: 409, body: failure(409, "EMAIL_ALREADY_USED", "Email taken") } });
    const { main, dialog } = session;
    await button(main, "New admin").click();
    await field(dialog, /^First name/).fill("Nour");
    await field(dialog, /^Email/).fill("support@example.com");
    await field(dialog, /^Temporary password/).fill("a-long-password-1");
    await dialog.getByRole("checkbox", { name: "Support", exact: true }).click();
    await button(dialog, "Create admin").click();
    await dialog.getByText("An account with this email already exists.").waitFor();
    await button(dialog, "Create admin").waitFor();
  });

  test("a super admin changes another admin's permissions", async () => {
    const session = await openUsers("SUPER", { [ADMIN_ROLES]: { data: { ...supportAdmin, adminRoles: ["FINANCE_ADMIN"] } } });
    const { page, requests, dialog } = session;
    await openAccount(session, "Sam Support");
    await button(dialog, "Change permissions").click();
    const support = dialog.getByRole("checkbox", { name: "Support", exact: true });
    assert.equal(await support.isChecked(), true);
    await support.click();
    await dialog.getByRole("checkbox", { name: "Finance", exact: true }).click();
    await button(dialog, "Save permissions").click();
    await waitFor(requests, ADMIN_ROLES);
    const put = lastSent(requests, ADMIN_ROLES);
    assert.equal(put.path, "/api/v1/admin/users/4/admin-roles");
    assert.deepEqual(JSON.parse(put.body), { adminRoles: ["FINANCE_ADMIN"] });
    await page.getByText("Permissions updated. Sam Support has to sign in again.").first().waitFor();
  });

  test("permissions can't be saved empty", async () => {
    const session = await openUsers("SUPER");
    const { page, requests, dialog } = session;
    await openAccount(session, "Sam Support");
    await button(dialog, "Change permissions").click();
    await dialog.getByRole("checkbox", { name: "Support", exact: true }).click();
    await button(dialog, "Save permissions").click();
    await dialog.getByText("Pick at least one permission.").waitFor();
    await settle(page);
    assert.equal(sent(requests, ADMIN_ROLES).length, 0);
  });

  test("a refused permission change shows the message", async () => {
    const session = await openUsers("SUPER", { [ADMIN_ROLES]: conflict("Keep at least one super admin") });
    const { dialog } = session;
    await openAccount(session, "Sam Support");
    await button(dialog, "Change permissions").click();
    await dialog.getByRole("checkbox", { name: "Finance", exact: true }).click();
    await button(dialog, "Save permissions").click();
    await dialog.getByText("Keep at least one super admin").waitFor();
  });

  test("a super admin can't lock themselves out", async () => {
    const session = await openUsers("SUPER");
    const { dialog } = session;
    await openAccount(session, "Sara Super");
    await dialog.getByText("You can't change your own account status.").waitFor();
    await button(dialog, "Change permissions").click();
    assert.equal(await dialog.getByRole("checkbox", { name: "Super admin", exact: true }).isDisabled(), true);
    await dialog.getByText("You can't remove your own super admin permission.").waitFor();
  });

  test("a super admin can change another admin's status", async () => {
    const session = await openUsers("SUPER", { [USER_STATUS]: { data: { ...supportAdmin, status: "SUSPENDED" } } });
    await openAccount(session, "Sam Support");
    await button(session.dialog, "Suspend").click();
    await button(session.dialog, "Suspend account").click();
    await waitFor(session.requests, USER_STATUS);
    assert.equal(lastSent(session.requests, USER_STATUS).path, "/api/v1/admin/users/4/status");
  });
});

describe("audit log", () => {
  const openAudit = async (role = "SUPPORT", options) => {
    const session = await app.open(role, options);
    await openNav(session.page, /^Audit log/);
    const main = session.page.getByRole("main");
    await main.getByText("signed in").waitFor();
    return { ...session, main };
  };

  test("each filter sends its parameter, and Clear drops them all", async () => {
    const { requests, main } = await openAudit();
    const first = lastSent(requests, AUDIT).query;
    for (const key of ["action", "entityType", "entityId", "actorUserId"]) assert.equal(first.get(key), null);

    await field(main, /^Action/).selectOption({ label: "Provider approved" });
    await field(main, /^Record type/).selectOption({ label: "Payment" });
    await field(main, /^Record id/).fill("80");
    await field(main, /^Actor account id/).fill("7");
    const count = sent(requests, AUDIT).length;
    await button(main, "Apply filters").click();
    await waitFor(requests, AUDIT, count + 1);
    const q = lastSent(requests, AUDIT).query;
    assert.equal(q.get("action"), "PROVIDER_APPROVED");
    assert.equal(q.get("entityType"), "PAYMENT");
    assert.equal(q.get("entityId"), "80");
    assert.equal(q.get("actorUserId"), "7");

    await button(main, "Clear").click();
    await waitFor(requests, AUDIT, count + 2);
    const cleared = lastSent(requests, AUDIT).query;
    for (const key of ["action", "entityType", "entityId", "actorUserId"]) assert.equal(cleared.get(key), null);
  });

  for (const [label, act, key, expected] of [
    ["action", (main) => field(main, /^Action/).selectOption({ label: "Login failed" }), "action", "LOGIN_FAILED"],
    ["record type", (main) => field(main, /^Record type/).selectOption({ label: "Dispute" }), "entityType", "DISPUTE"],
    ["record id", (main) => field(main, /^Record id/).fill("42"), "entityId", "42"],
    ["actor", (main) => field(main, /^Actor account id/).fill("9"), "actorUserId", "9"]
  ]) {
    test(`filtering by ${label} alone sends only ${key}`, async () => {
      const { requests, main } = await openAudit();
      await act(main);
      const count = sent(requests, AUDIT).length;
      await button(main, "Apply filters").click();
      await waitFor(requests, AUDIT, count + 1);
      const q = lastSent(requests, AUDIT).query;
      for (const other of ["action", "entityType", "entityId", "actorUserId"]) assert.equal(q.get(other), other === key ? expected : null);
    });
  }

  test("a row narrows the list to its actor", async () => {
    const { requests, main } = await openAudit();
    const count = sent(requests, AUDIT).length;
    await main.getByRole("button", { name: "Show everything account #1 did" }).click();
    await waitFor(requests, AUDIT, count + 1);
    assert.equal(lastSent(requests, AUDIT).query.get("actorUserId"), "1");
    await main.page().waitForFunction(() => [...document.querySelectorAll("main input")].some((i) => i.value === "1"));
  });

  test("finance can read the audit log, and a filter with no hits says so", async () => {
    const { requests, main } = await openAudit("FINANCE", {
      overrides: { [AUDIT]: (req) => ({ data: f.page(new URL(req.url()).searchParams.get("action") ? [] : [f.auditLog]) }) }
    });
    await field(main, /^Action/).selectOption({ label: "Register" });
    await button(main, "Apply filters").click();
    await main.getByText("No entries match these filters").waitFor();
    assert.equal(lastSent(requests, AUDIT).query.get("action"), "REGISTER");
  });

  test("a failed read offers a retry", async () => {
    const { page } = await app.open("SUPPORT", { overrides: { [AUDIT]: { status: 500, body: failure(500, "INTERNAL_ERROR", "boom") } } });
    await openNav(page, /^Audit log/);
    await page.getByRole("main").getByRole("button", { name: /retry|try again/i }).first().waitFor();
  });
});

describe("fraud flags", () => {
  const flag = { ...f.fraudFlag, subjectUserId: 1 };
  const openFlags = async (role = "SUPPORT", overrides = {}) => {
    const session = await app.open(role, { overrides: { [FLAGS]: () => ({ data: f.page([flag]) }), ...overrides } });
    await openNav(session.page, /^Fraud flags/);
    const main = session.page.getByRole("main");
    await main.getByText("Repeated payment proofs").waitFor();
    return { ...session, main, dialog: session.page.getByRole("dialog") };
  };

  test("the tabs send the status they show", async () => {
    const { requests, main } = await openFlags();
    assert.equal(lastSent(requests, FLAGS).query.get("status"), "OPEN");
    await button(main, "Reviewed").click();
    await until(() => lastSent(requests, FLAGS).query.get("status") === "REVIEWED");
    await button(main, "Dismissed").click();
    await until(() => lastSent(requests, FLAGS).query.get("status") === "DISMISSED");
    await button(main, "Open").click();
    await until(() => lastSent(requests, FLAGS).query.get("status") === "OPEN");
  });

  test("an empty tab says so and a decided flag offers no decision", async () => {
    const { main } = await openFlags("SUPPORT", {
      [FLAGS]: (req) => {
        const status = new URL(req.url()).searchParams.get("status");
        return { data: f.page(status === "DISMISSED" ? [] : [{ ...flag, status, reviewedAt: status === "REVIEWED" ? "2026-10-29T10:00:00Z" : null, reviewedBy: 3 }]) };
      }
    });
    await button(main, "Mark reviewed").waitFor();
    await button(main, "Reviewed").click();
    await main.getByText("by admin #3", { exact: false }).waitFor();
    assert.equal(await button(main, "Mark reviewed").count(), 0);
    await button(main, "Dismissed").click();
    await main.getByText("No dismissed flags").waitFor();
  });

  test("support marks a flag reviewed and it leaves the open list", async () => {
    const flags = [flag];
    const { page, requests, main, dialog } = await openFlags("SUPPORT", {
      [FLAGS]: () => ({ data: f.page(flags) }),
      [FLAG_REVIEW]: () => { flags.pop(); return { data: { ...flag, status: "REVIEWED" } }; }
    });
    await button(main, "Mark reviewed").click();
    await dialog.getByText("Mark this flag as reviewed?").waitFor();
    await button(dialog, "Mark reviewed").click();
    await waitFor(requests, FLAG_REVIEW);
    const post = lastSent(requests, FLAG_REVIEW);
    assert.equal(post.path, "/api/v1/admin/fraud-flags/810/review");
    assert.equal(post.query.get("status"), "REVIEWED");
    await page.getByText("Flag marked as reviewed.").first().waitFor();
    await main.getByText("No open flags").waitFor();
  });

  test("finance dismisses a flag, and can't open the account", async () => {
    const { page, requests, main, dialog } = await openFlags("FINANCE", { [FLAG_REVIEW]: { data: { ...flag, status: "DISMISSED" } } });
    assert.equal(await button(main, "View account").count(), 0);
    await button(main, "Their activity").waitFor();
    await button(main, "Dismiss flag").click();
    await dialog.getByText("Dismiss this flag?").waitFor();
    await button(dialog, "Dismiss flag").click();
    await waitFor(requests, FLAG_REVIEW);
    assert.equal(lastSent(requests, FLAG_REVIEW).query.get("status"), "DISMISSED");
    await page.getByText("Flag dismissed.").first().waitFor();
  });

  test("a refused review shows the message in the dialog", async () => {
    const { main, dialog } = await openFlags("SUPPORT", { [FLAG_REVIEW]: conflict("Someone already decided this flag") });
    await button(main, "Mark reviewed").click();
    await button(dialog, "Mark reviewed").click();
    await dialog.getByText("Someone already decided this flag").waitFor();
  });

  test("support opens the flagged account", async () => {
    const { requests, main, dialog } = await openFlags("SUPPORT", { [USER]: { data: f.userView("USER") } });
    await button(main, "View account").click();
    await dialog.getByText("user@example.com").first().waitFor();
    assert.equal(lastSent(requests, USER).path, "/api/v1/admin/users/1");
  });

  test("their activity opens the audit log filtered to that account", async () => {
    const { requests, main } = await openFlags("SUPPORT");
    const count = sent(requests, AUDIT).length;
    await button(main, "Their activity").click();
    await waitFor(requests, AUDIT, count + 1);
    assert.equal(lastSent(requests, AUDIT).query.get("actorUserId"), "1");
    await main.page().waitForFunction(() => [...document.querySelectorAll("main input")].some((i) => i.value === "1"));
  });
});
