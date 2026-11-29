package com.yigitozgumus.transmission.shop.lab

import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Checks that numbered signals arrive in exactly the order they were sent. */
fun orderingTransformer(dispatcher: CoroutineDispatcher = Dispatchers.Default) = transformer("ordering", dispatcher) {
    var expected = 0
    var received = 0
    var outOfOrder = 0

    on<LabSignal.Tick> { tick ->
        if (tick.sequence == 0) {
            expected = 0; received = 0; outOfOrder = 0
        }
        if (tick.sequence != expected) outOfOrder++
        expected = tick.sequence + 1
        received++
        if (tick.sequence == tick.total - 1) emit(OrderingResult(received, outOfOrder))
    }
}

/**
 * Increments a plain `Int` from a signal handler and an effect handler. They never run at the same time,
 * so no increment is lost.
 */
fun counterTransformer(dispatcher: CoroutineDispatcher = Dispatchers.Default) = transformer("counter", dispatcher) {
    var count = 0

    on<LabSignal.Increment> { count++ }
    on<IncrementEffect> { count++ }
    on<LabSignal.ReportCount> { emit(CounterResult(count)) }
    on<LabSignal.ResetCount> { count = 0 }
}

/** A handler that throws is reported to onError, and the transformer keeps handling the next signal. */
fun resilienceTransformer(dispatcher: CoroutineDispatcher = Dispatchers.Default) = transformer("resilience", dispatcher) {
    var errorsCaught = 0
    var pingsHandled = 0
    var lastError: String? = null

    on<LabSignal.Explode> { error("Boom #${errorsCaught + 1}") }
    on<LabSignal.Ping> {
        pingsHandled++
        emit(ResilienceResult(errorsCaught, pingsHandled, lastError))
    }
    onError { throwable ->
        errorsCaught++
        lastError = throwable.message
    }
}
