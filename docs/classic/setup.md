# Classic API: Setup

!!! warning "Deprecated"
    This is the setup for the classic API, which is deprecated: `TransmissionRouter { }` provided through DI, and
    ViewModels that extend `RouterViewModel`. It keeps working in 2.x. New code should follow [Setting Up](../setup.md).

`RouterViewModel` is in a separate artifact:

```kotlin
implementation("com.yigitozgumus:transmission-viewmodel:2.0.0-beta01")
```


## With Koin (Multiplatform)

```kotlin
// shared/src/commonMain/kotlin/di/TransmissionModule.kt
val transmissionModule = module {
    // Define transformers
    single { UserTransformer() }
    single { AuthTransformer() }
    single { DataTransformer() }
    
    // Create transformer set
    single<Set<Transformer>> { 
        setOf(
            get<UserTransformer>(), 
            get<AuthTransformer>(), 
            get<DataTransformer>()
        ) 
    }
    
    // Define router
    single { 
        TransmissionRouter {
            addTransformerSet(get<Set<Transformer>>())
            setCapacity(Capacity.Custom(256))
        }
    }
}

// In your app initialization
fun initKoin() {
    startKoin {
        modules(transmissionModule)
    }
}
```

If you're using a dependency injection framework like Hilt (Android) or Koin, you can create a module for your Transmission components:

## Hilt Example

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object TransmissionModule {
    
    @Provides
    @Singleton
    fun provideTransformers(): Set<Transformer> = setOf(
        MyTransformer1(),
        MyTransformer2(),
        MyTransformer3()
    )
    
    @Provides
    @Singleton
    fun provideTransmissionRouter(
        transformers: Set<Transformer>
    ): TransmissionRouter = TransmissionRouter {
        addTransformerSet(transformers)
    }
}
```

## Koin Example

```kotlin
val transmissionModule = module {
    // Define transformers
    single { MyTransformer1() }
    single { MyTransformer2() }
    single { MyTransformer3() }
    
    // Create a set of all transformers
    single<Set<Transformer>> { 
        setOf(get<MyTransformer1>(), get<MyTransformer2>(), get<MyTransformer3>()) 
    }
    
    // Define router
    single { 
        TransmissionRouter {
            addTransformerSet(get<Set<Transformer>>())
        }
    }
}
```


## RouterViewModel Module

For multiplatform projects using ViewModels, add the RouterViewModel dependency:

```kotlin
// Multiplatform module build.gradle.kts
kotlin {
    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation("com.yigitozgumus:transmission:<latest-version>")
                implementation("com.yigitozgumus:transmission-viewmodel:<latest-version>")
                
                // Multiplatform ViewModel
                implementation("androidx.lifecycle:lifecycle-viewmodel:2.7.0")
            }
        }
    }
}

// Or for Android-only module
dependencies {
    implementation("com.yigitozgumus:transmission:<latest-version>")
    implementation("com.yigitozgumus:transmission-viewmodel:<latest-version>")
    
    // ViewModel and Lifecycle
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
}
```

## With Dependency Injection

### Hilt + RouterViewModel

```kotlin
// Module setup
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
    fun provideTransformerSetLoader(
        transformers: Set<Transformer>
    ): TransformerSetLoader = object : TransformerSetLoader {
        override suspend fun load(): Set<Transformer> = transformers
    }
}

// ViewModel with injection
@HiltViewModel
class MainViewModel @Inject constructor(
    private val transformerSetLoader: TransformerSetLoader
) : RouterViewModel(
    loader = transformerSetLoader,
    config = RouterViewModelConfig(
        capacity = Capacity.Custom(256),
        dispatcher = Dispatchers.IO
    )
) {
    val uiState = streamDataAsState<UiState>(UiState.Loading)
    
    fun handleUserAction(action: UserAction) {
        processSignal(UserSignal.Action(action))
    }
}
```

### Koin + RouterViewModel

```kotlin
// Koin module
val androidTransmissionModule = module {
    // Transformers
    single { UserTransformer() }
    single { AuthTransformer() }
    single { DataTransformer() }
    
    // Transformer set
    single<Set<Transformer>> { 
        setOf(get<UserTransformer>(), get<AuthTransformer>(), get<DataTransformer>()) 
    }
    
    // RouterViewModel configuration
    single { 
        RouterViewModelConfig(
            capacity = Capacity.Custom(256),
            dispatcher = get(named("ioDispatcher"))
        )
    }
    
    // ViewModels
    viewModel { 
        UserViewModel(
            transformerSet = get<Set<Transformer>>(),
            config = get<RouterViewModelConfig>()
        )
    }
}

// ViewModel implementation
class UserViewModel(
    transformerSet: Set<Transformer>,
    config: RouterViewModelConfig
) : RouterViewModel(transformerSet, config) {
    
    val userState = streamDataAsState<UserData>(UserData.Empty)
    val loadingState = streamDataAsState<LoadingData>(LoadingData.Idle)
    
    override fun onEffect(effect: Transmission.Effect) {
        when (effect) {
            is NavigationEffect -> handleNavigation(effect)
            is ErrorEffect -> showError(effect.message)
        }
    }
    
    fun login(credentials: Credentials) {
        processSignal(AuthSignal.Login(credentials))
    }
}
```

## Compose Integration

```kotlin
// Compose usage with RouterViewModel
@Composable
fun UserScreen(
    viewModel: UserViewModel = hiltViewModel()
) {
    val userState by viewModel.userState.collectAsState()
    val loadingState by viewModel.loadingState.collectAsState()
    
    when (loadingState) {
        is LoadingData.Loading -> LoadingIndicator()
        is LoadingData.Error -> ErrorMessage(loadingState.message)
        else -> {
            UserContent(
                userData = userState,
                onLoginClick = { credentials ->
                    viewModel.login(credentials)
                }
            )
        }
    }
}
```
