import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { order } from "./lib/fixtures.mjs";
import { failure } from "./lib/mock-api.mjs";
import { acceptOf, field, openNav, setup } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

test("a wrong current password keeps the user signed in and says what is wrong", async () => {
  const { page } = await app.open("USER", {
    overrides: { "POST /api/v1/auth/change-password": { status: 401, body: failure(401, "INVALID_CREDENTIALS", "The current password is wrong.") } }
  });
  await openNav(page, /Profile/);
  await field(page, /^Current password/).fill("not-my-password");
  await field(page, /^New password/).fill("new-password-1");
  await field(page, /^Repeat new password/).fill("new-password-1");
  await page.getByRole("button", { name: "Change password" }).click();
  await page.getByText("The current password is wrong.").waitFor();
  await page.getByText("Password and sessions").waitFor();
  assert.equal(await page.evaluate(() => localStorage.getItem("wadii.session.v1") !== null), true);
});

test("an expired token still ends the session", async () => {
  const { page } = await app.open("USER", {
    overrides: { "GET /api/v1/users/me": { status: 401, body: failure(401, "TOKEN_EXPIRED", "Expired") } }
  });
  await page.getByRole("button", { name: /Sign in/ }).first().waitFor();
  assert.equal(await page.evaluate(() => localStorage.getItem("wadii.session.v1")), null);
});

test("the evidence picker refuses mov and accepts audio documents", async () => {
  const { page } = await app.open("USER");
  await openNav(page, /Disputes/);
  await page.getByText(/Transfer not recognised|Payment dispute/).first().click();
  await page.getByRole("button", { name: "Add evidence" }).first().click();
  const dialog = page.getByRole("dialog");
  await field(dialog, "Kind").selectOption({ label: "Video" });
  const video = await acceptOf(page, () => dialog.getByRole("button", { name: "Choose file" }).click());
  assert.ok(video.includes(".mp4") && !video.includes(".mov"), video);
  await field(dialog, "Kind").selectOption({ label: "Document" });
  const documentKinds = await acceptOf(page, () => dialog.getByRole("button", { name: /Choose file|Replace file/ }).click());
  for (const ext of [".pdf", ".mp3", ".ogg", ".m4a"]) assert.ok(documentKinds.includes(ext), documentKinds);
});

test("an offer amount with more than 2 decimals is refused before sending", async () => {
  const invited = { ...order("TARGETED_PROVIDER", { status: "QUOTING", acceptedProviderId: null, acceptedResponseId: null, myTargetStatus: "TARGETED" }) };
  const { page, requests } = await app.open("PROVIDER", {
    overrides: {
      "GET /api/v1/providers/me/orders": { data: { items: [invited], page: 0, size: 20, totalItems: 1, totalPages: 1 } },
      "GET /api/v1/orders/{id}": { data: invited },
      "GET /api/v1/orders/{id}/my-response": { status: 404, body: failure(404, "RESPONSE_NOT_FOUND", "No offer") }
    }
  });
  await openNav(page, /Invited orders/);
  await page.getByText("Toyota Corolla 2018").first().click();
  await page.getByRole("button", { name: "Your offer" }).first().click();
  await field(page, "What you'll do").fill("Replace the pads");
  await field(page, /^Labor/).fill("10.555");
  await page.getByText("Use at most 2 decimal places.").first().waitFor({ timeout: 5000 });
  const send = page.getByRole("button", { name: /Send offer/ });
  if (await send.isEnabled()) await send.click();
  assert.equal(requests.filter((r) => r.normalized === "POST /api/v1/responses").length, 0);
});
