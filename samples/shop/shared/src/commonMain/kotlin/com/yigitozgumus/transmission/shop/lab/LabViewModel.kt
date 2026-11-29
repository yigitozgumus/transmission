package com.yigitozgumus.transmission.shop.lab

import androidx.lifecycle.viewModelScope
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.inspector.InspectedRouterViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlin.time.TimeSource

data class OrderingRun(val sent: Int, val received: Int, val outOfOrder: Int, val millis: Long)

data class CounterRun(val expected: Int, val actual: Int)

/**
 * The lab's router does not join the global router. Its effects never reach the cart, even the same
 * [CartEffect.AddItem] the catalog publishes.
 */
class LabViewModel(
    ordering: OrderingTransformer,
    counter: CounterTransformer,
    resilience: ResilienceTransformer,
) : InspectedRouterViewModel("lab-router", setOf(ordering, counter, resilience), global = false) {

    private var burstStart: TimeSource.Monotonic.ValueTimeMark? = null
    private var burstSize = 0
    private var counterExpected = 0

    private val _ordering = MutableStateFlow<OrderingRun?>(null)
    val ordering: StateFlow<OrderingRun?> = _ordering.asStateFlow()

    val counter: StateFlow<CounterRun?> = streamData<CounterResult>()
        .map { CounterRun(expected = counterExpected, actual = it.value) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val resilience: StateFlow<ResilienceResult?> = streamDataAsState(null)

    private val _leakAttempts = MutableStateFlow(0)
    val leakAttempts: StateFlow<Int> = _leakAttempts.asStateFlow()

    fun runOrdering(size: Int = 10_000) {
        burstSize = size
        _ordering.value = null
        burstStart = TimeSource.Monotonic.markNow()
        repeat(size) { processSignal(LabSignal.Tick(it, size)) }
    }

    fun runCounter(perSource: Int = 5_000) {
        counterExpected = perSource * 2
        processSignal(LabSignal.ResetCount)
        repeat(perSource) {
            processSignal(LabSignal.Increment)
            processEffect(IncrementEffect)
        }
        processSignal(LabSignal.ReportCount)
    }

    fun explodeThenPing() {
        processSignal(LabSignal.Explode)
        processSignal(LabSignal.Ping)
    }

    fun publishToCartFromIsolatedRouter() {
        _leakAttempts.value += 1
        processEffect(CartEffect.AddItem("croissant"))
    }

    override fun onData(data: Transmission.Data) {
        super.onData(data)
        if (data is OrderingResult) {
            val elapsed = burstStart?.elapsedNow()?.inWholeMilliseconds ?: 0
            _ordering.value = OrderingRun(burstSize, data.received, data.outOfOrder, elapsed)
        }
    }
}
