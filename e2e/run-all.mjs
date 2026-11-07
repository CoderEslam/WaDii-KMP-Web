// Runs every browser test against the built development bundle and the API_V1 mock.
import { spawnSync } from "node:child_process";
import { rmSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
rmSync(join(here, ".artifacts", "seen"), { recursive: true, force: true });
const status = spawnSync(process.execPath, ["--test", "--test-concurrency=1", "*.test.mjs"], { cwd: here, stdio: "inherit" }).status ?? 1;
process.exit(status);
