# Real-backend lifecycle run

Mocked tests can't prove the client matches the backend. This script drives the whole order lifecycle through the UI
against a real `WaDii-Spring`, using a scratch database. It creates its own accounts, with a unique suffix per run.

## 1. Start the backend

From `../WaDii-Spring`, branch `feature/marketplace-rearchitecture`, against the scratch database `wadii_e2e`.
The arguments override `.env`. Don't point this at the `wadii` database.

```powershell
.\gradlew.bat bootRun --args="--server.port=8081 --spring.datasource.url=jdbc:postgresql://localhost:5432/wadii_e2e --ADMIN_EMAIL=e2e-admin@example.com --ADMIN_PASSWORD=E2e-admin-password-1"
```

The admin account is created on first start, in the scratch database only.

## 2. Build the client and run

```bash
./gradlew.bat jsBrowserDevelopmentWebpack --offline -q
cd e2e && REAL_API=http://localhost:8081 node real/lifecycle.mjs
```

The script refuses to start if `REAL_API` doesn't serve the public catalog without a token. API requests are rewritten
to `REAL_API`, and all other external traffic is blocked, so the hosted server in `Constants.kt` is never contacted.
