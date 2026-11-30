package com.yigitozgumus.transmission.transformer

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.TransmissionId
import com.yigitozgumus.transmission.transformer.dataholder.TransmissionDataHolder
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import com.yigitozgumus.transmission.transformer.handler.CommunicationScope
import com.yigitozgumus.transmission.transformer.handler.HandlerScope
import com.yigitozgumus.transmission.transformer.handler.onEffect
import com.yigitozgumus.transmission.transformer.handler.onSignal
import com.yigitozgumus.transmission.transformer.handler.extendEffect
import com.yigitozgumus.transmission.transformer.handler.extendSignal
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.QueryHandler
import com.yigitozgumus.transmission.transformer.request.computation.ComputationScope
import com.yigitozgumus.transmission.transformer.request.execution.ExecutionScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Configures a [Transformer] from a single class-friendly composition block.
 *
 * This API is intended for dependency-injected transformer classes where the class structure is still valuable,
 * but handlers, computations, executions, and lifecycle hooks should be declared together.
 *
 * Example:
 * ```kotlin
 * class CounterTransformer(
 *     private val repository: CounterRepository
 * ) : Transformer() {
 *     private val state = dataHolder(CounterState())
 *
 *     init {
 *         configure {
 *             onSignal<Increment> {
 *                 state.update { it.copy(count = it.count + 1) }
 *             }
 *
 *             computation(counterContract) {
 *                 repository.calculateCount()
 *             }
 *
 *             onError { throwable ->
 *                 repository.log(throwable)
 *             }
 *         }
 *     }
 * }
 * ```
 */
fun Transformer.configure(scope: TransformerConfigurationScope.() -> Unit): Transformer {
    TransformerConfigurationScope(this).apply(scope)
    return this
}

/**
 * Creates a [Transformer] configured with [configure]. Part of the classic API.
 *
 * New code should use the builder: `transformer(name) { }` or `transformer(contracts) { }` in
 * `com.yigitozgumus.transmission`, with `on<T>`, `state(...)`, `answer` and `handle`.
 *
 * @param capacity Ignored; kept for source compatibility. Set buffer sizes on the router with `setCapacity`.
 */
fun transformer(
    identity: Contract.Identity = Contract.identity(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    capacity: Capacity = Capacity.Default,
    scope: TransformerConfigurationScope.() -> Unit,
): Transformer = Transformer(identity, dispatcher, capacity).configure(scope)

/**
 * Unified transformer definition scope used by [configure].
 */
class TransformerConfigurationScope @PublishedApi internal constructor(
    @PublishedApi internal val transformer: Transformer,
) {

    /** Creates a data holder owned by the configured transformer. */
    fun <T : Transmission.Data?> dataHolder(
        initialValue: T,
        contract: Contract.DataHolder<T>? = null,
        publishUpdates: Boolean = true,
    ): TransmissionDataHolder<T> {
        return transformer.dataHolder(
            initialValue = initialValue,
            contract = contract,
            publishUpdates = publishUpdates,
        )
    }

    /** Replaces all existing handlers. Prefer direct [onSignal] and [onEffect] calls for appending. */
    fun replaceHandlers(scope: HandlerScope.() -> Unit) {
        transformer.handlerRegistry.clear()
        HandlerScope(transformer.handlerRegistry).apply(scope)
    }

    /** Appends handlers without clearing existing handlers. */
    fun appendHandlers(scope: HandlerScope.() -> Unit) {
        HandlerScope(transformer.handlerRegistry).apply(scope)
    }

    /**
     * Appends a signal handler. Registering several handlers for the same type stacks them:
     * they run in registration order for each signal.
     */
    inline fun <reified T : Transmission.Signal> onSignal(
        noinline lambda: suspend CommunicationScope.(signal: T) -> Unit,
    ) {
        transformer.updateHandlers {
            extendSignal<T>(lambda)
        }
    }

    /**
     * Appends an effect handler. Registering several handlers for the same type stacks them:
     * they run in registration order for each effect.
     */
    inline fun <reified T : Transmission.Effect> onEffect(
        noinline lambda: suspend CommunicationScope.(effect: T) -> Unit,
    ) {
        transformer.updateHandlers {
            extendEffect<T>(lambda)
        }
    }

    /** Appends an effect handler with a generated or explicit transmission ID. */
    inline fun <reified T : Transmission.Effect> onEffect(
        transmissionId: TransmissionId<T>,
        noinline lambda: suspend CommunicationScope.(effect: T) -> Unit,
    ) {
        transformer.updateHandlers {
            extendEffect<T>(lambda)
            extendEffect(transmissionId, lambda)
        }
    }

    /** Appends a signal handler with a generated or explicit transmission ID. */
    inline fun <reified T : Transmission.Signal> onSignal(
        transmissionId: TransmissionId<T>,
        noinline lambda: suspend CommunicationScope.(signal: T) -> Unit,
    ) {
        transformer.updateHandlers {
            extendSignal<T>(lambda)
            extendSignal(transmissionId, lambda)
        }
    }

    /** Replaces all existing computations. Prefer direct [computation] calls for appending. */
    fun replaceComputations(scope: ComputationScope.() -> Unit) {
        transformer.computationRegistry.clear()
        ComputationScope(transformer.computationRegistry).apply(scope)
    }

    /** Appends computations without clearing existing computations. */
    fun appendComputations(scope: ComputationScope.() -> Unit) {
        ComputationScope(transformer.computationRegistry).apply(scope)
    }

    /** Appends a computation without arguments. */
    fun <T : Any?> computation(
        contract: Contract.Computation<T>,
        computation: suspend QueryHandler.() -> T,
    ) {
        transformer.registerComputation(contract, computation)
    }

    /** Appends a computation with arguments. */
    fun <A : Any, T : Any?> computation(
        contract: Contract.ComputationWithArgs<A, T>,
        computation: suspend QueryHandler.(args: A) -> T,
    ) {
        transformer.registerComputation(contract, computation)
    }

    /** Replaces all existing executions. Prefer direct [execution] calls for appending. */
    fun replaceExecutions(scope: ExecutionScope.() -> Unit) {
        transformer.executionRegistry.clear()
        ExecutionScope(transformer.executionRegistry).apply(scope)
    }

    /** Appends executions without clearing existing executions. */
    fun appendExecutions(scope: ExecutionScope.() -> Unit) {
        ExecutionScope(transformer.executionRegistry).apply(scope)
    }

    /** Appends an execution without arguments. */
    fun execution(
        contract: Contract.Execution,
        execution: suspend QueryHandler.() -> Unit,
    ) {
        transformer.registerExecution(contract, execution)
    }

    /** Appends an execution with arguments. */
    fun <A : Any> execution(
        contract: Contract.ExecutionWithArgs<A>,
        execution: suspend QueryHandler.(args: A) -> Unit,
    ) {
        transformer.registerExecution(contract, execution)
    }

    /** Registers a callback invoked by [Transformer.onError]. */
    fun onError(callback: (Throwable) -> Unit) {
        transformer.registerConfiguredOnError(callback)
    }

    /** Registers a callback invoked by [Transformer.onCleared]. */
    fun onCleared(callback: () -> Unit) {
        transformer.registerConfiguredOnCleared(callback)
    }
}
