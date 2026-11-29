@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
@file:OptIn(ExperimentalTransmissionApi::class)

package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.GlobalTransmissionRouter
import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouterBuilderScope
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.ContractNotFoundException
import com.yigitozgumus.transmission.transformer.transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.yield
import com.yigitozgumus.transmission.router.streamData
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
    private data class Bump(val i: Int) : Transmission.Effect
    private data class Value(val v: Int) : Transmission.Data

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

    // ---- P8: one mailbox per transformer ----

    @Test
    fun `signal and effect handlers of one transformer never run concurrently`() = runBlocking {
        repeat(10) {
            var counter = 0
            val done = AtomicInteger()
            val sut = router(
                transformer {
                    onSignal<Numbered> { repeat(200) { counter++ }; done.incrementAndGet() }
                    onEffect<Bump> { repeat(200) { counter++ }; done.incrementAndGet() }
                }
            )
            sut.ready()

            repeat(500) { sut.send(Numbered(it)); sut.send(Bump(it)) }
            awaitCount(done, 1000, timeoutMs = 10_000)

            assertEquals(1000 * 200, counter)
            sut.clear()
        }
    }

    @Test
    fun `executions run serialized with the owner's handlers and in call order`() = runBlocking {
        repeat(10) {
            var counter = 0
            val order = Collections.synchronizedList(mutableListOf<Int>())
            val execution = Contract.executionWithArgs<Int>()
            val done = AtomicInteger()
            val owner = transformer {
                onSignal<Numbered> { repeat(200) { counter++ }; done.incrementAndGet() }
                execution(execution) { i -> repeat(200) { counter++ }; order += i; done.incrementAndGet() }
            }
            val caller = transformer { onSignal<Start> { repeat(500) { execute(execution, it) } } }
            val sut = router(owner, caller)
            sut.ready()

            sut.send(Start)
            repeat(500) { sut.send(Numbered(it)) }
            awaitCount(done, 1000, timeoutMs = 10_000)

            assertEquals(1000 * 200, counter)
            assertEquals((0 until 500).toList(), order.toList())
            sut.clear()
        }
    }

    @Test
    fun `publishing many effects to itself does not deadlock`() = runBlocking {
        val received = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Start> { repeat(5_000) { publish(Ping) } }
                onEffect<Ping> { received.incrementAndGet() }
            }
        )
        sut.ready()

        sut.send(Start)
        awaitCount(received, 5_000)

        assertEquals(5_000, received.get())
    }

    @Test
    fun `transformer keeps processing when nobody collects its data`() = runBlocking {
        val handled = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Start> { repeat(5_000) { send(Value(it)) } }
                onSignal<Numbered> { handled.incrementAndGet() }
            }
        )
        sut.ready()

        sut.send(Start)
        sut.send(Numbered(0))
        awaitCount(handled, 1)

        assertEquals(1, handled.get())
    }

    @Test
    fun `initial data holder value is always published before its first update`() = runBlocking {
        repeat(100) {
            val sut = router(
                transformer {
                    val holder = dataHolder(Value(0))
                    onSignal<Numbered> { signal -> holder.update { Value(signal.i) } }
                }
            )
            val received = async { sut.streamData<Value>().take(2).toList() }
            yield()
            sut.ready()

            sut.send(Numbered(1))

            assertEquals(listOf(Value(0), Value(1)), withTimeout(3_000) { received.await() })
            sut.clear()
        }
    }

    @Test
    fun `a handler waiting on a checkpoint can be released by its own transformer`() = runBlocking {
        val checkpoint = Contract.checkpoint()
        val resumed = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Start> { pauseOn(checkpoint); resumed.incrementAndGet() }
                onSignal<Numbered> { validate(checkpoint) }
            }
        )
        sut.ready()

        sut.send(Start)
        sut.send(Numbered(0))
        awaitCount(resumed, 1)

        assertEquals(1, resumed.get())
    }

    @Test
    fun `a handler can wait on checkpoints more than once`() = runBlocking {
        val first = Contract.checkpoint()
        val second = Contract.checkpoint()
        val steps = Collections.synchronizedList(mutableListOf<String>())
        val done = AtomicInteger()
        val sut = router(
            transformer {
                onSignal<Start> {
                    steps += "start"; pauseOn(first)
                    steps += "after-first"; pauseOn(second)
                    steps += "after-second"; done.incrementAndGet()
                }
                onSignal<Numbered> { signal ->
                    steps += "validate-${signal.i}"
                    validate(if (signal.i == 1) first else second)
                }
            }
        )
        sut.ready()

        sut.send(Start)
        sut.send(Numbered(1))
        sut.send(Numbered(2))
        awaitCount(done, 1)

        assertEquals(listOf("start", "validate-1", "after-first", "validate-2", "after-second"), steps.toList())
    }

    @Test
    fun `a resumed handler stays exclusive with other handlers`() = runBlocking {
        repeat(10) {
            val checkpoint = Contract.checkpoint()
            var counter = 0
            val done = AtomicInteger()
            val sut = router(
                transformer {
                    onSignal<Start> {
                        pauseOn(checkpoint)
                        repeat(10_000) { counter++ }
                        done.incrementAndGet()
                    }
                    onSignal<Numbered> { repeat(200) { counter++ }; done.incrementAndGet() }
                },
                transformer { onEffect<Ping> { validate(checkpoint) } },
            )
            sut.ready()

            sut.send(Start)
            delay(50) // a validation that arrives before anyone waits is dropped by design
            sut.send(Ping)
            repeat(300) { sut.send(Numbered(it)) }
            awaitCount(done, 301, timeoutMs = 10_000)

            assertEquals(10_000 + 300 * 200, counter)
            sut.clear()
        }
    }

    // ---- P9: direct query engine ----

    @Test
    fun `a computation can query another transformer's computation`() = runBlocking {
        val base = Contract.computation<Int>()
        val doubled = Contract.computation<Int>()
        val result = CompletableDeferred<Int>()
        val sut = router(
            transformer { computation(base) { 21 } },
            transformer { computation(doubled) { compute(base) * 2 } },
            transformer { onSignal<Start> { result.complete(compute(doubled)) } },
        )
        sut.ready()

        sut.process(Start)

        assertEquals(42, withTimeout(3_000) { result.await() })
    }

    @Test
    fun `a handler can query its own transformer's computation and data`() = runBlocking {
        val computation = Contract.computation<Int>()
        val holderContract = Contract.dataHolder<Value>()
        val result = CompletableDeferred<Pair<Int, Value>>()
        val sut = router(
            transformer {
                dataHolder(Value(7), holderContract)
                computation(computation) { 5 }
                onSignal<Start> { result.complete(compute(computation) to getData(holderContract)) }
            }
        )
        sut.ready()

        sut.process(Start)

        assertEquals(5 to Value(7), withTimeout(3_000) { result.await() })
    }

    @Test
    fun `contracts registered after initialization are still resolved`() = runBlocking {
        val lateComputation = Contract.computationWithArgs<Int, Int>()
        val owner = transformer { onSignal<Numbered> { } }
        val sut = router(owner)
        sut.ready()

        owner.configure { computation(lateComputation) { it + 1 } }

        assertEquals(42, withTimeout(3_000) { sut.queryHelper.compute(lateComputation, 41) })
    }

    @Test
    fun `cached computations run once until invalidated`() = runBlocking {
        val calls = AtomicInteger()
        val cached = Contract.computation<Int>(useCache = true)
        val sut = router(transformer { computation(cached) { calls.incrementAndGet() } })
        sut.ready()

        repeat(100) { sut.queryHelper.compute(cached) }
        val afterInvalidate = sut.queryHelper.compute(cached, invalidate = true)

        assertEquals(2, calls.get())
        assertEquals(2, afterInvalidate)
    }

    @Test
    fun `concurrent queries from many transformers all resolve`() = runBlocking {
        val square = Contract.computationWithArgs<Int, Int>()
        val total = AtomicInteger()
        val done = AtomicInteger()
        val askers = (0 until 20).map {
            transformer {
                onSignal<Start> {
                    repeat(500) { i -> total.addAndGet(compute(square, i % 10)) }
                    done.incrementAndGet()
                }
            }
        }
        val sut = router(transformer { computation(square) { it * it } }, *askers.toTypedArray())
        sut.ready()

        sut.process(Start)
        awaitCount(done, 20, timeoutMs = 10_000)

        assertEquals(20 * 50 * (0 until 10).sumOf { it * it }, total.get())
    }
}
