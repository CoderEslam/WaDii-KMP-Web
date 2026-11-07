# Bind Every API_REFERENCE Endpoint: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every endpoint in `API_REFERENCE.md` sections 2-22 has a repository binding and a screen its role can reach, apart from the owner's listed exceptions, proven by running the app.

**Architecture:** Extend the existing `data/`, `domain/`, `features/` layers. New screens reuse `PagedListViewModel`, `BaseViewModel`, `SectionModel` and `ui/*`. A new `e2e/` Node project drives the built app with Playwright, using a recording API mock and then the real backend.

**Tech Stack:** Kotlin 2.1.20 (JS IR), Compose HTML, Voyager, Koin, Ktor; Node's built-in test runner with `playwright-core`.

**Spec:** `docs/superpowers/specs/2026-11-04-bind-all-api-design.md`

## Global Constraints

- Read `docs/FRONTEND_ARCHITECTURE.md`. Copy the closest existing feature; add no new abstraction types.
- Do not edit `../WaDii-Spring`. Report backend defects.
- **Make no git commits.** The owner chose to leave the tree uncommitted. Do not stage or delete existing changes, including `legacy/`, `wadii-dist/`.
- Permission checks go only through `PermissionManager` (`core/session/Permissions.kt`). Never compare roles in screens.
- Every new user-facing string uses `tr("English key")` with an entry in the matching `core/i18n/ar/*Ar.kt`.
- Every screen has loading, empty and error states. Mutations re-fetch. Irreversible actions use `ConfirmDialog`.
- Before any UI edit in a session, run `"C:/Users/M/.claude/plugins/cache/impeccable/impeccable/4.8.0/skills/impeccable/scripts/impeccable.cmd" context` once and read that skill's `reference/craft-floor.md`. Mode is Operate; keep the existing design system.
- Never run tests against the service now on port 8080, and never point a backend at the `wadii` database.
- No cross-feature contract signature in `FRONTEND_ARCHITECTURE.md` may change, except by adding optional parameters.

**Verify command** (after every task):

```bash
cd C:/Users/M/IdeaProjects/WaDii-KMP
bash scripts/check.sh                 # expected: 0 total errors
node scripts/i18n-check.mjs           # expected: no missing keys in files you touched
./gradlew.bat jsBrowserDevelopmentWebpack --offline -q && (cd e2e && npm test)
```

## Review Focus

1. A finance-only admin following any order link or notification lands on a working read-only view, never a 403. Test in Task 3.
2. A wrong current password keeps the user signed in, while a truly expired token still ends the session. Test in Task 2.
3. A provider who is also a customer never sees "Offers received", because the backend would return their sent offers under that heading. Test in Task 4.
4. After a customer deletes their rating, the card returns to "Rate the provider" rather than showing a stale rating. Test in Task 5.
5. Arabic layout on each new screen stays right-to-left, with no untranslated strings. Check in Task 9.

---

### Task 1: E2E harness and the endpoint coverage check

**Files:**
- Create: `e2e/package.json`, `e2e/lib/server.mjs`, `e2e/lib/mock-api.mjs`, `e2e/lib/session.mjs`, `e2e/endpoints.mjs`, `e2e/coverage.test.mjs`, `e2e/smoke.test.mjs`
- Modify: `.gitignore` (add `e2e/node_modules/`, `e2e/.artifacts/`)

**Interfaces:**
- Produces:
  - `startServer(): Promise<{url, close}>` serves `build/processedResources/js/main` and `build/kotlin-webpack/js/developmentExecutable` on port 3010.
  - `mockApi(page, {overrides, recorder})` fulfils `http://localhost:8080/**` with envelope-shaped fixtures. `overrides` is a map of `"METHOD /path"` to `{status, body}`. Unknown routes return 404 and are logged.
  - `signInAs(page, role)`, where role is `USER | PROVIDER | SUPER | SUPPORT | CONTENT | FINANCE`. It writes the session keys `core/session/Session` reads, then reloads.
  - `openNav(page, /name/)` clicks a nav item by accessible name.
  - `recorder.seen: Set<"METHOD /normalized/path">`, with numeric ids normalized to `{id}`, persisted to `e2e/.artifacts/seen-*.json` per test file.
  - `ENDPOINTS: string[]` and `EXCEPTIONS: {[endpoint]: reason}` in `endpoints.mjs`.

- [ ] **Step 1:** Create `e2e/package.json` with `"type": "module"`, dev dependency `playwright-core`, and `"test": "node --test --test-concurrency=1 ."`. Run `npm install` in `e2e/`. Do not add a root `package.json`, which could interfere with the Kotlin build. Launch `%LOCALAPPDATA%\ms-playwright\chromium-1248\chrome-win64\chrome.exe`, falling back to `chromium-1228`, with `--use-angle=swiftshader`. Run headless by default and headed when `HEADED=1`, because the suite runs repeatedly on the owner's desktop.
- [ ] **Step 2:** Write `endpoints.mjs` listing every REST endpoint of sections 2-22 as `"METHOD /api/v1/normalized/path"`, transcribed directly from the reference. Put in `EXCEPTIONS`: `vendor=AGORA` variants (D2) and any endpoint that a later task's real-backend run covers but a mock can't trigger, each with a reason. STOMP `/app/chat.send` (D1) is noted but isn't a REST row.
- [ ] **Step 3:** Write `smoke.test.mjs`: test `each role signs in and sees its start screen`. For each role, sign in and assert no uncaught page errors and the expected nav item is visible (USER "My orders", PROVIDER "Invited orders", SUPER/SUPPORT "Orders", CONTENT "Catalog", FINANCE "Payments").
- [ ] **Step 4:** Write `coverage.test.mjs`: test `every endpoint is exercised or excepted`. It merges `.artifacts/seen-*.json` and fails listing `ENDPOINTS` minus seen minus exceptions. Name it so it runs last under `--test-concurrency=1`, or run it as a separate script from `npm test` if ordering is unreliable.
- [ ] **Step 5:** Run the verify command. Expected: smoke PASS, coverage FAIL with a long missing list. That list is the task backlog baseline; later tasks and existing-flow tests shrink it.

### Task 2: Contract bugs (A1-A4)

**Files:**
- Modify: `core/network/ApiClient.kt:170`, `features/account/profile/Profile.kt:161`, `features/money/components/DisputeForms.kt:107`, `core/Common.kt`, `data/money/MoneyRepositoryImpl.kt:13`, `data/provider/ProviderRepositoryImpl.kt:96-125`, `features/provider/offer/ProviderOfferPanel.kt:231`, `features/provider/policies/ProviderPoliciesScreen.kt:185`, `data/shared/SharedData.kt:126`, `domain/shared/SharedDomains.kt:123`, `domain/comms/CommsModels.kt` (comment), `features/comms/notifications/NotificationLinks.kt` (comment)
- Test: `e2e/contract-bugs.test.mjs`

**Interfaces:**
- Produces: `fun roundMoney(v: Double): Double` in `core/Common.kt`, replacing the private `money()`.

(All Kotlin paths in this plan are relative to `src/jsMain/kotlin/com/wadii/`.)

- [ ] **Step 1: Write failing tests** in `contract-bugs.test.mjs`:
  - `wrong current password stays signed in`: mock `POST /api/v1/auth/change-password` as 401 `{code:"INVALID_CREDENTIALS", message:"The current password is wrong."}`. Submit the form. Assert the text "The current password is wrong." is visible and the Profile page, not sign-in, remains.
  - `expired token still ends the session`: mock `GET /api/v1/users/me` as 401 `TOKEN_EXPIRED`. Assert sign-in shows.
  - `evidence picker refuses mov and offers audio`: open the add-evidence dialog as USER. For VIDEO assert the file input's `accept` lacks `.mov`. For DOCUMENT assert it contains `.mp3`, `.ogg` and `.m4a`.
  - `offer amount over 2 decimals is refused client-side`: enter labor `10.555`. Assert an inline error and that no `POST /api/v1/responses` was recorded.
- [ ] **Step 2:** Run `cd e2e && node --test contract-bugs.test.mjs`. Expected: FAIL on all but the expired-token test.
- [ ] **Step 3:** A1: in `ApiClient.failure` do not call `Session.end` when `code == ErrorCodes.INVALID_CREDENTIALS`. In `Profile.kt:161`, when `r.apiCode == INVALID_CREDENTIALS`, show `tr("The current password is wrong.")` on `currentPassword`. Sign-in keeps its own message.
- [ ] **Step 4:** A2: update the `accept` strings. A3: move rounding to `roundMoney`, apply it to `laborCost`, `partsCost`, `discount` and part prices in `submit` and `update`, and extend `moneyError` to reject more than 2 decimals with `tr("Use at most 2 decimal places.")`.
- [ ] **Step 5:** A4: remove `createdAt` from `PolicyTermsDto`, its mapper and `Policy` only if no snapshot use depends on it. `SnapshotView` does send it, so keep the field if `/orders/{id}/policies` uses it, and delete only the history row at `ProviderPoliciesScreen.kt:185`. A5: rewrite the comments to say the backend doesn't send these keys today and the order is the landing page.
- [ ] **Step 6:** Run the verify command. Expected: these tests PASS.

### Task 3: Finance order view and the shared order route (B3, B7, A5)

**Files:**
- Create: `features/money/order/FinanceOrderScreen.kt`, `features/orders/OrderRoute.kt`
- Modify: `features/money/MoneyModule.kt`, `features/money/order/OrderMoneySection.kt:23-60,153-160`, `features/money/payments/PaymentDetailScreen.kt:131`, `features/money/refunds/RefundDetailScreen.kt:108`, `features/money/disputes/DisputeDetailScreen.kt:149`, `features/comms/notifications/NotificationLinks.kt:23`
- Test: `e2e/finance-order.test.mjs`

**Interfaces:**
- Produces:
  - `fun orderScreen(orderId: Long): Screen` in `OrderRoute.kt`: returns `FinanceOrderScreen(orderId)` when `can(VIEW_PAYMENTS) && !can(VIEW_ALL_ORDERS)`, else `OrderDetailScreen(orderId)`.
  - `class FinanceOrderScreen(val orderId: Long) : Screen`, with `key` overridden.
  - `OrderMoneyModel.charges: RequestState<List<Charge>>`, loaded in `reload()` through `repo.charges(orderId)`.

- [ ] **Step 1: Write failing tests:**
  - `finance reaches a working order view from a payment`: FINANCE opens a payment, clicks "Open order". Assert financial totals, charges and appointment show, and `GET /api/v1/orders/{id}` was never requested.
  - `finance notification opens the finance view`: a `PAYMENT_DISPUTED` notification with `orderId` and no `data` leads to the same screen.
  - `support still gets the full order`: SUPPORT clicking "Open order" requests `GET /api/v1/orders/{id}`.
  - `invoice before completion`: `/invoice` mocked 404 `INVOICE_NOT_FOUND` shows "Issued when the order completes", not an error.
  - `no appointment`: `/appointment` mocked 404 shows an empty message.
  - `charges load from their endpoint`: on a customer's order payments tab, `GET /api/v1/orders/{id}/charges` is recorded and its rows display.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** Implement `orderScreen` and replace `OrderDetailScreen(...)` at the three money screens and in `notificationDestination`. Leave customer and provider call sites and `ConversationScreen:88` unchanged, since those callers can open orders.
- [ ] **Step 4:** Add `charges` to `OrderMoneyModel`. Change `ChargesBlock` to take that list instead of `f.charges`, showing its loading and error states. Totals stay on `OrderFinancials`.
- [ ] **Step 5:** Implement `FinanceOrderScreen` with a small `BaseViewModel` holding four independent `RequestState`s, so one failing section doesn't blank the page. Reuse `BreakdownBlock`, `InvoiceView` and existing rows, changing `private` to `internal` where needed. Show read-only sections only: no action controls. Register it in `MoneyModule`.
- [ ] **Step 6:** Run the verify command. Expected: these tests PASS.

### Task 4: Sent and received offers (B1, B2)

**Files:**
- Create: `features/provider/orders/SentOffersScreen.kt`, `features/orders/list/ReceivedOffersScreen.kt`
- Modify: `domain/orders/Orders.kt:248`, `data/orders/OrdersData.kt:319`, `features/provider/ProviderModule.kt`, `features/orders/OrdersModule.kt`, `ui/Layout.kt`, `core/session/Permissions.kt`
- Test: `e2e/offers-lists.test.mjs`

**Interfaces:**
- Produces:
  - `OrdersRepository.receivedOffers(page: Int, size: Int = 20): RequestState<Page<Offer>>` calling `GET /responses/mine`.
  - `class SentOffersViewModel(repo: ProviderWorkspaceRepository) : PagedListViewModel<MyOffer, Nothing>()`, as `MyPaymentsViewModel` does.
  - `class ReceivedOffersViewModel(repo: OrdersRepository) : PagedListViewModel<Offer, Nothing>()`.
  - `Permission.VIEW_RECEIVED_OFFERS`, granted only to `Role.USER`.

- [ ] **Step 1: Write failing tests:**
  - `provider lists sent offers`: nav "Sent offers" shows a row with price and status. Clicking opens the order.
  - `customer lists received offers`: USER nav "Offers received" shows the provider name and price. Clicking opens the order.
  - `provider acting as customer has no received offers link`: PROVIDER nav lacks "Offers received".
  - `empty and error states`: empty page shows the hint. A 500 shows retry, and retrying reloads.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** Implement both, modelled on `features/money/payments/MyPaymentsScreen.kt`, using `ListRow` with `status.label` and `status.tone`. Add nav links: Workspace "Sent offers" using `Icons.TAG`; Activity "Offers received" gated on the new permission. An offer with null `orderId` renders no click action.
- [ ] **Step 4:** Run the verify command. Expected: these tests PASS.

### Task 5: Delete and moderate ratings (B4, B5)

**Files:**
- Modify: `features/orders/detail/OrderSections.kt:240`, `features/orders/detail/OrderDetailViewModel.kt`, `features/orders/detail/OrderDialogs.kt`, `features/marketplace/providers/ProviderPublicViewModel.kt`, `features/marketplace/providers/ProviderPublicScreen.kt:72-74,144-148,195-215`, `features/marketplace/providers/ProvidersScreen.kt`, `ui/Layout.kt`
- Test: `e2e/ratings.test.mjs`

**Interfaces:**
- Produces: `OrderDialog.DeleteRating`, `OrderDetailEvent.DeleteRating`, `ProviderPublicEvent.DeleteRating(id: Long)`.

- [ ] **Step 1: Write failing tests:**
  - `author deletes own rating`: confirm the dialog, `DELETE /api/v1/ratings/{id}` is recorded, and with `/rating` then mocked 404 the card shows "Rate the provider".
  - `canceling the dialog keeps the rating`: no DELETE is recorded.
  - `content admin removes a review`: CONTENT uses nav "Provider reviews", opens a provider, deletes a review, and it leaves the list.
  - `moderator sees no customer actions`: CONTENT sees no Follow, quote or save controls on the provider page.
  - `customer sees no moderation`: USER sees no delete on another customer's review.
  - `delete failure`: a 403 toasts the message and keeps the row.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** Order rating card: show Delete when `customer || can(MODERATE_RATINGS)`, through `ConfirmDialog`, then re-fetch the rating.
- [ ] **Step 4:** Provider page: delete on each review when `can(MODERATE_RATINGS)`, reload ratings after success. Gate Follow, quote and save on `can(PLACE_ORDERS)`. Check the "Follow them" copy at line 215 and the empty hint at line 131 still read correctly for admins.
- [ ] **Step 5:** `ui/Layout.kt`: admin group adds "Provider reviews" opening `ProvidersScreen()` when `MODERATE_RATINGS` is held. Check that `ProvidersScreen` shows no order action for admins.
- [ ] **Step 6:** Run the verify command. Expected: these tests PASS.

### Task 6: Support chat and platform policies (B6, B8)

**Files:**
- Create: `features/marketplace/policies/PlatformPoliciesScreen.kt`
- Modify: `features/orders/detail/OrderDetailScreen.kt:254`, `features/marketplace/providers/ProviderPublicScreen.kt:259` (`PolicyCard` becomes `internal`), `features/marketplace/MarketplaceModule.kt`, `features/account/profile/Profile.kt`
- Test: `e2e/support-and-policies.test.mjs`

**Interfaces:**
- Produces: `class PlatformPoliciesScreen : Screen`, loading `PoliciesRepository.platform()`.

- [ ] **Step 1: Write failing tests:**
  - `support reads an order chat`: SUPPORT opens an accepted order, clicks "Open chat", sees messages and the Read-only notice, sees no composer, and no `POST .../read` is recorded. A media message requests `GET /api/v1/messages/{id}/file`.
  - `chat not open yet`: `/conversation` mocked 404 shows "Chat opens once an offer is accepted".
  - `platform policies from profile`: USER, PROVIDER and FINANCE each open Profile, click the link, and see policy cards. A 500 shows retry.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** Extend the condition at `OrderDetailScreen.kt:254` to include `OrderRelation.ADMIN`. The read-only mode in `ConversationViewModel.kt:49` already handles the rest; do not add new logic there.
- [ ] **Step 4:** Implement the screen and add a link section on Profile for all roles.
- [ ] **Step 5:** Run the verify command. Expected: these tests PASS.

### Task 7: Admin parameters (C1, C2, C5, C6)

**Files:**
- Modify: `features/admin/ads/AdminAdsScreen.kt:154-160`, `features/admin/ads/AdminAdsViewModel.kt:86-90,178`, `features/admin/catalog/AdminCatalogScreen.kt`, `features/admin/catalog/AdminCatalogViewModel.kt:96,120,157`
- Test: `e2e/admin-params.test.mjs`

**Interfaces:**
- Produces: `AdminAdsEvent.StatsDays(days: Int)`, `AdminCatalogEvent.ShowInactive(show: Boolean)`, and an `active: Boolean` field on `AdminCatalogEvent.AddService` and `AddReason`.

- [ ] **Step 1: Write failing tests:**
  - `mark ad expired`: after confirming, `PUT /api/v1/admin/advertisements/{id}/status/EXPIRED` is recorded. An already expired ad offers no such action.
  - `ad stats period`: choosing 7 requests `stats?days=7`, and the dialog defaults to `days=30`.
  - `hide inactive services`: turning the toggle off requests `includeInactive=false`, and it starts on.
  - `create inactive`: switching Active off on the service and reason forms sends `"active":false`.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** Implement using `AdConfirm.Status(ad, AdStatus.EXPIRED)`, `FilterChips` for days, and the existing `Toggle`.
- [ ] **Step 4:** Run the verify command. Expected: these tests PASS.

### Task 8: Order parameters (C3, C4, C7)

**Files:**
- Modify: `features/orders/detail/OrderDetailViewModel.kt:82,138-143`, `features/orders/detail/OrderDialogs.kt:204-240`, `App.kt`, `features/money/components/DisputeForms.kt:66-110`, `features/money/disputes/DisputeDetailScreen.kt:159`
- Test: `e2e/order-params.test.mjs`

**Interfaces:**
- Produces:
  - `OrderDetailEvent.Schedule(startAt: String, reason: String?, branchId: Long?)`.
  - `OrderDetailState.branches: RequestState<List<ProviderBranch>>` (use the existing branch domain type).
  - `AddEvidenceDialog(..., messages: RequestState<List<ChatMessage>>?, ...)`, where `null` means the caller can't read chats.

- [ ] **Step 1: Write failing tests:**
  - `customer picks a branch`: the schedule dialog lists active branches of the accepted provider, loaded by `GET /api/v1/providers/{id}`, defaults to the current one, and the `PUT` body has the chosen `branchId`.
  - `provider picks a branch`: the list loads from `GET /api/v1/providers/me`.
  - `restored session sends the FCM token`: with `FcmService` stubbed to return a token, `PATCH /api/v1/users/me` has `fcmToken`, and a 500 there shows nothing to the user.
  - `support picks a chat message as evidence`: the list shows message text, and the POST has the chosen `messageId`.
  - `no chat yet`: conversation 404 shows the short message, and submit is refused.
  - `finance has no message kind`: FINANCE's Kind options lack the chat message kind but keep others, and `GET .../conversation` was never requested.
- [ ] **Step 2:** Run the file. Expected: FAIL.
- [ ] **Step 3:** C3: load branches when the dialog opens: `/providers/me` when `order.relation == ACCEPTED_PROVIDER`, else `GET /providers/{id}` by `acceptedProviderId`. Only active branches. Render `SelectField`. Send the choice, falling back to the current logic at `OrderDetailViewModel.kt:142` while branches are unavailable. Support admins see no scheduling, as now.
- [ ] **Step 4:** C4: in `App.kt`'s signed-in `LaunchedEffect`, fetch the token and call `AccountRepository.updateProfile(ProfileUpdate(fcmToken = token))`, ignoring the result. Send once per stored-token change to avoid a PATCH on every load: keep the last token in `localStorage`. Check that `ProfileUpdate` with only `fcmToken` omits the other fields in JSON, since this is a partial update and a null name must not reach the backend as a value.
- [ ] **Step 5:** C7: in `DisputeDetailScreen`, when `can(HANDLE_SUPPORT_DISPUTES)` or the caller is a party, load `chat.forOrder(d.orderId)` then `chat.messages(id, 0)` when the dialog opens, else pass `null`. Replace the number field with `SelectField` showing a trimmed text and time. With `messages == null`, remove `EvidenceKind.MESSAGE` from choices.
- [ ] **Step 6:** Run the verify command. Expected: these tests PASS.

### Task 9: Close coverage, then review the design

**Files:**
- Create: `e2e/existing-flows.test.mjs`, split by role if it passes about 500 lines
- Modify: `e2e/endpoints.mjs`, `core/i18n/ar/*Ar.kt`, `docs/FRONTEND_ARCHITECTURE.md` (contracts table: new screens, `orderScreen`)

- [ ] **Step 1:** Run `npm test` and read the coverage failure list. For each remaining endpoint, add a short role-driven test that triggers it by clicking through the UI. If a control can't be reached, that's a defect: fix it here, or stop and report it if the fix isn't small.
- [ ] **Step 2:** Add an exception only with a specific reason. Do not add one to make the check pass.
- [ ] **Step 3:** Run `npm test`. Expected: coverage PASS with only reasoned exceptions.
- [ ] **Step 4:** Screenshot each new or changed screen at 375px and 1280px, in English and Arabic, and light and dark, into `e2e/.artifacts/`. Look at them. Fix overflow, RTL, truncation and hierarchy problems, batching fixes before reshooting.
- [ ] **Step 5:** Run `/impeccable audit` and the `design-review` skill on the new screens. Fix material findings. Run keyboard and focus checks on the new dialogs and controls.
- [ ] **Step 6:** Run the verify command. Expected: everything passes.

### Task 10: Full lifecycle on the real backend

**Files:**
- Create: `e2e/real/lifecycle.mjs`, `e2e/real/README.md`
- Modify: `e2e/lib/session.mjs` (real-login mode)

**Interfaces:**
- Consumes: `REAL_API` (backend origin), `ADMIN_EMAIL`, `ADMIN_PASSWORD` from the environment. Never hard-code or log them.

- [ ] **Step 1:** Write the script. Refuse to start unless `REAL_API` is set and `GET $REAL_API/api/v1/catalog/countries` returns 200 without a token; that's the check that it isn't the unknown service on 8080. Rewrite `http://localhost:8080/**` to `REAL_API` through `page.route`, and use `context.routeWebSocket` for `/ws-native`. `SecurityConfig.java:40` allows any origin.
- [ ] **Step 2:** Create data through the API with unique emails per run: customer and provider by `/auth/register`; SUPPORT, CONTENT and FINANCE by `POST /admin/users/admins` as SUPER; verify the provider, then add branch hours, a service and a payment account.
- [ ] **Step 3:** Drive through the UI, asserting each step: create order with `providerId`, submit offer, accept, schedule with branch, select method, upload proof, confirm, start, mark done, confirm completion, invoice, rate, delete and re-rate, open a payment dispute, resolve as FINANCE, read chat as SUPPORT, moderate as CONTENT, sent and received offer lists, finance order view, wrong current password.
- [ ] **Step 4:** Ask the owner to start the backend with the command in the README, then wait. Do not launch Java from a tool:

```bash
./gradlew bootRun --args="--server.port=8081 --spring.datasource.url=jdbc:postgresql://localhost:5432/wadii_e2e"
```

Confirm the Gradle or Maven wrapper in `../WaDii-Spring` and the database credentials before writing this into the README. Also confirm `wadii_e2e` is safe to migrate.
- [ ] **Step 5:** Run `REAL_API=http://localhost:8081 node real/lifecycle.mjs`. Fix each client mismatch at its cause. Record each backend defect for the owner. This task, and the work, finish only when the run passes or each remaining failure is explained.
- [ ] **Step 6:** Write the final report in the format in `~/.claude/engineering-workflow.md`, including the backend and docs defects listed in the spec. Save any non-obvious learning to memory.
