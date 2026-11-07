// Starts the app in a browser signed in as a role, and records what it asks the API for.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { basename, dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright-core";
import { ROLES, userView } from "./fixtures.mjs";
import { mockApi } from "./mock-api.mjs";
import { startServer } from "./server.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const artifacts = join(here, "..", ".artifacts");

function chromePath() {
  const base = join(process.env.LOCALAPPDATA ?? "", "ms-playwright");
  const found = ["chromium-1248", "chromium-1228"].map((v) => join(base, v, "chrome-win64", "chrome.exe")).find(existsSync);
  if (!found) throw new Error(`No cached Chromium under ${base}`);
  return found;
}

/** The Tailwind CDN script is fetched once and kept, so each page load is fast and works offline after the first run. */
async function tailwind() {
  const file = join(artifacts, "tailwind-cdn.js");
  if (existsSync(file)) return readFileSync(file);
  const body = Buffer.from(await (await fetch("https://cdn.tailwindcss.com/3.4.17")).arrayBuffer());
  mkdirSync(artifacts, { recursive: true });
  writeFileSync(file, body);
  return body;
}

/**
 * Call once per test file. `open(role)` returns `{page, requests, unknown, errors, live}`; `finish()` closes everything
 * and saves the endpoints this file exercised for the coverage check.
 */
export async function setup(testFile) {
  const server = await startServer();
  const browser = await chromium.launch({ executablePath: chromePath(), headless: process.env.HEADED !== "1", args: ["--use-angle=swiftshader"] });
  const tailwindBody = await tailwind();
  const seen = new Set();
  const contexts = [];

  async function open(role, { overrides, lang, dark, viewport = { width: 1280, height: 900 }, fonts = false, signedIn = true, initScript, storage = {}, external = {} } = {}) {
    // Live pages keep running timers and scenes, so leaving earlier ones open starves later page loads.
    await Promise.all(contexts.splice(0).map((c) => c.close().catch(() => {})));
    const context = await browser.newContext({ viewport });
    contexts.push(context);
    const page = await context.newPage();
    page.setDefaultTimeout(Number(process.env.E2E_TIMEOUT ?? 30_000));
    const requests = [];
    const unknown = [];
    const errors = [];
    page.on("pageerror", (e) => errors.push(e.message));
    await page.route(/^https?:\/\/(?!127\.0\.0\.1|localhost)/, (route) => {
      const url = route.request().url();
      if (url.includes("cdn.tailwindcss.com")) return route.fulfill({ contentType: "text/javascript", body: tailwindBody });
      const faked = Object.entries(external).find(([host]) => url.includes(host));
      if (faked) return route.fulfill({ contentType: "application/json", headers: { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*" }, body: JSON.stringify(faked[1]) });
      if (fonts) return route.continue();
      return route.abort();
    });
    const live = await mockApi(page, { role, overrides, seen, requests, unknown });
    const stored = signedIn ? JSON.stringify({ token: `mock-${role}`, user: userView(role), providerId: ROLES[role].providerId ?? null }) : null;
    await context.addInitScript(([session, language, isDark]) => {
      if (session) localStorage.setItem("wadii.session.v1", session);
      if (language) localStorage.setItem("language", language);
      if (isDark) localStorage.setItem("darkMode", "true");
    }, [stored, lang ?? null, dark ?? false]);
    await context.addInitScript((seed) => { for (const [k, v] of Object.entries(seed)) localStorage.setItem(k, v); }, storage);
    if (initScript) await context.addInitScript(initScript);
    await page.goto(server.url);
    return { page, requests, unknown, errors, live, context };
  }

  async function finish() {
    await Promise.all(contexts.map((c) => c.close().catch(() => {})));
    await browser.close();
    await server.close();
    const dir = join(artifacts, "seen");
    mkdirSync(dir, { recursive: true });
    writeFileSync(join(dir, `${basename(testFile).replace(/\W/g, "_")}.json`), JSON.stringify([...seen]));
  }

  return { open, finish };
}

/** Clicks a navigation item. The name is a regex because unread badges add text to the accessible name. */
export async function openNav(page, name) {
  const item = page.getByRole("button", { name }).or(page.getByRole("link", { name })).first();
  await item.click();
}

/** The input of a labelled form field. The design system's labels aren't tied to inputs by `for`, so this goes by structure. */
export const field = (scope, label) => {
  const page = typeof scope.page === "function" ? scope.page() : scope;
  return scope.locator("div:has(> label)").filter({ has: page.locator("> label", { hasText: label }) }).last().locator("input, select, textarea").first();
};

/** Resolves once `file chooser` opens from `action`, with the input's `accept` attribute. */
export async function acceptOf(page, action) {
  const [chooser] = await Promise.all([page.waitForEvent("filechooser"), action()]);
  return chooser.element().getAttribute("accept");
}

/** Waits for a condition on recorded state that no element reflects, and fails with `message` if it never holds. */
export async function until(condition, message = "condition never became true", timeoutMs = 10_000) {
  const end = Date.now() + timeoutMs;
  while (!condition()) {
    if (Date.now() > end) throw new Error(message);
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
}
