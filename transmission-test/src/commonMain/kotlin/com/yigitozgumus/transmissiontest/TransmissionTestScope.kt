package com.yigitozgumus.transmissiontest

import com.yigitozgumus.transmission.Command
import com.yigitozgumus.transmission.CommandWithArgs
import com.yigitozgumus.transmission.Query
import com.yigitozgumus.transmission.QueryWithArgs
import com.yigitozgumus.transmission.StateHandle
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamEffect
import com.yigitozgumus.transmission.transformer
import com.yigitozgumus.transmission.transformer.Transformer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Tests this transformer by sending messages and awaiting what it produces.
 *
 * ```kotlin
 * @Test
 * fun `address then payment places the order`() = checkoutTransformer(gateway, dispatcher).test(dispatcher) {
 *     fake(Cart.summary) { cart }
 *     val clear = fake(Cart.clear)
 *     send(Checkout.Start)
 *     send(SubmitAddress(address))
 *     send(SubmitPayment(card))
 *     assertEquals(Step.Confirmed("TS-1001"), awaitState(Checkout.state).step)
 *     assertEquals(OrderPlaced("TS-1001", 3600), awaitEffect<OrderPlaced>())
 *     assertEquals(1, clear.calls)
 * }
 * ```
 *
 * Create the transformer with the same [dispatcher]: processing then runs on the test scheduler, delays in fakes run
 * in virtual time, and awaiting first lets every pending message be handled.
 *
 * @param timeout How long an await waits for work running on other dispatchers before failing.
 */
fun Transformer.test(
    dispatcher: TestDispatcher = StandardTestDispatcher(),
    timeout: Duration = 5.seconds,
    block: suspend TransmissionTestScope.() -> Unit,
): TestResult = runTest(dispatcher) {
    val scope = TransmissionTestScope(this, this@test, dispatcher, timeout)
    try {
        scope.block()
    } finally {
        scope.close()
    }
}

/** Records the calls a [TransmissionTestScope.fake] command received. */
class FakeCommand internal constructor() {
    var calls: Int = 0
        internal set
}

/** Records the arguments a [TransmissionTestScope.fake] command received, in call order. */
class FakeCommandWithArgs<A : Any> internal constructor() {
    private val recorded = mutableListOf<A>()
    val calls: List<A> get() = recorded.toList()
    internal fun record(args: A) {
        recorded += args
    }
}

/** Sends messages to the transformer under test, fakes what it depends on, and awaits its output. */
class TransmissionTestScope internal constructor(
    private val testScope: TestScope,
    private val subject: Transformer,
    private val dispatcher: TestDispatcher,
    private val timeout: Duration,
) {
    private val fakes = mutableListOf<Transformer>()
    private var router: TransmissionRouter? = null
    private var collectors: Job? = null
    private val data = Channel<Transmission.Data>(Channel.UNLIMITED)
    private val effects = Channel<Transmission.Effect>(Channel.UNLIMITED)

    // Everything observed, for failure messages.
    private val seenData = mutableListOf<Transmission.Data>()
    private val seenEffects = mutableListOf<Transmission.Effect>()

    // region fakes: declare before the first send or await

    /** Answers [query] with [answer], in place of the transformer that serves it. */
    fun <R> fake(query: Query<R>, answer: () -> R) =
        addFake(transformer("fake $query", dispatcher) { answer(query) { answer() } })

    /** Answers [query] with [answer] for each argument. */
    fun <A : Any, R> fake(query: QueryWithArgs<A, R>, answer: (A) -> R) =
        addFake(transformer("fake $query", dispatcher) { answer(query) { args -> answer(args) } })

    /** Publishes [value] as [state], as another transformer would. */
    fun <T : Transmission.Data?> fake(state: StateHandle<T>, value: T) =
        addFake(transformer("fake $state", dispatcher) { state(state, value) })

    /** Accepts [command] and counts its calls. */
    fun fake(command: Command): FakeCommand {
        val recorder = FakeCommand()
        addFake(transformer("fake $command", dispatcher) { handle(command) { recorder.calls++ } })
        return recorder
    }

    /** Accepts [command] and records its arguments. */
    fun <A : Any> fake(command: CommandWithArgs<A>): FakeCommandWithArgs<A> {
        val recorder = FakeCommandWithArgs<A>()
        addFake(transformer("fake $command", dispatcher) { handle(command) { args -> recorder.record(args) } })
        return recorder
    }

    private fun addFake(fake: Transformer) {
        check(router == null) { "Declare fakes before the first send or await." }
        fakes += fake
    }

    // endregion

    /** Sends a signal or an effect to the router, in order with earlier sends. */
    fun send(message: Transmission.Message) {
        val router = start()
        when (message) {
            is Transmission.Signal -> router.process(message)
            is Transmission.Effect -> router.process(message)
        }
    }

    /** Runs every pending message to completion. Handlers waiting in `awaitSignal` count as settled. */
    fun settle() {
        start()
        testScope.advanceUntilIdle()
    }

    /** The current value of [handle] once everything sent so far has been handled. */
    suspend fun <T : Transmission.Data?> awaitState(handle: StateHandle<T>): T {
        settle()
        return start().queryHelper.getData(handle.contract)
    }

    /** The next data of type [T], skipping data of other types. Fails, listing what arrived, if none does. */
    suspend inline fun <reified T : Transmission.Data> awaitData(): T = awaitData(T::class)

    /** The next data of [type], skipping data of other types. */
    suspend fun <T : Transmission.Data> awaitData(type: KClass<T>): T = awaitNext(data, type, "data", seenData)

    /** The next effect of type [T], skipping effects of other types. Fails, listing what arrived, if none does. */
    suspend inline fun <reified T : Transmission.Effect> awaitEffect(): T = awaitEffect(T::class)

    /** The next effect of [type], skipping effects of other types. */
    suspend fun <T : Transmission.Effect> awaitEffect(type: KClass<T>): T = awaitNext(effects, type, "effect", seenEffects)

    /** Fails if any effect not yet awaited was published. */
    fun expectNoEffects() {
        settle()
        val remaining = generateSequence { effects.tryReceive().getOrNull() }.toList()
        if (remaining.isNotEmpty()) throw AssertionError("Expected no more effects, but got: $remaining")
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> awaitNext(channel: Channel<out Any>, type: KClass<T>, kind: String, seen: List<Any>): T {
        settle()
        while (true) {
            // Work on the test scheduler has run; wait in real time only for work on other dispatchers.
            val next = channel.tryReceive().getOrNull()
                ?: withContext(Dispatchers.Default) { withTimeoutOrNull(timeout) { channel.receive() } }
                ?: throw AssertionError(
                    "No ${type.simpleName} $kind arrived after the ones already awaited. " +
                        "All ${kind}s seen in this test, in order: ${seen.toList()}"
                )
            if (type.isInstance(next)) return next as T
        }
    }

    private fun start(): TransmissionRouter = router ?: TransmissionRouter {
        addDispatcher(dispatcher)
        addTransformerSet(setOf(subject) + fakes)
    }.also { created ->
        router = created
        collectors = testScope.launch(start = CoroutineStart.UNDISPATCHED) {
            launch(start = CoroutineStart.UNDISPATCHED) {
                created.streamData().collect { seenData += it; data.send(it) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                created.streamEffect().collect { seenEffects += it; effects.send(it) }
            }
        }
    }

    internal fun close() {
        collectors?.cancel()
        router?.clear()
    }
}
