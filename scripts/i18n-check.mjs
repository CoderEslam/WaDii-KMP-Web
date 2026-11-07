// Lists English keys used in tr(...) / trCount(...) calls that have no Arabic entry in core/i18n/ar.
// Usage: node scripts/i18n-check.mjs [path-filter]
// Only string literals are checked; keys passed through variables (enum labels) are not.
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(fileURLToPath(new URL(".", import.meta.url)), "..", "src", "jsMain", "kotlin", "com", "wadii");
const filter = process.argv[2] ?? "";

const files = [];
(function walk(dir) {
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) walk(p);
    else if (p.endsWith(".kt")) files.push(p);
  }
})(root);

// A Kotlin "..." literal without templates; \" and \\ escapes are unescaped to the runtime text.
const lit = String.raw`"((?:[^"\\$]|\\.|\$(?![{a-zA-Z]))*)"`;
const unescape = (s) => s.replace(/\\(.)/g, (_, c) => ({ n: "\n", t: "\t" }[c] ?? c));

const dictionary = new Map();
for (const f of files.filter((f) => f.includes(join("core", "i18n", "ar")))) {
  const src = readFileSync(f, "utf8");
  for (const m of src.matchAll(new RegExp(`${lit}\\s+to\\s+${lit}`, "g"))) dictionary.set(unescape(m[1]), unescape(m[2]));
}

const missing = new Map();
const templated = [];
for (const f of files) {
  const rel = relative(root, f).replaceAll("\\", "/");
  if (rel.startsWith("core/i18n")) continue;
  const src = readFileSync(f, "utf8");
  for (const m of src.matchAll(new RegExp(String.raw`\btr\(\s*${lit}`, "g"))) {
    const key = unescape(m[1]);
    if (!dictionary.has(key)) missing.set(key, (missing.get(key) ?? new Set()).add(rel));
  }
  for (const m of src.matchAll(new RegExp(String.raw`\btrCount\([^,]+,\s*${lit}\s*,\s*${lit}`, "g"))) {
    for (const key of [unescape(m[1]), unescape(m[2])]) {
      if (!dictionary.has(key)) missing.set(key, (missing.get(key) ?? new Set()).add(rel));
    }
  }
  // tr("... $x ...") would look up a different key every time: always a bug.
  for (const m of src.matchAll(/\btr\(\s*"[^"]*\$[{a-zA-Z][^"]*"/g)) templated.push(`${rel}: ${m[0]}`);
}

let shown = 0;
for (const [key, where] of missing) {
  const places = [...where];
  if (filter && !places.some((p) => p.includes(filter))) continue;
  shown++;
  console.log(`missing: ${JSON.stringify(key)}  <- ${places.join(", ")}`);
}
for (const t of templated) if (!filter || t.includes(filter)) console.log(`template in key: ${t}`);
console.log(`---- ${shown} missing${filter ? ` matching '${filter}'` : ""}, ${missing.size} total, ${dictionary.size} Arabic entries`);
