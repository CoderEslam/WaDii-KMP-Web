// Lists API_V1.md endpoints whose path never appears in the Kotlin data layer.
// Usage: node scripts/endpoint-coverage.mjs        (exit 1 when something is missing)
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(fileURLToPath(new URL(".", import.meta.url)), "..");
const contract = readFileSync(join(root, "API_V1.md"), "utf8");

const endpoints = new Set();
const add = (method, path) => {
  path = path.replace(/[`*]/g, "").split("?")[0].replace(/[.,;:)]+$/, "");
  if (!path.startsWith("/")) return;
  // Expand "a|b|c" alternatives inside one segment: /admin/users/{id}/suspend|ban|reactivate
  const segs = path.split("/");
  const idx = segs.findIndex((s) => s.includes("|"));
  if (idx >= 0) { for (const alt of segs[idx].split("|")) add(method, [...segs.slice(0, idx), alt, ...segs.slice(idx + 1)].join("/")); return; }
  endpoints.add(`${method} ${path}`);
};

for (const m of contract.matchAll(/\b(GET|POST|PUT|PATCH|DELETE)\s*\|?\s*`?(\/[A-Za-z0-9/{}\-_.|]+)/g)) add(m[1], m[2]);
// Order actions table: "| start | provider | …" → POST /orders/{id}/start
const actions = contract.split("Order actions")[1]?.split("### GET /orders/{id}/events")[0] ?? "";
for (const m of actions.matchAll(/^\| ([a-z][a-z\-/{}, ]+?) \|/gm)) {
  for (const a of m[1].split(",").map((s) => s.trim())) {
    if (a.startsWith("charges/{cid}/approve")) { add("POST", "/orders/{id}/charges/{cid}/approve"); add("POST", "/orders/{id}/charges/{cid}/reject"); }
    else if (a && a !== "action" && !a.startsWith("/")) add("POST", `/orders/{id}/${a}`);
  }
}
// Admin applications row uses "…/{providerId}/action"
for (const a of ["start-review", "approve", "reject"]) add("POST", `/admin/provider-applications/{providerId}/${a}`);
for (const e of [...endpoints]) if (e.includes("…") || e.endsWith("/")) endpoints.delete(e);

const sources = [];
(function walk(dir) {
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) walk(p); else if (p.endsWith(".kt")) sources.push(readFileSync(p, "utf8"));
  }
})(join(root, "src", "jsMain", "kotlin", "com", "wadii"));
const code = sources.join("\n");

const esc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
const missing = [];
for (const e of [...endpoints].sort()) {
  const path = e.split(" ")[1];
  const pattern = path.split("/").map((seg) => (seg.startsWith("{") ? "(\\$\\{?[^/\"]+\\}?|\\$\\w+)" : esc(seg))).join("/");
  if (!new RegExp(`"${pattern}"`).test(code) && !new RegExp(`"${pattern}/?\\$`).test(code) && !new RegExp(`${pattern}"`).test(code)) missing.push(e);
}
console.log(`${endpoints.size} endpoints in API_V1.md, ${endpoints.size - missing.length} referenced in code`);
for (const m of missing) console.log(`missing: ${m}`);
process.exit(missing.length ? 1 : 0);
