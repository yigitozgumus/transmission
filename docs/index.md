# Transmission

Transmission is a Kotlin Multiplatform library for asynchronous communication between business-logic components.
Components talk through typed **Signals**, **Effects**, **Data** and contract-based queries, without holding
references to each other.

```kotlin
dependencies {
    implementation("com.yigitozgumus:transmission:2.0.0-beta01")
    implementation("com.yigitozgumus:transmission-viewmodel:2.0.0-beta01") // optional
    testImplementation("com.yigitozgumus:transmission-test:2.0.0-beta01")   // optional
}
```

!!! note "New in 2.0"
    Each transformer processes its messages one at a time and in order, so plain `var` state inside a transformer is
    safe; a failing handler no longer stops a transformer; routers are isolated unless they opt in to the global
    router; and queries are answered directly, about 50 times faster. 2.0 moves to the `com.yigitozgumus` group and
    packages. See [Migrating to 2.0](migration-2.0.md).

## Quick Start

```kotlin
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure

object Increment : Transmission.Signal
data class CounterData(val count: Int) : Transmission.Data

class CounterTransformer : Transformer() {
    private var count = 0

    init {
        configure {
            onSignal<Increment> {
                count += 1
                send(CounterData(count))
            }
        }
    }
}

val router = TransmissionRouter {
    addTransformerSet(setOf(CounterTransformer()))
}

router.process(Increment)

router.streamData<CounterData>().collect { data ->
    println(data.count)
}
```

## Core Concepts

- **Signals**: inputs from UI or external events.
- **Effects**: asynchronous messages between transformers. Effects can be broadcast with `publish(effect)` or targeted with `send(effect, identity)`.
- **Data**: output values observed from router streams.
- **Transformers**: business-logic units that handle signals/effects, update data holders, and expose computations or executions.
- **TransmissionRouter**: coordinates transformers, streams data/effects, and ids queries.
- **Contracts**: typed keys for identities, data holders, computations, executions, and checkpoints.

## Documentation

- **[Getting Started](how_to_use.md)** - Learn the basics and start using Transmission
- **[Setup Guide](setup.md)** - Installation and configuration instructions
- **[Transmissions](transmissions.md)** - Signal, Effect, and Data types
- **[Transformers](transformer.md)** - Core business-logic components
- **[TransmissionRouter](router.md)** - Router configuration and global routing
- **[DataHolder](dataholder.md)** - Transformer-owned state
- **[Handlers](handlers.md)** - Signal/effect handlers
- **[Contracts](contracts.md)** - Type-safe inter-transformer contracts
- **[Transformer Communication](transformer_communication.md)** - Effects, computations, executions, and checkpoints
- **[Testing](testing.md)** - Testing strategies and utilities
- **[Sample App](sample.md)** - A shop app for Android, desktop and iOS that uses every feature
- **[Migrating to 2.0](migration-2.0.md)** - New coordinates, packages and behaviour changes

## API Reference

📚 **[API Documentation](api/0.x/)** - Generated Dokka reference for public classes and methods.
