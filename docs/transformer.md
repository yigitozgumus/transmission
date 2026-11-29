# Transformer

A **Transformer** is the core component that processes transmissions and contains your business logic. Transformers receive Signals and Effects, process them, and produce Data or additional Effects.

## Basic Structure

Use `configure { ... }` to declare handlers, computations, executions, data holders, and lifecycle callbacks together:

```kotlin
class MyTransformer : Transformer() {
    init {
        configure {
            onSignal<MySignal> { signal ->
                // Handle signal
            }

            onEffect<MyEffect> { effect ->
                // Handle effect
            }

            computation(myComputationContract) {
                // Return computed value
            }

            execution(myExecutionContract) {
                // Run fire-and-forget work
            }
        }
    }
}
```

For tests and simple local definitions, use the `transformer { ... }` factory:

```kotlin
val myTransformer = transformer {
    onSignal<MySignal> { signal ->
        send(MyData(signal.value))
    }
}
```

Older override-based definitions still work, but `handlers`, `computations`, and `executions` replacement DSLs are deprecated in favor of `configure`.

## Constructor Parameters

```kotlin
open class Transformer(
    identity: Contract.Identity = Contract.identity(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val capacity: Capacity = Capacity.Default
)
```

- **identity**: Unique identifier for the transformer (auto-generated if not provided)
- **dispatcher**: Coroutine dispatcher for processing (defaults to `Dispatchers.Default`)
- **capacity**: Buffer capacity for internal channels

## Handlers

Handlers define how your Transformer responds to incoming Signals and Effects.

### Signal Handlers

```kotlin
override val handlers: Handlers = handlers {
    onSignal<UserLoginSignal> { signal ->
        // Process the login signal
        val result = authenticateUser(signal.credentials)
        
        if (result.isSuccess) {
            send(UserData(result.user))
            publish(NavigationEffect.GoToHome)
        } else {
            send(ErrorData("Login failed"))
        }
    }
}
```

### Effect Handlers

```kotlin
override val handlers: Handlers = handlers {
    onEffect<RefreshDataEffect> { effect ->
        // Handle refresh effect
        val freshData = fetchFreshData()
        send(DataRefreshedData(freshData))
    }
}
```

### Example from the Shop Sample

A transformer can be very small. The promotions transformer validates a code and answers only the cart, with a
targeted effect (`samples/shop/shared/src/commonMain/kotlin/com/yigitozgumus/transmission/shop/cart/PromotionTransformer.kt`):

```kotlin
class PromotionTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(identity = Contract.identity("promotions"), dispatcher = dispatcher) {

    init {
        configure {
            onSignal<CartSignal.ApplyPromo> { signal ->
                val code = signal.code.trim().uppercase()
                val percentOff = CODES[code]
                val outcome = when {
                    code.isEmpty() -> PromoEffect.Rejected(signal.code, "enter a code")
                    percentOff == null -> PromoEffect.Rejected(code, "unknown code")
                    else -> PromoEffect.Applied(Promo(code, percentOff))
                }
                send(outcome, CartContracts.identity)
            }
        }
    }

    companion object {
        val CODES = mapOf("SAVE10" to 10, "HALFOFF" to 50)
    }
}
```

## Communication Scope

Within handler lambdas, you have access to `CommunicationScope` which provides:

### Sending Data

```kotlin
// Send data to the router's data stream
send(UserData(user))
```

### Publishing and Targeting Effects

```kotlin
// Broadcast effect to all matching handlers
publish(LoggingEffect("User logged in"))

// Send effect to a specific transformer identity
send(
    effect = NotificationEffect("Welcome!"),
    identity = notificationTransformerIdentity,
)
```

### Query Other Transformers

```kotlin
// Compute value from another transformer
val userData = compute(userDataContract)

// Compute with arguments
val validationResult = compute(validationContract, inputData)
```

### Execute Operations

```kotlin
// Fire-and-forget execution
execute(cleanupContract)

// Execute with arguments
execute(logContract, "User action performed")
```

## Data Holders

Data Holders provide state management within Transformers:

```kotlin
class UserTransformer : Transformer() {
    
    // Create a data holder with initial state
    private val userHolder = dataHolder(
        initialValue = UserState(),
        contract = userStateContract
    )
    
    override val handlers: Handlers = handlers {
        onSignal<UpdateUserSignal> { signal ->
            // Update the held state
            userHolder.update { currentState ->
                currentState.copy(name = signal.newName)
            }
            
            // The updated state is automatically sent as Data
        }
        
        onSignal<GetUserSignal> {
            // Access current state
            val currentUser = userHolder.getValue()
            send(CurrentUserData(currentUser))
        }
    }
}
```

### Data Holder Features

- **Automatic Data Publishing**: Updates are automatically sent to the data stream
- **Thread-Safe**: Updates are synchronized
- **State Tracking**: Previous states are tracked for debugging

### Creating Data Holders

```kotlin
// Basic data holder
val holder = dataHolder(initialValue = MyState(), contract = myContract)

// Data holder without auto-publishing  
val holder = dataHolder(
    initialValue = MyState(), 
    contract = myContract,
    publishUpdates = false
)
```

## Computations

Computations enable inter-transformer communication for retrieving values:

```kotlin
class CalculatorTransformer : Transformer() {
    init {
        configure {
            computation(currentValueContract) {
                getCurrentCalculatorValue()
            }

            computation(calculateContract) { input: CalculationInput ->
                performCalculation(input)
            }
        }
    }
}
```

Contract-level caching is enabled when the contract is created, for example `Contract.computation<Result>(useCache = true)`.

### Using Computations

```kotlin
override val handlers: Handlers = handlers {
    onSignal<DisplayResultSignal> {
        // Query another transformer's computation
        val currentValue = compute(currentValueContract)
        send(DisplayData(currentValue))
    }
    
    onSignal<PerformCalculationSignal> { signal ->
        // Query with arguments
        val result = compute(calculateContract, signal.input)
        send(CalculationResultData(result))
    }
}
```

## Executions

Executions are fire-and-forget operations for side effects:

```kotlin
class LoggingTransformer : Transformer() {
    init {
        configure {
            execution(logMessageContract) {
                writeToLogFile("Message logged")
            }

            execution(logWithLevelContract) { logEntry: LogEntry ->
                writeToLogFile(logEntry.level, logEntry.message)
            }
        }
    }
}
```

### Using Executions

```kotlin
override val handlers: Handlers = handlers {
    onSignal<UserActionSignal> { signal ->
        // Fire-and-forget logging
        execute(logMessageContract)
        
        // With arguments
        execute(logWithLevelContract, LogEntry(LogLevel.INFO, "User action: ${signal.action}"))
        
        // Continue with main logic
        send(ActionCompletedData(signal.action))
    }
}
```

## Concurrency Guarantees

Each transformer processes its signals, effects and executions one at a time, in arrival order, through a single
mailbox. Handlers of one transformer never run concurrently, so plain `var` state inside a transformer is safe.

- Messages from one sender to one transformer arrive in the order they were sent.
- `router.process(...)` calls are routed in caller order; calls made before the router finishes initializing are delivered once it is ready.
- Data from one transformer reaches observers in the order it was sent; initial data holder values come first.
- Different transformers run concurrently. There is no global order across transformers.
- `send`, `publish` and `execute` never suspend. `compute` and `getData` wait for their answer while keeping the turn.
- `pauseOn` gives up the turn while waiting, so other messages, including ones from this transformer, can run and validate the checkpoint. The handler continues right after the message that released it.
- Computations run in the caller's coroutine, outside the owner's mailbox, and should only read state. Cancelling the caller cancels the computation.
- Queries are answered directly, without messaging: `getData` reads the owner's storage, and `execute` hands the work to the owner's mailbox in call order.

## Advanced Features

### Checkpoint Tracking (Experimental)

Checkpoints enable debugging and flow control:

```kotlin
@OptIn(ExperimentalTransmissionApi::class)
class ComplexTransformer : Transformer() {
    
    override val handlers: Handlers = handlers {
        onSignal<ProcessDataSignal> { signal ->
            // Pause execution at checkpoint
            val validatedData = pauseOn(validationCheckpoint)
            
            // Continue processing
            send(ProcessedData(validatedData))
        }
        
        onEffect<ValidationCompleteEffect> { effect ->
            // Validate checkpoint with result
            validate(validationCheckpoint, effect.validatedData)
        }
    }
    
    companion object {
        val validationCheckpoint = Contract.checkpointWithArgs<ValidatedData>()
    }
}
```

### Custom Error Handling

```kotlin
class SafeTransformer : Transformer() {
    init {
        configure {
            onError { throwable ->
                // Handle errors that occur in this transformer
                println("Transformer error: ${throwable.message}")
            }

            onSignal<RiskyOperationSignal> { signal ->
                try {
                    val result = riskyOperation(signal.data)
                    send(SuccessData(result))
                } catch (e: Exception) {
                    send(ErrorData(e.message))
                }
            }
        }
    }
}
```

### Lifecycle Management

```kotlin
class ResourceTransformer : Transformer() {
    
    private val database = openDatabase()
    
    override fun onCleared() {
        // Cleanup when transformer is cleared
        database.close()
        super.onCleared()
    }
}
```

## Complete Example from the Shop Sample

The checkout is one handler that reads top to bottom. It pauses on a checkpoint for the address, then for the
payment (again after each declined card), then places the order. While it waits it gives up its turn, so the same
transformer's `SubmitAddress` and `SubmitPayment` handlers can release it (`samples/shop/shared/src/commonMain/kotlin/com/yigitozgumus/transmission/shop/checkout/CheckoutTransformer.kt`):

```kotlin
onSignal<CheckoutSignal.Start> {
    val cart = compute(CartContracts.summary)          // reads the cart router
    if (cart.lines.isEmpty()) {
        state.update { CheckoutState(message = "Your cart is empty.") }
        return@onSignal
    }
    state.update { CheckoutState(step = CheckoutStep.Address, cart = cart) }

    val address = when (val input = pauseOn(CheckoutContracts.address)) {
        is StepInput.Submitted -> input.value
        StepInput.Cancelled -> return@onSignal state.update { CheckoutState(message = "Checkout cancelled.") }
    }
    state.update { it.copy(step = CheckoutStep.Payment, address = address) }

    while (true) {
        val payment = when (val input = pauseOn(CheckoutContracts.payment)) {
            is StepInput.Submitted -> input.value
            StepInput.Cancelled -> return@onSignal state.update { CheckoutState(message = "Checkout cancelled.") }
        }
        state.update { it.copy(step = CheckoutStep.Placing, message = null) }
        val orderId = try {
            paymentGateway.charge(payment, cart.totalCents)
        } catch (declined: PaymentDeclinedException) {
            state.update { it.copy(step = CheckoutStep.Payment, message = declined.message) }
            continue
        }
        execute(CartContracts.clear)                       // empties the cart in the cart router
        publish(CheckoutEffect.OrderPlaced(orderId, cart.totalCents))
        state.update { it.copy(step = CheckoutStep.Confirmed(orderId)) }
        return@onSignal
    }
}

onSignal<CheckoutSignal.SubmitAddress> { signal ->
    validate(CheckoutContracts.address, StepInput.Submitted(signal.address))
}

onSignal<CheckoutSignal.SubmitPayment> { signal ->
    validate(CheckoutContracts.payment, StepInput.Submitted(signal.payment))
}
```

## Best Practices

### 1. Single Responsibility
Keep each Transformer focused on a specific domain:

```kotlin
// Good - focused on user authentication
class AuthTransformer : Transformer()

// Good - focused on data caching  
class CacheTransformer : Transformer()

// Avoid - mixed responsibilities
class AuthAndCacheTransformer : Transformer()
```

### 2. Immutable State
Use immutable data classes for state:

```kotlin
data class UserState(
    val user: User? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)
```

### 3. Error Handling
Handle errors gracefully:

```kotlin
onSignal<LoadDataSignal> { signal ->
    try {
        val data = loadData(signal.id)
        send(DataLoadedData(data))
    } catch (e: Exception) {
        send(ErrorData("Failed to load data: ${e.message}"))
    }
}
```

### 4. Use Contracts for Communication
Define contracts for inter-transformer communication:

```kotlin
companion object {
    val userDataContract = Contract.computation<UserData>()
    val validateUserContract = Contract.computationWithArgs<User, Boolean>()
}
```