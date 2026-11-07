# Bind every API_REFERENCE endpoint: data layer and screens

Status: draft for approval. Date: 2026-11-04.

## Why

The product owner asked for a data-layer binding and a screen for every endpoint in `API_REFERENCE.md`. An audit found
that the REST paths are nearly all present in `data/*` already. The real gaps are endpoints nobody can trigger from the
UI, roles that hit dead ends, and a few contract bugs. This work closes those gaps without rebuilding what works.

Audit evidence is static (code reading on both sides) and the project type-checks with 0 errors. Nothing has been
exercised against a live backend yet.

## Definition of "bound"

An endpoint is bound when all of these hold:

1. A repository method calls it with the method, path, body and query parameters the backend source defines.
2. A control or screen load fires it for a role the reference lists in its "Who" column.
3. That screen is reachable through navigation for that role.
4. The response is displayed, or the mutation's result is shown and the state re-fetched.

Where the reference says "any", at least the roles that use the feature must reach it. Admins are not given
customer-only actions: `core/session/Permissions.kt:9` records that admins do not order, so follow, save and create-order
stay hidden from them.

## Goals

- Every endpoint in sections 2-22 meets the definition above, except those listed under Non-goals.
- Each role reaches what its permissions allow, with no 403 dead ends from a link the UI itself offers.
- The contract bugs below are fixed.
- Coverage is proven by running the app, not by reading it.

## Non-goals

- Section 23 deprecated endpoints. Their successors are bound and the client has no caller. The reference's claim that
  they are "kept for the current WaDii-KMP client" is out of date.
- Changes to `../WaDii-Spring`. Backend defects are reported, not patched.
- A new visual identity. New screens use the existing Workshop/Space design system.
- Automated coverage of real LiveKit or FCM delivery. Both need external services.

## Work

### A. Contract bugs

| ID | Problem | Evidence | Change |
|---|---|---|---|
| A1 | A wrong current password signs the user out, because the backend answers 401 `INVALID_CREDENTIALS` and `ApiClient` ends the session on any 401. The friendly message also replaces the server's text. | `AuthService.java:118`, `ApiClient.kt:170` | `INVALID_CREDENTIALS` never ends a session. Profile shows "The current password is wrong." inline. |
| A2 | The dispute evidence picker offers `.mov`, which the backend always rejects, and omits audio it accepts. | `FileKind.java`, `DisputeForms.kt:107` | Remove `.mov`. Add `.mp3,.ogg,.m4a` under the DOCUMENT evidence kind. Add these MIME types to any client type check that needs them. |
| A3 | Offer amounts with more than 2 decimals get 400, because offer requests skip the rounding other money requests use. | `ResponseDtos.java:24`, `ProviderRepositoryImpl.kt:100-119` | Validate to 2 decimals in the offer panel, and apply the same `money()` rounding in the repository. Move `money()` somewhere both repositories can import it. |
| A4 | Policy history reads a `createdAt` the backend never sends. | `PolicyService.java:38`, `ProviderPoliciesScreen.kt:185` | Remove the dead field and date row. Show `versionNo` only. |
| A5 | Notification deep links rely on `data` keys the backend never sends, so payment, refund and dispute taps fall back to the order page. | `NotificationService.java:36-44`, `NotificationLinks.kt:26` | Keep falling back to the order, through the shared route in B7, so a finance admin's dispute notification doesn't hit a 403. Correct the misleading comment in `CommsModels.kt` and report the backend gap. |

### B. Missing endpoints and dead ends

| ID | Endpoint | Role | Change |
|---|---|---|---|
| B1 | `GET /responses/mine` | Provider | New `SentOffersScreen` under Workspace, built on the existing `sent()`. Row opens the order. |
| B2 | `GET /responses/mine` | User | New `ReceivedOffersScreen` under Activity, with a new `OrdersRepository` method. Shown only to role USER, because the backend returns sent offers to anyone with a provider profile (`ResponseService.java:288`). |
| B3 | `GET /orders/{id}/charges` | Parties, SUPPORT, FINANCE | The charges list in `OrderMoneySection` and the new finance view load from this endpoint instead of `financials.charges`. Totals still come from `/financials`. |
| B4 | `DELETE /ratings/{id}` | Author, CONTENT, SUPPORT | Delete with `ConfirmDialog` on the order's rating card (author) and on provider ratings (when `MODERATE_RATINGS`). |
| B5 | Provider browse for moderation | CONTENT, SUPPORT | Add a "Provider reviews" nav link for `MODERATE_RATINGS`, opening `ProvidersScreen` and `ProviderPublicScreen`. Ordering, follow and save controls stay hidden unless `PLACE_ORDERS`. This is how CONTENT admins reach ratings, since they cannot open orders. |
| B6 | `GET /orders/{id}/conversation`, messages, `/messages/{id}/file` | SUPPORT | `OrderChatButton` also shows for `VIEW_ALL_ORDERS` admins and opens `ConversationScreen` read-only. No composer, typing or read marks for admins. An order without a conversation (404) shows an empty message. |
| B7 | `/orders/{id}/financials`, `/invoice`, `/appointment`, `/charges` | FINANCE without SUPPORT | New read-only `FinanceOrderScreen(orderId)`. `GET /orders/{id}` gives finance a 403 (`OrderAccess.java:49`), so one shared route helper chooses the screen: admins without `VIEW_ALL_ORDERS` go here, everyone else to `OrderDetailScreen`. Every order link an admin can reach uses it, including payment, refund and dispute screens and notification taps. A 404 invoice shows "Issued when the order completes". |
| B8 | `GET /policies/platform` | Any | New `PlatformPoliciesScreen`, linked from Profile for every role (admins reach it from their profile too). |

### C. Parameters no control can set

| ID | Parameter | Change |
|---|---|---|
| C1 | Ad `status/EXPIRED` | "Mark expired" action on non-expired ads, with `ConfirmDialog`. |
| C2 | Ad `stats?days=` | 7 / 30 / 90 day chips. Default stays 30. |
| C3 | Appointment `branchId` | Branch selector in the schedule and reschedule dialogs, listing the accepted provider's active branches. Provider side uses `/providers/me`; customer side uses `GET /providers/{id}`. Default stays the current branch. |
| C4 | `PATCH /users/me` `fcmToken` | When `FcmService` obtains a token during a restored session, send it. Sign-in and register keep sending it as they do now. Failures stay silent, because push must not affect the session. |
| C5 | `services?includeInactive` | "Show inactive" toggle in admin catalog. Default on, matching today. |
| C6 | `cancellation-reasons` `active`, `services` `active` on create | "Active" toggle in the create forms. Default on. |
| C7 | Evidence `messageId` | Replace the number field with a picker of the order's chat messages, using the existing `GET /conversations/{id}/messages`. Show a short message for an order without a conversation. Finance-only admins get a 403 reading chats (`ConversationService.requireReader`), so the MESSAGE kind is hidden for them; they can still add other evidence, and existing message evidence shows as "Chat message #N". |

### D. Deliberate exceptions (owner's decision)

| ID | Item | Decision | Reason |
|---|---|---|---|
| D1 | `/app/chat.send` (STOMP) | Not built. Keep sending over REST. | REST returns the saved message or an error directly (`ConversationViewModel.kt:64`). STOMP send has no acknowledgement tied to the request, so failures would have to arrive through `/user/queue/errors` with no link to a draft. |
| D2 | `vendor=AGORA` | Not built. Stay on LiveKit. | Agora needs a new SDK dependency and a second call implementation for the same feature. |

## Constraints

- Follow `docs/FRONTEND_ARCHITECTURE.md` and the eslam-skill patterns: `RequestState`, `BaseViewModel<State, Event>`,
  `MutableStateFlow`, Koin modules per feature, Voyager screens, repository interfaces in `domain/`, DTOs and impls in
  `data/`. Signatures in its cross-feature contracts table may only gain optional parameters.
- Screens: loading, empty and error states; `PagedList` for pages; re-fetch after mutations; `ConfirmDialog` for
  irreversible or money actions; permission checks only through `PermissionManager`.
- Every new string uses `tr("English key")` with an Arabic entry in `core/i18n/ar`. RTL must hold.
  `scripts/i18n-check.mjs` must pass.
- New UI goes through Impeccable's context step and craft floor before editing, in Operate mode: precision and existing
  patterns, not new expression.

## Verification

- `bash scripts/check.sh` reports 0 errors after each task.
- The repo has no test source set, so behaviour is proven with a Playwright suite under `e2e/`, extending the known
  harness approach (`playwright-core`, in-process `page.route` mock, one session per role).
- The mock records each request. A coverage check compares recorded `method + path` against a checked-in list of every
  sections 2-22 endpoint, and fails on anything unexercised apart from D1, D2 and listed exceptions (each with a reason).
- Failure paths: A1 stays signed in; 403, 404, 409 and 422 show messages; finance reaches no dead end; a CONTENT admin
  sees no order links; a provider does not see "Offers received".
- Screens are checked at mobile and desktop widths, in English and Arabic, then given a design review.
- Mocks cannot prove the contract, so a scripted run drives the full lifecycle on the real `WaDii-Spring` backend: order,
  offer, accept, pay, complete, rate and dispute, with customer, provider and SUPER, SUPPORT, CONTENT and FINANCE admin
  accounts. Accounts and data are created through the API, because `DevDataSeeder` only creates customers and providers.
- It runs against the scratch database `wadii_e2e`, using `--spring.datasource.url` on the command line. The owner must
  start the backend, because tool-launched Java was killed before. The service currently answering on port 8080 does not
  match this source, so it must not be used.
- This work is not finished until that run passes or each failure is explained. Client mismatches are fixed. Backend
  defects are reported to the owner, not patched.

## Working tree

The owner chose to leave the existing client uncommitted. This work makes no commits unless asked, so plan steps have no
commit step, and changes will be mixed in with the existing uncommitted code.

## Reported, not fixed (backend and docs)

- Notifications never populate `data` (A5). Policy versions have no date (A4).
- `POST /orders/{id}/cancel` returns `relation: CUSTOMER` to providers and admins.
- A wrong current password arguably should not be 401.
- Doc drift: working hours format, `ProviderOwnView` fields, `/offers?providerId=` returning ended offers, missing enum
  and error values, auth aliases, the "section 22" cross-reference, and appointment `history[]` fields.

## Left to the builder

File splits, ViewModel shapes, copy wording, icons, and whether B1 and B2 share a row component.
