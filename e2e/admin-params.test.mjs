import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { field, openNav, setup, until } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

test("a content admin marks a running ad expired", async () => {
  const { page, requests } = await app.open("CONTENT");
  await openNav(page, /Advertisements/);
  await page.getByRole("button", { name: "Mark expired" }).first().click();
  await page.getByRole("dialog").getByRole("button", { name: "Mark expired" }).click();
  await until(() => requests.some((r) => r.method === "PUT" && r.path.endsWith("/status/EXPIRED")));
});

test("an expired ad doesn't offer to be marked expired again", async () => {
  const { page } = await app.open("CONTENT");
  await openNav(page, /Advertisements/);
  await page.getByText("Old sale").first().waitFor();
  await page.getByRole("button", { name: "Mark expired" }).first().waitFor();
  assert.equal(await page.getByRole("button", { name: "Mark expired" }).count(), 1);
});

test("ad stats default to 30 days and the period can change", async () => {
  const { page, requests } = await app.open("CONTENT");
  const days = () => requests.filter((r) => r.normalized.endsWith("/stats")).map((r) => r.query.get("days"));
  await openNav(page, /Advertisements/);
  await page.getByRole("button", { name: "Stats" }).first().click();
  await until(() => days().includes("30"));
  await page.getByRole("dialog").getByRole("button", { name: "7 days" }).click();
  await until(() => days().includes("7"));
  await page.getByRole("dialog").getByText("Last 7 days").waitFor();
});

test("inactive services show by default and can be hidden", async () => {
  const { page, requests } = await app.open("CONTENT");
  const flags = () => requests.filter((r) => r.normalized === "GET /api/v1/catalog/services").map((r) => r.query.get("includeInactive"));
  await openNav(page, /Catalog/);
  await page.getByText("Retired service", { exact: true }).waitFor();
  await page.getByText("Show inactive services").click();
  await page.getByText("Retired service", { exact: true }).waitFor({ state: "detached" });
  assert.ok(flags().includes("false"));
});

test("a service can be created inactive", async () => {
  const { page, requests } = await app.open("CONTENT");
  await openNav(page, /Catalog/);
  await field(page, /^Name/).fill("Detailing");
  await page.getByText("Active: customers can pick it").click();
  await page.getByRole("button", { name: "Add service" }).click();
  await until(() => requests.some((r) => r.normalized === "POST /api/v1/catalog/services"));
  assert.equal(JSON.parse(requests.find((r) => r.normalized === "POST /api/v1/catalog/services").body).active, false);
});

test("a cancellation reason can be created inactive", async () => {
  const { page, requests } = await app.open("CONTENT");
  await openNav(page, /Catalog/);
  await page.getByRole("main").getByRole("button", { name: /reasons/i }).click();
  await field(page, /^Reason/).fill("Too far away");
  await page.getByText("Active: people can choose it").click();
  await page.getByRole("button", { name: "Add reason" }).click();
  await until(() => requests.some((r) => r.normalized === "POST /api/v1/catalog/cancellation-reasons"));
  assert.equal(JSON.parse(requests.find((r) => r.normalized === "POST /api/v1/catalog/cancellation-reasons").body).active, false);
});
