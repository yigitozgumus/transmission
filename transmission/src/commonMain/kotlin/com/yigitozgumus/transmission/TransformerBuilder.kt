package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.TransmissionEnvelope
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.dataholder.PublishesInitialValue
import com.yigitozgumus.transmission.transformer.handler.CommunicationScope
import com.yigitozgumus.transmission.transformer.handler.TransmissionLambda
import com.yigitozgumus.transmission.transformer.registerComputation
import com.yigitozgumus.transmission.transformer.registerExecution
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.reflect.KClass
import kotlin.time.Duration

@DslMarker
annotation class TransmissionDsl

/**
 * Builds a transformer named [name].
 *
 * ```kotlin
 * fun counter() = transformer("counter") {
 *     val count = state(Counter.count, Count(0))
 *     on<Increment> { count.update { Count(it.value + 1) } }
 * }
 * ```
 *
 * The result is a regular [Transformer] and works with every router API.
 */
fun transformer(
    name: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    capacity: Capacity = Capacity.Default,
    block: TransformerBuilder.() -> Unit,
): Transformer = buildTransformer(Contract.identity(name), dispatcher, capacity, block)

/**
 * Builds the transformer that owns [contracts]. Other transformers can address it with
 * `publish(effect, to = contracts)`.
 */
fun transformer(
    contracts: Contracts,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    capacity: Capacity = Capacity.Default,
    block: TransformerBuilder.() -> Unit,
): Transformer = buildTransformer(contracts.identity, dispatcher, capacity, block)

private fun buildTransformer(
    identity: Contract.Identity,
    dispatcher: CoroutineDispatcher,
    capacity: Capacity,
    block: TransformerBuilder.() -> Unit,
): Transformer {
    val transformer = Transformer(identity, dispatcher, capacity)
    TransformerBuilder(transformer).block()
    return transformer
}

/** Declares a transformer's state, message handlers, and the queries and commands it serves. */
@TransmissionDsl
class TransformerBuilder internal constructor(
    @PublishedApi internal val transformer: Transformer,
) {
    @PublishedApi
    internal val scope: TransmissionScope = TransmissionScopeImpl(transformer)

    /**
     * State published as [handle]: every change reaches observers and other transformers can read it. The returned
     * [TransformerState] is a [StateFlow] whose value you assign or [TransformerState.update].
     */
    fun <T : Transmission.Data?> state(handle: StateHandle<T>, initial: T): TransformerState<T> =
        TransformerState(transformer, handle.contract, initial)

    /** Published state without a handle: observers receive it by type. */
    fun <T : Transmission.Data> state(initial: T): TransformerState<T> =
        TransformerState(transformer, Contract.dataHolder(), initial)

    /**
     * Handles every message of type [T], a [Transmission.Signal] or a [Transmission.Effect]. Handlers of one
     * transformer run one at a time, in arrival order. Several handlers for the same type all run, in registration
     * order.
     */
    inline fun <reified T : Transmission.Message> on(noinline block: suspend TransmissionScope.(T) -> Unit) {
        register(T::class) { message -> scope.block(message as T) }
    }

    @PublishedApi
    internal fun register(type: KClass<out Transmission.Message>, handler: suspend (Transmission.Message) -> Unit) {
        // The message kind is not known from a KClass in common code, so the handler joins both registries.
        // Routing is by exact type, so a signal type is never delivered as an effect, and vice versa.
        @Suppress("UNCHECKED_CAST")
        val signalLambda: TransmissionLambda<Transmission.Signal> = { handler(it) }
        val effectLambda: TransmissionLambda<Transmission.Effect> = { handler(it) }
        @Suppress("UNCHECKED_CAST")
        transformer.handlerRegistry.signalRegistry.extend(type as KClass<out Transmission.Signal>, signalLambda)
        @Suppress("UNCHECKED_CAST")
        transformer.handlerRegistry.effectRegistry.extend(type as KClass<out Transmission.Effect>, effectLambda)
    }

    /**
     * Routes messages of type [T] to this transformer without a handler, so a handler can receive them with
     * [awaitSignal]. A [T] that arrives while nobody waits is ignored.
     */
    inline fun <reified T : Transmission.Message> accepts() {
        register(T::class) { }
    }

    /** Serves [query]. Runs in the caller's coroutine, outside this transformer's mailbox: read state only. */
    fun <R> answer(query: Query<R>, block: suspend TransmissionScope.() -> R) {
        transformer.registerComputation(query.contract) { scope.block() }
    }

    /** Serves [query] for an argument. Runs in the caller's coroutine: read state only. */
    fun <A : Any, R> answer(query: QueryWithArgs<A, R>, block: suspend TransmissionScope.(A) -> R) {
        transformer.registerComputation(query.contract) { args -> scope.block(args) }
    }

    /** Runs [command] in this transformer's mailbox, serialized with its handlers, in call order. */
    fun handle(command: Command, block: suspend TransmissionScope.() -> Unit) {
        transformer.registerExecution(command.contract) { scope.block() }
    }

    /** Runs [command] with an argument in this transformer's mailbox. */
    fun <A : Any> handle(command: CommandWithArgs<A>, block: suspend TransmissionScope.(A) -> Unit) {
        transformer.registerExecution(command.contract) { args -> scope.block(args) }
    }

    /** Called with any exception a handler or command of this transformer throws. Processing continues. */
    fun onError(block: (Throwable) -> Unit) = transformer.registerConfiguredOnError(block)

    /** Called when the transformer is cleared with its router. */
    fun onCleared(block: () -> Unit) = transformer.registerConfiguredOnCleared(block)
}

/** What a handler can do: produce output and talk to other transformers. */
@TransmissionDsl
interface TransmissionScope {

    /** Sends [data] to observers. */
    suspend fun emit(data: Transmission.Data)

    /** Broadcasts [effect] to every transformer that handles it (and to other global routers). */
    suspend fun publish(effect: Transmission.Effect)

    /** Sends [effect] only to the transformer that owns [to]. */
    suspend fun publish(effect: Transmission.Effect, to: Contracts)

    /** Sends [effect] only to [to]. */
    suspend fun publish(effect: Transmission.Effect, to: Transformer)

    /** Reads the current value of another transformer's state. */
    suspend operator fun <T : Transmission.Data?> StateHandle<T>.invoke(): T

    /** Asks the transformer that serves this query. */
    suspend operator fun <R> Query<R>.invoke(invalidate: Boolean = false): R

    /** Asks the transformer that serves this query, with [args]. */
    suspend operator fun <A : Any, R> QueryWithArgs<A, R>.invoke(args: A, invalidate: Boolean = false): R

    /** Triggers the command in its owning transformer. Returns without waiting for it to run. */
    suspend operator fun Command.invoke()

    /** Triggers the command with [args]. Returns without waiting for it to run. */
    suspend operator fun <A : Any> CommandWithArgs<A>.invoke(args: A)

    /**
     * Suspends until the next message of [type] reaches this transformer and returns it; prefer [awaitSignal].
     * Returns null when a [cancelOn] message arrives first or [timeout] elapses.
     */
    suspend fun <T : Transmission.Message> awaitMessage(
        type: KClass<T>,
        cancelOn: KClass<out Transmission.Message>? = null,
        timeout: Duration = Duration.INFINITE,
    ): T?

    /** The classic handler scope, for APIs not covered here (checkpoints, payload effects). */
    val communication: CommunicationScope
}

internal class TransmissionScopeImpl(private val transformer: Transformer) : TransmissionScope {

    override val communication: CommunicationScope get() = transformer.communicationScope

    override suspend fun emit(data: Transmission.Data) = communication.send(data)

    override suspend fun publish(effect: Transmission.Effect) = communication.publish(effect)

    override suspend fun publish(effect: Transmission.Effect, to: Contracts) = communication.send(effect, to.identity)

    override suspend fun publish(effect: Transmission.Effect, to: Transformer) = communication.send(effect, to.identity)

    override suspend fun <T : Transmission.Data?> StateHandle<T>.invoke(): T = communication.getData(contract)

    override suspend fun <R> Query<R>.invoke(invalidate: Boolean): R = communication.compute(contract, invalidate)

    override suspend fun <A : Any, R> QueryWithArgs<A, R>.invoke(args: A, invalidate: Boolean): R =
        communication.compute(contract, args, invalidate)

    override suspend fun Command.invoke() = communication.execute(contract)

    override suspend fun <A : Any> CommandWithArgs<A>.invoke(args: A) = communication.execute(contract, args)

    override suspend fun <T : Transmission.Message> awaitMessage(
        type: KClass<T>,
        cancelOn: KClass<out Transmission.Message>?,
        timeout: Duration,
    ): T? = transformer.awaitMessage(type, cancelOn, timeout)
}

/**
 * Suspends this handler until the next [T] reaches the transformer, and returns it. While waiting, the handler gives
 * up its turn so the transformer keeps processing other messages; it continues right after the message that released
 * it. Declare [T] with `accepts<T>()` or an `on<T>` handler so it is routed here.
 *
 * ```kotlin
 * on<Checkout.Start> {
 *     val address = awaitSignal<SubmitAddress>(cancelOn = Cancel::class)?.address ?: return@on cancelled()
 * }
 * ```
 */
suspend inline fun <reified T : Transmission.Message> TransmissionScope.awaitSignal(): T =
    awaitMessage(T::class) ?: error("awaitSignal completed without a message")

/** Like [awaitSignal], but returns null when a [cancelOn] message arrives first or [timeout] elapses. */
suspend inline fun <reified T : Transmission.Message> TransmissionScope.awaitSignal(
    cancelOn: KClass<out Transmission.Message>,
    timeout: Duration = Duration.INFINITE,
): T? = awaitMessage(T::class, cancelOn, timeout)

/** Like [awaitSignal], but returns null when [timeout] elapses first. */
suspend inline fun <reified T : Transmission.Message> TransmissionScope.awaitSignal(timeout: Duration): T? =
    awaitMessage(T::class, timeout = timeout)

/**
 * State owned by a transformer. Reading it is a [StateFlow]; assigning [value] or calling [update] publishes the new
 * value to observers and makes it readable by other transformers. Change it from this transformer's handlers and
 * commands, which never run concurrently.
 */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
class TransformerState<T : Transmission.Data?> internal constructor(
    private val transformer: Transformer,
    private val contract: Contract.DataHolder<T>,
    initial: T,
    private val flow: MutableStateFlow<T> = MutableStateFlow(initial),
) : StateFlow<T> by flow, PublishesInitialValue {

    init {
        transformer.storage.updateHolderDataReferenceToTrack(contract.key, contract.debugName)
        if (initial != null) transformer.storage.updateHolderData(initial, contract.key)
        transformer.dataHolders.add(this)
    }

    override var value: T
        get() = flow.value
        set(newValue) {
            val previous = flow.value
            flow.value = newValue
            if (newValue != previous) publish(newValue)
        }

    /** Replaces the value with [transform] applied to it, and publishes the result. */
    fun update(transform: (T) -> T) {
        value = transform(flow.value)
    }

    override fun publishCurrentValue() {
        flow.value?.let { emit(it) }
    }

    private fun publish(newValue: T) {
        if (newValue == null) return
        transformer.storage.updateHolderData(newValue, contract.key)
        emit(newValue)
    }

    private fun emit(data: Transmission.Data) {
        transformer.emitData(TransmissionEnvelope(payload = data, source = transformer.identity, dataHolder = contract))
    }
}
