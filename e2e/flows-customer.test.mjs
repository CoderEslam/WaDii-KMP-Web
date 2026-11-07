// Customer flows, driven through the UI: sign-up and sign-in, profile, marketplace, orders, chat, calls, notifications, ads.
import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { ad, appointment, call, callSession, offer, order, page as pageOf, promo, rating, userView } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const api = (method, path) => `${method} /api/v1${path}`;
const sent = (requests, method, path) => requests.filter((r) => r.normalized === api(method, path));
const fails = (status, code, message, details) => ({ status, body: failure(status, code, message, details) });
const main = (page) => page.getByRole("main");
const png = { name: "photo.png", mimeType: "image/png", buffer: Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==", "base64") };
const textFile = { name: "notes.txt", mimeType: "text/plain", buffer: Buffer.from("not an image") };

async function pick(page, action, file) {
  const [chooser] = await Promise.all([page.waitForEvent("filechooser"), action()]);
  await chooser.setFiles(file);
}

// ── Sign-up and sign-in ─────────────────────────────────────────────────────────────────────────────

async function signUpForm(role, overrides) {
  const session = await app.open(role, { signedIn: false, overrides });
  await session.page.getByRole("button", { name: "Create an account" }).click();
  return session;
}

async function fillAccount(page) {
  await field(page, /^First name/).fill("Mona");
  await field(page, /^Last name/).fill("Ali");
  await field(page, /^Email/).fill("mona@example.com");
  await field(page, /^Phone/).fill("+201001234567");
  await field(page, /^Password/).fill("secret-pass");
}

async function chooseCity(page) {
  await field(page, /^Province/).selectOption({ label: "Cairo" });
  await field(page, /^City/).selectOption({ label: "Nasr City" });
}

test("a customer signs up through the country, province and city cascade", async () => {
  const { page, requests } = await signUpForm("USER");
  await fillAccount(page);
  await chooseCity(page);
  await page.getByRole("button", { name: "Create account", exact: true }).click();
  await page.getByText("Hi Mona").waitFor();
  assert.equal(sent(requests, "GET", "/catalog/countries").length, 1);
  assert.equal(sent(requests, "GET", "/catalog/countries/{id}/provinces")[0].path, "/api/v1/catalog/countries/1/provinces");
  assert.equal(sent(requests, "GET", "/catalog/provinces/{id}/cities")[0].path, "/api/v1/catalog/provinces/2/cities");
  const body = JSON.parse(sent(requests, "POST", "/auth/register")[0].body);
  assert.equal(body.firstName, "Mona");
  assert.equal(body.lastName, "Ali");
  assert.equal(body.email, "mona@example.com");
  assert.equal(body.password, "secret-pass");
  assert.equal(body.phone, "+201001234567");
  assert.equal(body.cityId, 3);
  assert.equal(body.userType, 0);
});

test("sign-up without a city or a valid email sends nothing and says what's missing", async () => {
  const { page, requests } = await signUpForm("USER");
  await field(page, /^First name/).fill("Mona");
  await field(page, /^Email/).fill("nope");
  await field(page, /^Password/).fill("short");
  await page.getByRole("button", { name: "Create account", exact: true }).click();
  await page.getByText("Enter a valid email address.").waitFor();
  await page.getByText("Use at least 8 characters.").waitFor();
  await page.getByText("Choose your city.").waitFor();
  assert.equal(sent(requests, "POST", "/auth/register").length, 0);
});

test("an email that's already used shows the conflict and keeps the form", async () => {
  const { page } = await signUpForm("USER", { [api("POST", "/auth/register")]: fails(409, "EMAIL_ALREADY_USED", "Email exists") });
  await fillAccount(page);
  await chooseCity(page);
  await page.getByRole("button", { name: "Create account", exact: true }).click();
  await page.getByText("An account with this email already exists.").waitFor();
  assert.equal(await field(page, /^Email/).inputValue(), "mona@example.com");
});

test("a provider signs up with a workshop name and reaches the workspace", async () => {
  const { page, requests } = await signUpForm("PROVIDER");
  await page.getByRole("radio", { name: /I run a workshop/ }).click();
  await fillAccount(page);
  await chooseCity(page);
  await page.getByRole("button", { name: "Create provider account" }).click();
  await page.getByText("Enter your workshop or shop name.").waitFor();
  assert.equal(sent(requests, "POST", "/auth/register").length, 0);
  await field(page, /^Workshop name/).fill("Fast Garage");
  await page.getByRole("button", { name: "Create provider account" }).click();
  await page.getByRole("button", { name: /Invited orders/ }).first().waitFor();
  const body = JSON.parse(sent(requests, "POST", "/auth/register")[0].body);
  assert.equal(body.userType, 1);
  assert.equal(body.providerName, "Fast Garage");
});

test("signing in sends the credentials and opens the home screen", async () => {
  const { page, requests } = await app.open("USER", { signedIn: false });
  await field(page, /^Email/).fill("user@example.com");
  await field(page, /^Password/).fill("secret-pass");
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.getByText("Hi Mona").waitFor();
  const body = JSON.parse(sent(requests, "POST", "/auth/login")[0].body);
  assert.equal(body.email, "user@example.com");
  assert.equal(body.password, "secret-pass");
});

test("wrong credentials stay on the sign-in form with a clear message", async () => {
  const { page } = await app.open("USER", { signedIn: false, overrides: { [api("POST", "/auth/login")]: fails(401, "INVALID_CREDENTIALS", "Bad credentials") } });
  await field(page, /^Email/).fill("user@example.com");
  await field(page, /^Password/).fill("wrong-pass");
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.getByText("That email and password don't match.").waitFor();
  assert.equal(await page.getByRole("button", { name: "Sign in", exact: true }).count(), 1);
});

// ── Profile ─────────────────────────────────────────────────────────────────────────────────────────

async function profile(overrides) {
  const session = await app.open("USER", { overrides });
  await session.page.getByRole("button", { name: "Open profile" }).click();
  await main(session.page).getByText("Personal details").waitFor();
  return session;
}

test("sign out everywhere asks first, then returns to sign-in with the reason", async () => {
  const { page, requests } = await profile();
  await main(page).getByRole("button", { name: "Sign out everywhere" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Back" }).click();
  await dialog.waitFor({ state: "hidden" });
  assert.equal(sent(requests, "POST", "/auth/logout-all").length, 0);
  await main(page).getByRole("button", { name: "Sign out everywhere" }).click();
  await dialog.getByRole("button", { name: "Sign out everywhere" }).click();
  await page.getByText("You were signed out on every device.").waitFor();
  await page.getByRole("button", { name: "Sign in", exact: true }).waitFor();
  assert.equal(sent(requests, "POST", "/auth/logout-all").length, 1);
});

test("if signing out everywhere fails, the session stays and the error shows", async () => {
  const { page } = await profile({ [api("POST", "/auth/logout-all")]: fails(500, "INTERNAL_ERROR", "Broken") });
  await main(page).getByRole("button", { name: "Sign out everywhere" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Sign out everywhere" }).click();
  await page.getByText("The server had a problem. Please try again in a moment.").first().waitFor();
  await main(page).getByText("Personal details").waitFor();
});

test("a new profile photo and cover image upload and confirm", async () => {
  const { page, requests } = await profile({ [api("POST", "/users/me/image")]: { data: { ...userView("USER"), image: "me.png" } } });
  await pick(page, () => main(page).getByRole("button", { name: "Change profile photo" }).click(), png);
  await main(page).getByText("Uploaded").waitFor();
  assert.equal(sent(requests, "POST", "/users/me/image").length, 1);
  assert.match(String(sent(requests, "POST", "/users/me/image")[0].body), /name="?file"?/);
  await pick(page, () => main(page).getByRole("button", { name: "Change cover image" }).click(), png);
  await until(() => sent(requests, "POST", "/users/me/background-image").length === 1, "the cover image wasn't sent");
  await main(page).getByText("Uploaded").nth(1).waitFor();
});

test("a profile picture of the wrong type is refused without a request", async () => {
  const { page, requests } = await profile();
  await pick(page, () => main(page).getByRole("button", { name: "Change profile photo" }).click(), textFile);
  await main(page).getByText("Use a JPG, PNG, WebP or GIF image.").waitFor();
  assert.equal(sent(requests, "POST", "/users/me/image").length, 0);
});

test("a server refusal of a cover image shows its message", async () => {
  const { page } = await profile({ [api("POST", "/users/me/background-image")]: fails(422, "FILE_CONTENT_MISMATCH", "Mismatch") });
  await pick(page, () => main(page).getByRole("button", { name: "Change cover image" }).click(), png);
  await main(page).getByText("That file's content doesn't match its type.").waitFor();
});

test("applying as a provider sends the workshop and signs out for a new session", async () => {
  const { page, requests } = await profile();
  await main(page).getByRole("button", { name: "Apply as a provider" }).click();
  await main(page).getByText("Enter your workshop name.").waitFor();
  assert.equal(sent(requests, "POST", "/providers/apply").length, 0);
  await field(main(page), /^Workshop name/).fill("Fast Garage");
  await field(main(page), /^About the workshop/).fill("Brakes since 2010");
  await main(page).getByRole("button", { name: "Apply as a provider" }).click();
  await page.getByText(/Your workshop "Fast Garage" was created and is waiting for verification/).waitFor();
  await page.getByRole("button", { name: "Sign in", exact: true }).waitFor();
  assert.deepEqual(JSON.parse(sent(requests, "POST", "/providers/apply")[0].body), { name: "Fast Garage", description: "Brakes since 2010" });
});

test("applying twice shows the conflict and stays on the profile", async () => {
  const { page } = await profile({ [api("POST", "/providers/apply")]: fails(409, "PROVIDER_ALREADY_EXISTS", "Exists") });
  await field(main(page), /^Workshop name/).fill("Fast Garage");
  await main(page).getByRole("button", { name: "Apply as a provider" }).click();
  await main(page).getByText("You already have a provider profile.").waitFor();
});

// ── Following ───────────────────────────────────────────────────────────────────────────────────────

const notFollowing = { [api("GET", "/users/me/following")]: { data: pageOf([]) } };

async function providerPage(overrides) {
  const session = await app.open("USER", { overrides });
  await openNav(session.page, /^Providers$/);
  await session.page.getByRole("link", { name: "Open Fast Garage" }).first().click();
  await until(() => sent(session.requests, "GET", "/users/me/following").length > 0, "follow state wasn't read");
  return session;
}

test("following then unfollowing a provider from their page", async () => {
  const { page, requests } = await providerPage(notFollowing);
  await main(page).getByRole("button", { name: "Follow", exact: true }).click();
  await main(page).getByRole("button", { name: "Following", exact: true }).waitFor();
  await page.getByText("You follow this provider").first().waitFor();
  assert.equal(sent(requests, "POST", "/providers/{id}/follow")[0].path, "/api/v1/providers/12/follow");
  await main(page).getByRole("button", { name: "Following", exact: true }).click();
  await main(page).getByRole("button", { name: "Follow", exact: true }).waitFor();
  await page.getByText("Unfollowed").first().waitFor();
  assert.equal(sent(requests, "DELETE", "/providers/{id}/follow")[0].path, "/api/v1/providers/12/follow");
});

test("a refused follow leaves the button as it was and says why", async () => {
  const { page } = await providerPage({ ...notFollowing, [api("POST", "/providers/{id}/follow")]: fails(403, "ACCESS_DENIED", "No") });
  await main(page).getByRole("button", { name: "Follow", exact: true }).click();
  await page.getByText("You don't have permission to do that.").first().waitFor();
  await main(page).getByRole("button", { name: "Follow", exact: true }).waitFor();
});

test("a provider already followed elsewhere reads as followed after the 409", async () => {
  const { page } = await providerPage({ ...notFollowing, [api("POST", "/providers/{id}/follow")]: fails(409, "ALREADY_FOLLOWING", "Already") });
  await main(page).getByRole("button", { name: "Follow", exact: true }).click();
  await main(page).getByRole("button", { name: "Following", exact: true }).waitFor();
});

test("unfollowing from the Following list removes the provider", async () => {
  const { page, requests } = await app.open("USER");
  await openNav(page, /^Following$/);
  await main(page).getByRole("button", { name: "Unfollow" }).click();
  await page.getByText("Unfollowed Fast Garage").first().waitFor();
  await main(page).getByText("You don't follow anyone yet").waitFor();
  assert.equal(sent(requests, "DELETE", "/providers/{id}/follow").length, 1);
});

// ── Saved offers ────────────────────────────────────────────────────────────────────────────────────

test("saving an offer marks it, and saving again removes it", async () => {
  const { page, requests } = await app.open("USER");
  await openNav(page, /^Offers$/);
  await main(page).getByRole("button", { name: "Save this offer" }).click();
  await page.getByText("Offer saved").first().waitFor();
  const saved = main(page).getByRole("button", { name: "Remove from saved offers" });
  assert.equal(await saved.getAttribute("aria-pressed"), "true");
  assert.equal(sent(requests, "POST", "/offers/{id}/save")[0].path, "/api/v1/offers/500/save");
  await saved.click();
  await main(page).getByRole("button", { name: "Save this offer" }).waitFor();
  assert.equal(sent(requests, "DELETE", "/offers/{id}/save")[0].path, "/api/v1/offers/500/save");
});

test("an offer saved on another device reads as saved after the 409", async () => {
  const { page } = await app.open("USER", { overrides: { [api("POST", "/offers/{id}/save")]: fails(409, "OFFER_ALREADY_SAVED", "Already") } });
  await openNav(page, /^Offers$/);
  await main(page).getByRole("button", { name: "Save this offer" }).click();
  await main(page).getByRole("button", { name: "Remove from saved offers" }).waitFor();
});

test("a failed save stays unsaved and shows the error", async () => {
  const { page } = await app.open("USER", { overrides: { [api("POST", "/offers/{id}/save")]: fails(500, "INTERNAL_ERROR", "Broken") } });
  await openNav(page, /^Offers$/);
  await main(page).getByRole("button", { name: "Save this offer" }).click();
  await page.getByText("The server had a problem. Please try again in a moment.").first().waitFor();
  await main(page).getByRole("button", { name: "Save this offer" }).waitFor();
});

test("the saved offers list shows what was kept and removes one", async () => {
  const { page, requests } = await app.open("USER");
  await openNav(page, /^Saved offers$/);
  await main(page).getByText("Winter oil deal").waitFor();
  assert.ok(sent(requests, "GET", "/users/me/saved-offers").length > 0);
  await main(page).getByRole("button", { name: "Remove from saved offers" }).click();
  await main(page).getByText("No saved offers").waitFor();
  assert.equal(sent(requests, "DELETE", "/offers/{id}/save").length, 1);
});

test("a failed removal keeps the saved offer listed", async () => {
  const { page } = await app.open("USER", { overrides: { [api("DELETE", "/offers/{id}/save")]: fails(500, "INTERNAL_ERROR", "Broken"), [api("GET", "/users/me/saved-offers")]: { data: pageOf([promo({ saved: true })]) } } });
  await openNav(page, /^Saved offers$/);
  await main(page).getByRole("button", { name: "Remove from saved offers" }).click();
  await page.getByText("The server had a problem. Please try again in a moment.").first().waitFor();
  await main(page).getByText("Winter oil deal").waitFor();
});

// ── Creating an order ───────────────────────────────────────────────────────────────────────────────

const created = (over = {}) => order("CUSTOMER", { id: 11, status: "QUOTING", acceptedProviderId: null, acceptedResponseId: null, acceptedAt: null, ...over });
const openCreated = { [api("GET", "/orders/{id}")]: { data: created() }, [api("GET", "/orders/{id}/responses")]: { data: pageOf([]) } };

async function newOrderForm(overrides) {
  const session = await app.open("USER", { overrides: { ...openCreated, ...overrides } });
  await main(session.page).getByRole("button", { name: "Start a request" }).click();
  await main(session.page).getByRole("button", { name: "Oil change" }).waitFor();
  return session;
}

async function fillOrder(page) {
  await field(main(page), /^Car type/).selectOption({ label: "Toyota" });
  await field(main(page), /^Car description/).fill("Toyota Corolla 2018");
  await main(page).getByRole("button", { name: "Oil change" }).click();
  await field(main(page), /^Preferred day/).fill("2030-03-04");
  await field(main(page), /^Address/).fill("Nasr City");
  await field(main(page), /^Anything else providers should know/).fill("Noise when braking");
}

test("a customer creates an order with a suggested part and a photo", async () => {
  const { page, requests } = await newOrderForm();
  assert.equal(sent(requests, "GET", "/catalog/car-types").length, 1);
  assert.equal(sent(requests, "GET", "/catalog/spare-parts").length, 1);
  await fillOrder(page);
  await main(page).getByRole("button", { name: "Brake pads" }).click();
  await pick(page, () => main(page).getByRole("button", { name: "Add a file" }).click(), png);
  await main(page).getByText("photo.png").waitFor();
  await main(page).getByRole("button", { name: "Send order", exact: true }).click();
  await page.getByText("Order #11 created.").first().waitFor();
  await main(page).getByRole("heading", { name: "Order #11" }).waitFor();
  assert.deepEqual(JSON.parse(sent(requests, "POST", "/orders")[0].body), {
    carTypeId: 1, carDescription: "Toyota Corolla 2018", requestedDate: "2030-03-04", address: "Nasr City",
    comment: "Noise when braking", serviceIds: [1], spareParts: ["Brake pads"]
  });
  assert.equal(sent(requests, "POST", "/orders/{id}/attachments")[0].path, "/api/v1/orders/11/attachments");
});

test("an incomplete order is held back with field messages", async () => {
  const { page, requests } = await newOrderForm();
  await main(page).getByRole("button", { name: "Send order", exact: true }).click();
  await main(page).getByText("Pick at least one service.").waitFor();
  await main(page).getByText(/^Describe the car/).waitFor();
  assert.equal(sent(requests, "POST", "/orders").length, 0);
});

test("a server validation error keeps the input and marks the field", async () => {
  const { page } = await newOrderForm({ [api("POST", "/orders")]: fails(422, "VALIDATION_FAILED", "Some fields need fixing.", { carDescription: "Too vague" }) });
  await fillOrder(page);
  await main(page).getByRole("button", { name: "Send order", exact: true }).click();
  await main(page).getByText("The order wasn't created").waitFor();
  await main(page).getByText("Too vague").first().waitFor();
  assert.equal(await field(main(page), /^Car description/).inputValue(), "Toyota Corolla 2018");
});

test("a file that fails to upload doesn't lose the created order", async () => {
  const { page } = await newOrderForm({ [api("POST", "/orders/{id}/attachments")]: fails(413, "PAYLOAD_TOO_LARGE", "Too big") });
  await fillOrder(page);
  await pick(page, () => main(page).getByRole("button", { name: "Add a file" }).click(), png);
  await main(page).getByText("photo.png").waitFor();
  await main(page).getByRole("button", { name: "Send order", exact: true }).click();
  await page.getByText("Order #11 created, but 1 file didn't upload. Add it again from the order.").first().waitFor();
  await main(page).getByRole("heading", { name: "Order #11" }).waitFor();
});

// ── One order ───────────────────────────────────────────────────────────────────────────────────────

const quoting = (over = {}) => order("CUSTOMER", { status: "QUOTING", acceptedProviderId: null, acceptedResponseId: null, acceptedAt: null, ...over });
const pending = offer({ status: "PENDING" });

async function openOrder(overrides) {
  const session = await app.open("USER", { overrides });
  await openNav(session.page, /My orders/);
  await main(session.page).getByText("Toyota Corolla 2018").first().click();
  await main(session.page).getByRole("heading", { name: "Order #10" }).waitFor();
  return session;
}

const openTab = (page, name) => main(page).getByRole("button", { name, exact: true }).click();

test("a customer edits an order before any offer, and only changes are sent", async () => {
  const { page, requests } = await openOrder({ [api("GET", "/orders/{id}")]: { data: quoting() }, [api("GET", "/orders/{id}/responses")]: { data: pageOf([]) } });
  await main(page).getByRole("button", { name: "Edit order" }).click();
  const dialog = page.getByRole("dialog");
  await field(dialog, /^Address/).fill("Maadi");
  await dialog.getByRole("button", { name: "Save changes" }).click();
  await page.getByText("Order updated.").first().waitFor();
  await dialog.waitFor({ state: "hidden" });
  const patch = sent(requests, "PATCH", "/orders/{id}")[0];
  assert.equal(patch.path, "/api/v1/orders/10");
  assert.deepEqual(JSON.parse(patch.body), { address: "Maadi" });
});

test("a server refusal of an edit stays in the dialog on the field", async () => {
  const { page } = await openOrder({
    [api("GET", "/orders/{id}")]: { data: quoting() },
    [api("GET", "/orders/{id}/responses")]: { data: pageOf([]) },
    [api("PATCH", "/orders/{id}")]: fails(422, "VALIDATION_FAILED", "Some fields need fixing.", { address: "Outside the service area" })
  });
  await main(page).getByRole("button", { name: "Edit order" }).click();
  const dialog = page.getByRole("dialog");
  await field(dialog, /^Address/).fill("Mars");
  await dialog.getByRole("button", { name: "Save changes" }).click();
  await dialog.getByText("Outside the service area").waitFor();
  assert.equal(await field(dialog, /^Address/).inputValue(), "Mars");
});

test("an order with offers can't be edited any more", async () => {
  const { page } = await openOrder({ [api("GET", "/orders/{id}")]: { data: quoting() }, [api("GET", "/orders/{id}/responses")]: { data: pageOf([pending]) } });
  await main(page).getByRole("button", { name: "Cancel order" }).waitFor();
  assert.equal(await main(page).getByRole("button", { name: "Edit order" }).count(), 0);
});

test("canceling sends the reason, then the cancellation record shows", async () => {
  let canceled = false;
  const { page, requests } = await openOrder({
    [api("GET", "/orders/{id}")]: () => ({ data: order("CUSTOMER", canceled ? { status: "CANCELED", canceledAt: "2026-10-30T10:00:00Z" } : {}) }),
    [api("POST", "/orders/{id}/cancel")]: () => { canceled = true; return { data: { order: order("CUSTOMER", { status: "CANCELED" }), refundIds: [95] } }; }
  });
  await main(page).getByRole("button", { name: "Cancel order" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.locator("select").first().waitFor();
  await field(dialog, /^Reason/).selectOption({ label: "Changed my mind" });
  await field(dialog, /^Details/).fill("Found a closer workshop");
  await dialog.getByRole("button", { name: "Cancel order", exact: true }).click();
  await page.getByText("Order canceled. 1 refund was created; see Payments.").first().waitFor();
  await main(page).getByText("Reason: Changed my mind").waitFor();
  assert.deepEqual(JSON.parse(sent(requests, "POST", "/orders/{id}/cancel")[0].body), { reasonId: 1, reason: "Found a closer workshop" });
  assert.equal(sent(requests, "GET", "/orders/{id}/cancellation")[0].path, "/api/v1/orders/10/cancellation");
});

test("canceling an order that moved on reloads it instead of pretending", async () => {
  const { page, requests } = await openOrder({ [api("POST", "/orders/{id}/cancel")]: fails(409, "ORDER_INVALID_STATE", "Moved on") });
  const before = sent(requests, "GET", "/orders/{id}").length;
  await main(page).getByRole("button", { name: "Cancel order" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Cancel order", exact: true }).click();
  await page.getByText("This order has moved on. We reloaded it.").first().waitFor();
  await dialog.waitFor({ state: "hidden" });
  await until(() => sent(requests, "GET", "/orders/{id}").length > before, "the order wasn't re-read");
});

test("attachments show through the private file endpoint, and a new one uploads", async () => {
  const { page, requests } = await openOrder();
  await openTab(page, "Attachments");
  await main(page).getByAltText("Attachment 900").waitFor();
  assert.equal(sent(requests, "GET", "/orders/{id}/attachments/{id}/file")[0].path, "/api/v1/orders/10/attachments/900/file");
  await pick(page, () => main(page).getByRole("button", { name: "Add a file" }).click(), png);
  await main(page).getByText("Uploaded").waitFor();
  assert.equal(sent(requests, "POST", "/orders/{id}/attachments")[0].path, "/api/v1/orders/10/attachments");
});

test("an attachment the server won't serve says so", async () => {
  const { page } = await openOrder({ [api("GET", "/orders/{id}/attachments/{id}/file")]: fails(403, "ACCESS_DENIED", "No") });
  await openTab(page, "Attachments");
  await main(page).getByText("Can't open this file").waitFor();
});

test("an attachment of the wrong type or refused by the server shows why", async () => {
  const { page, requests, live } = await openOrder();
  await openTab(page, "Attachments");
  await pick(page, () => main(page).getByRole("button", { name: "Add a file" }).click(), textFile);
  await main(page).getByText("notes.txt: only JPG, PNG, WEBP or PDF files.").waitFor();
  assert.equal(sent(requests, "POST", "/orders/{id}/attachments").length, 0);
  live.overrides[api("POST", "/orders/{id}/attachments")] = fails(422, "FILE_TYPE_NOT_ALLOWED", "No");
  await pick(page, () => main(page).getByRole("button", { name: "Add a file" }).click(), png);
  await main(page).getByText("That file type isn't allowed here.").waitFor();
});

function offerOverrides() {
  const state = { accepted: false, declined: false };
  return {
    state,
    overrides: {
      [api("GET", "/orders/{id}")]: () => ({ data: state.accepted ? order("CUSTOMER") : quoting() }),
      [api("GET", "/orders/{id}/responses")]: () => ({ data: pageOf([offer({ status: state.accepted ? "ACCEPTED" : state.declined ? "DECLINED" : "PENDING" })]) }),
      [api("POST", "/responses/{id}/accept")]: () => { state.accepted = true; return { data: { accepted: offer(), orderId: 10, paymentId: 80, conversationId: 200 } }; },
      [api("POST", "/responses/{id}/decline")]: () => { state.declined = true; return { data: offer({ status: "DECLINED" }) }; }
    }
  };
}

test("accepting a pending offer opens payment on the order", async () => {
  const { overrides } = offerOverrides();
  const { page, requests } = await openOrder(overrides);
  await openTab(page, "Offers");
  await main(page).getByRole("button", { name: "Accept offer" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByText(/You're choosing Fast Garage/).waitFor();
  await dialog.getByRole("button", { name: "Accept offer" }).click();
  await page.getByText("Offer accepted. Payment is now open on this order.").first().waitFor();
  await main(page).getByText(/^Offer accepted\. Pay what's due/).waitFor();
  await main(page).getByRole("button", { name: "Payments", exact: true }).waitFor();
  assert.equal(await main(page).getByRole("button", { name: "Accept offer" }).count(), 0);
  assert.equal(sent(requests, "POST", "/responses/{id}/accept")[0].path, "/api/v1/responses/50/accept");
});

test("declining a pending offer keeps it as history", async () => {
  const { overrides } = offerOverrides();
  const { page, requests } = await openOrder(overrides);
  await openTab(page, "Offers");
  await main(page).getByRole("button", { name: "Decline", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Decline offer" }).click();
  await page.getByText("Offer declined. It stays in the list as history.").first().waitFor();
  await main(page).getByText("Declined on").waitFor();
  assert.equal(await main(page).getByRole("button", { name: "Accept offer" }).count(), 0);
  assert.equal(sent(requests, "POST", "/responses/{id}/decline")[0].path, "/api/v1/responses/50/decline");
});

test("an offer that expired on the server closes the dialog and reloads", async () => {
  const { overrides } = offerOverrides();
  const { page, requests } = await openOrder({ ...overrides, [api("POST", "/responses/{id}/accept")]: fails(409, "OFFER_EXPIRED", "Expired") });
  const before = sent(requests, "GET", "/orders/{id}").length;
  await openTab(page, "Offers");
  await main(page).getByRole("button", { name: "Accept offer" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Accept offer" }).click();
  await page.getByText("This offer has expired.").first().waitFor();
  await dialog.waitFor({ state: "hidden" });
  await until(() => sent(requests, "GET", "/orders/{id}").length > before, "the order wasn't re-read");
});

test("a refused decline stays in the dialog with the reason", async () => {
  const { overrides } = offerOverrides();
  const { page } = await openOrder({ ...overrides, [api("POST", "/responses/{id}/decline")]: fails(403, "ACCESS_DENIED", "No") });
  await openTab(page, "Offers");
  await main(page).getByRole("button", { name: "Decline", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Decline offer" }).click();
  await dialog.getByText("You don't have permission to do that.").waitFor();
});

const startedAppointment = { [api("GET", "/orders/{id}/appointment")]: { data: { ...appointment, scheduledStart: "2020-01-01T10:00:00Z", scheduledEnd: "2020-01-01T11:30:00Z" } } };

test("a customer reports a no-show once the appointment has started", async () => {
  const { page, requests } = await openOrder(startedAppointment);
  await openTab(page, "Appointment");
  await main(page).getByRole("button", { name: "Provider didn't show up" }).click();
  const dialog = page.getByRole("dialog");
  await field(dialog, /^What happened/).fill("Nobody at the branch");
  await dialog.getByRole("button", { name: "Report no-show" }).click();
  await page.getByText("No-show reported. The other party can dispute it.").first().waitFor();
  assert.deepEqual(JSON.parse(sent(requests, "POST", "/orders/{id}/appointment/no-show")[0].body), { reason: "Nobody at the branch" });
});

test("no-show can't be reported before the appointment starts", async () => {
  const { page } = await openOrder();
  await openTab(page, "Appointment");
  await main(page).getByRole("button", { name: "Reschedule" }).waitFor();
  assert.equal(await main(page).getByRole("button", { name: "Provider didn't show up" }).count(), 0);
});

test("a no-show reported too early shows the server's rule in the dialog", async () => {
  const { page } = await openOrder({ ...startedAppointment, [api("POST", "/orders/{id}/appointment/no-show")]: fails(422, "NO_SHOW_TOO_EARLY", "Too early") });
  await openTab(page, "Appointment");
  await main(page).getByRole("button", { name: "Provider didn't show up" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Report no-show" }).click();
  await dialog.getByText("You can report a no-show 30 minutes after the appointment starts.").waitFor();
});

const completed = { [api("GET", "/orders/{id}")]: { data: order("CUSTOMER", { status: "COMPLETED", completedAt: "2026-10-30T10:00:00Z" }) } };
const unrated = { [api("GET", "/orders/{id}/rating")]: fails(404, "RATING_NOT_FOUND", "None") };

test("a customer rates a completed order, and stars are required", async () => {
  let rated = false;
  const { page, requests } = await openOrder({
    ...completed,
    [api("GET", "/orders/{id}/rating")]: () => (rated ? { data: rating({ score: 4, comment: "Quick and honest" }) } : unrated[api("GET", "/orders/{id}/rating")]),
    [api("POST", "/orders/{id}/rating")]: () => { rated = true; return { data: rating({ score: 4, comment: "Quick and honest" }) }; }
  });
  await main(page).getByRole("button", { name: "Rate the provider" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Send rating" }).click();
  await dialog.getByText("Pick 1 to 5 stars.").waitFor();
  assert.equal(sent(requests, "POST", "/orders/{id}/rating").length, 0);
  await dialog.getByRole("button", { name: "4 stars" }).click();
  await field(dialog, /^Comment/).fill("Quick and honest");
  await dialog.getByRole("button", { name: "Send rating" }).click();
  await page.getByText("Thanks for rating the provider.").first().waitFor();
  await main(page).getByText("Quick and honest").waitFor();
  assert.deepEqual(JSON.parse(sent(requests, "POST", "/orders/{id}/rating")[0].body), { score: 4, comment: "Quick and honest" });
});

test("a refused rating stays in the dialog", async () => {
  const { page } = await openOrder({ ...completed, ...unrated, [api("POST", "/orders/{id}/rating")]: fails(422, "RATING_NOT_ALLOWED", "No") });
  await main(page).getByRole("button", { name: "Rate the provider" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "5 stars" }).click();
  await dialog.getByRole("button", { name: "Send rating" }).click();
  await dialog.getByText("You can rate once the order is completed.").waitFor();
});

test("an existing rating opens filled in, and edits go to the rating", async () => {
  const { page, requests } = await openOrder(completed);
  await main(page).getByText("Good and fast").waitFor();
  await main(page).getByRole("button", { name: "Edit", exact: true }).click();
  const dialog = page.getByRole("dialog");
  assert.equal(await field(dialog, /^Comment/).inputValue(), "Good and fast");
  await dialog.getByRole("button", { name: "2 stars" }).click();
  await field(dialog, /^Comment/).fill("Went downhill");
  await dialog.getByRole("button", { name: "Save rating" }).click();
  await page.getByText("Rating updated.").first().waitFor();
  const patch = sent(requests, "PATCH", "/ratings/{id}")[0];
  assert.equal(patch.path, "/api/v1/ratings/120");
  assert.deepEqual(JSON.parse(patch.body), { score: 2, comment: "Went downhill" });
});

// ── Chat ────────────────────────────────────────────────────────────────────────────────────────────

/** Replaces the mocked socket for the page, so the test can read client frames and push server frames, then reloads to connect. */
async function liveSocket(session) {
  const socket = { ws: null, frames: [], subs: new Map() };
  await session.page.routeWebSocket(/\/ws-native/, (ws) => {
    socket.ws = ws;
    ws.onMessage((raw) => {
      const frame = String(raw);
      socket.frames.push(frame);
      if (frame.startsWith("CONNECT")) ws.send("CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0");
      if (frame.startsWith("SUBSCRIBE")) socket.subs.set(frame.match(/destination:(.+)/)[1], frame.match(/\nid:(.+)/)[1]);
    });
  });
  await session.page.reload();
  await until(() => socket.subs.has("/user/queue/calls"), "the client never subscribed to calls");
  return socket;
}

function pushCallSignal(socket, event, over = {}) {
  const id = socket.subs.get("/user/queue/calls");
  const body = JSON.stringify({ event, call: { ...call, callerId: 2, calleeId: 1, ...over } });
  socket.ws.send(`MESSAGE\nsubscription:${id}\ndestination:/user/queue/calls\nmessage-id:1\n\n${body}\0`);
}

async function openChat(page) {
  await openNav(page, /Messages/);
  await main(page).getByRole("button", { name: "Open chat for order #10" }).click();
  await page.getByRole("log", { name: "Messages" }).getByText("See you tomorrow").waitFor();
}

test("the conversation list opens a chat with its messages and private photo", async () => {
  const { page, requests } = await app.open("USER");
  await openChat(page);
  assert.ok(sent(requests, "GET", "/conversations").length > 0);
  const log = page.getByRole("log", { name: "Messages" });
  await log.getByText("Thanks").waitFor();
  await log.getByAltText("Photo").waitFor();
  assert.equal(sent(requests, "GET", "/messages/{id}/file")[0].path, "/api/v1/messages/203/file");
});

test("an empty inbox and a failed inbox each say so", async () => {
  const empty = await app.open("USER", { overrides: { [api("GET", "/conversations")]: { data: pageOf([]) } } });
  await openNav(empty.page, /Messages/);
  await main(empty.page).getByText("No conversations yet").waitFor();
  const broken = await app.open("USER", { overrides: { [api("GET", "/conversations")]: fails(500, "INTERNAL_ERROR", "Broken") } });
  await openNav(broken.page, /Messages/);
  await main(broken.page).getByText("The server had a problem. Please try again in a moment.").waitFor();
});

test("sending a text posts it and shows the server's message", async () => {
  const { page, requests } = await app.open("USER");
  await openChat(page);
  const box = page.getByRole("textbox", { name: "Message" });
  await box.fill("  On my way  ");
  await page.getByRole("button", { name: "Send message" }).click();
  await page.getByRole("log", { name: "Messages" }).getByText("Sent", { exact: true }).first().waitFor();
  const post = sent(requests, "POST", "/conversations/{id}/messages")[0];
  assert.equal(post.path, "/api/v1/conversations/200/messages");
  assert.deepEqual(JSON.parse(post.body), { text: "On my way" });
  assert.equal(await box.inputValue(), "");
});

test("a refused message shows why and keeps the draft", async () => {
  const { page } = await app.open("USER", { overrides: { [api("POST", "/conversations/{id}/messages")]: fails(403, "ACCESS_DENIED", "No") } });
  await openChat(page);
  const box = page.getByRole("textbox", { name: "Message" });
  await box.fill("On my way");
  await box.press("Enter");
  await page.getByRole("alert").getByText("You don't have permission to do that.").waitFor();
  assert.equal(await box.inputValue(), "On my way");
});

test("a photo with a caption goes to the media endpoint", async () => {
  const { page, requests } = await app.open("USER");
  await openChat(page);
  await pick(page, () => page.getByRole("button", { name: "Attach a photo or voice message" }).click(), png);
  await page.getByText("photo.png").waitFor();
  await page.getByRole("textbox", { name: "Message" }).fill("The noise is here");
  await page.getByRole("button", { name: "Send message" }).click();
  await page.getByText("photo.png").waitFor({ state: "hidden" });
  const post = sent(requests, "POST", "/conversations/{id}/media")[0];
  assert.equal(post.path, "/api/v1/conversations/200/media");
  assert.match(String(post.body), /name="?caption"?[sS]*The noise is here/);
  assert.match(String(post.body), /name="?file"?/);
});

test("a file that can't be sent in chat is refused, by the app or by the server", async () => {
  const { page, requests, live } = await app.open("USER");
  await openChat(page);
  const attach = () => page.getByRole("button", { name: "Attach a photo or voice message" }).click();
  await pick(page, attach, { name: "contract.pdf", mimeType: "application/pdf", buffer: Buffer.from("%PDF-1.4") });
  await page.getByText("Send a photo (JPG, PNG, WebP) or audio (MP3, OGG, M4A).").waitFor();
  assert.equal(sent(requests, "POST", "/conversations/{id}/media").length, 0);
  live.overrides[api("POST", "/conversations/{id}/media")] = fails(422, "FILE_CONTENT_MISMATCH", "Mismatch");
  await pick(page, attach, png);
  await page.getByText("photo.png").waitFor();
  await page.getByRole("button", { name: "Send message" }).click();
  await page.getByText("Upload failed: That file's content doesn't match its type.").waitFor();
});

test("with the realtime socket down, reading a chat falls back to REST", async () => {
  const session = await app.open("USER");
  await session.page.routeWebSocket(/\/ws-native/, (ws) => ws.close());
  await session.page.reload();
  await openChat(session.page);
  await until(() => sent(session.requests, "POST", "/conversations/{id}/read").length > 0, "no REST read receipt");
  assert.equal(sent(session.requests, "POST", "/conversations/{id}/read")[0].path, "/api/v1/conversations/200/read");
});

test("with the realtime socket up, reading a chat goes over STOMP, not REST", async () => {
  const session = await app.open("USER");
  const socket = await liveSocket(session);
  await openChat(session.page);
  await until(() => socket.frames.some((f) => f.startsWith("SEND") && f.includes("/app/chat.read")), "no STOMP read receipt");
  assert.equal(sent(session.requests, "POST", "/conversations/{id}/read").length, 0);
});

// ── Calls ───────────────────────────────────────────────────────────────────────────────────────────
// LiveKit has no server here: the fixture's token URL refuses connections, so a join fails for real. Tests that need the
// call to stay up hold the LiveKit socket open without answering, which leaves the call ringing.

const holdLiveKit = (page) => page.routeWebSocket(/127\.0\.0\.1:1\//, () => {});
const callDialog = (page) => page.getByRole("dialog", { name: "Call in progress" });

test("a voice call that can't connect retries with a new token, then ends and says so", async () => {
  const { page, requests } = await app.open("USER");
  await openChat(page);
  await page.getByRole("button", { name: "Start voice call" }).click();
  await until(() => sent(requests, "POST", "/calls/{id}/end").length > 0, "the failed call was never ended", 30_000);
  await page.getByText("Couldn't connect the call. Check your microphone permission and try again.").first().waitFor();
  await callDialog(page).waitFor({ state: "hidden" });
  const start = sent(requests, "POST", "/conversations/{id}/calls")[0];
  assert.equal(start.path, "/api/v1/conversations/200/calls");
  assert.equal(start.query.get("type"), "AUDIO");
  assert.equal(start.query.get("vendor"), "LIVEKIT");
  const token = sent(requests, "POST", "/calls/{id}/token")[0];
  assert.equal(token.path, "/api/v1/calls/300/token");
  assert.equal(token.query.get("vendor"), "LIVEKIT");
  assert.equal(sent(requests, "POST", "/calls/{id}/end")[0].path, "/api/v1/calls/300/end");
  const order = requests.map((r) => r.normalized);
  assert.ok(order.indexOf(api("POST", "/calls/{id}/token")) < order.indexOf(api("POST", "/calls/{id}/end")));
});

test("the caller hangs up a ringing video call", async () => {
  const { page, requests } = await app.open("USER");
  await holdLiveKit(page);
  await openChat(page);
  await page.getByRole("button", { name: "Start video call" }).click();
  await callDialog(page).getByText("Ringing").waitFor();
  assert.equal(sent(requests, "POST", "/conversations/{id}/calls")[0].query.get("type"), "VIDEO");
  await callDialog(page).getByRole("button", { name: "Hang up" }).click();
  await callDialog(page).waitFor({ state: "hidden" });
  await until(() => sent(requests, "POST", "/calls/{id}/end").length === 1, "hanging up didn't end the call");
});

test("a call the server refuses to start closes and shows the reason", async () => {
  const { page, requests } = await app.open("USER", { overrides: { [api("POST", "/conversations/{id}/calls")]: fails(409, "CONFLICT", "The other side is busy") } });
  await openChat(page);
  await page.getByRole("button", { name: "Start voice call" }).click();
  await page.getByText("The other side is busy").first().waitFor();
  await callDialog(page).waitFor({ state: "hidden" });
  assert.equal(sent(requests, "POST", "/calls/{id}/end").length, 0);
});

test("an incoming call can be declined", async () => {
  const session = await app.open("USER");
  const socket = await liveSocket(session);
  pushCallSignal(socket, "CALL_INVITE");
  const incoming = session.page.getByRole("alertdialog", { name: "Incoming voice call" });
  await incoming.getByRole("button", { name: "Decline" }).click();
  await incoming.waitFor({ state: "hidden" });
  await until(() => sent(session.requests, "POST", "/calls/{id}/reject").length === 1, "declining didn't reject the call");
  assert.equal(sent(session.requests, "POST", "/calls/{id}/reject")[0].path, "/api/v1/calls/300/reject");
});

test("an incoming call can be accepted, and a failed join ends it", async () => {
  const session = await app.open("USER", { overrides: { [api("POST", "/calls/{id}/accept")]: { data: { ...callSession, call: { ...call, callerId: 2, calleeId: 1, status: "ACCEPTED" } } } } });
  const socket = await liveSocket(session);
  pushCallSignal(socket, "CALL_INVITE", { callType: "VIDEO" });
  const incoming = session.page.getByRole("alertdialog", { name: "Incoming video call" });
  await incoming.getByRole("button", { name: "Accept" }).click();
  await until(() => sent(session.requests, "POST", "/calls/{id}/end").length > 0, "the failed call was never ended", 30_000);
  const accept = sent(session.requests, "POST", "/calls/{id}/accept")[0];
  assert.equal(accept.path, "/api/v1/calls/300/accept");
  assert.equal(accept.query.get("vendor"), "LIVEKIT");
  assert.equal(sent(session.requests, "POST", "/calls/{id}/token").length, 1);
  await session.page.getByText("Couldn't connect the call. Check your microphone permission and try again.").first().waitFor();
});

test("accepting a call that already ended closes it and says why", async () => {
  const session = await app.open("USER", { overrides: { [api("POST", "/calls/{id}/accept")]: fails(409, "CONFLICT", "This call has ended") } });
  const socket = await liveSocket(session);
  pushCallSignal(socket, "CALL_INVITE");
  const incoming = session.page.getByRole("alertdialog", { name: "Incoming voice call" });
  await incoming.getByRole("button", { name: "Accept" }).click();
  await session.page.getByText("This call has ended").first().waitFor();
  await incoming.waitFor({ state: "hidden" });
});

// ── Notifications ───────────────────────────────────────────────────────────────────────────────────

test("mark all as read updates the inbox", async () => {
  let cleared = false;
  const { page, requests } = await app.open("USER", {
    overrides: {
      [api("GET", "/notifications/unread-count")]: () => ({ data: { count: cleared ? 0 : 1 } }),
      [api("GET", "/notifications")]: () => ({ data: pageOf([{ id: 400, type: "ORDER_CREATED", title: "Order update", body: "Something changed", orderId: 10, read: cleared, createdAt: "2026-10-29T10:00:00Z" }]) }),
      [api("POST", "/notifications/read-all")]: () => { cleared = true; return { data: { updated: 3 } }; }
    }
  });
  await openNav(page, /Notifications/);
  await main(page).getByText("1 unread").waitFor();
  await main(page).getByRole("button", { name: "Mark all as read" }).click();
  await page.getByText("All caught up").first().waitFor();
  await main(page).getByText("You're all caught up.").waitFor();
  assert.equal(sent(requests, "POST", "/notifications/read-all").length, 1);
  assert.equal(await main(page).getByRole("button", { name: "Mark all as read" }).count(), 0);
});

test("a failed mark-all leaves the inbox unread and shows the error", async () => {
  const { page } = await app.open("USER", { overrides: { [api("POST", "/notifications/read-all")]: fails(500, "INTERNAL_ERROR", "Broken") } });
  await openNav(page, /Notifications/);
  await main(page).getByRole("button", { name: "Mark all as read" }).click();
  await page.getByText("The server had a problem. Please try again in a moment.").first().waitFor();
  await main(page).getByRole("button", { name: "Mark all as read" }).waitFor();
});

// ── Advertisements ──────────────────────────────────────────────────────────────────────────────────

// The target is a closed local port: the ad's new tab must never reach a real host.
const liveAd = { [api("GET", "/advertisements/live")]: { data: pageOf([ad({ targetUrl: "http://127.0.0.1:9/tyres" })]) } };

test("a live ad counts one impression and a click, and opens its link in a new tab", async () => {
  const { page, requests, context } = await app.open("USER", { overrides: liveAd });
  await context.route("**/*", (route) => route.abort());
  const tile = main(page).getByRole("link", { name: /Tyre week/ });
  await tile.waitFor();
  await until(() => sent(requests, "POST", "/advertisements/{id}/impression").length > 0, "no impression was counted");
  await Promise.all([context.waitForEvent("page"), tile.click()]);
  await until(() => sent(requests, "POST", "/advertisements/{id}/click").length === 1, "the click wasn't counted");
  assert.equal(sent(requests, "POST", "/advertisements/{id}/click")[0].path, "/api/v1/advertisements/600/click");
  assert.equal(sent(requests, "POST", "/advertisements/{id}/impression").length, 1);
  assert.equal(sent(requests, "POST", "/advertisements/{id}/impression")[0].path, "/api/v1/advertisements/600/impression");
});

test("an ad without a link isn't clickable and only counts the impression", async () => {
  const { page, requests } = await app.open("USER", { overrides: { [api("GET", "/advertisements/live")]: { data: pageOf([ad()]) } } });
  await main(page).getByText("Tyre week").waitFor();
  await until(() => sent(requests, "POST", "/advertisements/{id}/impression").length === 1, "no impression was counted");
  assert.equal(await main(page).getByRole("link", { name: /Tyre week/ }).count(), 0);
  await main(page).getByText("Tyre week").click();
  await page.waitForTimeout(300);
  assert.equal(sent(requests, "POST", "/advertisements/{id}/click").length, 0);
});

test("a failed impression stays out of the customer's way", async () => {
  const { page, requests } = await app.open("USER", { overrides: { ...liveAd, [api("POST", "/advertisements/{id}/impression")]: fails(500, "INTERNAL_ERROR", "Broken") } });
  await main(page).getByRole("link", { name: /Tyre week/ }).waitFor();
  await until(() => sent(requests, "POST", "/advertisements/{id}/impression").length > 0, "no impression was attempted");
  await page.waitForTimeout(300);
  assert.equal(await page.getByText("The server had a problem. Please try again in a moment.").count(), 0);
});

test("the customer confirms a finished job and is asked to rate it", async () => {
  let done = false;
  const { page, requests } = await openOrder({
    [api("GET", "/orders/{id}")]: () => ({ data: order("CUSTOMER", done ? { status: "COMPLETED", completedAt: "2026-10-30T10:00:00Z" } : { status: "IN_PROGRESS", startedAt: "2026-10-29T11:00:00Z", providerCompletedAt: "2026-10-30T09:00:00Z" }) }),
    [api("POST", "/orders/{id}/confirm-completion")]: () => { done = true; return { data: order("CUSTOMER", { status: "COMPLETED" }) }; },
    [api("GET", "/orders/{id}/rating")]: { status: 404, body: failure(404, "NOT_FOUND", "None") }
  });
  await main(page).getByRole("button", { name: "Confirm completion" }).first().click();
  await page.getByRole("dialog").getByRole("button", { name: "Confirm completion" }).click();
  await until(() => sent(requests, "POST", "/orders/{id}/confirm-completion").length === 1, "completion was never confirmed");
  await page.getByRole("button", { name: "Rate the provider" }).first().waitFor();
});
