import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { appointment } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const noAppointment = { "GET /api/v1/orders/{id}/appointment": { status: 404, body: failure(404, "APPOINTMENT_NOT_FOUND", "None") } };
const put = (requests) => requests.find((r) => r.normalized === "PUT /api/v1/orders/{id}/appointment");

async function scheduleDialog(role, nav) {
  const session = await app.open(role, { overrides: noAppointment });
  await openNav(session.page, nav);
  await session.page.getByRole("main").getByText("Toyota Corolla 2018").first().click();
  await session.page.getByRole("main").getByRole("button", { name: "Appointment" }).click();
  await session.page.getByRole("button", { name: "Set appointment" }).click();
  return { ...session, dialog: session.page.getByRole("dialog") };
}

async function chooseBranchAndSave({ dialog, requests }) {
  await field(dialog, /^Branch/).selectOption({ label: "Maadi branch" });
  await field(dialog, /^Date and time/).fill("2030-03-04T10:00");
  await dialog.getByRole("button", { name: "Save appointment" }).click();
  await until(() => put(requests));
  assert.equal(JSON.parse(put(requests).body).branchId, 5);
}

test("a customer picks the branch from the provider's public profile", async () => {
  const session = await scheduleDialog("USER", /My orders/);
  await field(session.dialog, /^Branch/).waitFor();
  assert.ok(session.requests.some((r) => r.normalized === "GET /api/v1/providers/{id}"));
  await chooseBranchAndSave(session);
});

test("a provider picks from their own active branches only", async () => {
  const session = await scheduleDialog("PROVIDER", /Invited orders/);
  const select = field(session.dialog, /^Branch/);
  await select.waitFor();
  assert.ok(session.requests.some((r) => r.normalized === "GET /api/v1/providers/me"));
  assert.equal(await select.locator("option", { hasText: "Closed branch" }).count(), 0);
  await chooseBranchAndSave(session);
});

test("the branch defaults to the accepted offer's branch", async () => {
  const session = await scheduleDialog("USER", /My orders/);
  const select = field(session.dialog, /^Branch/);
  await select.waitFor();
  assert.equal(await select.locator("option:checked").innerText(), "Nasr City branch");
});

test("if branches can't load, scheduling still works with the current one", async () => {
  const session = await app.open("USER", { overrides: { ...noAppointment, "GET /api/v1/providers/{id}": { status: 500, body: failure(500, "INTERNAL_ERROR", "Broken") } } });
  await openNav(session.page, /My orders/);
  await session.page.getByRole("main").getByText("Toyota Corolla 2018").first().click();
  await session.page.getByRole("main").getByRole("button", { name: "Appointment" }).click();
  await session.page.getByRole("button", { name: "Set appointment" }).click();
  const dialog = session.page.getByRole("dialog");
  await field(dialog, /^Date and time/).fill("2030-03-04T10:00");
  await dialog.getByRole("button", { name: "Save appointment" }).click();
  await until(() => put(session.requests));
  assert.equal(JSON.parse(put(session.requests).body).branchId, 4);
});

test("rescheduling keeps the appointment's branch unless changed", async () => {
  const session = await app.open("USER", { overrides: { "GET /api/v1/orders/{id}/appointment": { data: { ...appointment, branchId: 5, branchName: "Maadi branch" } } } });
  await openNav(session.page, /My orders/);
  await session.page.getByRole("main").getByText("Toyota Corolla 2018").first().click();
  await session.page.getByRole("main").getByRole("button", { name: "Appointment" }).click();
  await session.page.getByRole("button", { name: "Reschedule" }).click();
  const dialog = session.page.getByRole("dialog");
  const select = field(dialog, /^Branch/);
  await select.waitFor();
  assert.equal(await select.locator("option:checked").innerText(), "Maadi branch");
});

// A stand-in for the browser's push service: the real FcmService and Firebase code run against it.
function fakePush() {
  const subscription = {
    endpoint: "https://push.example/1",
    expirationTime: null,
    getKey: () => new Uint8Array([1, 2, 3, 4]).buffer,
    unsubscribe: async () => true,
    toJSON: () => ({ endpoint: "https://push.example/1", keys: {} })
  };
  const registration = Object.create(ServiceWorkerRegistration.prototype);
  Object.defineProperty(registration, "pushManager", { value: { getSubscription: async () => subscription, subscribe: async () => subscription } });
  Object.defineProperty(registration, "active", { value: { state: "activated" } });
  Object.defineProperty(registration, "scope", { value: location.origin + "/" });
  navigator.serviceWorker.register = async () => registration;
  Object.defineProperty(window, "Notification", { value: { permission: "granted", requestPermission: async () => "granted" } });
}

async function restoredSessionWithPush(lastSent) {
  const session = await app.open("USER", {
    initScript: fakePush,
    storage: lastSent ? { "wadii.fcm.sent": lastSent } : {},
    external: {
      "firebaseinstallations.googleapis.com": { fid: "fid1", refreshToken: "r", authToken: { token: "a", expiresIn: "604800s" } },
      "fcmregistrations.googleapis.com": { token: "fcm-token-1" }
    }
  });
  await session.page.getByRole("button", { name: /My orders/ }).first().waitFor();
  return session;
}

const tokenPatches = (requests) => requests.filter((r) => r.normalized === "PATCH /api/v1/users/me").map((r) => JSON.parse(r.body));

test("a restored session sends its push token once, with nothing else", async () => {
  const { requests } = await restoredSessionWithPush();
  await until(() => tokenPatches(requests).length > 0, "no token was sent");
  assert.deepEqual(tokenPatches(requests)[0], { fcmToken: "fcm-token-1" });
});

test("a token the server already has isn't sent again", async () => {
  const { page, requests } = await restoredSessionWithPush("fcm-token-1");
  await page.waitForTimeout(3000);
  assert.equal(tokenPatches(requests).length, 0);
});

async function evidenceDialog(role, overrides) {
  const session = await app.open(role, { overrides });
  await openNav(session.page, /Disputes/);
  await session.page.getByRole("main").getByText(/Transfer not recognised|Payment dispute/).first().click();
  await session.page.getByRole("button", { name: "Add evidence" }).first().click();
  return { ...session, dialog: session.page.getByRole("dialog") };
}

test("support picks a chat message as evidence", async () => {
  const { dialog, requests } = await evidenceDialog("SUPPORT");
  await field(dialog, /^Kind/).selectOption({ label: "Chat message" });
  const picker = field(dialog, /^Chat message/);
  await picker.waitFor();
  const label = await picker.locator("option", { hasText: "Thanks" }).innerText();
  await picker.selectOption({ label });
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  await until(() => requests.some((r) => r.normalized === "POST /api/v1/disputes/{id}/evidence"));
  const body = requests.find((r) => r.normalized === "POST /api/v1/disputes/{id}/evidence").body;
  assert.match(String(body), /202/);
});

test("an order with no chat explains why no message can be picked", async () => {
  const { dialog, requests } = await evidenceDialog("USER", { "GET /api/v1/orders/{id}/conversation": { status: 404, body: failure(404, "CONVERSATION_NOT_FOUND", "None") } });
  await field(dialog, /^Kind/).selectOption({ label: "Chat message" });
  await dialog.getByText("This order has no chat yet.").waitFor();
  await dialog.getByRole("button", { name: "Add evidence" }).click();
  await dialog.getByText("Choose a chat message.").waitFor();
  assert.equal(requests.filter((r) => r.normalized === "POST /api/v1/disputes/{id}/evidence").length, 0);
});

test("finance isn't offered chat messages and doesn't touch the chat", async () => {
  const { dialog, requests, page } = await evidenceDialog("FINANCE");
  const kinds = await field(dialog, /^Kind/).locator("option").allInnerTexts();
  assert.ok(kinds.includes("Image"));
  assert.ok(!kinds.includes("Chat message"));
  await page.waitForTimeout(500);
  assert.equal(requests.filter((r) => r.normalized === "GET /api/v1/orders/{id}/conversation").length, 0);
});
