# WaDii web client — architecture (`/api/v1`)

Kotlin/JS + Compose HTML, Voyager navigation, Koin DI. Contract: `API_REFERENCE.md` and `APP_GUIDE_BY_ROLE.md`
in the repo root. When the docs and the backend disagree, the backend source in `../WaDii-Spring`
(`src/main/java/com/doubleclick/wadii/<module>`) wins; note every discrepancy in your report.

## Layers and packages

```
core/network      ApiClient (only HTTP entry point), ApiEnvelope, PageDto/Page, ErrorCodes, ApiConfig
core/session      Session (JWT + SessionUser + providerId), Role, AdminRole, Permission, PermissionManager
core/Common.kt    wireEnum(), Paged<T>, formatMoney, formatDate/formatDateTime/timeAgo, expiryLabel, rememberNow
core/File.kt      UploadFile, File.toUpload()
domain/shared     OrderStatus, OrderRelation, TargetStatus, OrderRef, NamedRef, ProviderSummary,
                  Advertisement/AdsRepository, Rating/RatingsRepository, Policy/PoliciesRepository
domain/catalog    CatalogRepository (cached reference data)
data/catalog, data/shared   their implementations (examples of the data-layer style)

data/<feature>/      <Feature>Dtos.kt (@Serializable DTOs, exact backend field names), mappers (DTO -> domain),
                     <Feature>RepositoryImpl.kt (calls ApiClient)
domain/<feature>/    models (plain Kotlin, enums with UNKNOWN), <Feature>Repository interface, use cases if logic
features/<feature>/  <Feature>Module.kt (Koin), screens (Voyager Screen), ViewModels (BaseViewModel), components
```

Old code (`screens/`, `pages/`, `data/api`, `data/repo`, `domain/model`, `domain/repo`, `domain/usecase`, `viewmodel/`,
`state/AppState` user/token) targets the removed API and will be deleted. **Do not import from it.** Exceptions you may
use: `ui/*` (design system), `utils/RequestState`, `utils/Validation` helpers, `BaseViewModel`,
`state.AppState.toast(...)` and `AppState.darkMode`, `core/File.kt`.

## Data layer

```kotlin
class OrdersRepositoryImpl(private val api: ApiClient) : OrdersRepository {
    override suspend fun order(id: Long): RequestState<Order> =
        api.get<OrderViewDto>("/orders/$id").map { it.toDomain() }
    override suspend fun mine(status: OrderStatus?, page: Int, size: Int): RequestState<Page<Order>> =
        api.get<PageDto<OrderViewDto>>("/orders/mine", mapOf("status" to status?.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }
    override suspend fun cancel(id: Long, reasonId: Long?, reason: String?) =
        api.post<CancelRequestDto, CancelResultDto>("/orders/$id/cancel", CancelRequestDto(reasonId, reason)).map { it.toDomain() }
}
```

- Paths are relative to `/api/v1`. `ApiClient` adds the JWT, unwraps the envelope, accepts any 2xx (creates are 201),
  and returns `RequestState.Error(message, status, apiCode, details)` with a user-facing message. 401 ends the session.
- Endpoints returning `ApiResponse<Void>` use `RequestState<Unit>`.
- Uploads: `api.upload<T>(path, file, fields = mapOf("note" to note))` (part name `file`).
- Private files: never a plain URL. Use the `PrivateFile(path, contentType)` composable (fetches with the token).
- Public images (avatars): `ApiConfig.publicFile(key)`.
- Money is `Double` (2 decimals, EGP). **Never compute totals the server returns**; display with `formatMoney`.
- Timestamps are ISO instants (UTC) kept as `String` in models; format with `formatDateTime` / `timeAgo`.
- Enums: DTO fields are `String?`; map with `wireEnum(value, UNKNOWN)`. Every status enum has `UNKNOWN`,
  a user-facing `label` and a `tone: ui.Tone`. Never compare status strings in UI code.
- DTOs and domain models are separate: screens only see domain models.
- Ids come from the server. Never send `userId` / `providerId` / role in a body to identify the caller (JWT only).

## Presentation layer

```kotlin
data class OrderDetailState(val order: RequestState<Order> = RequestState.Idle, val busy: Boolean = false)
sealed interface OrderDetailEvent { data object Refresh : OrderDetailEvent; data class Accept(val responseId: Long) : OrderDetailEvent }

class OrderDetailViewModel(private val orderId: Long, private val repo: OrdersRepository) :
    BaseViewModel<OrderDetailState, OrderDetailEvent>() {
    override val initialState get() = OrderDetailState()          // getter! base class reads it in its constructor
    override val state = _state.asStateFlow()
    init { load() }
    override fun onEvent(event: OrderDetailEvent) { when (event) { ... } }
    private fun load() = screenModelScope.launch {
        updateState { it.copy(order = RequestState.Loading) }
        val r = repo.order(orderId)
        updateState { it.copy(order = r) }
    }
}
// Koin (features/orders/OrdersModule.kt):  factory { (id: Long) -> OrderDetailViewModel(id, get()) }
// Screen:  val vm = koinScreenModel<OrderDetailViewModel> { parametersOf(orderId) }; val state by vm.state.collectAsState()
```

- One state data class per screen; loading/error/success via `RequestState<T>` or `Paged<T>`, not loose booleans.
- Paginated lists (`?page=&size=`): keep a `Paged<T>` in state; render with `PagedList(...)` (load more, empty, retry).
- Every screen: loading skeleton, empty state with a useful sentence, `ErrorPanel` with retry (`StateView` helps).
- After any mutation that changes business state, **re-fetch from the server** (order, offers, payment, timeline...).
  On `RequestState.Error` whose `apiCode in ErrorCodes.staleState`, show the message and re-fetch.
- Confirm irreversible / money actions with `ConfirmDialog`. Toast results with `AppState.toast(message, isError)`.
- Navigation: `LocalNavigator.currentOrThrow.push(Screen)`. Screens with parameters override `key`.
- Permissions: `PermissionManager.can(Permission.X)` for what to show; per-object actions come from the server data
  (`order.relation`, statuses). The server re-checks everything; always handle 403.

## Design system (ui/)

Layout shell, `PageHeader`, `SectionTitle`, `Card`, buttons (`PrimaryButton` = the single solid yellow action per view,
`SecondaryButton`, `GhostButton`, `DangerButton`, `SuccessButton`), `InputField`, `TextArea`, `SelectField`, `Toggle`,
`Chip`, `Tabs`, `Badge`, `StatusPill(label, tone)`, `Modal`, `ConfirmDialog`, `Alert`, `EmptyState`, `ErrorPanel`,
`StateView`, `PagedList`, `KeyValue`, `InfoRow`, `Avatar`, `FilePickerButton`, `PrivateFile`, `StarPicker`,
icons in `ui/Icons.kt`, charts in `ui/Charts.kt`, motion in `ui/Motion.kt` (`Reveal`, `CountUp`, `Tilt`).
Rules: classes via `classes(...)` with one token per argument, or `classes(*classNames("a b"))` for strings with
spaces (a space inside one token throws at runtime). Colours only through tokens (`text-heading`, `bg-surface`,
`text-fg-brand`, ...). Plain, specific copy in sentence case. One `Reveal` entrance per screen at most.

## Cross-feature contracts (do not change signatures)

| Owner | Contract |
|---|---|
| orders | `orders.list.MyOrdersScreen()`, `orders.create.CreateOrderScreen(providerId: Long? = null, providerName: String? = null, serviceIds: List<Long> = emptyList())`, `orders.detail.OrderDetailScreen(orderId: Long)`, `orders.admin.AdminOrdersScreen()` |
| money | `money.order.OrderMoneySection(order: OrderRef, onOrderChanged: () -> Unit)`, `OrderDisputesSection(...)`, `OrderAftercareSection(...)`; screens `money.payments.MyPaymentsScreen()`, `PaymentDetailScreen(paymentId)`, `money.refunds.RefundDetailScreen(refundId)`, `money.disputes.MyDisputesScreen()`, `DisputeDetailScreen(disputeId)`, `money.admin.AdminPaymentsScreen()`, `AdminRefundsScreen()`, `AdminDisputesScreen()` |
| provider | `provider.offer.ProviderOfferPanel(order: OrderRef, onChanged: () -> Unit)`; screens `provider.workspace.ProviderHomeScreen()`, `provider.orders.ProviderOrdersScreen()`, `provider.profile.ProviderBusinessScreen()`, `provider.policies.ProviderPoliciesScreen()`, `provider.promotions.ProviderPromotionsScreen()`, `provider.admin.AdminProvidersScreen()` |
| comms | `comms.chat.OrderChatButton(orderId: Long)`, `comms.chat.ConversationsScreen()`, `ConversationScreen(conversationId: Long)`, `comms.notifications.NotificationsScreen()`, realtime/unread counts (see comms) |
| admin | `admin.dashboard.AdminDashboardScreen()`, `admin.users.AdminUsersScreen()`, `admin.ads.AdminAdsScreen()`, `admin.catalog.AdminCatalogScreen()`, `admin.audit.AuditLogScreen()`, `admin.fraud.FraudFlagsScreen()` |
| marketplace | `marketplace.home.HomeScreen()`, `marketplace.providers.ProvidersScreen(initialQuery: String = "", serviceId: Long? = null)`, `ProviderPublicScreen(providerId: Long)`, `marketplace.offers.PromotionsScreen()`, `SavedOffersScreen()`, `marketplace.following.FollowingScreen()` |
| account | sign in / register / profile, Session, Layout navigation, App routing |

(all under `com.wadii.features.`)

## Checking your work

`bash scripts/check.sh features/<yours>` type-checks the project (serialized with a lock, safe to run while others
work) and prints only errors in files matching the filter. Other features may have errors while they are being
written; only yours must reach zero.
