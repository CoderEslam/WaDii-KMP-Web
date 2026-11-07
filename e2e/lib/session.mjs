// Starts the app in a browser signed in as a role (and mode), and records what it asks the API for.
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { basename, dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright-core";
import { me, ROLES } from "./fixtures.mjs";
import { mockApi } from "./mock-api.mjs";
import { startServer } from "./server.mjs";

const here = dirname(fileURLToPath(import.meta.url));
export const artifacts = join(here, "..", ".artifacts");

function chromePath() {
  const base = join(process.env.LOCALAPPDATA ?? "", "ms-playwright");
  const found = ["chromium-1248", "chromium-1228"].map((v) => join(base, v, "chrome-win64", "chrome.exe")).find(existsSync);
  if (!found) throw new Error(`No cached Chromium under ${base}`);
  return found;
}

/**
 * Call once per test file. `open(role, opts)` returns `{page, requests, unknown, errors}`; `finish()` closes everything
 * and saves the endpoints this file exercised.
 */
export async function setup(testFile) {
  const server = await startServer();
  const browser = await chromium.launch({ executablePath: chromePath(), headless: process.env.HEADED !== "1", args: ["--use-angle=swiftshader"] });
  const seen = new Set();
  const contexts = [];

  async function open(role, { overrides, lang = "en", viewport = { width: 1280, height: 900 }, signedIn = true, mode } = {}) {
    await Promise.all(contexts.splice(0).map((c) => c.close().catch(() => {})));
    const context = await browser.newContext({ viewport });
    contexts.push(context);
    const page = await context.newPage();
    page.setDefaultTimeout(Number(process.env.E2E_TIMEOUT ?? 15_000));
    const requests = [];
    const unknown = [];
    const errors = [];
    page.on("pageerror", (e) => errors.push(e.message));
    page.on("console", (m) => { if (m.type() === "error" && !/Failed to load resource/.test(m.text())) errors.push(m.text()); });
    // No network outside the test server (fonts fall back to system fonts).
    await page.route(/^https?:\/\/(?!127\.0\.0\.1|localhost)/, (route) => route.abort());
    await mockApi(page, { role, overrides, seen, requests, unknown });
    const stored = signedIn ? JSON.stringify({ token: `mock-${role}`, user: me(role) }) : null;
    await context.addInitScript(([session, language, appMode]) => {
      if (session) localStorage.setItem("wadii.session.v2", session);
      localStorage.setItem("language", language);
      localStorage.setItem("wadii.mode", appMode);
    }, [stored, lang, mode ?? ROLES[role]?.mode ?? "CUSTOMER"]);
    await page.goto(server.url);
    return { page, requests, unknown, errors, context };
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

/** Clicks a navigation item (rail on desktop). The name is a regex because badges add text. */
export async function openNav(page, name) {
  await page.locator(".rail").getByRole("button", { name }).first().click();
}

/** Saves a full-page screenshot under e2e/.artifacts/shots. */
export async function shot(page, name) {
  const dir = join(artifacts, "shots");
  mkdirSync(dir, { recursive: true });
  await page.screenshot({ path: join(dir, `${name}.png`), fullPage: true });
}

/** Waits for a condition on recorded state that no element reflects. */
export async function until(condition, message = "condition never became true", timeoutMs = 10_000) {
  const end = Date.now() + timeoutMs;
  while (!condition()) {
    if (Date.now() > end) throw new Error(message);
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
}
