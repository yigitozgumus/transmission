# TransmissionRouter

A router connects transformers: it delivers signals and effects, answers queries, and streams data and effects to
observers. Create it from a coroutine scope so it lives exactly as long as the scope.

## Creating a Router

```kotlin
class CartViewModel(cart: Transformer, promotions: Transformer) : ViewModel() {
    private val router = viewModelScope.router("cart-router", cart, promotions) { global() }

    val state: StateFlow<CartState> = router.state(Cart.state, CartState())

    fun applyPromo(code: String) = router.process(CartSignal.ApplyPromo(code))
}
```

- **Lifecycle:** `scope.router(name, transformers…)` clears the router and its transformers when the scope ends;
  there is nothing to clear by hand and no base class to extend.
- **Global routing:** routers are isolated by default. Call `global()` on every router that should exchange effects
  and queries with other routers.
- **Options:** the trailing block also takes `setCapacity(...)`, `addDispatcher(...)` and the other builder options
  below.

## Sending and Observing

| You want to | Write |
| --- | --- |
| Send a signal or effect | `router.process(message)` (in caller order; buffered until the router is ready) |
| Follow a feature's state | `router.state(handle, initial)`: a `StateFlow` starting from the current value |
| Every new value of a state | `router.stream(handle)` |
| Data or effects by type | `router.streamData<T>()`, `router.streamEffect<T>()` |
| Query from outside a transformer | `router.queryHelper.compute(handle.contract)` |

Observer streams keep up to `Capacity` items for observers that have not subscribed yet or are behind, then drop the
oldest; transformers are never slowed down by observers. `router.state(...)` always reflects the latest value.

## In the Shop

Each screen's ViewModel owns one scoped router. Catalog, cart and checkout call `global()`, so the catalog's
`AddItem` effect reaches the cart and checkout can query the cart; the lab router stays isolated. Transformers are
created per ViewModel in the Koin module:

```kotlin
val viewModelModule = module {
    viewModel { CatalogViewModel(catalogTransformer(get())) }
    viewModel { CartViewModel(cartTransformer(), promotionTransformer()) }
    viewModel { CheckoutViewModel(checkoutTransformer(get())) }
}
```

## Classic API

Routers can also be created with `TransmissionRouter { }` and cleared with `router.clear()`, and ViewModels can extend `RouterViewModel`, which owns a router and offers stream helpers. Both keep working.

### Basic Setup

#### Simple Router Creation

```kotlin
val router = TransmissionRouter {
    addTransformerSet(setOf(
        UserTransformer(),
        AuthTransformer(),
        DataTransformer()
    ))
}
```

#### With Custom Configuration

```kotlin
val router = TransmissionRouter {
    addTransformerSet(transformers)
    addDispatcher(Dispatchers.IO) 
    setCapacity(Capacity.Custom(256))
}
```

### Creation API

Create routers with the builder function from `com.yigitozgumus.transmission.router.builder.TransmissionRouter`:

```kotlin
fun TransmissionRouter(
    identity: Contract.Identity = Contract.identity(),
    scope: TransmissionRouterBuilderScope.() -> Unit,
): TransmissionRouter
```

Important builder options:

- `addTransformerSet(setOf(...))`: install a static, non-empty transformer set.
- `addLoader(loader)`: install a `TransformerSetLoader` for deferred loading during initialization.
- `addDispatcher(dispatcher)`: set the router coroutine dispatcher.
- `setCapacity(capacity)`: set internal channel capacity.
- `overrideInitialization()`: disable automatic initialization; call `initialize(loader)` later.
- `registerToGlobalRouter(enabled)`: opt in/out of process-wide router registration. Disabled by default.
- `validateGlobalContracts(enabled)`: fail initialization when another globally registered router exposes duplicate data/computation/execution contracts. Disabled by default.

### Builder Configuration

#### Adding Transformers

```kotlin
// Direct transformer set
val router = TransmissionRouter {
    addTransformerSet(setOf(
        CounterTransformer(),
        LoggingTransformer()
    ))
}

// Using a loader for lazy initialization
val router = TransmissionRouter {
    addLoader(MyTransformerSetLoader())
}
```

#### Setting Capacity

Capacity sets how many data and effect items the router keeps for observers (`streamData`, `streamEffect`)
that have not subscribed yet or are falling behind. When the buffer is full the oldest items are dropped, so a slow
or missing observer never stalls a transformer. Use `Capacity.Unlimited` to never drop. Transformers themselves
always receive every signal and effect: their mailboxes are not bounded by capacity.

```kotlin
val router = TransmissionRouter {
    addTransformerSet(transformers)
    setCapacity(Capacity.Custom(256)) // keep up to 256 items for slow observers
}

// Available capacity options
Capacity.Default
Capacity.Custom(128) // value must be between 0 and 256
Capacity.Unlimited
```

#### Custom Dispatcher

```kotlin
val router = TransmissionRouter {
    addTransformerSet(transformers)
    addDispatcher(Dispatchers.IO) // Use IO dispatcher for network/database operations
}
```

#### Manual Initialization

```kotlin
val router = TransmissionRouter {
    overrideInitialization() // Disable auto-initialization
}

// Later, initialize manually
router.initialize(myTransformerSetLoader)
```

### Processing Transmissions

#### Processing Signals

```kotlin
// Process signals from UI
router.process(UserLoginSignal(credentials))
router.process(RefreshDataSignal)
router.process(CounterSignal.Increment)
```

#### Processing Effects

```kotlin
// Process effects (typically from other transformers)
router.process(LoggingEffect("Manual log entry"))
router.process(NotificationEffect("Custom notification"))
```

### Data Streams

#### Observing All Data

```kotlin
// Collect all data from all transformers
lifecycleScope.launch {
    router.streamData().collect { data ->
        when (data) {
            is UserData -> updateUserUI(data)
            is CounterData -> updateCounterUI(data)
            is ErrorData -> showError(data)
        }
    }
}
```

#### Filtering Specific Data Types

```kotlin
// Observe only user data
lifecycleScope.launch {
    router.streamData<UserData>()
        .collect { userData ->
            updateUserProfile(userData)
        }
}

// Observe multiple specific types
lifecycleScope.launch {
    router.streamData()
        .filter { it is UserData || it is ProfileData }
        .collect { data ->
            when (data) {
                is UserData -> handleUserData(data)
                is ProfileData -> handleProfileData(data) 
            }
        }
}
```

### Effect Streams

Access to the effect stream for monitoring:

```kotlin
lifecycleScope.launch {
    router.streamEffect<LoggingEffect>()
        .collect { effect ->
            println("Log: ${effect.message}")
        }
}
```

### Query Helper

The router provides a query helper for debugging and monitoring:

```kotlin
val queryHelper: QueryHandler = router.queryHelper

// Use for debugging transformer states
// (Specific usage depends on your debugging needs)
```

### Advanced Features

#### Custom Transformer Set Loader

For complex applications, you might want to load transformers dynamically:

```kotlin
class CustomTransformerSetLoader : TransformerSetLoader {
    override suspend fun load(): Set<Transformer> {
        return buildSet {
            // Load based on configuration
            if (isFeatureEnabled("auth")) {
                add(AuthTransformer())
            }
            if (isFeatureEnabled("analytics")) {
                add(AnalyticsTransformer()) 
            }
            // Always include core transformers
            add(CoreTransformer())
        }
    }
}

val router = TransmissionRouter {
    addLoader(CustomTransformerSetLoader())
}
```

#### Multiple Routers and Global Routing

Routers are isolated by default. Routers that opt in with `registerToGlobalRouter()` join the process-wide global router, which allows:

- broadcast effects from one router to be received by other registered routers;
- targeted effects to cross routers when the target transformer identity exists in another router;
- unresolved data/computation/execution queries to fall back to other registered routers.

```kotlin
val authRouter = TransmissionRouter(Contract.identity("auth-router")) {
    addTransformerSet(authTransformers)
    registerToGlobalRouter()
}

val dataRouter = TransmissionRouter(Contract.identity("data-router")) {
    addTransformerSet(dataTransformers)
    registerToGlobalRouter()
}
```

Only routers that opt in see each other. A transformer in one registered router can query contracts owned by another; the result is routed back to the asking router.

Enable duplicate-contract validation when global query ownership must be deterministic:

```kotlin
val router = TransmissionRouter {
    addTransformerSet(featureTransformers)
    registerToGlobalRouter()
    validateGlobalContracts()
}
```

### Lifecycle Management

#### Proper Cleanup

```kotlin
class MyRepository {
    private val router = TransmissionRouter { 
        addTransformerSet(transformers)
    }
    
    fun cleanup() {
        router.clear() // Cleans up all transformers and coroutines
    }
}

// In Android ViewModel
class MyViewModel : ViewModel() {
    private val router = TransmissionRouter { /* config */ }
    
    override fun onCleared() {
        router.clear()
        super.onCleared()
    }
}
```

#### Integration with Dependency Injection

##### Hilt Example

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object TransmissionModule {
    
    @Provides
    @Singleton
    fun provideTransformers(): Set<Transformer> = setOf(
        UserTransformer(),
        AuthTransformer(),
        DataTransformer()
    )
    
    @Provides
    @Singleton
    fun provideTransmissionRouter(
        transformers: Set<Transformer>
    ): TransmissionRouter = TransmissionRouter {
        addTransformerSet(transformers)
        setCapacity(Capacity.Custom(256))
    }
}
```

##### Koin Example

```kotlin
val transmissionModule = module {
    single { UserTransformer() }
    single { AuthTransformer() }
    single { DataTransformer() }
    
    single<Set<Transformer>> { 
        setOf(get<UserTransformer>(), get<AuthTransformer>(), get<DataTransformer>()) 
    }
    
    single { 
        TransmissionRouter {
            addTransformerSet(get<Set<Transformer>>())
            setCapacity(Capacity.Custom(256))
        }
    }
}
```

### Error Handling

The router includes built-in error handling:

```kotlin
// Transformer errors are isolated and don't crash the router
// Individual transformers can override onError() to handle their own errors

class SafeTransformer : Transformer() {
    override fun onError(throwable: Throwable) {
        // Handle transformer-specific errors
        publish(ErrorEffect("Transformer error: ${throwable.message}"))
    }
}
```

### Performance Considerations

#### Capacity Settings

```kotlin
// For high-throughput applications
val router = TransmissionRouter {
    addTransformerSet(transformers)
    setCapacity(Capacity.Custom(256)) // or Capacity.Unlimited for extreme cases
}

// For memory-constrained environments
val router = TransmissionRouter {
    addTransformerSet(transformers) 
    setCapacity(Capacity.Custom(16))
}
```

#### Dispatcher Selection

```kotlin
// For CPU-intensive work
val router = TransmissionRouter {
    addTransformerSet(transformers)
    addDispatcher(Dispatchers.Default)
}

// For IO-intensive work
val router = TransmissionRouter {
    addTransformerSet(transformers)
    addDispatcher(Dispatchers.IO)
}

// For UI-related work (use sparingly)
val router = TransmissionRouter {
    addTransformerSet(transformers)
    addDispatcher(Dispatchers.Main.immediate)
}
```

### RouterViewModel

**RouterViewModel** is a convenience wrapper around TransmissionRouter that extends `androidx.lifecycle.ViewModel`. It's fully Kotlin Multiplatform compatible and provides automatic setup, lifecycle management, and simplified stream handling across all platforms.

#### Key Features

- **Automatic Setup**: Router is configured and initialized automatically
- **Lifecycle Management**: Router cleanup is handled in `onCleared()`
- **Stream Collection**: Data and effect streams are automatically collected in `viewModelScope`
- **Hook Methods**: Override `onData`, `onEffect`, `onProcessSignal`, and `onProcessEffect` for custom logic
- **Query Support**: Built-in access to `QueryHandler` for querying transformer states
- **StateFlow Helpers**: Built-in methods for converting streams to StateFlow
- **Error Handling**: Built-in error handling with `onError` callback

#### Basic Usage

##### Simple Implementation

```kotlin
class UserViewModel : RouterViewModel(
    setOf(
        UserTransformer(),
        AuthTransformer(),
        ProfileTransformer()
    )
) {
    // Create StateFlow from data streams
    val userState = streamDataAsState<UserData>(UserData.Empty)
    val authState = streamDataAsState<AuthData>(AuthData.LoggedOut)
    
    // Handle data updates
    override fun onData(data: Transmission.Data) {
        when (data) {
            is UserData -> logUserUpdate(data)
            is AuthData -> handleAuthChange(data)
        }
    }
    
    // Handle effects
    override fun onEffect(effect: Transmission.Effect) {
        when (effect) {
            is NavigationEffect -> navigateTo(effect.destination)
            is ErrorEffect -> showError(effect.message)
        }
    }
    
    // User actions
    fun login(credentials: Credentials) {
        processSignal(AuthSignal.Login(credentials))
    }
    
    fun updateProfile(profile: Profile) {
        processSignal(UserSignal.UpdateProfile(profile))
    }
}
```

##### Advanced Configuration

```kotlin
class FeatureViewModel : RouterViewModel(
    loader = FeatureTransformerSetLoader(),
    config = RouterViewModelConfig(
        capacity = Capacity.Custom(256),
        dispatcher = Dispatchers.IO,
        identity = Contract.identity("feature-router")
    )
) {
    // Type-safe stream access
    val errorStream = streamEffect<ErrorEffect>()
    val loadingData = streamData<LoadingData>()
    
    // Custom error handling
    override fun onError(throwable: Throwable) {
        logError("Router error", throwable)
        processEffect(ErrorEffect("System error occurred"))
    }
    
    // Post-processing hooks
    override fun onProcessSignal(signal: Transmission.Signal) {
        analytics.trackSignal(signal::class.simpleName)
    }
    
    // Query transformer states
    suspend fun getCurrentUserData(): UserData? {
        return queryHandler.getData(UserTransformer.dataContract)
    }
}
```

#### Configuration Options

##### RouterViewModelConfig

```kotlin
data class RouterViewModelConfig(
    val capacity: Capacity = Capacity.Default,           // Buffer capacity
    val dispatcher: CoroutineDispatcher = Dispatchers.Default, // Coroutine dispatcher
    val identity: Contract.Identity = Contract.identity(),      // Router identity
    val registerToGlobalRouter: Boolean = false,                // Join the global router
)
```

##### Usage with Configuration

```kotlin
// High-performance configuration
val config = RouterViewModelConfig(
    capacity = Capacity.Custom(256),
    dispatcher = Dispatchers.IO
)

class MyViewModel : RouterViewModel(transformers, config) {
    // Implementation
}
```

#### Stream Helpers

##### StateFlow Creation

State helpers share in `viewModelScope` and start eagerly, so data published while the UI is not collecting is not
missed. Prefer the contract-based variant for data holders: it follows one holder and starts from its current value.

```kotlin
class ShoppingViewModel : RouterViewModel(shoppingTransformers) {
    // Follows one data holder; starts from its current value
    val cartState = streamDataAsState(Cart.state, CartData.Empty)

    // Latest data of a type, from any transformer
    val productsState = streamDataAsState<ProductListData>(ProductListData.Loading)

    // Nullable: empty until the first result is published
    val lastReceipt = streamDataAsState<ReceiptData?>(null)

    // Custom sharing behavior
    val userPreferences = streamDataAsState<UserPreferencesData>(
        initialValue = UserPreferencesData.Default,
        started = SharingStarted.WhileSubscribed(5_000)
    )
}
```

##### Type-Safe Stream Access

```kotlin
class ChatViewModel : RouterViewModel(chatTransformers) {
    // Access specific data types
    val messageFlow = streamData<MessageData>()
    val userStatusFlow = streamData<UserStatusData>()
    
    // Access specific effect types  
    val notificationEffects = streamEffect<NotificationEffect>()
    val navigationEffects = streamEffect<NavigationEffect>()
    
    init {
        // Custom stream handling
        viewModelScope.launch {
            navigationEffects.collect { effect ->
                handleNavigation(effect)
            }
        }
    }
}
```

#### Dependency Injection Integration

##### Hilt Example

```kotlin
@HiltViewModel
class MainViewModel @Inject constructor(
    private val transformerSetLoader: MainTransformerSetLoader
) : RouterViewModel(
    loader = transformerSetLoader,
    config = RouterViewModelConfig(capacity = Capacity.Custom(256))
) {
    val mainState = streamDataAsState<MainScreenData>(MainScreenData.Loading)
    
    fun refreshData() {
        processSignal(RefreshSignal)
    }
}
```

##### Koin Example

```kotlin
val viewModelModule = module {
    viewModel { 
        UserViewModel(
            transformerSet = get<Set<Transformer>>(),
            config = RouterViewModelConfig(
                dispatcher = get(named("ioDispatcher"))
            )
        )
    }
}

class UserViewModel(
    transformerSet: Set<Transformer>,
    config: RouterViewModelConfig
) : RouterViewModel(transformerSet, config) {
    // Implementation
}
```

#### Error Handling

```kotlin
class RobustViewModel : RouterViewModel(transformers) {
    override fun onError(throwable: Throwable) {
        when (throwable) {
            is NetworkException -> handleNetworkError(throwable)
            is ValidationException -> handleValidationError(throwable)
            else -> {
                logError("Unexpected router error", throwable)
                processEffect(ErrorEffect("Something went wrong"))
            }
        }
    }
    
    override fun onProcessSignal(signal: Transmission.Signal) {
        // Log all processed signals for debugging
        if (BuildConfig.DEBUG) {
            Log.d("RouterViewModel", "Processed signal: $signal")
        }
    }
}
```

#### Multiplatform Support

RouterViewModel is built using `androidx.lifecycle.ViewModel` which is fully multiplatform:

```kotlin
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
```

This means you can use RouterViewModel across all supported platforms:
- **Android**: Native AndroidX ViewModel support
- **iOS**: Full lifecycle management via androidx.lifecycle-viewmodel
- **Desktop**: JVM-based lifecycle management  
- **Web**: Kotlin/JS lifecycle management

##### Platform-Specific Considerations

While RouterViewModel works on all platforms, you may want different configurations per platform:

```kotlin
// Platform-specific configurations
expect fun defaultRouterConfig(): RouterViewModelConfig

// androidMain
actual fun defaultRouterConfig() = RouterViewModelConfig(
    capacity = Capacity.Custom(256),
    dispatcher = Dispatchers.Main.immediate
)

// iosMain  
actual fun defaultRouterConfig() = RouterViewModelConfig(
    capacity = Capacity.Default,
    dispatcher = Dispatchers.Main
)

// Usage
class MyViewModel : RouterViewModel(
    transformers = myTransformers,
    config = defaultRouterConfig()
)
```

#### Comparison: Direct Router vs RouterViewModel

##### Direct TransmissionRouter

```kotlin
class ManualViewModel : ViewModel() {
    private val router = TransmissionRouter {
        addTransformerSet(transformers)
    }
    
    val dataState = router.streamData<MyData>()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), MyData.Empty)
    
    init {
        viewModelScope.launch {
            router.streamEffect<MyEffect>().collect { effect ->
                handleEffect(effect)
            }
        }
    }
    
    fun processUserAction(action: MySignal) {
        router.process(action)
    }
    
    override fun onCleared() {
        router.clear()
        super.onCleared()
    }
}
```

##### RouterViewModel

```kotlin
class SimpleViewModel : RouterViewModel(transformers) {
    val dataState = streamDataAsState<MyData>(MyData.Empty)
    
    override fun onEffect(effect: Transmission.Effect) {
        if (effect is MyEffect) {
            handleEffect(effect)
        }
    }
    
    fun processUserAction(action: MySignal) {
        processSignal(action)
    }
    
    // Cleanup is automatic!
}
```

#### Best Practices for RouterViewModel

##### 1. Use StateFlow for UI State

```kotlin
class GoodViewModel : RouterViewModel(transformers) {
    // ✅ Good: Direct StateFlow creation
    val uiState = streamDataAsState<UiState>(UiState.Loading)
    
    // ❌ Avoid: Manual StateFlow conversion in ViewModels
    // val uiState = streamData<UiState>()
    //     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), UiState.Loading)
}
```

##### 2. Handle Effects Properly

```kotlin
class EffectHandlingViewModel : RouterViewModel(transformers) {
    override fun onEffect(effect: Transmission.Effect) {
        when (effect) {
            is NavigationEffect -> {
                // Handle navigation - don't process signals here
                navigationManager.navigateTo(effect.destination)
            }
            is ValidationEffect -> {
                // Handle validation feedback
                showValidationError(effect.message)
            }
        }
    }
}
```

##### 3. Use Configuration for Performance

```kotlin
// ✅ Good: Configure based on use case
class HighThroughputViewModel : RouterViewModel(
    transformers = heavyTransformers,
    config = RouterViewModelConfig(
        capacity = Capacity.Custom(256),
        dispatcher = Dispatchers.Default
    )
)

class IOIntensiveViewModel : RouterViewModel(
    transformers = networkTransformers,
    config = RouterViewModelConfig(
        dispatcher = Dispatchers.IO
    )
)
```

#### Best Practices

1. **Single Router per Feature**: Use one router per logical feature or module
2. **Proper Cleanup**: Always call `router.clear()` when done
3. **Appropriate Capacity**: Choose capacity based on your app's throughput needs
4. **Error Handling**: Implement proper error handling in transformers
5. **Stream Management**: Use appropriate lifecycle scopes for data stream collection
6. **Testing**: The router is designed to be easily testable - see [Testing](testing.md) guide
