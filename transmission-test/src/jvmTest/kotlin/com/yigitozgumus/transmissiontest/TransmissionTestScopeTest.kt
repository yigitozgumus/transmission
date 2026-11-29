package com.yigitozgumus.transmissiontest

import com.yigitozgumus.transmission.Contracts
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.awaitSignal
import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class TransmissionTestScopeTest {

    data class Count(val value: Int) : Transmission.Data
    data class Add(val amount: Int) : Transmission.Signal
    data object Confirm : Transmission.Signal
    data class Added(val total: Int) : Transmission.Effect
    data object Other : Transmission.Effect

    object Counter : Contracts() {
        val count by state<Count>()
        val limit by query<Int>()
        val reset by command()
    }

    private val dispatcher = StandardTestDispatcher()

    private fun counter() = transformer(Counter, dispatcher) {
        val count = state(Counter.count, Count(0))
        accepts<Confirm>()
        on<Add> { signal ->
            val limit = Counter.limit()
            count.update { Count(minOf(limit, it.value + signal.amount)) }
            publish(Other)
            publish(Added(count.value.value))
        }
    }

    @Test
    fun `fakes, sends and awaits read top to bottom`() = counter().test(dispatcher) {
        fake(Counter.limit) { 10 }

        send(Add(4))
        send(Add(4))
        send(Add(4))

        assertEquals(Count(10), awaitState(Counter.count))
        assertEquals(Added(4), awaitEffect<Added>())     // skips the Other effect before it
        assertEquals(Added(8), awaitEffect<Added>())
    }

    @Test
    fun `a missing effect fails with what arrived instead`() {
        val error = assertFailsWith<AssertionError> {
            counter().test(dispatcher, timeout = 100.milliseconds) {
                fake(Counter.limit) { 10 }
                send(Add(1))
                awaitEffect<Added>()
                awaitEffect<Added>()
            }
        }
        assertTrue("No Added effect arrived" in error.message!! && "[Other, Added(total=1)]" in error.message!!, error.message)
    }

    @Test
    fun `expectNoEffects fails when effects are left`() {
        val error = assertFailsWith<AssertionError> {
            counter().test(dispatcher) {
                fake(Counter.limit) { 10 }
                send(Add(1))
                expectNoEffects()
            }
        }
        assertTrue("Other" in error.message!!, error.message)
    }

    @Test
    fun `fakes must be declared before the first send`() {
        assertFailsWith<IllegalStateException> {
            counter().test(dispatcher) {
                send(Add(1))
                fake(Counter.limit) { 10 }
            }
        }
    }

    @Test
    fun `a fake command records its calls`() = transformer("caller", dispatcher) {
        on<Add> { Counter.reset() }
    }.test(dispatcher) {
        val reset = fake(Counter.reset)
        send(Add(1))
        send(Add(1))
        settle()
        assertEquals(2, reset.calls)
    }

    @Test
    fun `a handler waiting with awaitSignal receives later sends`() = transformer("flow", dispatcher) {
        accepts<Confirm>()
        on<Add> { signal ->
            awaitSignal<Confirm>()
            publish(Added(signal.amount))
        }
    }.test(dispatcher) {
        send(Add(7))
        expectNoEffects()
        send(Confirm)
        assertEquals(Added(7), awaitEffect<Added>())
    }
}
