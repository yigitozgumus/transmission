package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamDataAsState
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.ContractNotFoundException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuilderApiTest {

    data class Count(val value: Int) : Transmission.Data
    data class Note(val text: String) : Transmission.Data
    data class Add(val amount: Int) : Transmission.Signal
    data class Bonus(val amount: Int) : Transmission.Effect
    data object Ping : Transmission.Effect
    data object Start : Transmission.Signal

    object Counter : Contracts() {
        val count by state<Count>()
        val total by query<Int>()
        val doubled by queryWith<Int, Int>()
        val reset by command()
        val addMany by commandWith<Int>()
    }

    object Missing : Contracts() {
        val nothing by query<Int>()
    }

    private val routers = mutableListOf<TransmissionRouter>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() {
        routers.forEach { it.clear() }
        scope.cancel()
    }

    private fun router(vararg transformers: Transformer) =
        TransmissionRouter { addTransformerSet(transformers.toSet()) }.also { routers += it }

    private suspend fun TransmissionRouter.ready() = withTimeout(5_000) { isInitialized.first { it } }

    private fun counter() = transformer(Counter) {
        val count = state(Counter.count, Count(0))
        on<Add> { signal -> count.update { Count(it.value + signal.amount) } }
        on<Bonus> { effect -> count.update { Count(it.value + effect.amount) } }
        answer(Counter.total) { count.value.value }
        answer(Counter.doubled) { n -> n * 2 }
        handle(Counter.reset) { count.value = Count(0) }
        handle(Counter.addMany) { n -> repeat(n) { count.update { Count(it.value + 1) } } }
    }

    @Test
    fun `handles are named after their object and property`() {
        assertEquals("Counter.count", Counter.count.toString())
        assertEquals("Counter.doubled", Counter.doubled.toString())
        assertEquals("Counter", Counter.name)
    }

    @Test
    fun `a missing query names the handle in the error`() = runBlocking {
        val failure = CompletableDeferred<Throwable?>()
        val sut = router(transformer("asker") {
            on<Start> { failure.complete(runCatching { Missing.nothing() }.exceptionOrNull()) }
        })
        sut.ready()
        sut.process(Start)

        val thrown = withTimeout(3_000) { failure.await() }
        assertTrue(thrown is ContractNotFoundException && "Missing.nothing" in thrown.message!!, "was $thrown")
    }

    @Test
    fun `state starts from its initial value and publishes every change`() = runBlocking {
        val sut = router(counter())
        val state = sut.streamDataAsState(Counter.count.contract, scope, Count(-1), SharingStarted.Eagerly)
        assertEquals(Count(0), withTimeout(5_000) { state.first { it.value >= 0 } })

        sut.process(Add(2))
        sut.process(Add(3))

        assertEquals(Count(5), withTimeout(5_000) { state.first { it.value == 5 } })
    }

    @Test
    fun `on handles both signals and effects`() = runBlocking {
        val sut = router(counter())
        sut.ready()

        sut.process(Add(1))
        sut.process(Bonus(10))

        assertEquals(Count(11), withTimeout(5_000) { sut.streamDataAsState(Counter.count.contract, scope, Count(-1)).first { it.value == 11 } })
    }

    @Test
    fun `several handlers for one type all run in registration order`() = runBlocking {
        val calls = Collections.synchronizedList(mutableListOf<String>())
        val done = AtomicInteger()
        val sut = router(transformer("multi") {
            on<Start> { calls += "first" }
            on<Start> { calls += "second"; done.incrementAndGet() }
        })
        sut.ready()
        sut.process(Start)
        withTimeoutOrNull(3_000) { while (done.get() < 1) delay(2) }

        assertEquals(listOf("first", "second"), calls.toList())
    }

    @Test
    fun `queries, state reads and commands work across transformers`() = runBlocking {
        val results = CompletableDeferred<List<Int>>()
        val reader = transformer("reader") {
            on<Start> {
                Counter.addMany(4)
                // addMany runs in the counter's mailbox; the next query sees it once it has run.
                withTimeout(3_000) { while (Counter.total() != 4) delay(2) }
                results.complete(listOf(Counter.total(), Counter.doubled(21), Counter.count().value))
            }
        }
        val sut = router(counter(), reader)
        sut.ready()
        sut.process(Start)

        assertEquals(listOf(4, 42, 4), withTimeout(5_000) { results.await() })
    }

    @Test
    fun `publish to a Contracts object reaches only its transformer`() = runBlocking {
        val owner = AtomicInteger()
        val bystander = AtomicInteger()
        val sut = router(
            transformer(Counter) { on<Ping> { owner.incrementAndGet() } },
            transformer("bystander") { on<Ping> { bystander.incrementAndGet() } },
            transformer("sender") { on<Start> { publish(Ping, to = Counter) } },
        )
        sut.ready()
        sut.process(Start)
        withTimeoutOrNull(3_000) { while (owner.get() < 1) delay(2) }
        delay(100)

        assertEquals(1, owner.get())
        assertEquals(0, bystander.get())
    }

    @Test
    fun `emit sends data to observers`() = runBlocking {
        val received = CompletableDeferred<Note>()
        val sut = router(transformer("writer") { on<Start> { emit(Note("hello")) } })
        val collector = scope.launchCollect(sut) { if (it is Note) received.complete(it) }
        sut.ready()
        sut.process(Start)

        assertEquals(Note("hello"), withTimeout(3_000) { received.await() })
        collector.cancel()
    }

    @Test
    fun `a throwing handler is reported to onError and processing continues`() = runBlocking {
        val errors = AtomicInteger()
        val handled = AtomicInteger()
        val sut = router(transformer("fragile") {
            on<Add> { signal -> if (signal.amount < 0) error("negative") else handled.incrementAndGet() }
            onError { errors.incrementAndGet() }
        })
        sut.ready()
        sut.process(Add(-1))
        sut.process(Add(1))
        withTimeoutOrNull(3_000) { while (handled.get() < 1) delay(2) }

        assertEquals(1, errors.get())
        assertEquals(1, handled.get())
    }

    private fun CoroutineScope.launchCollect(router: TransmissionRouter, onData: (Transmission.Data) -> Unit) =
        launch(start = CoroutineStart.UNDISPATCHED) {
            router.streamData().collect(onData)
        }
}
