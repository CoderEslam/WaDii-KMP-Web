// Runs every browser test, then the endpoint coverage check, and reports both even when the tests fail.
import { spawnSync } from "node:child_process";
import { rmSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
// Coverage must describe this run only, so requests recorded by earlier runs are cleared first.
rmSync(join(here, ".artifacts", "seen"), { recursive: true, force: true });

const run = (args) => spawnSync(process.execPath, args, { cwd: here, stdio: "inherit" }).status ?? 1;
const tests = run(["--test", "--test-concurrency=1", "*.test.mjs"]);
const coverage = run(["coverage-check.mjs"]);
process.exit(tests || coverage);
