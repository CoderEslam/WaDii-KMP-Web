// Dev server: http://localhost:3005. Every /api call goes to the Spring backend, path unchanged
// (the backend serves /api/v1/...). Override the target with WADII_API_URL, e.g.
//   WADII_API_URL=http://localhost:8081 ./gradlew jsBrowserDevelopmentRun
config.devServer = Object.assign({}, config.devServer, {
    port: 3005,
    historyApiFallback: true,
    proxy: [
        {
            context: ["/api"],
            target: process.env.WADII_API_URL || "http://localhost:8080",
            changeOrigin: true
        }
    ]
});
