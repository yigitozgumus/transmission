package com.yigitozgumus.transmission.shop.lab

import com.yigitozgumus.transmission.transformer.Transformer
import androidx.lifecycle.viewModelScope
import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.shop.inspector.InspectedViewModel
import kotlinx.coroutines.launch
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
    ordering: Transformer,
    counter: Transformer,
    resilience: Transformer,
) : InspectedViewModel("lab-router", global = false, ordering, counter, resilience) {

    private var burstStart: TimeSource.Monotonic.ValueTimeMark? = null
    private var burstSize = 0
    private var counterExpected = 0

    private val _ordering = MutableStateFlow<OrderingRun?>(null)
    val ordering: StateFlow<OrderingRun?> = _ordering.asStateFlow()

    val counter: StateFlow<CounterRun?> = router.streamData<CounterResult>()
        .map { CounterRun(expected = counterExpected, actual = it.value) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val resilience: StateFlow<ResilienceResult?> = router.streamData<ResilienceResult>()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            router.streamData<OrderingResult>().collect { result ->
                val elapsed = burstStart?.elapsedNow()?.inWholeMilliseconds ?: 0
                _ordering.value = OrderingRun(burstSize, result.received, result.outOfOrder, elapsed)
            }
        }
    }

    private val _leakAttempts = MutableStateFlow(0)
    val leakAttempts: StateFlow<Int> = _leakAttempts.asStateFlow()

    fun runOrdering(size: Int = 10_000) {
        burstSize = size
        _ordering.value = null
        burstStart = TimeSource.Monotonic.markNow()
        repeat(size) { send(LabSignal.Tick(it, size)) }
    }

    fun runCounter(perSource: Int = 5_000) {
        counterExpected = perSource * 2
        send(LabSignal.ResetCount)
        repeat(perSource) {
            send(LabSignal.Increment)
            send(IncrementEffect)
        }
        send(LabSignal.ReportCount)
    }

    fun explodeThenPing() {
        send(LabSignal.Explode)
        send(LabSignal.Ping)
    }

    fun publishToCartFromIsolatedRouter() {
        _leakAttempts.value += 1
        send(CartEffect.AddItem("croissant"))
    }
}
