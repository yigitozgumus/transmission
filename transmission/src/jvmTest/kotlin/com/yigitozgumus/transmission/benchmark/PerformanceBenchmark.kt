package com.yigitozgumus.transmission.benchmark

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureNanoTime
import kotlin.test.Test

/**
 * Throughput and latency benchmarks on the real [kotlinx.coroutines.Dispatchers.Default].
 *
 * Excluded from normal test runs. Run with `./gradlew :transmission:jvmTest -Pbenchmark`;
 * results are printed as `BENCH|<scenario>|<value>` lines in the test output.
 */
class PerformanceBenchmark {

    private data class Hit(val i: Int) : Transmission.Signal
    private data class Idle(val i: Int) : Transmission.Signal
    private data class Bump(val i: Int) : Transmission.Effect
    private object Start : Transmission.Signal

    private fun report(scenario: String, value: String) = println("BENCH|$scenario|$value")

    private fun router(transformers: List<Transformer>): TransmissionRouter = TransmissionRouter {
        addTransformerSet(transformers.toSet())
        setCapacity(Capacity.Custom(256))
    }

    private suspend fun TransmissionRouter.ready() = withTimeout(5_000) { isInitialized.first { it } }

    @Test
    fun signalThroughput() = runBlocking {
        for (count in listOf(1, 10, 100)) {
            val handled = AtomicInteger()
            val transformers = List(count) { index ->
                if (index == 0) transformer { onSignal<Hit> { handled.incrementAndGet() } }
                else transformer { onSignal<Idle> { } }
            }
            val sut = router(transformers)
            sut.ready()
            repeat(5_000) { sut.send(Hit(it)) }
            withTimeout(10_000) { while (handled.get() < 5_000) yield() }
            handled.set(0)

            val total = 200_000
            val nanos = measureNanoTime {
                repeat(total) { sut.send(Hit(it)) }
                withTimeout(30_000) { while (handled.get() < total) yield() }
            }
            report("signal throughput, $count transformers (1 interested)", "%.0f k msg/s".format(total * 1e6 / nanos))
            sut.clear()
        }
    }

    @Test
    fun effectThroughput() = runBlocking {
        val total = 200_000
        val handled = AtomicInteger()
        val sut = router(
            listOf(
                transformer { onSignal<Start> { repeat(total) { publish(Bump(it)) } } },
                transformer { onEffect<Bump> { handled.incrementAndGet() } },
            )
        )
        sut.ready()
        val nanos = measureNanoTime {
            sut.send(Start)
            withTimeout(60_000) { while (handled.get() < total) yield() }
        }
        report("effect publish to handle", "%.0f k effects/s".format(total * 1e6 / nanos))
        sut.clear()
    }

    @Test
    fun queryLatency() = runBlocking {
        for (bystanders in listOf(0, 100)) {
            val contract = Contract.computationWithArgs<Int, Int>()
            val queries = 200_000
            val elapsed = CompletableDeferred<Long>()
            val transformers = listOf(
                transformer { computation(contract) { it * 2 } },
                transformer {
                    onSignal<Start> {
                        repeat(10_000) { compute(contract, it) }
                        elapsed.complete(measureNanoTime { repeat(queries) { compute(contract, it) } })
                    }
                },
            ) + List(bystanders) { transformer { onSignal<Idle> { } } }
            val sut = router(transformers)
            sut.ready()
            sut.send(Start)
            val nanos = withTimeout(60_000) { elapsed.await() }
            report("compute() round trip, ${transformers.size} transformers", "%.3f us/query".format(nanos / 1e3 / queries))
            sut.clear()
        }
    }
}
