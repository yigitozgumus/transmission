@file:OptIn(ExperimentalTransmissionApi::class)

package com.trendyol.transmission

import com.trendyol.transmission.router.Capacity
import com.trendyol.transmission.router.GlobalTransmissionRouter
import com.trendyol.transmission.router.TransmissionRouter
import com.trendyol.transmission.router.builder.TransmissionRouter
import com.trendyol.transmission.router.builder.TransmissionRouterBuilderScope
import com.trendyol.transmission.transformer.Transformer
import com.trendyol.transmission.transformer.configure
import com.trendyol.transmission.transformer.request.Contract
import com.trendyol.transmission.transformer.request.ContractNotFoundException
import com.trendyol.transmission.transformer.transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Concurrency regression tests that run on the real multi-threaded [kotlinx.coroutines.Dispatchers.Default].
 * Timing-dependent scenarios repeat several times, because a single passing run proves little.
 */
class ConcurrencyRegressionTest {

    private data class Numbered(val i: Int) : Transmission.Signal
    private data class Other(val i: Int) : Transmission.Signal
    private object Start : Transmission.Signal
    private object Ping : Transmission.Effect

    private val routers = mutableListOf<TransmissionRouter>()

    @AfterTest
    fun tearDown() {
        routers.forEach { it.clear() }
        GlobalTransmissionRouter.clear()
    }

    private fun router(
        vararg transformers: Transformer,
        identity: Contract.Identity = Contract.identity(),
        block: TransmissionRouterBuilderScope.() -> Unit = {},
    ): TransmissionRouter = TransmissionRouter(identity) {
        addTransformerSet(transformers.toSet())
        block()
    }.also { routers += it }

    private suspend fun TransmissionRouter.ready() = withTimeout(5_000) { isInitialized.first { it } }

    private suspend fun awaitCount(counter: AtomicInteger, expected: Int, timeoutMs: Long = 5_000) {
        withTimeoutOrNull(timeoutMs) { while (counter.get() < expected) delay(2) }
    }

    @Test
    fun `process keeps caller order`() = runBlocking {
        repeat(20) {
            val seen = Collections.synchronizedList(mutableListOf<Int>())
            val counter = AtomicInteger()
            val sut = router(transformer { onSignal<Numbered> { seen += it.i; counter.incrementAndGet() } })
            sut.ready()

            repeat(500) { sut.process(Numbered(it)) }
            awaitCount(counter, 500)

            assertEquals((0 until 500).toList(), seen.toList())
            sut.clear()
        }
    }

    @Test
    fun `signals processed before initialization are delivered`() = runBlocking {
        repeat(50) {
            val counter = AtomicInteger()
            val sut = router(transformer { onSignal<Numbered> { counter.incrementAndGet() } })

            sut.process(Numbered(0))
            awaitCount(counter, 1, timeoutMs = 2_000)

            assertEquals(1, counter.get())
            sut.clear()
        }
    }

    @Test
    fun `transformer keeps processing after a handler throws`() = runBlocking {
        val handled = AtomicInteger()
        val errors = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Numbered> { if (it.i == 0) error("boom") else handled.incrementAndGet() }
                onError { errors.incrementAndGet() }
            }
        )
        sut.ready()

        sut.process(Numbered(0))
        sut.process(Numbered(1))
        sut.process(Numbered(2))
        awaitCount(handled, 2)

        assertEquals(2, handled.get())
        assertEquals(1, errors.get())
    }

    @Test
    fun `routers do not exchange effects unless both opt in`() = runBlocking {
        val leaked = AtomicInteger()
        val sender = router(transformer { onSignal<Start> { publish(Ping) } })
        val receiver = router(transformer { onEffect<Ping> { leaked.incrementAndGet() } })
        sender.ready(); receiver.ready()

        sender.process(Start)
        delay(300)

        assertEquals(0, leaked.get())
    }

    @Test
    fun `transformer can query a computation owned by another global router`() = runBlocking {
        val contract = Contract.computation<Int>()
        val result = CompletableDeferred<Int?>()
        val owner = router(transformer { computation(contract) { 42 } }) { registerToGlobalRouter() }
        val asker = router(
            transformer { onSignal<Start> { result.complete(withTimeoutOrNull(2_000) { compute(contract) }) } }
        ) { registerToGlobalRouter() }
        owner.ready(); asker.ready()

        asker.process(Start)

        assertEquals(42, withTimeout(3_000) { result.await() })
    }

    @Test
    fun `tryProcess delivers to every interested transformer or none`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fast = AtomicInteger()
        val slow = AtomicInteger()
        val sut = router(
            transformer { onSignal<Numbered> { fast.incrementAndGet() } },
            transformer { onSignal<Numbered> { gate.await(); slow.incrementAndGet() } },
        ) { setCapacity(Capacity.Custom(1)) }
        sut.ready()

        val accepted = (0 until 20).count { sut.tryProcess(Numbered(it)) }
        gate.complete(Unit)
        awaitCount(slow, accepted)
        awaitCount(fast, accepted)

        assertEquals(accepted, fast.get())
        assertEquals(accepted, slow.get())
    }

    @Test
    fun `every waiter on the same checkpoint is released by one validation each`() = runBlocking {
        val checkpoint = Contract.checkpoint()
        val resumed = AtomicInteger()
        val sut = router(
            transformer { onSignal<Start> { pauseOn(checkpoint); resumed.incrementAndGet() } },
            transformer { onSignal<Start> { pauseOn(checkpoint); resumed.incrementAndGet() } },
            transformer { onSignal<Numbered> { validate(checkpoint) } },
        )
        sut.ready()

        sut.process(Start)
        delay(100)
        sut.process(Numbered(0))
        awaitCount(resumed, 1)
        assertEquals(1, resumed.get())

        sut.process(Numbered(1))
        awaitCount(resumed, 2)
        assertEquals(2, resumed.get())
    }

    @Test
    fun `querying a missing computation throws ContractNotFoundException`() = runBlocking {
        val contract = Contract.computation<Int>(debugName = "missing")
        val failure = CompletableDeferred<Throwable?>()
        val sut = router(
            transformer {
                onSignal<Start> { failure.complete(runCatching { compute(contract) }.exceptionOrNull()) }
            }
        )
        sut.ready()

        sut.process(Start)

        val thrown = withTimeout(3_000) { failure.await() }
        assertTrue(thrown is ContractNotFoundException, "was $thrown")
    }

    @Test
    fun `a throwing computation fails the caller with the same exception`() = runBlocking {
        val contract = Contract.computation<Int>()
        val failure = CompletableDeferred<Throwable?>()
        val sut = router(
            transformer { computation(contract) { throw IllegalArgumentException("bad input") } },
            transformer { onSignal<Start> { failure.complete(runCatching { compute(contract) }.exceptionOrNull()) } },
        )
        sut.ready()

        sut.process(Start)

        val thrown = withTimeout(3_000) { failure.await() }
        assertTrue(thrown is IllegalArgumentException && thrown.message == "bad input", "was $thrown")
    }

    @Test
    fun `configure stacks handlers registered for the same signal`() = runBlocking {
        val first = AtomicInteger()
        val second = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Numbered> { first.incrementAndGet() }
                onSignal<Numbered> { second.incrementAndGet() }
            }
        )
        sut.ready()

        sut.process(Numbered(0))
        awaitCount(second, 1)

        assertEquals(1, first.get())
        assertEquals(1, second.get())
    }

    @Test
    fun `changing handlers after the router is initialized fails fast`() = runBlocking {
        val target = transformer { onSignal<Numbered> { } }
        router(target).ready()

        assertFailsWith<IllegalStateException> {
            target.configure { onSignal<Other> { } }
        }
        Unit
    }
}
