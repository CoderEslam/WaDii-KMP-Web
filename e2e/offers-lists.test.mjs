import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { page as pageOf } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { openNav, setup } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

test("a provider lists sent offers and opens the order", async () => {
  const { page, requests } = await app.open("PROVIDER");
  await openNav(page, /Sent offers/);
  const row = page.getByRole("main").getByText("Order #10").first();
  await row.waitFor();
  await page.getByRole("main").getByText("EGP 300.00").first().waitFor();
  await row.click();
  await page.getByRole("button", { name: "Your offer" }).first().waitFor();
  assert.ok(requests.some((r) => r.normalized === "GET /api/v1/responses/mine"));
});

test("a customer lists received offers and opens the order", async () => {
  const { page } = await app.open("USER");
  await openNav(page, /Offers received/);
  const row = page.getByRole("main").getByText("Fast Garage").first();
  await row.waitFor();
  await page.getByRole("main").getByText("EGP 300.00").first().waitFor();
  await row.click();
  await page.getByRole("button", { name: "Timeline" }).first().waitFor();
});

test("a provider acting as a customer has no received offers link", async () => {
  const { page } = await app.open("PROVIDER");
  await page.getByRole("button", { name: /Sent offers/ }).first().waitFor();
  assert.equal(await page.getByRole("button", { name: /Offers received/ }).count(), 0);
});

test("admins have neither offer list", async () => {
  const { page } = await app.open("SUPER");
  await page.getByRole("button", { name: /Orders/ }).first().waitFor();
  assert.equal(await page.getByRole("button", { name: /Sent offers|Offers received/ }).count(), 0);
});

test("an empty list explains itself", async () => {
  const { page } = await app.open("USER", { overrides: { "GET /api/v1/responses/mine": { data: pageOf([]) } } });
  await openNav(page, /Offers received/);
  await page.getByText("No offers yet").waitFor();
});

test("a failed list can be retried", async () => {
  const session = await app.open("PROVIDER", { overrides: { "GET /api/v1/responses/mine": { status: 500, body: failure(500, "INTERNAL_ERROR", "Broken") } } });
  await openNav(session.page, /Sent offers/);
  const retry = session.page.getByRole("button", { name: "Try again" });
  await retry.waitFor();
  session.live.overrides = {};
  await retry.click();
  await session.page.getByRole("main").getByText("Order #10").first().waitFor();
});
