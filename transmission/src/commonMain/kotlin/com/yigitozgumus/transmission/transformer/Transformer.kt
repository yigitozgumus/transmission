package com.yigitozgumus.transmission.transformer

import com.yigitozgumus.transmission.ExperimentalTransmissionApi
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.QueryManager
import com.yigitozgumus.transmission.router.TransmissionEnvelope
import com.yigitozgumus.transmission.transformer.checkpoint.CheckpointTracker
import com.yigitozgumus.transmission.transformer.handler.CommunicationScope
import com.yigitozgumus.transmission.transformer.handler.HandlerRegistry
import com.yigitozgumus.transmission.transformer.handler.Handlers
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.TransformerQueryDelegate
import com.yigitozgumus.transmission.transformer.request.computation.ComputationRegistry
import com.yigitozgumus.transmission.transformer.request.computation.Computations
import com.yigitozgumus.transmission.transformer.request.execution.ExecutionRegistry
import com.yigitozgumus.transmission.transformer.request.execution.Executions
import com.yigitozgumus.transmission.transformer.dataholder.PublishesInitialValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.isActive
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.reflect.KClass
import kotlin.time.Duration

/**
 * Base class for implementing business logic processors in the Transmission framework.
 * 
 * Transformers are the core processing units that handle [Transmission.Signal]s and [Transmission.Effect]s,
 * converting them into [Transmission.Data] or other effects. Each transformer operates independently with its
 * own coroutine scope and can maintain internal state through data holders.
 * 
 * Key capabilities:
 * - Handle signals from UI/external sources
 * - Process effects from other transformers
 * - Emit data representing application state
 * - Maintain internal state with data holders
 * - Communicate with other transformers via queries
 * - Support checkpoint-based flow control
 * 
 * @param identity Unique identifier for this transformer instance. Used for targeted communication.
 * @param dispatcher Coroutine dispatcher for this transformer's operations. Defaults to [Dispatchers.Default].
 * @param capacity Ignored; kept for source compatibility. A transformer's mailbox is unbounded so that `send`,
 * `publish` and executions never suspend. Set buffer sizes on the router with `setCapacity`.
 * 
 * Example implementation:
 * ```kotlin
 * class UserTransformer : Transformer() {
 *     private val userState = dataHolder(UserState())
 *     
 *     override val handlers: Handlers = handlers {
 *         onSignal<UserSignal.Login> { signal ->
 *             val user = authenticateUser(signal.credentials)
 *             userState.update { it.copy(currentUser = user) }
 *             send(UserData.LoggedIn(user))
 *         }
 *         
 *         onEffect<UserEffect.Logout> {
 *             userState.update { it.copy(currentUser = null) }
 *             send(UserData.LoggedOut)
 *         }
 *     }
 * }
 * ```
 * 
 * @see handlers for defining signal and effect processing
 * @see computations for exposing query-able computations
 * @see executions for exposing executable operations
 * @see com.yigitozgumus.transmission.transformer.dataholder.dataHolder for state management
 */
@OptIn(ExperimentalTransmissionApi::class)
open class Transformer(
    identity: Contract.Identity = Contract.identity(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    @Suppress("UNUSED_PARAMETER") capacity: Capacity = Capacity.Default
) {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        reportError(throwable)
    }

    @PublishedApi
    internal val transformerScope = CoroutineScope(dispatcher + SupervisorJob() + exceptionHandler)

    private val _identity: Contract.Identity = identity
    internal val identity: Contract.Identity = _identity

    /**
     * Single FIFO mailbox: signals, effects and executions addressed to this transformer are processed one at a time,
     * in arrival order. Internal producers never suspend on it.
     */
    private val mailbox: Channel<MailboxItem> = Channel(Channel.UNLIMITED)

    /** Parked handlers ready to continue; always served before new mailbox work. */
    private val resumes: Channel<Resume> = Channel(Channel.UNLIMITED)
    private var mailboxStarted = false

    @Volatile
    private var dataSink: ((TransmissionEnvelope<Transmission.Data>) -> Unit)? = null

    @Volatile
    private var effectSink: ((TransmissionEnvelope<Transmission.Effect>) -> Unit)? = null

    internal val dataHolders = mutableListOf<PublishesInitialValue>()

    private val cleared = MutableStateFlow(false)

    private var checkpointProvider: () -> CheckpointTracker? = { null }
    private var queryManagerProvider: () -> QueryManager? = { null }
    private val requestDelegate by lazy {
        TransformerQueryDelegate(
            checkpointTrackerProvider = { checkpointProvider() },
            queryManagerProvider = { queryManagerProvider() },
            parker = parker,
        )
    }

    internal val storage = TransformerStorage()

    private val configuredOnErrorCallbacks = mutableListOf<(Throwable) -> Unit>()
    private val configuredOnClearedCallbacks = mutableListOf<() -> Unit>()

    internal val handlerRegistry by lazy { HandlerRegistry() }
    internal val executionRegistry: ExecutionRegistry by lazy { ExecutionRegistry(this) }
    internal val computationRegistry: ComputationRegistry by lazy {
        ComputationRegistry(this)
    }

    /**
     * Defines how this transformer handles [Transmission.Signal]s and [Transmission.Effect]s.
     * 
     * Override this property to specify the processing logic for different signal and effect types.
     * The handlers DSL provides type-safe methods for registering signal and effect processors.
     * 
     * Example:
     * ```kotlin
     * override val handlers: Handlers = handlers {
     *     onSignal<MySignal> { signal ->
     *         // Process signal and emit data
     *         send(MyData(signal.value))
     *     }
     *     onEffect<MyEffect> { effect ->
     *         // Handle effect from another transformer
     *         publish(AnotherEffect(effect.data))
     *     }
     * }
     * ```
     * 
     * @see com.yigitozgumus.transmission.transformer.handler.handlers
     * @see com.yigitozgumus.transmission.transformer.handler.onSignal
     * @see com.yigitozgumus.transmission.transformer.handler.onEffect
     */
    protected open val handlers: Handlers by lazy { Handlers() }
    
    /**
     * Defines computations that other transformers can query from this transformer.
     * 
     * Computations provide a way for transformers to expose data or calculations that
     * other transformers can request. Results can be cached to improve performance.
     * 
     * Example:
     * ```kotlin
     * override val computations: Computations = computations {
     *     register(userCountContract) {
     *         userRepository.getUserCount()
     *     }
     *     register(userByIdContract) { userId ->
     *         userRepository.findById(userId)
     *     }
     * }
     * ```
     * 
     * @see com.yigitozgumus.transmission.transformer.request.computation.computations
     * @see com.yigitozgumus.transmission.transformer.request.computation.register
     */
    protected open val computations: Computations by lazy { Computations() }
    
    /**
     * Defines executable operations that other transformers can trigger on this transformer.
     * 
     * Executions provide a way for transformers to expose operations that other transformers
     * can invoke remotely, useful for triggering side effects or coordinated actions.
     * 
     * Example:
     * ```kotlin
     * override val executions: Executions = executions {
     *     register(clearCacheContract) {
     *         cache.clear()
     *     }
     *     register(sendNotificationContract) { message ->
     *         notificationService.send(message)
     *     }
     * }
     * ```
     * 
     * @see com.yigitozgumus.transmission.transformer.request.execution.executions  
     * @see com.yigitozgumus.transmission.transformer.request.execution.register
     */
    protected open val executions: Executions by lazy { Executions() }

    var currentEffectProcessing: Job? = null
    var currentSignalProcessing: Job? = null

    val communicationScope: CommunicationScope by lazy {
        CommunicationScopeImpl(
            emitData = ::emitData,
            emitEffect = ::emitEffect,
            queryDelegate = requestDelegate,
            sourceIdentity = _identity,
        )
    }

    internal fun emitData(envelope: TransmissionEnvelope<Transmission.Data>) {
        dataSink?.invoke(envelope.copy(source = envelope.source ?: _identity))
    }

    internal fun emitEffect(envelope: TransmissionEnvelope<Transmission.Effect>) {
        effectSink?.invoke(envelope)
    }

    /**
     * Connects this transformer to a router. Initial data holder values are published before the mailbox starts,
     * so they always precede any update.
     */
    internal fun bind(
        checkpointTracker: CheckpointTracker,
        dataSink: (TransmissionEnvelope<Transmission.Data>) -> Unit,
        effectSink: (TransmissionEnvelope<Transmission.Effect>) -> Unit,
        queryManager: QueryManager,
    ) {
        checkpointProvider = { checkpointTracker }
        queryManagerProvider = { queryManager }
        this.dataSink = dataSink
        this.effectSink = effectSink
        dataHolders.forEach { holder -> holder.publishCurrentValue() }
        startMailbox()
    }

    internal fun enqueueSignal(envelope: TransmissionEnvelope<Transmission.Signal>) {
        mailbox.trySend(
            MailboxItem.Work(MailboxItem.Kind.Signal) {
                if (!deliverToWaiter(envelope.payload)) {
                    handlerRegistry.dispatchSignal(communicationScope, envelope.payload, envelope.transmissionId)
                }
            }
        )
    }

    internal fun enqueueEffect(envelope: TransmissionEnvelope<Transmission.Effect>) {
        mailbox.trySend(
            MailboxItem.Work(MailboxItem.Kind.Effect) {
                if (!deliverToWaiter(envelope.payload)) {
                    handlerRegistry.dispatchEffect(communicationScope, envelope.payload, envelope.transmissionId)
                }
            }
        )
    }

    /** A handler suspended in `awaitSignal`, waiting for the next message of one of [types]. */
    private class MessageWaiter(
        val types: Set<KClass<*>>,
        val cancelOn: KClass<*>?,
        val completion: CompletableDeferred<Transmission.Message?>,
    )

    /** Oldest first. Only touched within this transformer's mailbox turn. */
    private val waiters = ArrayList<MessageWaiter>()

    /**
     * Hands [message] to the oldest handler waiting for its type, instead of the regular handlers.
     * Returns true when a waiter took it. Runs in the mailbox.
     */
    private fun deliverToWaiter(message: Transmission.Message): Boolean {
        if (waiters.isEmpty()) return false
        val iterator = waiters.iterator()
        while (iterator.hasNext()) {
            val waiter = iterator.next()
            if (waiter.completion.isCompleted) {
                iterator.remove() // timed out
                continue
            }
            if (message::class in waiter.types) {
                iterator.remove()
                waiter.completion.complete(if (message::class == waiter.cancelOn) null else message)
                return true
            }
        }
        return false
    }

    /**
     * Suspends the calling handler until the next message of [type] reaches this transformer, giving up the turn
     * meanwhile. Returns null when a [cancelOn] message arrives first or [timeout] elapses.
     */
    @Suppress("UNCHECKED_CAST")
    internal suspend fun <T : Transmission.Message> awaitMessage(
        type: KClass<T>,
        cancelOn: KClass<out Transmission.Message>?,
        timeout: Duration,
    ): T? {
        check(currentCoroutineContext()[MailboxLoop] != null) {
            "awaitSignal can only be called from on<T> handlers and commands, which run in the transformer's mailbox."
        }
        val routable = handlerRegistry.signalTypes() as Set<KClass<*>> + handlerRegistry.effectTypes() as Set<KClass<*>>
        listOfNotNull(type, cancelOn).forEach { awaited ->
            check(awaited in routable) {
                "${awaited.simpleName} is never delivered to this transformer: " +
                    "declare accepts<${awaited.simpleName}>() or an on<${awaited.simpleName}> handler in its builder."
            }
        }
        val completion = CompletableDeferred<Transmission.Message?>()
        val waiter = MessageWaiter(setOfNotNull(type, cancelOn), cancelOn, completion)
        waiters += waiter
        val timer = if (timeout.isFinite()) {
            transformerScope.launch {
                delay(timeout)
                completion.complete(null)
            }
        } else {
            null
        }
        try {
            return parker.park(completion) as T?
        } finally {
            timer?.cancel()
            waiters.remove(waiter)
        }
    }

    internal fun enqueueExecution(block: suspend () -> Unit) {
        mailbox.trySend(MailboxItem.Work(MailboxItem.Kind.Execution, block))
    }

    private fun startMailbox() {
        if (mailboxStarted) return
        mailboxStarted = true
        startMailboxLoop()
    }

    private fun startMailboxLoop() {
        val loop = MailboxLoop()
        transformerScope.launch(loop) { runMailboxLoop(loop) }
    }

    /**
     * Processes the mailbox one item at a time. Handlers run inline in this coroutine: no launch, context switch or
     * turn object per message. A handler that parks hands the loop over to a new coroutine and keeps this one;
     * when it finishes, this coroutine ends.
     */
    private suspend fun runMailboxLoop(loop: MailboxLoop) {
        while (true) {
            val resume = resumes.tryReceive().getOrNull()
            if (resume != null) {
                resume.grant.complete(Unit)
                // Wait until the resumed handler finishes or parks again.
                resume.turn.awaitYield()
                continue
            }
            when (val item = mailbox.receiveCatching().getOrNull() ?: return) {
                MailboxItem.Wake -> Unit
                is MailboxItem.Work -> {
                    val processing = Job()
                    when (item.kind) {
                        MailboxItem.Kind.Signal -> currentSignalProcessing = processing
                        MailboxItem.Kind.Effect, MailboxItem.Kind.Execution -> currentEffectProcessing = processing
                    }
                    loop.currentTurn = null
                    try {
                        runIsolated(item.block)
                    } finally {
                        processing.complete()
                    }
                    val turn = loop.currentTurn
                    if (turn != null && turn.detached) {
                        // Another coroutine runs the loop now and is waiting for this handler to finish.
                        turn.yieldTurn()
                        return
                    }
                }
            }
        }
    }

    /**
     * Gives up this handler's turn until a completion arrives, so the mailbox keeps moving. The resume request is
     * queued synchronously by whoever completes it, so the handler continues right after the message that released
     * it. Outside a mailbox handler it simply awaits.
     */
    private val parker = object : HandlerParker {
        override suspend fun <T> park(completion: CompletableDeferred<T>): T {
            val loop = currentCoroutineContext()[MailboxLoop] ?: return completion.await()
            val turn = loop.currentTurn ?: HandlerTurn().also { loop.currentTurn = it }
            val grant = CompletableDeferred<Unit>()
            val resumeRequest = completion.invokeOnCompletion { cause ->
                if (cause == null && resumes.trySend(Resume(turn, grant)).isSuccess) {
                    mailbox.trySend(MailboxItem.Wake)
                }
            }
            if (turn.detached) {
                turn.yieldTurn()
            } else {
                turn.detached = true
                startMailboxLoop()
            }
            try {
                val value = completion.await()
                grant.await()
                return value
            } finally {
                resumeRequest.dispose()
            }
        }
    }

    /**
     * Runs one queued message so that a failing handler is reported through [onError]
     * instead of terminating the processing loop. Cancellation of the transformer itself is rethrown.
     */
    private suspend fun runIsolated(process: suspend () -> Unit) {
        try {
            process()
        } catch (throwable: Throwable) {
            currentCoroutineContext().ensureActive()
            reportError(throwable)
        }
    }

    internal fun reportError(throwable: Throwable) {
        try {
            onError(throwable)
        } catch (_: Throwable) {
            // onError must never take down the processing loop.
        }
    }

    /**
     * Called when this transformer is being cleared and resources should be released.
     * 
     * Override this method to perform cleanup operations such as:
     * - Closing database connections
     * - Cancelling background operations
     * - Releasing resources
     * - Saving state
     * 
     * This method is called before the transformer's coroutine scope is cancelled,
     * so it's safe to launch final coroutines if needed.
     * 
     * Example:
     * ```kotlin
     * override fun onCleared() {
     *     super.onCleared()
     *     database.close()
     *     preferences.save()
     * }
     * ```
     */
    open fun onCleared() {
        configuredOnClearedCallbacks.forEach { callback ->
            callback()
        }
    }

    internal fun registerConfiguredOnCleared(callback: () -> Unit) {
        configuredOnClearedCallbacks.add(callback)
    }

    /**
     * Clears this transformer by calling [onCleared], cancelling its coroutine scope, and clearing storage.
     * 
     * This method should be called when the transformer is no longer needed to ensure proper resource cleanup.
     * After calling this method, the transformer should not be used anymore.
     * 
     * The cleanup process:
     * 1. Calls [onCleared] for custom cleanup logic
     * 2. Cancels the transformer's coroutine scope
     * 3. Clears internal storage
     * 
     * @see onCleared for custom cleanup logic
     */
    fun clear() {
        // Idempotent: a transformer may be cleared by its router and by the scope that created the router.
        if (!cleared.compareAndSet(expect = false, update = true)) return
        onCleared()
        mailbox.close()
        resumes.close()
        transformerScope.cancel()
        storage.clear()
    }

    /**
     * Called when an uncaught exception occurs within this transformer's coroutine scope.
     * 
     * Override this method to implement custom error handling logic such as:
     * - Logging errors
     * - Reporting crashes
     * - Recovery mechanisms
     * - Notifying other components
     * 
     * By default, this method does nothing (errors are silently ignored).
     * 
     * @param throwable The uncaught exception that occurred
     * 
     * Example:
     * ```kotlin
     * override fun onError(throwable: Throwable) {
     *     super.onError(throwable)
     *     logger.error("Transformer error", throwable)
     *     crashReporter.report(throwable)
     * }
     * ```
     */
    open fun onError(throwable: Throwable) {
        configuredOnErrorCallbacks.forEach { callback ->
            callback(throwable)
        }
    }

    internal fun registerConfiguredOnError(callback: (Throwable) -> Unit) {
        configuredOnErrorCallbacks.add(callback)
    }
}
