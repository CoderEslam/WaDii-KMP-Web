// Fails when an endpoint in API_REFERENCE.md sections 2-22 was neither requested during the run nor excepted with a reason.
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { ENDPOINTS, EXCEPTIONS } from "./endpoints.mjs";

const dir = join(dirname(fileURLToPath(import.meta.url)), ".artifacts", "seen");
const seen = new Set();
if (existsSync(dir)) {
  for (const file of readdirSync(dir)) {
    for (const endpoint of JSON.parse(readFileSync(join(dir, file), "utf8"))) seen.add(endpoint);
  }
}

const known = new Set(ENDPOINTS);
const missing = ENDPOINTS.filter((e) => !seen.has(e) && !(e in EXCEPTIONS));
const unlisted = [...seen].filter((e) => !known.has(e)).sort();

console.log(`\nEndpoint coverage: ${ENDPOINTS.length - missing.length}/${ENDPOINTS.length} (${Object.keys(EXCEPTIONS).length} excepted)`);
if (unlisted.length) console.log(`Requested but not in the reference:\n  ${unlisted.join("\n  ")}`);
if (missing.length) {
  console.log(`Not exercised:\n  ${missing.join("\n  ")}`);
  process.exit(1);
}
