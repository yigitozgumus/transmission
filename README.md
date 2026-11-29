# Transmission

![Maven Central Version](https://img.shields.io/maven-central/v/com.yigitozgumus/transmission)

Transmission is a Kotlin Multiplatform library for router-based asynchronous communication between business-logic components.

## Minimal Example

```kotlin
data object Increment : Transmission.Signal
data class Count(val value: Int) : Transmission.Data

object Counter : Contracts() {
    val count by state<Count>()
}

fun counterTransformer() = transformer(Counter) {
    val count = state(Counter.count, Count(0))
    on<Increment> { count.update { Count(it.value + 1) } }
}

class CounterViewModel : ViewModel() {
    private val router = viewModelScope.router("counter", counterTransformer())
    val count: StateFlow<Count> = router.state(Counter.count, Count(0))
    fun increment() = router.process(Increment)
}
```

Test it with the `transmission-test` DSL:

```kotlin
@Test
fun `increment bumps the count`() = counterTransformer().test {
    send(Increment)
    assertEquals(Count(1), awaitState(Counter.count))
}
```

The classic API (`Transformer` subclasses with `configure { }`, `Contract` factories, `RouterViewModel`) is deprecated.
It keeps working in 2.x; see [Migrating to 2.0](docs/migration-2.0.md) to move to the builder API.

## Sample App

[`samples/shop`](samples/shop) is a small shop for Android, desktop and iOS that uses every feature: multiple routers
that opt in to talk to each other, cross-router effects and queries, targeted effects, a multi-step checkout with `awaitSignal`,
error isolation, and a live inspector. Run it on desktop with `./gradlew :samples:shop:desktopApp:run`.

## Documentation

- **Online Documentation**: <https://yigitozgumus.github.io/transmission/>
- **Getting Started**: [docs/how_to_use.md](docs/how_to_use.md)
- **API Overview**: [docs/api-overview.md](docs/api-overview.md)
- **Setup Guide**: [docs/setup.md](docs/setup.md)
- **Generate Locally**: `./gradlew generateDocs`

## License

MIT License. See [LICENSE](LICENSE).
