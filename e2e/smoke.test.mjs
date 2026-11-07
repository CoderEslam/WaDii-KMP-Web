// Every destination of every mode renders without a runtime error, without a stub, and only calls contract routes.
import assert from "node:assert/strict";
import { after, test } from "node:test";
import { fileURLToPath } from "node:url";
import { setup, shot } from "./lib/session.mjs";

const app = await setup(fileURLToPath(import.meta.url));
after(() => app.finish());

for (const role of ["CUSTOMER", "PROVIDER", "SELLER", "SUPER", "SUPPORT", "FINANCE", "CONTENT"]) {
  test(`${role}: every navigation destination renders`, async () => {
    const { page, errors, unknown } = await app.open(role);
    const rail = page.locator(".rail");
    await rail.waitFor();
    const names = (await rail.locator("button.rail-link").allInnerTexts()).map((t) => t.replace(/\d+\+?$/, "").trim()).filter((t) => t && !/^(English|العربية)$/.test(t));
    assert.ok(names.length >= 4, `expected navigation for ${role}, got ${names}`);
    for (const name of names) {
      await rail.locator("button.rail-link", { hasText: name }).first().click();
      await page.waitForTimeout(700);
      const stub = await page.getByText("This screen isn't available yet.").count();
      assert.equal(stub, 0, `${role} → ${name} is still a stub`);
      await shot(page, `${role}-${name.replace(/\W+/g, "_")}`);
    }
    assert.deepEqual(errors, [], `runtime errors for ${role}`);
    assert.deepEqual(unknown, [], `routes outside API_V1 for ${role}`);
  });
}

test("signed out: sign in screen, Arabic, phone width", async () => {
  const { page, errors } = await app.open("CUSTOMER", { signedIn: false, lang: "ar", viewport: { width: 390, height: 844 } });
  await page.getByRole("heading", { name: "تسجيل الدخول" }).waitFor();
  assert.equal(await page.evaluate(() => document.documentElement.dir), "rtl");
  await shot(page, "signin-ar-390");
  assert.deepEqual(errors, []);
});
