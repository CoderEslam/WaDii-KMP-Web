// Live smoke against a running backend: signs in through the UI with seeded accounts, opens every navigation
// destination of every mode the account has, and reports runtime errors and failed API calls.
// Usage: WADII_API_URL=http://localhost:8081 node e2e/live.mjs   (build the dev bundle first)
import { existsSync, mkdirSync } from "node:fs";
import { createServer, request as httpRequest } from "node:http";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright-core";
import { startServer } from "./lib/server.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const api = new URL(process.env.WADII_API_URL ?? "http://localhost:8080");
const shots = join(here, ".artifacts", "live");
mkdirSync(shots, { recursive: true });

const accounts = (process.env.ACCOUNTS ?? "customer@wadii.dev:Password123,seller@wadii.dev:Password123,provider1@wadii.dev:Password123,admin@wadii.dev:AdminPass123!")
  .split(",").map((s) => { const i = s.indexOf(":"); return [s.slice(0, i), s.slice(i + 1)]; });

// Static bundle + /api proxy on one origin, like the dev server.
const statics = await startServer();
const proxy = createServer((req, res) => {
  const target = req.url.startsWith("/api") ? { host: api.hostname, port: api.port, path: req.url } : { host: "127.0.0.1", port: new URL(statics.url).port, path: req.url };
  const up = httpRequest({ ...target, method: req.method, headers: { ...req.headers, host: `${target.host}:${target.port}`, ...(req.headers.origin ? { origin: "http://localhost:3005" } : {}) } }, (r) => { res.writeHead(r.statusCode, r.headers); r.pipe(res); });
  up.on("error", () => { res.writeHead(502).end(); });
  req.pipe(up);
});
await new Promise((r) => proxy.listen(0, "127.0.0.1", r));
const base = `http://127.0.0.1:${proxy.address().port}`;

const exe = ["chromium-1248", "chromium-1228"].map((v) => join(process.env.LOCALAPPDATA, "ms-playwright", v, "chrome-win64", "chrome.exe")).find(existsSync);
const browser = await chromium.launch({ executablePath: exe, args: ["--use-angle=swiftshader"] });
let problems = 0;

const closeDialogs = async (page) => { for (let i = 0; i < 3 && await page.locator(".scrim").count(); i++) { await page.keyboard.press("Escape"); await page.waitForTimeout(200); } };
for (const [email, password] of accounts) {
  const page = await browser.newPage({ viewport: { width: 1280, height: 900 } });
  const errors = [];
  const failed = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("console", (m) => { if (m.type() === "error" && !/Failed to load resource/.test(m.text())) errors.push(m.text()); });
  page.on("response", async (r) => {
    if (!r.url().includes("/api/v1/") || r.status() < 400) return;
    let code = ""; try { code = (await r.json()).code ?? ""; } catch {}
    failed.push(`${r.request().method()} ${new URL(r.url()).pathname}${new URL(r.url()).search} → ${r.status()} ${code}`);
  });
  await page.route(/^https?:\/\/(?!127\.0\.0\.1|localhost)/, (route) => route.abort());
  await page.goto(base);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  try { await page.locator(".rail").waitFor({ timeout: 15000 }); } catch (e) { await page.screenshot({ path: join(shots, "login-failed.png") }); console.log("login failed for", email, errors, failed); throw e; }
  await page.waitForTimeout(1500);
  // Every mode this account can use.
  await closeDialogs(page); await page.locator(".rail .plate-button").click();
  const modes = await page.locator(".dialog .mode-opt:not([disabled]) .strong").allInnerTexts();
  await page.keyboard.press("Escape");
  for (const mode of modes) {
    await closeDialogs(page); await page.locator(".rail .plate-button").click();
    await page.locator(".dialog .mode-opt", { hasText: mode }).first().click();
    await page.waitForTimeout(1200);
    const names = (await page.locator(".rail button.rail-link").allInnerTexts()).map((t) => t.replace(/\d+\+?$/, "").trim()).filter((t) => t && !/^(English|العربية)$/.test(t));
    for (const name of names) {
      await closeDialogs(page); await page.locator(".rail button.rail-link", { hasText: name }).first().click();
      await page.waitForTimeout(1500);
      const errorBoxes = await page.locator(".alert-bad").allInnerTexts();
      if (errorBoxes.length) failed.push(`[${mode} → ${name}] shows: ${errorBoxes.join(" | ").replace(/\s+/g, " ").slice(0, 200)}`);
      await page.screenshot({ path: join(shots, `${email.split("@")[0]}-${mode}-${name}`.replace(/\W+/g, "_") + ".png"), fullPage: true });
      // Open the first row of lists to exercise detail screens.
      const row = page.locator("main button.ticket, main .listing").first();
      if (await row.count()) {
        await row.click().catch(() => {});
        await page.waitForTimeout(1800);
        const detailErrors = await page.locator(".alert-bad").allInnerTexts();
        if (detailErrors.length) failed.push(`[${mode} → ${name} → first row] shows: ${detailErrors.join(" | ").replace(/\s+/g, " ").slice(0, 200)}`);
        await page.screenshot({ path: join(shots, `${email.split("@")[0]}-${mode}-${name}-detail`.replace(/\W+/g, "_") + ".png"), fullPage: true });
      }
    }
  }
  console.log(`\n== ${email}: modes ${modes.join(", ")}`);
  for (const e of [...new Set(errors)]) console.log(`  runtime: ${e.slice(0, 300)}`);
  for (const f of [...new Set(failed)]) console.log(`  ${f}`);
  problems += errors.length + failed.length;
  await page.close();
}
await browser.close();
proxy.close();
await statics.close();
process.exit(problems ? 1 : 0);
