import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { fileURLToPath } from "node:url";
import { setup } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

for (const [role, nav] of Object.entries({ USER: /My orders/, PROVIDER: /Invited orders/, SUPER: /Orders/, SUPPORT: /Orders/, CONTENT: /Catalog/, FINANCE: /Payments/ })) {
  test(`${role} signs in and sees its navigation`, async () => {
    const { page, errors, unknown } = await app.open(role);
    await page.getByRole("button", { name: nav }).first().waitFor({ timeout: 30_000 });
    assert.deepEqual(errors, []);
    assert.deepEqual(unknown, []);
  });
}
