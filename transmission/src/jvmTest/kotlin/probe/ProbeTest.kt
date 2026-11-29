@file:OptIn(com.trendyol.transmission.ExperimentalTransmissionApi::class)

package probe

import com.trendyol.transmission.Transmission
import com.trendyol.transmission.router.Capacity
import com.trendyol.transmission.router.TransmissionRouter
import com.trendyol.transmission.router.builder.TransmissionRouter
import com.trendyol.transmission.router.builder.TransmissionRouterBuilderScope
import com.trendyol.transmission.router.streamData
import com.trendyol.transmission.transformer.Transformer
import com.trendyol.transmission.transformer.request.Contract
import com.trendyol.transmission.transformer.transformer
import com.trendyol.transmission.transformer.configure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureNanoTime
import kotlin.test.Test

data class Sig(val i: Int) : Transmission.Signal
data class Sig2(val i: Int) : Transmission.Signal
data class Eff(val i: Int) : Transmission.Effect
object Start : Transmission.Signal
object Ping : Transmission.Effect
data class D(val v: Int) : Transmission.Data

fun report(name: String, ok: Boolean, detail: String) =
    println("PROBE|$name|${if (ok) "OK" else "GAP"}|$detail")

suspend fun TransmissionRouter.ready() = withTimeout(5000) { isInitialized.first { it } }

fun router(vararg t: Transformer, block: TransmissionRouterBuilderScope.() -> Unit = {}) =
    TransmissionRouter {
        addTransformerSet(t.toSet())
        registerToGlobalRouter(false)
        block()
    }

class ProbeTest {

    @Test
    fun p01_processOrdering() = runBlocking {
        var badRuns = 0
        repeat(20) {
            val seen = Collections.synchronizedList(mutableListOf<Int>())
            val t = transformer { onSignal<Sig> { seen.add(it.i) } }
            val r = router(t); r.ready()
            repeat(500) { r.process(Sig(it)) }
            withTimeoutOrNull(5000) { while (seen.size < 500) delay(5) }
            if (seen.toList() != (0 until 500).toList()) badRuns++
            r.clear()
        }
        report("process() preserves caller order", badRuns == 0, "$badRuns/20 runs reordered")
    }

    @Test
    fun p02_signalBeforeInit() = runBlocking {
        var lost = 0
        repeat(50) {
            val got = AtomicInteger()
            val t = transformer { onSignal<Sig> { got.incrementAndGet() } }
            val r = router(t)
            r.process(Sig(0)) // immediately after construction
            delay(50)
            if (got.get() == 0) lost++
            r.clear()
        }
        report("signal sent before init is delivered", lost == 0, "$lost/50 dropped")
    }

    @Test
    fun p03_handlerThrows() = runBlocking {
        val got = AtomicInteger()
        val errors = AtomicInteger()
        val t = transformer {
            onSignal<Sig> { if (it.i == 0) error("boom") else got.incrementAndGet() }
            onError { errors.incrementAndGet() }
        }
        val r = router(t); r.ready()
        r.process(Sig(0)); delay(50)
        r.process(Sig(1)); r.process(Sig(2)); delay(200)
        report("transformer survives handler exception", got.get() == 2, "after throw: handled=${got.get()}/2, onError=${errors.get()}")
        r.clear()
    }

    @Test
    fun p04_signalEffectRace() = runBlocking {
        var lostTotal = 0
        repeat(10) {
            var counter = 0 // plain var: framework promises single-writer per transformer
            val done = AtomicInteger()
            val t = transformer {
                onSignal<Sig> { repeat(200) { counter++ }; done.incrementAndGet() }
                onEffect<Eff> { repeat(200) { counter++ }; done.incrementAndGet() }
            }
            val r = router(t); r.ready()
            repeat(500) { r.send(Sig(it)); r.send(Eff(it)) }
            withTimeoutOrNull(10000) { while (done.get() < 1000) delay(5) }
            lostTotal += 1000 * 200 - counter
            r.clear()
        }
        report("signal+effect handlers are mutually serialized", lostTotal == 0, "lost $lostTotal increments over 10 runs")
    }

    @Test
    fun p05_executionVsHandlerRace() = runBlocking {
        var lostTotal = 0
        repeat(10) {
            var counter = 0
            val exec = Contract.execution()
            val done = AtomicInteger()
            val owner = transformer {
                onSignal<Sig> { repeat(200) { counter++ }; done.incrementAndGet() }
                execution(exec) { repeat(200) { counter++ }; done.incrementAndGet() }
            }
            val caller = transformer { onSignal<Sig2> { execute(exec) } }
            val r = router(owner, caller); r.ready()
            repeat(500) { r.send(Sig(it)); r.send(Sig2(it)) }
            withTimeoutOrNull(10000) { while (done.get() < 1000) delay(5) }
            lostTotal += 1000 * 200 - counter
            r.clear()
        }
        report("executions serialized with owner's handlers", lostTotal == 0, "lost $lostTotal increments")
    }

    @Test
    fun p06_executionOrder() = runBlocking {
        var bad = 0
        repeat(20) {
            val seen = Collections.synchronizedList(mutableListOf<Int>())
            val exec = Contract.executionWithArgs<Int>()
            val owner = transformer { execution(exec) { a -> seen.add(a) } }
            val caller = transformer { onSignal<Start> { repeat(200) { execute(exec, it) } } }
            val r = router(owner, caller); r.ready()
            r.send(Start)
            withTimeoutOrNull(5000) { while (seen.size < 200) delay(5) }
            if (seen.toList() != (0 until 200).toList()) bad++
            r.clear()
        }
        report("execute() calls run in call order", bad == 0, "$bad/20 runs reordered")
    }

    @Test
    fun p07_dataHolderFinalValue() = runBlocking {
        var stale = 0
        repeat(100) {
            val t = transformer {
                val h = dataHolder(D(0))
                onSignal<Sig> { h.update { D(it.v + 1) } }
            }
            val r = router(t)
            val last = async { r.streamData<D>().take(2).toList() }
            yield()
            r.ready(); r.send(Sig(0))
            val l = withTimeoutOrNull(2000) { last.await() }
            if (l == null || l.last() != D(1)) stale++
            r.clear()
        }
        report("initial holder value never published after an update", stale == 0, "$stale/100 runs stale/out-of-order")
    }

    @Test
    fun p08_effectCycleDeadlock() = runBlocking {
        val got = AtomicInteger()
        val t = transformer {
            onSignal<Start> { publish(Eff(0)) }
            onEffect<Eff> { repeat(1000) { publish(Ping) } }
            onEffect<Ping> { got.incrementAndGet() }
        }
        val r = router(t); r.ready(); r.send(Start)
        withTimeoutOrNull(5000) { while (got.get() < 1000) delay(10) }
        report("effect fan-out to self does not deadlock", got.get() == 1000, "delivered ${got.get()}/1000 within 5s")
        r.clear()
    }

    @Test
    fun p09_noCollectorBackpressure() = runBlocking {
        val second = AtomicInteger()
        val t = transformer {
            onSignal<Start> { repeat(1000) { send(D(it)) } }
            onSignal<Sig> { second.incrementAndGet() }
        }
        val r = router(t); r.ready()
        r.send(Start); r.send(Sig(1))
        delay(2000)
        report("transformer keeps working with no data collector", second.get() == 1, "next signal handled=${second.get()}")
        r.clear()
    }

    @Test
    fun p10_globalEffectLeak() = runBlocking {
        val leaked = AtomicInteger()
        val a = transformer { onSignal<Start> { publish(Ping) } }
        val b = transformer { onEffect<Ping> { leaked.incrementAndGet() } }
        val ra = TransmissionRouter { addTransformerSet(setOf(a)) }
        val rb = TransmissionRouter { addTransformerSet(setOf(b)) }
        ra.ready(); rb.ready(); ra.send(Start); delay(300)
        report("routers isolated by default", leaked.get() == 0, "effect from router A handled by unrelated router B: ${leaked.get()}")
        ra.clear(); rb.clear()
    }

    @Test
    fun p11_crossRouterQueryFromTransformer() = runBlocking {
        val c = Contract.computation<Int>()
        val owner = transformer { computation(c) { 42 } }
        var result: Int? = -1
        val asker = transformer { onSignal<Start> { result = withTimeoutOrNull(2000) { compute(c) } } }
        val ra = TransmissionRouter { addTransformerSet(setOf(owner)); registerToGlobalRouter() }
        val rb = TransmissionRouter { addTransformerSet(setOf(asker)); registerToGlobalRouter() }
        ra.ready(); rb.ready(); rb.send(Start); delay(2500)
        report("transformer can query computation in another global router", result == 42, "result=$result (null = timed out)")
        ra.clear(); rb.clear()
    }

    @Test
    fun p12_tryProcessPartial() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val a = AtomicInteger(); val b = AtomicInteger()
        val ta = transformer { onSignal<Sig> { a.incrementAndGet() } }
        val tb = transformer { onSignal<Sig> { gate.await(); b.incrementAndGet() } }
        val r = router(ta, tb) { setCapacity(Capacity.Custom(1)) }; r.ready()
        var sent = 0; var falses = 0
        repeat(20) { if (r.tryProcess(Sig(it))) sent++ else falses++ }
        delay(100); gate.complete(Unit); delay(200)
        val partial = a.get() > sent
        report("tryProcess is all-or-nothing", !partial, "accepted=$sent rejected=$falses, A handled=${a.get()}, B handled=${b.get()}")
        r.clear()
    }

    @Test
    fun p13_checkpointSameTransformer() = runBlocking {
        val cp = Contract.checkpoint()
        val passed = AtomicInteger()
        val t = transformer {
            onSignal<Start> { pauseOn(cp); passed.incrementAndGet() }
            onSignal<Sig> { validate(cp) }
        }
        val r = router(t); r.ready()
        r.send(Start); delay(50); r.send(Sig(0)); delay(500)
        report("checkpoint validated by same transformer's signal", passed.get() == 1, "resumed=${passed.get()} (0 = signal queue head-of-line blocked)")
        r.clear()
    }

    @Test
    fun p14_concurrentPauseSameCheckpoint() = runBlocking {
        val cp = Contract.checkpoint()
        val passed = AtomicInteger()
        val waiter1 = transformer { onSignal<Start> { pauseOn(cp); passed.incrementAndGet() } }
        val waiter2 = transformer { onSignal<Start> { pauseOn(cp); passed.incrementAndGet() } }
        val v = transformer { onSignal<Sig> { validate(cp) } }
        val r = router(waiter1, waiter2, v); r.ready()
        r.send(Start); delay(100); r.send(Sig(0)); delay(100); r.send(Sig(1)); delay(300)
        report("two waiters on same checkpoint both resumable", passed.get() == 2, "resumed=${passed.get()}/2")
        r.clear()
    }

    @Test
    fun p15_missingComputationNonNull() = runBlocking {
        val c = Contract.computation<Int>()
        var outcome = ""
        val t = transformer {
            onSignal<Start> {
                outcome = runCatching { val x: Int = compute(c); "returned ${x + 1}" }
                    .fold({ it }, { "threw ${it::class.simpleName}" })
            }
        }
        val r = router(t); r.ready(); r.send(Start); delay(300)
        report("missing computation surfaces a typed error", outcome.contains("ContractNotFound"), "compute(non-null Int) -> $outcome")
        r.clear()
    }

    @Test
    fun p16_duplicateHandlerSameType() = runBlocking {
        val a = AtomicInteger(); val b = AtomicInteger()
        val t = transformer {
            onSignal<Sig> { a.incrementAndGet() }
            onSignal<Sig> { b.incrementAndGet() }
        }
        val r = router(t); r.ready(); r.send(Sig(0)); delay(100)
        report("configure{} onSignal 'appends' as documented", a.get() == 1 && b.get() == 1, "first=${a.get()} second=${b.get()}")
        r.clear()
    }

    @Test
    fun p17_handlerAddedAfterInit() = runBlocking {
        val got = AtomicInteger()
        val t = transformer { onSignal<Sig> { } }
        val r = router(t); r.ready()
        val failedFast = runCatching { t.configure { onSignal<Sig2> { got.incrementAndGet() } } }.isFailure
        report("handler change after init fails fast instead of being ignored", failedFast, "threw=$failedFast")
        r.clear()
    }

    // ---------------- performance ----------------

    @Test
    fun perf_throughput() = runBlocking {
        for (n in listOf(1, 10, 100)) {
            val got = AtomicInteger()
            val ts = (0 until n).map { i ->
                if (i == 0) transformer { onSignal<Sig> { got.incrementAndGet() } }
                else transformer { onSignal<Sig2> { } }
            }
            val r = router(*ts.toTypedArray()) { setCapacity(Capacity.Custom(256)) }; r.ready()
            val total = 200_000
            repeat(5_000) { r.send(Sig(it)) }
            withTimeout(10000) { while (got.get() < 5_000) yield() }
            got.set(0)
            val ns = measureNanoTime {
                repeat(total) { r.send(Sig(it)) }
                withTimeout(30000) { while (got.get() < total) yield() }
            }
            println("PERF|signal throughput, $n transformers (1 interested)|${total * 1e9 / ns / 1000} k msg/s")
            r.clear()
        }
    }

    @Test
    fun perf_queryLatency() = runBlocking { for (b in listOf(0, 100)) queryLatency(b) }

    private suspend fun queryLatency(bystanderCount: Int) {
        val c = Contract.computationWithArgs<Int, Int>()
        val owner = transformer { computation(c) { it * 2 } }
        val done = CompletableDeferred<Long>()
        val n = 20_000
        val asker = transformer {
            onSignal<Start> {
                repeat(1000) { compute(c, it) }
                val ns = measureNanoTime { repeat(n) { compute(c, it) } }
                done.complete(ns)
            }
        }
        val bystanders = (0 until bystanderCount).map { transformer { onSignal<Sig2> { } } }
        val r = router(owner, asker, *bystanders.toTypedArray()); r.ready(); r.send(Start)
        val ns = withTimeout(60000) { done.await() }
        println("PERF|sequential compute() round trip, ${bystanderCount + 2} transformers|${ns / n / 1000.0} us/query")
        r.clear()
    }

    @Test
    fun perf_effectRoundTrip() = runBlocking {
        val n = 50_000
        val got = AtomicInteger()
        val a = transformer { onSignal<Start> { repeat(n) { publish(Eff(it)) } } }
        val b = transformer { onEffect<Eff> { got.incrementAndGet() } }
        val r = router(a, b) { setCapacity(Capacity.Custom(256)) }; r.ready()
        val ns = measureNanoTime {
            r.send(Start)
            withTimeout(60000) { while (got.get() < n) yield() }
        }
        println("PERF|effect publish->handle|${n * 1e9 / ns / 1000} k effects/s")
        r.clear()
    }
}
