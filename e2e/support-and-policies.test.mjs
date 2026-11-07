import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { failure } from "./lib/mock-api.mjs";
import { openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

async function supportOrder(overrides = {}) {
  const session = await app.open("SUPPORT", { overrides });
  await openNav(session.page, /^Orders/);
  await session.page.getByRole("main").getByText("Toyota Corolla 2018").first().click();
  await session.page.getByRole("button", { name: "Timeline" }).first().waitFor();
  return session;
}

test("support reads an order's chat without being able to write", async () => {
  const { page, requests } = await supportOrder();
  await page.getByRole("button", { name: /Open chat/ }).click();
  await page.getByText("See you tomorrow").first().waitFor();
  await page.getByText("Read-only").waitFor();
  assert.equal(await page.getByRole("button", { name: /^Send/ }).count(), 0);
  await until(() => requests.some((r) => r.normalized === "GET /api/v1/messages/{id}/file"));
  assert.equal(requests.filter((r) => r.normalized === "POST /api/v1/conversations/{id}/read").length, 0);
});

test("support sees a clear note when the chat isn't open yet", async () => {
  const { page } = await supportOrder({ "GET /api/v1/orders/{id}/conversation": { status: 404, body: failure(404, "CONVERSATION_NOT_FOUND", "None") } });
  await page.getByText("Chat opens once an offer is accepted").waitFor();
});

for (const role of ["USER", "PROVIDER", "FINANCE"]) {
  test(`${role} reads the platform policies from their profile`, async () => {
    const { page } = await app.open(role);
    await openNav(page, /Profile/);
    await page.getByRole("button", { name: "Platform policies" }).click();
    await page.getByText("REFUND terms apply").waitFor();
  });
}

test("platform policies that fail to load can be retried", async () => {
  const session = await app.open("USER", { overrides: { "GET /api/v1/policies/platform": { status: 500, body: failure(500, "INTERNAL_ERROR", "Broken") } } });
  await openNav(session.page, /Profile/);
  await session.page.getByRole("button", { name: "Platform policies" }).click();
  const retry = session.page.getByRole("button", { name: "Try again" });
  await retry.waitFor();
  session.live.overrides = {};
  await retry.click();
  await session.page.getByText("REFUND terms apply").waitFor();
});
