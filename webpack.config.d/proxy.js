// Dev server: http://localhost:3005. Every /api call goes to the Spring backend, path unchanged
// (the backend serves /api/v1/...). Override the target with WADII_API_URL, e.g.
//   WADII_API_URL=http://localhost:8081 ./gradlew jsBrowserDevelopmentRun
config.devServer = Object.assign({}, config.devServer, {
    port: 3005,
    // Voyager handles navigation inside the page. Send browser visits to old paths back to its entry point.
    setupMiddlewares(middlewares) {
        middlewares.unshift({
            name: "wadii-entry-redirect",
            middleware(req, res, next) {
                const pathname = new URL(req.url, "http://localhost").pathname;
                const isPage = ["GET", "HEAD"].includes(req.method) && req.headers.accept?.includes("text/html");
                const isApi = pathname === "/api" || pathname.startsWith("/api/");
                if (isPage && pathname !== "/" && !isApi && !/\.[^/]+$/.test(pathname)) {
                    res.writeHead(302, { Location: "/" });
                    res.end();
                    return;
                }
                next();
            }
        });
        return middlewares;
    },
    proxy: [
        {
            context: ["/api"],
            target: process.env.WADII_API_URL || "http://localhost:8080",
            changeOrigin: true
        }
    ]
});
