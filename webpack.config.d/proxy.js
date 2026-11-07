// Dev server: http://localhost:3005. Every /api call goes to the local Spring backend, path unchanged
// (the backend serves /api/v1/...).
config.devServer = Object.assign({}, config.devServer, {
    port: 3005,
    historyApiFallback: true,
    proxy: [
        {
            context: ["/api"],
            target: "http://localhost:8080",
            changeOrigin: true
        }
    ]
});
