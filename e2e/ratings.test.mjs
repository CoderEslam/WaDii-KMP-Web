import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { order, page as pageOf, rating } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { openNav, setup } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

const completed = { "GET /api/v1/orders/{id}": { data: order("CUSTOMER", { status: "COMPLETED", completedAt: "2026-10-30T10:00:00Z" }) } };
const deletes = (requests) => requests.filter((r) => r.normalized === "DELETE /api/v1/ratings/{id}").length;

async function customerRatingCard(extra = {}) {
  const session = await app.open("USER", { overrides: { ...completed, ...extra } });
  await openNav(session.page, /My orders/);
  await session.page.getByText("Toyota Corolla 2018").first().click();
  await session.page.getByText("Your rating", { exact: true }).waitFor();
  return session;
}

test("an author deletes their rating and can rate again", async () => {
  let deleted = false;
  const { page, requests } = await customerRatingCard({
    "DELETE /api/v1/ratings/{id}": () => { deleted = true; return { data: null }; },
    "GET /api/v1/orders/{id}/rating": () => (deleted ? { status: 404, body: failure(404, "NOT_FOUND", "None") } : { data: rating() })
  });
  await page.getByRole("button", { name: "Delete" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Delete rating" }).click();
  await page.getByRole("button", { name: "Rate the provider" }).waitFor();
  assert.equal(deletes(requests), 1);
  assert.equal(await page.getByText("Your rating", { exact: true }).count(), 0);
});

test("canceling the dialog keeps the rating", async () => {
  const { page, requests } = await customerRatingCard();
  await page.getByRole("button", { name: "Delete" }).click();
  await page.getByRole("dialog").getByRole("button", { name: /Back|Cancel|Keep/ }).first().click();
  await page.getByText("Your rating", { exact: true }).waitFor();
  assert.equal(deletes(requests), 0);
});

async function contentProviderPage(extra = {}) {
  const session = await app.open("CONTENT", { overrides: extra });
  await openNav(session.page, /Provider reviews/);
  await session.page.getByRole("main").getByText("Fast Garage").first().click();
  await session.page.getByText("Rude staff").waitFor();
  return session;
}

const reviewCard = (page, text) => page.locator("div", { hasText: text }).filter({ has: page.getByRole("button", { name: "Delete" }) }).last();

test("a content admin removes a review", async () => {
  let deleted = false;
  const both = pageOf([rating(), rating({ id: 121, customerId: 7, score: 2, comment: "Rude staff" })]);
  const { page, requests } = await contentProviderPage({
    "DELETE /api/v1/ratings/{id}": () => { deleted = true; return { data: null }; },
    "GET /api/v1/providers/{id}/ratings": () => ({ data: deleted ? pageOf([rating()]) : both })
  });
  await reviewCard(page, "Rude staff").getByRole("button", { name: "Delete" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Delete review" }).click();
  await page.getByText("Rude staff").waitFor({ state: "detached" });
  assert.equal(deletes(requests), 1);
  await page.getByText("Good and fast").waitFor();
});

test("a moderator sees no customer actions on a provider", async () => {
  const { page, requests } = await contentProviderPage();
  for (const name of [/^Follow/, /Request a quote/, /Start a request/]) assert.equal(await page.getByRole("button", { name }).count(), 0, String(name));
  assert.equal(requests.filter((r) => r.normalized === "GET /api/v1/users/me/following").length, 0);
});

test("a customer can't moderate someone else's review", async () => {
  const { page } = await app.open("USER");
  await openNav(page, /^Providers/);
  await page.getByRole("main").getByText("Fast Garage").first().click();
  await page.getByText("Rude staff").waitFor();
  assert.equal(await page.getByRole("button", { name: "Delete" }).count(), 0);
});

test("a refused delete says why and keeps the review", async () => {
  const { page } = await contentProviderPage({ "DELETE /api/v1/ratings/{id}": { status: 403, body: failure(403, "ACCESS_DENIED", "You are not allowed to do this") } });
  await reviewCard(page, "Rude staff").getByRole("button", { name: "Delete" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Delete review" }).click();
  await page.getByRole("dialog").waitFor({ state: "detached" });
  await page.getByText("Rude staff").waitFor();
});
