// Serves the built development bundle, so tests need no Gradle dev server holding a port.
import { createReadStream, existsSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { dirname, extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..", "..", "build");
const dirs = [join(root, "processedResources", "js", "main"), join(root, "kotlin-webpack", "js", "developmentExecutable")];
const types = { ".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".mjs": "text/javascript", ".wasm": "application/wasm", ".map": "application/json", ".json": "application/json", ".png": "image/png", ".svg": "image/svg+xml" };

export function startServer() {
  if (!existsSync(join(dirs[1], "wadii.js"))) {
    throw new Error("Bundle not found. Run: gradlew jsBrowserDevelopmentWebpack --offline");
  }
  const server = createServer((req, res) => {
    const rel = normalize(decodeURIComponent(new URL(req.url, "http://x").pathname)).replace(/^[/\\]+/, "") || "index.html";
    if (rel.includes("..")) { res.writeHead(400).end(); return; }
    const file = dirs.map((d) => join(d, rel)).find((f) => existsSync(f) && statSync(f).isFile());
    if (!file) { res.writeHead(404).end(); return; }
    res.writeHead(200, { "Content-Type": types[extname(file)] ?? "application/octet-stream" });
    createReadStream(file).pipe(res);
  });
  return new Promise((resolve) => {
    server.listen(0, "127.0.0.1", () => resolve({
      url: `http://127.0.0.1:${server.address().port}`,
      close: () => new Promise((done) => { server.closeAllConnections(); server.close(done); })
    }));
  });
}
