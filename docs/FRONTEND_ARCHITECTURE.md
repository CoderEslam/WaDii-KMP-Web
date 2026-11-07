# WaDii web client — architecture

Kotlin/JS + Compose HTML, Voyager navigation, Koin DI, Ktor client, kotlinx.serialization.
Contract: `API_V1.md` in the repo root is the single source of truth for every path, field name, enum value and error
code. Visual language: `docs/DESIGN.md`. Languages: `docs/I18N.md`.

## Layers and packages (`src/jsMain/kotlin/com/wadii`)

```
App.kt                 main(), session gate, catalog preload, push token, Navigator per (user, mode)
BaseViewModel.kt       BaseViewModel<State, Event> : ScreenModel (lazy MutableStateFlow, updateState, onEvent)
utils/RequestState     Idle / Loading / Success / Error(message, StatusCode, apiCode, details)
core/network           ApiClient (only HTTP entry point), ApiEnvelope, PageDto/Page, ErrorCodes (§15), ApiConfig
core/session           Session (JWT + SessionUser = `Me`), AdminRole, AppMode + AppModeState (mode switch)
core/i18n              tr(...), I18n (language + dir), ar/<Area>Ar.kt dictionaries
core/Common.kt         wireEnum(), Paged<T>, formatMoney, formatDate/formatDateTime/timeAgo, rememberNow, date-input helpers
core/File.kt           UploadFile, File.toUpload()
state/AppState         toast + navigation badge counters (unread notifications / messages)
ui/                    design system (Kit, Forms, States, Overlay, Domain, Files, Icons) — see docs/DESIGN.md §6

domain/shared          models + enums used by several features (Category, Area, PublicConfig, Pricing, Part, Warranty,
                       VehicleSnapshot, Rating, RequestSummary, OrderSummary, LedgerEntry, Dispute, WarrantyClaim,
                       ProviderSubscription, ProviderApplication, Listing, FilePurpose, FileRef, …)
data/shared            their DTOs (SharedDtos.kt) and mappers (SharedMappers.kt), plus small shared bodies
domain/catalog         CatalogRepository (cached §2), FilesRepository (§4), `Catalog` (Compose-readable lookups)
data/catalog           their implementations

data/<area>/           <Area>Dtos.kt (@Serializable, exact API_V1 field names), mappers, <Area>RepositoryImpl.kt
domain/<area>/         models (plain Kotlin, enums with UNKNOWN + label + tone) and the <Area>Repository interface
features/<area>/       <Area>Module.kt (Koin), one State + Event + ViewModel + Screen per screen, area components
features/shell/        AppShell (rail / top bar / tabs), Destinations (nav per mode), ModeSwitcher, goTo/switchMode
```

Feature areas and the files they own:

| Area | Packages | Koin module | Arabic file |
|---|---|---|---|
| account | features/account, data/account, domain/account | accountModule | AccountAr.kt |
| customer | features/customer/{vehicles,requests,providers}, data+domain/{vehicles,requests,providers} | customerModule | CustomerAr.kt |
| orders | features/{orders,warranty,disputes}, data+domain/{orders,warranty,disputes} | ordersModule | OrdersAr.kt |
| provider | features/provider/**, data+domain/provider | providerModule | ProviderAr.kt |
| seller | features/seller, data+domain/seller | sellerModule | SellerAr.kt |
| comms | features/comms/{chat,notifications}, data+domain/comms | commsModule | CommsAr.kt |
| admin | features/admin/**, data+domain/admin | adminModule | AdminAr.kt |

## Data layer

```kotlin
class VehiclesRepositoryImpl(private val api: ApiClient) : VehiclesRepository {
    override suspend fun list(): RequestState<List<Vehicle>> =
        api.get<List<VehicleDto>>("/vehicles").map { list -> list.map { it.toDomain() } }
    override suspend fun create(make: String, model: String, year: Int): RequestState<Vehicle> =
        api.post<VehicleBody, VehicleDto>("/vehicles", VehicleBody(make, model, year)).map { it.toDomain() }
    override suspend fun delete(id: Long): RequestState<Unit> = api.delete("/vehicles/$id")
}
```

- Paths are relative to `/api/v1`. `ApiClient` adds the JWT, unwraps the envelope, accepts any 2xx (creates are 201),
  and returns `RequestState.Error(message, status, apiCode, details)` with a user-facing message.
  **A 401 (or `ACCOUNT_SUSPENDED`) ends the session** (except `INVALID_CREDENTIALS`).
- Endpoints whose `data` is `null` use `RequestState<Unit>`. POST without body: `api.post<T>(path)`.
- Paged endpoints: `api.get<PageDto<XDto>>(path, mapOf("page" to page, "size" to 20, "status" to status?.name))`
  then `.map { p -> p.map { it.toDomain() } }` → `Page<X>`. Null query values are skipped.
- Uploads: `FilesRepository.upload(file, FilePurpose.X)` (`POST /files`, part `file`, field `purpose`); in UI use
  `ui.FileUploadButton` / `ui.PhotoKeysEditor`.
- Private files: never a URL in `<img src>`. Use `ui.PrivateImage(key, alt)` / `PrivateFileLink` / `PrivateGallery`
  (authenticated fetch of `/files/{key}` into an object URL). Public listing photos: `ui.PublicImage(key, alt)`.
- Money is `Double` (EGP). **Never compute totals the server returns**; display with `formatMoney` / `PriceBreakdown`.
- Instants are ISO strings; format with `formatDateTime` / `timeAgo`. For `datetime-local` inputs use
  `instantToLocalInput` / `localInputToInstant`.
- Enums: DTO fields are `String?`; map with `wireEnum(value, X.UNKNOWN)`. Every status enum has `UNKNOWN`, a `label`
  (`tr` of an English key) and a `tone: ui.Tone`. Never compare status strings in UI code.
- DTOs and domain models are separate; screens only see domain models. `SessionUser` is the one exception: it is the
  persisted `Me` and is used directly.
- Ids come from the server. Never send the caller's id / role in a body (JWT only).

## Presentation layer

```kotlin
data class VehiclesState(val vehicles: RequestState<List<Vehicle>> = RequestState.Idle, val form: VehicleForm? = null)
sealed interface VehiclesEvent { data object Refresh : VehiclesEvent; data object Add : VehiclesEvent; ... }

class VehiclesViewModel(private val repo: VehiclesRepository) : BaseViewModel<VehiclesState, VehiclesEvent>() {
    override val initialState: VehiclesState get() = VehiclesState()
    override val state: StateFlow<VehiclesState> = _state.asStateFlow()
    init { load() }
    override fun onEvent(event: VehiclesEvent) { when (event) { ... } }
    private fun load() = screenModelScope.launch {
        updateState { it.copy(vehicles = RequestState.Loading) }
        val r = repo.list()
        updateState { it.copy(vehicles = r) }
    }
}
// Koin:   factory { VehiclesViewModel(get()) }      with params: factory { (id: Long) -> OrderDetailViewModel(id, get()) }
// Screen: val vm = koinScreenModel<VehiclesViewModel>()  /  koinScreenModel<OrderDetailViewModel> { parametersOf(orderId) }
//         val state by vm.state.collectAsState()
```

- One State data class + one sealed Event interface + one ViewModel per screen. Loading/error/success via
  `RequestState<T>` (render with `StateView`) or `Paged<T>` (render with `PagedView`), not loose booleans.
- Every screen: `Page(title, subtitle, back, actions) { … }`, a skeleton while loading, an `EmptyState` that invites the
  next action, `ErrorBox` with retry, and the success content.
- After any mutation that changes business state, **re-fetch from the server**. On `RequestState.Error` whose
  `apiCode in ErrorCodes.staleState`, toast the message and re-fetch.
- **Allowed actions come from the server** where the contract provides them (`OrderDetail.actions`, `editable`,
  statuses). Never derive order actions from status.
- Confirm irreversible / money actions with `ConfirmDialog`; forms in `Dialog`. Toast results with
  `AppState.toast(message, isError)`; the toast wording matches the button ("Accept offer" → "Offer accepted").
- Navigation: `LocalNavigator.currentOrThrow.push(Screen)`. Parameterised screens are `data class` with a stable
  `key`. Top-level destinations live in `features/shell/Destinations.kt`.
- Modes: `AppModeState.mode` (CUSTOMER / PROVIDER / SELLER / ADMIN). Provider mode only when
  `Session.user.canOperateAsProvider`; admin screens gate on `Session.hasAdminRole(...)`.

## Cross-feature contracts (do not change signatures)

| Owner | Contract |
|---|---|
| customer | `customer.requests.RequestsScreen()`, `CreateRequestScreen(providerId: Long? = null, providerName: String? = null, editRequestId: Long? = null)`, `RequestDetailScreen(requestId: Long)`, `customer.providers.PublicProviderScreen(providerId: Long)`, `customer.vehicles.VehiclesScreen()` |
| orders | `orders.OrdersScreen(asProvider: Boolean = false)`, `orders.OrderDetailScreen(orderId: Long)`, `warranty.WarrantiesScreen(asProvider: Boolean = false)`, `disputes.DisputesScreen()`, `disputes.DisputeDetailScreen(disputeId: Long)` |
| provider | `provider.application.ProviderApplicationScreen()`, `provider.dashboard.ProviderDashboardScreen()`, `provider.inbox.ProviderInboxScreen()`, `provider.inbox.ProviderRequestScreen(requestId: Long)`, `provider.offers.ProviderOffersScreen()`, `provider.business.ProviderBusinessScreen()`, `provider.branches.ProviderBranchesScreen()`, `provider.finance.ProviderFinanceScreen()` |
| seller | `seller.MarketScreen()`, `seller.ListingDetailScreen(listingId: Long)`, `seller.MyListingsScreen()`, `seller.ListingEditorScreen(listingId: Long? = null)`, `seller.SellerAccountScreen()` |
| comms | `comms.chat.ConversationsScreen()`, `comms.chat.ConversationScreen(conversationId: Long, title: String = "")`, `comms.chat.StartChatButton(kind: ConversationKind, refId: Long, label: String, providerId: Long? = null, small: Boolean = false)`, `comms.chat.ConversationKind`, `comms.notifications.NotificationsScreen()`, `comms.notifications.NotificationPoller()` |
| admin | `admin.overview.AdminOverviewScreen()`, `admin.users.{AdminUsersScreen, AdminAccountsScreen}()`, `admin.providers.{AdminApplicationsScreen(), AdminApplicationScreen(providerId: Long), AdminProvidersScreen()}`, `admin.catalog.AdminCategoriesScreen()`, `admin.config.AdminConfigScreen()`, `admin.operations.{AdminRequestsScreen, AdminOrdersScreen}()`, `admin.trust.{AdminDisputesScreen, AdminWarrantyClaimsScreen, AdminFraudScreen}()`, `admin.finance.{AdminSubscriptionsScreen, AdminLedgerScreen}()`, `admin.content.{AdminListingsScreen, AdminRatingsScreen}()`, `admin.audit.AdminAuditScreen()` |

(all under `com.wadii.features.`). Admins open order / request / dispute details through the customer/orders screens
(`GET /orders/{id}`, `GET /requests/{id}`, `GET /disputes/{id}` allow admins); those screens hide party actions when
`AppModeState.mode == ADMIN` or when the server says the caller is `ADMIN` (`OrderDetail.myRole`).

## Checking your work

- `bash scripts/check.sh features/<yours>` type-checks (serialized with a lock, safe while others work) and prints
  only errors in files matching the filter.
- `node scripts/i18n-check.mjs features/<yours>` lists `tr("…")` literals without Arabic.
- Full bundle: `./gradlew jsBrowserDevelopmentWebpack` (dev) / `jsBrowserProductionWebpack` (prod), with
  `JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"` and
  `-Dorg.gradle.jvmargs="-Djavax.net.ssl.trustStoreType=Windows-ROOT"`.
- Dev server: `./gradlew jsBrowserDevelopmentRun` → http://localhost:3005, `/api` proxied to http://localhost:8080
  (override with the env var `WADII_API_URL`, e.g. `WADII_API_URL=http://localhost:8081`).
