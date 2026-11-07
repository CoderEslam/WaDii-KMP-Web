# WaDii Frontend — Full API Re-Integration & Business Flow Re-Architecture

## ROLE

You are a senior Kotlin Multiplatform / Compose Multiplatform engineer responsible for completely updating the WaDii frontend application to match the latest backend implementation.

The backend has been significantly re-architected.

Your job is NOT to make small patches.

You must inspect the existing frontend, understand the current architecture, compare it against the latest:

- `API_REFERENCE.md`
- `APP_GUIDE_BY_ROLE.md`

and then reorganize, refactor, and re-bind the frontend so that it correctly implements the new backend contract and business rules.

---

# 1. SOURCE OF TRUTH

The following files are the ONLY source of truth for backend behavior:

1. `API_REFERENCE.md`
2. `APP_GUIDE_BY_ROLE.md`

Do not assume that old frontend behavior is still valid.

Do not rely on:

- old API implementations
- old DTOs
- old endpoint names
- old request parameters
- old response structures
- old status handling
- old role assumptions
- old payment logic
- old order logic

If the current frontend conflicts with the documentation, update the frontend.

If the backend API has already been implemented differently from the documentation, first inspect the actual backend contract and synchronize the frontend with the final implemented API.

Never invent API fields.

Never invent endpoints.

Never silently adapt incorrect backend behavior inside the frontend.

---

# 2. FIRST TASK — FULL PROJECT AUDIT

Before modifying code, inspect the entire frontend project.

Understand:

- project structure
- commonMain
- androidMain
- iosMain
- networking layer
- authentication
- token management
- DTOs
- serialization
- repositories
- use cases
- ViewModels
- navigation
- screens
- components
- state management
- file uploads
- WebSocket
- notifications
- payment screens
- order screens
- provider screens
- admin screens
- chat
- calls
- profile
- ads
- ratings
- saved offers
- follows
- location handling
- error handling
- pagination
- loading states
- empty states

Search the project for all usages of:

- Order
- Response
- Offer
- Payment
- Provider
- User
- Admin
- Notification
- Chat
- Message
- Rating
- Refund
- Dispute
- Policy
- Branch
- Appointment
- Advertisement
- SavedOffer
- Follow

Create a mental map of the current architecture before changing it.

---

# 3. DO NOT PRESERVE BAD LEGACY ARCHITECTURE

If the existing implementation has:

- duplicated API models
- duplicated business logic
- ViewModels calling HTTP directly
- screens containing business rules
- hardcoded role checks
- hardcoded status strings
- duplicated DTOs
- duplicated navigation logic
- incorrect ownership assumptions
- old payment models
- old response models
- old order flow

refactor them.

Prefer clean separation:

```text
data/
    remote/
    dto/
    api/
    mapper/
    repository/

domain/
    model/
    repository/
    usecase/

features/
    auth/
    home/
    orders/
    offers/
    payments/
    providers/
    profile/
    chat/
    notifications/
    disputes/
    ratings/
    admin/
    ...
```

Follow the architecture already established in the project where it is good.

Do not introduce an entirely different architecture unnecessarily.

---

# 4. API LAYER

Update all API services/interfaces to exactly match `API_REFERENCE.md`.

For every endpoint verify:

- HTTP method
- URL
- path parameters
- query parameters
- request body
- multipart requirements
- headers
- authentication requirements
- role requirements
- ownership requirements
- response DTO
- pagination
- HTTP status codes
- error codes

Remove obsolete endpoints from frontend code.

Add newly introduced endpoints.

Do not keep old endpoint wrappers simply because they compile.

---

# 5. AUTHENTICATION

Authentication must use the backend JWT contract.

Implement:

```text
login
register
logout
token persistence
token refresh if supported
authenticated requests
unauthenticated requests
401 handling
403 handling
session expiration
```

Never trust role/user ID values coming from UI state when backend identity is JWT-based.

The frontend may display role information, but backend authorization remains authoritative.

Handle:

```text
401 Unauthorized
403 Forbidden
404 Not Found
409 Conflict
422 Validation Error
500 Server Error
```

with proper UI states.

---

# 6. ROLE SYSTEM

Support the backend role model:

```text
USER
PROVIDER
ADMIN
```

and prepare the architecture for:

```text
SUPER_ADMIN
SUPPORT_ADMIN
CONTENT_ADMIN
FINANCE_ADMIN
```

Do not scatter role checks throughout the application.

Create a centralized permission/role mechanism.

For example:

```text
Permission
Role
UserSession
PermissionManager
```

The exact implementation can follow the existing project architecture.

Never assume:

```text
role == ADMIN
```

means every admin has every permission if the backend introduces admin subroles.

---

# 7. USER FLOW

Implement the complete USER experience described in `APP_GUIDE_BY_ROLE.md`.

The user must be able to:

- register
- login
- update profile
- upload profile image
- manage personal information
- browse services
- create an order
- select requested services
- select provider when applicable
- provide vehicle information
- provide location
- add notes
- upload attachments
- submit order
- view matching providers
- receive provider offers
- compare offers
- view offer expiration
- accept an offer
- cancel an order where allowed
- communicate with accepted provider
- make payment
- upload payment proof
- see payment status
- see disputes
- request refund where supported
- see invoice
- see order timeline
- see appointment
- reschedule where allowed
- confirm service completion
- rate provider
- save offers
- follow providers
- receive notifications

Every action must follow backend authorization and state rules.

---

# 8. ORDER SYSTEM

The order lifecycle must reflect the backend:

```text
CREATED
MATCHING
QUOTING
RESPONSES_AVAILABLE
ACCEPTED
IN_PROGRESS
COMPLETED
CANCELED
EXPIRED
```

Do not hardcode assumptions that every order follows every state.

The UI must render actions according to the current server status.

For example:

```text
CREATED
→ show waiting/matching state

QUOTING
→ show provider offers

RESPONSES_AVAILABLE
→ show offers

ACCEPTED
→ show accepted provider

IN_PROGRESS
→ show active service

COMPLETED
→ show rating/review

CANCELED
→ show cancellation information

EXPIRED
→ show expired state
```

Never infer order status locally if backend provides it.

---

# 9. PROVIDER MATCHING

The frontend must understand the backend matching behavior.

If the customer explicitly selects a provider:

```text
Order → selected provider only
```

If no provider is selected:

```text
Order
→ backend matches eligible providers
→ providers receive notification
→ providers submit offers
→ customer sees offers
```

Do not implement provider matching logic in the frontend.

The backend is responsible for determining eligibility.

---

# 10. PROVIDER TARGETING

If the API exposes provider targeting information such as:

```text
TARGETED
VIEWED
RESPONDED
DECLINED
EXPIRED
```

display it where appropriate for the provider/admin experience.

Do not expose internal analytics unnecessarily to normal customers.

---

# 11. OFFER / RESPONSE SYSTEM

The frontend must treat provider responses as offers.

Expected states:

```text
PENDING
ACCEPTED
DECLINED
EXPIRED
CANCELED
```

Every offer may have:

```text
price
currency
description
estimatedDuration
expiresAt
createdAt
updatedAt
```

Display expiration clearly.

Example:

```text
Offer expires in 3h 25m
```

or:

```text
Expired
```

The frontend must never allow accepting:

- expired offer
- declined offer
- canceled offer
- already accepted offer

However, backend validation remains authoritative.

If acceptance returns:

```text
OFFER_EXPIRED
```

show a proper user-friendly error.

---

# 12. ACCEPT OFFER FLOW

Implement:

```text
Customer
→ Open order
→ View offers
→ Select offer
→ Confirm acceptance
→ Backend validates
→ Backend accepts one offer
→ Other pending offers become declined
→ Order becomes ACCEPTED
```

After success:

- refresh order
- refresh offers
- refresh payment
- refresh provider information
- update timeline
- update chat availability
- update notification state

Do not assume other offers are deleted.

Declined offers remain historical records.

---

# 13. CONCURRENT ACCEPTANCE

The frontend must handle backend conflict responses.

Example:

```text
Customer A accepts offer
Customer B / another action attempts conflicting state
```

If backend returns:

```text
ORDER_ALREADY_ACCEPTED
```

or equivalent:

refresh the order and display the current state.

Never show a stale success state.

---

# 14. PAYMENT SYSTEM

Payment is a separate domain.

Do NOT model payment simply as:

```text
Order.paymentStatus
```

unless that field is explicitly returned by backend as a derived value.

Implement payment models based on `API_REFERENCE.md`.

Supported initial payment methods:

```text
VODAFONE_CASH
INSTAPAY
CASH
```

Expected statuses include:

```text
PENDING
PROOF_SUBMITTED
PROVIDER_CONFIRMED
REJECTED
DISPUTED
EXPIRED
CANCELED
REFUNDED
```

Use backend values exactly.

---

# 15. PAYMENT FLOW

### Vodafone Cash / InstaPay

Flow:

```text
Customer selects payment method
↓
Backend provides receiving information
↓
Customer transfers money externally
↓
Customer uploads payment proof
↓
Payment = PROOF_SUBMITTED
↓
Provider reviews
↓
Provider confirms or rejects
```

The frontend MUST NOT mark payment as confirmed simply because the user uploaded a screenshot.

Screenshot = evidence only.

---

# 16. CASH PAYMENT

For cash:

```text
Customer selects CASH
↓
Service occurs
↓
Customer pays provider
↓
Provider confirms payment
```

The frontend must clearly distinguish:

```text
payment selected
payment pending
payment confirmed
```

---

# 17. PAYMENT PROOF

Support:

- upload
- preview
- upload progress
- success
- rejection
- replacement/new attempt where backend supports it
- history where exposed

Payment proofs are private.

Never expose payment proof URLs publicly.

Handle:

```text
PAYMENT_PROOF_NOT_FOUND
PAYMENT_ALREADY_CONFIRMED
PAYMENT_DISPUTED
PAYMENT_NOT_OWNED
```

properly.

---

# 18. PAYMENT ATTEMPTS

If backend supports `PaymentAttempt`, implement it.

The UI should distinguish:

```text
Payment
    └── PaymentAttempt
```

Do not overwrite historical payment attempts.

If a customer changes payment method after an unsuccessful attempt, follow backend behavior rather than mutating old payment history.

---

# 19. REFUNDS

Implement the refund flow if exposed:

```text
REQUESTED
APPROVED
REJECTED
PROCESSING
COMPLETED
FAILED
```

Customer UI:

```text
Request refund
View refund status
View refund amount
View reason
View history
```

Provider/Admin UI according to permissions.

Never assume refund success from request submission.

---

# 20. DISPUTES

Implement dispute UI.

Types may include:

```text
ORDER_DISPUTE
PAYMENT_DISPUTE
SERVICE_DISPUTE
PRODUCT_DISPUTE
REFUND_DISPUTE
WARRANTY_DISPUTE
```

Statuses:

```text
OPEN
UNDER_REVIEW
WAITING_CUSTOMER
WAITING_PROVIDER
RESOLVED
REJECTED
CANCELED
```

User should be able to:

- open dispute
- select reason
- add description
- upload evidence
- view dispute timeline
- respond to requests
- view resolution

Provider should have corresponding authorized capabilities.

Admin/support should be able to manage disputes according to their permissions.

---

# 21. DISPUTE EVIDENCE

Support:

- images
- videos
- documents
- payment proof references
- service evidence

Use secure uploads.

Show:

```text
uploaded
reviewing
accepted
rejected
```

where provided by API.

---

# 22. PROVIDER POLICIES

Provider policies are now important business data.

Support:

```text
Return Policy
Refund Policy
Cancellation Policy
Warranty Policy
Payment Policy
Service Policy
No-Show Policy
```

Providers should be able to manage policies only if their role/permissions allow it.

Customers should be able to view applicable policies before accepting an offer/order.

---

# 23. POLICY VERSIONING

If backend exposes:

```text
ProviderPolicy
ProviderPolicyVersion
OrderPolicySnapshot
```

implement them correctly.

Historical orders must display the policy snapshot associated with that transaction.

Do NOT always fetch the provider's latest policy and display it for old orders.

For an old order:

```text
Order
→ Policy Snapshot
```

For a new transaction:

```text
Provider
→ Current Policy Version
```

---

# 24. ADDITIONAL CHARGES

If backend supports additional charges:

```text
Provider requests additional charge
↓
Customer reviews
↓
Customer accepts/rejects
↓
Order/payment amount updates
```

The frontend must NOT silently change the original accepted offer price.

Show:

```text
Original amount
Additional charges
Discounts
Refunds
Total
Paid
Remaining
```

according to backend invoice/payment data.

---

# 25. INVOICE

Implement invoice UI if exposed.

Display:

```text
Invoice number
Customer
Provider
Order
Subtotal
Discount
Additional charges
Refunds
Total
Paid
Remaining
Currency
Issued date
```

Do not calculate financial totals independently if backend already provides them.

Backend remains authoritative.

---

# 26. APPOINTMENTS

If appointment functionality exists:

Support:

- appointment date/time
- branch
- service duration
- status
- rescheduling
- appointment history

For rescheduling, preserve history if API provides it.

Never overwrite the visible history with only the latest date.

---

# 27. ORDER TIMELINE

Implement a timeline component for important order events.

Possible events:

```text
ORDER_CREATED
PROVIDERS_NOTIFIED
OFFER_SUBMITTED
OFFER_ACCEPTED
PAYMENT_PROOF_UPLOADED
PAYMENT_CONFIRMED
SERVICE_STARTED
SERVICE_COMPLETED
ORDER_CANCELED
REFUND_REQUESTED
REFUND_COMPLETED
DISPUTE_OPENED
DISPUTE_RESOLVED
```

Use backend timeline data when available.

Do not fabricate events locally.

---

# 28. ORDER COMPLETION

Implement:

```text
Provider marks service completed
↓
Customer confirms completion
↓
Order becomes COMPLETED
```

If backend supports automatic completion after a timeout, the frontend must display the current server status rather than trying to run the timeout locally.

---

# 29. RATINGS

Rating should only be available for qualifying completed orders.

Prevent duplicate submissions in UI.

Backend remains authoritative.

Handle:

```text
already rated
order not completed
rating not allowed
```

properly.

---

# 30. PROVIDER MANAGEMENT

Provider screens should support the backend model:

```text
Provider
Provider Branch
Provider Services
Provider Working Hours
Provider Links
Provider Policies
Provider Payment Information
Provider Subscription
```

If a provider has multiple branches, do not assume only one branch.

Provider location and branch selection should use backend data.

---

# 31. PROVIDER PROFILE

Support:

- profile information
- services
- branches
- working hours
- links
- policies
- ratings
- availability
- documents where authorized

Never expose private verification documents to unauthorized users.

---

# 32. PROVIDER APPLICATION

Implement the complete provider application process from the API documentation.

Support:

```text
application
pending
approved
rejected
resubmission if supported
```

Display backend rejection reasons if available.

Do not create local fake approval states.

---

# 33. ADMIN APPLICATION

Admin functionality must follow backend permissions.

Support where authorized:

### SUPER_ADMIN

Full management.

### SUPPORT_ADMIN

Customer/provider support, disputes, operational issues.

### CONTENT_ADMIN

Services, categories, advertisements, content/reference data.

### FINANCE_ADMIN

Payments, refunds, invoices, financial data.

Never expose finance or administrative data to users without backend authorization.

---

# 34. ADVERTISEMENT SYSTEM

Implement:

```text
ACTIVE
INACTIVE
EXPIRED
```

Support:

- listing
- details
- activation/deactivation
- expiration
- impressions
- clicks

Do not assume an ad remains active forever.

If backend scheduler expires advertisements, frontend should reflect returned status.

---

# 35. NOTIFICATIONS

Notifications must support persisted in-app notifications.

FCM is the delivery mechanism, not the source of truth.

Implement:

```text
notification list
unread count
mark read
mark all read
notification deep links
```

Examples:

```text
NEW_OFFER
OFFER_ACCEPTED
OFFER_DECLINED
OFFER_EXPIRED
PAYMENT_PROOF_SUBMITTED
PAYMENT_CONFIRMED
PAYMENT_REJECTED
PAYMENT_DISPUTED
ORDER_UPDATED
DISPUTE_UPDATED
REFUND_UPDATED
```

Only use event types actually exposed by the backend.

---

# 36. NOTIFICATION DEEP LINKS

Notifications must navigate to the correct entity.

Examples:

```text
NEW_OFFER
→ Order Details / Offers

PAYMENT_PROOF_SUBMITTED
→ Payment Details

PAYMENT_DISPUTED
→ Dispute Details

REFUND_UPDATED
→ Refund Details

ORDER_UPDATED
→ Order Details
```

If the referenced entity no longer exists or is inaccessible, show a safe fallback.

---

# 37. CHAT

Chat must be order-aware.

Prefer:

```text
Conversation
    orderId
    customerId
    providerId
```

rather than treating chat as an unrestricted customer/provider chat.

Chat access must only be available when allowed by backend rules.

Support:

- messages
- unread count
- typing
- read receipts
- online presence
- attachments if API supports them

---

# 38. WEBSOCKET

Synchronize the frontend with the backend WebSocket contract.

Verify:

```text
STOMP endpoint
JWT authentication
destination
subscription
message format
typing events
read receipts
presence
```

Do not assume the old WebSocket contract is still valid.

Handle reconnects safely.

Avoid duplicate subscriptions.

---

# 39. CALLING

If Agora/LiveKit is used:

The frontend must request the token from backend.

Never generate Agora/LiveKit authorization tokens on the client.

Validate:

```text
participant
room/channel
token
expiration
```

according to backend API.

Do not expose provider secrets or backend credentials.

---

# 40. FILE UPLOADS

Centralize upload handling.

Support appropriate validation for:

- profile image
- background image
- order attachments
- provider documents
- payment proofs
- dispute evidence
- response attachments

UI should show:

```text
uploading
success
failure
retry
```

Do not assume an upload succeeded until backend confirms it.

---

# 41. LOCATION

If location is used:

Support:

- user location
- saved location
- order location
- provider branch location

Do not perform provider matching locally.

Do not expose unnecessary precise location information.

Respect platform permissions.

---

# 42. PAGINATION

Every paginated endpoint must have a reusable pagination implementation.

Avoid loading thousands of records into memory.

Support:

```text
initial loading
loading more
refresh
empty
error
retry
end reached
```

Apply to:

- orders
- offers
- notifications
- providers
- payments
- disputes
- audit logs
- advertisements
- messages
- ratings

where API supports pagination.

---

# 43. ERROR HANDLING

Create centralized API error parsing.

Support backend error structure such as:

```json
{
  "success": false,
  "code": "OFFER_EXPIRED",
  "message": "This offer has expired.",
  "timestamp": "..."
}
```

Map business codes to user-friendly UI messages.

Examples:

```text
ORDER_NOT_FOUND
ORDER_NOT_OWNED
ORDER_ALREADY_ACCEPTED
ORDER_EXPIRED
ORDER_CANCELED
PROVIDER_NOT_ELIGIBLE
RESPONSE_ALREADY_EXISTS
OFFER_EXPIRED
OFFER_NOT_PENDING
PAYMENT_NOT_FOUND
PAYMENT_NOT_OWNED
PAYMENT_PROOF_NOT_FOUND
PAYMENT_ALREADY_CONFIRMED
PAYMENT_DISPUTED
UNAUTHORIZED
FORBIDDEN
```

Do not display raw technical exceptions to users.

---

# 44. STATE MANAGEMENT

Every feature should have clear states.

For example:

```kotlin
sealed interface OrderState
```

or the equivalent architecture already used by the project.

Avoid:

```text
isLoading
isError
isSuccess
data
message
```

scattered inconsistently across multiple unrelated variables.

Use the existing project state architecture where possible.

---

# 45. VIEWMODEL RULES

ViewModels should:

- manage UI state
- call use cases/repositories
- react to events
- expose state
- handle pagination
- coordinate refreshes

ViewModels should NOT:

- directly build HTTP requests
- contain raw URLs
- parse JSON
- contain backend authorization logic
- duplicate repository logic

---

# 46. DTO VS DOMAIN MODELS

Keep API DTOs separate from domain/UI models where the current architecture supports it.

Example:

```text
OrderDto
↓
OrderMapper
↓
Order
↓
UI
```

Do not expose backend DTOs throughout the entire UI layer.

This will make future API changes safer.

---

# 47. STATUS ENUMS

Do not hardcode status strings throughout Compose screens.

Centralize enums/status models.

Example:

```text
OrderStatus
OfferStatus
PaymentStatus
RefundStatus
DisputeStatus
ProviderStatus
AdvertisementStatus
```

If backend returns an unknown status, the app must not crash.

Use:

```text
UNKNOWN
```

or a safe fallback.

---

# 48. REFRESH STRATEGY

After important mutations, refresh server state.

For example:

```text
Accept offer
→ refresh order
→ refresh offers
→ refresh payment
→ refresh timeline

Confirm payment
→ refresh payment
→ refresh order
→ refresh timeline
→ refresh notifications

Create dispute
→ refresh dispute
→ refresh order/timeline
```

Do not rely solely on optimistic UI for business-critical operations.

---

# 49. CACHING

Use caching where appropriate for:

- reference data
- countries
- provinces
- cities
- services
- provider profiles

Do not cache sensitive financial/dispute information incorrectly.

Always respect server freshness for:

- order status
- offer expiration
- payment status
- dispute status
- appointment status

---

# 50. UI/UX

Do not only make the APIs compile.

Update the UI to represent the new business model.

Important UI components:

### Order

```text
Order Status
Offers
Accepted Provider
Payment
Appointment
Timeline
Dispute
Policies
Invoice
Rating
```

### Offer

```text
Provider
Price
Currency
Description
Estimated Duration
Expiration
Status
Accept
```

### Payment

```text
Amount
Method
Status
Proof
Confirmation
Dispute
Refund
```

### Dispute

```text
Type
Status
Reason
Description
Evidence
Timeline
Resolution
```

---

# 51. LOADING / EMPTY / ERROR STATES

Every major screen must have:

```text
Loading
Success
Empty
Error
Retry
```

Do not show blank screens.

Example:

```text
No offers yet
Waiting for providers to respond.
```

instead of an empty list.

---

# 52. OFFLINE / NETWORK FAILURES

Handle:

```text
timeout
no internet
server unavailable
401
403
500
serialization error
upload failure
WebSocket disconnect
```

Gracefully.

Never lose user-entered form data unnecessarily.

---

# 53. SECURITY

Never store:

- passwords
- provider secrets
- payment secrets
- backend credentials
- admin credentials

in the app.

Never trust client-side role checks as security.

Never expose private files.

Never expose payment proof publicly.

Never generate payment confirmation locally.

Never generate Agora/LiveKit tokens locally.

Never allow UI to bypass backend ownership rules.

---

# 54. DATA CONSISTENCY

The frontend must always use backend IDs.

Never use array indexes as business identifiers.

Never create fake IDs.

Never infer:

```text
providerId = currentUser.id
```

unless backend explicitly defines that relationship.

---

# 55. SEARCH FOR OLD BUSINESS LOGIC

Before finishing, search for and remove obsolete assumptions such as:

```text
order.userId from request body
response.providerId from arbitrary UI input
role switch from frontend
payment inside order only
single provider branch
single provider policy
offer without expiration
delete declined offers
accept multiple offers
local order status
hardcoded admin permissions
```

Replace them with the new backend contract.

---

# 56. API CONTRACT VALIDATION

For every API used by frontend:

Compare:

```text
Frontend request
vs
API_REFERENCE.md

Frontend response model
vs
API_REFERENCE.md

Frontend business behavior
vs
APP_GUIDE_BY_ROLE.md
```

Fix every mismatch.

Do not mark the task complete because the app compiles.

---

# 57. DOCUMENTATION CONSISTENCY

After frontend integration, inspect the final backend documentation again.

The frontend must implement every relevant documented flow.

If documentation is contradictory or ambiguous:

1. inspect actual backend implementation
2. determine the real contract
3. update frontend accordingly
4. report the discrepancy

Do not silently invent behavior.

---

# 58. TESTING

Create/execute tests for:

## Authentication

- register
- login
- logout
- expired token
- invalid token
- unauthorized endpoint
- forbidden endpoint

## Orders

- create order
- order validation
- selected provider
- automatic provider matching
- order cancellation
- expired order

## Offers

- create offer
- duplicate offer
- offer expiration
- accept offer
- accept expired offer
- accept already accepted offer
- multiple offers
- declined offers remain visible

## Payments

- create payment
- select payment method
- upload proof
- reject proof
- confirm payment
- duplicate confirmation
- payment dispute
- refund

## Policies

- current provider policy
- policy version
- historical order policy snapshot

## Disputes

- create
- upload evidence
- status transitions
- resolution

## Chat

- connection
- reconnect
- messages
- typing
- read receipts
- authorization

## Notifications

- list
- unread count
- mark read
- deep links

---

# 59. ROLE-BASED END-TO-END TESTING

Test the application as:

```text
USER
PROVIDER
ADMIN
SUPER_ADMIN
SUPPORT_ADMIN
CONTENT_ADMIN
FINANCE_ADMIN
```

where those roles are actually enabled.

For every role verify:

```text
What can I see?
What can I create?
What can I update?
What can I delete?
What can I approve?
What can I confirm?
What can I dispute?
What can I refund?
```

Compare results with `APP_GUIDE_BY_ROLE.md`.

---

# 60. BACKEND SECURITY IS AUTHORITATIVE

Never implement security assumptions that contradict backend authorization.

The frontend should improve UX, but backend remains the final authority.

Example:

Even if UI hides:

```text
Accept Offer
```

backend must still reject unauthorized requests.

The frontend must correctly handle the backend rejection.

---

# 61. DATABASE / API CHANGES

If the backend is still under active development, do not create frontend workarounds for temporary API problems.

If an API response is incorrect:

Document:

```text
Endpoint
Expected
Actual
Frontend impact
```

and report it.

Do not introduce fragile parsing such as:

```text
try field A
else field B
else field C
```

unless backward compatibility is explicitly required.

---

# 62. CODE QUALITY

Remove:

- dead code
- unused DTOs
- obsolete endpoints
- duplicate models
- duplicate repositories
- unused imports
- temporary workarounds
- TODOs caused by the old architecture
- hardcoded test values

Use clear naming.

Keep features modular.

Avoid giant ViewModels.

Avoid giant Compose screens.

Extract reusable components.

---

# 63. FINAL VALIDATION

Before saying the task is complete, verify:

### API

- Every API matches documentation.
- No obsolete API remains.
- DTOs match actual backend responses.
- Serialization works.
- Multipart works.
- Authentication works.
- Error handling works.

### Business

- Order lifecycle works.
- Provider matching works.
- Offer expiration works.
- Offer acceptance works.
- Payment flow works.
- Payment proof works.
- Refund works.
- Dispute works.
- Policies work.
- Invoice works.
- Appointment works.
- Rating works.

### Communication

- Chat works.
- WebSocket works.
- Push notifications work.
- Deep links work.
- Calling works if enabled.

### Roles

- USER works.
- PROVIDER works.
- ADMIN works.
- Admin subroles work where enabled.

### UX

- Loading states.
- Empty states.
- Error states.
- Retry.
- Pagination.
- Pull to refresh.
- Expiration countdown.
- Proper confirmation dialogs.
- Proper success/error messages.

---

# 64. IMPORTANT — DO NOT STOP AT COMPILATION

A successful build is NOT the definition of completion.

The task is complete only when:

```text
Backend API
        ↓
API_REFERENCE.md
        ↓
Frontend API layer
        ↓
Repositories
        ↓
Use Cases
        ↓
ViewModels
        ↓
UI
        ↓
User business flow
```

are all consistent.

---

# 65. FINAL REPORT

When finished, provide a report containing:

## 1. Architecture Changes

What was reorganized/refactored.

## 2. API Changes

List all APIs added/removed/updated.

## 3. Models

List important DTO/domain model changes.

## 4. Business Flows

Confirm implementation of:

- Order
- Matching
- Offers
- Expiration
- Payment
- Refund
- Dispute
- Policies
- Invoice
- Appointment
- Rating
- Notifications
- Chat
- Calling

## 5. Role Support

Confirm:

- USER
- PROVIDER
- ADMIN
- admin subroles where available

## 6. Security

Explain frontend security-related improvements.

## 7. Testing

List tests executed and results.

## 8. Remaining Issues

Clearly list anything blocked by backend/API problems.

Do NOT hide unresolved problems.

---

# FINAL INSTRUCTION

Treat this as a **full frontend synchronization and re-architecture task**, not a simple API binding task.

The goal is:

> Make the WaDii frontend a clean, maintainable, production-ready client of the new backend contract, with all business rules represented correctly in the UI and application architecture.

Use:

```text
API_REFERENCE.md
APP_GUIDE_BY_ROLE.md
```

as the primary contract.

Inspect the existing implementation deeply.

Refactor where necessary.

Do not preserve broken legacy assumptions just because they already exist.

Do not invent backend behavior.

Do not fake missing data.

Do not bypass backend authorization.

Do not mark the work complete until the full end-to-end business flows are synchronized and tested.