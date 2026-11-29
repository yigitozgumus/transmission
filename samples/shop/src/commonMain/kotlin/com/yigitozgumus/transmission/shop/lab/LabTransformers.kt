package com.yigitozgumus.transmission.shop.lab

import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Checks that numbered signals arrive in exactly the order they were sent. */
class OrderingTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(dispatcher = dispatcher) {

    private var expected = 0
    private var received = 0
    private var outOfOrder = 0

    init {
        configure {
            onSignal<LabSignal.Tick> { tick ->
                if (tick.sequence == 0) {
                    expected = 0; received = 0; outOfOrder = 0
                }
                if (tick.sequence != expected) outOfOrder++
                expected = tick.sequence + 1
                received++
                if (tick.sequence == tick.total - 1) send(OrderingResult(received, outOfOrder))
            }
        }
    }
}

/**
 * Increments a plain `Int` from a signal handler and an effect handler. They never run at the same time,
 * so no increment is lost.
 */
class CounterTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(dispatcher = dispatcher) {

    private var count = 0

    init {
        configure {
            onSignal<LabSignal.Increment> { count++ }
            onEffect<IncrementEffect> { count++ }
            onSignal<LabSignal.ReportCount> { send(CounterResult(count)) }
            onSignal<LabSignal.ResetCount> { count = 0 }
        }
    }
}

/** A handler that throws is reported to onError, and the transformer keeps handling the next signal. */
class ResilienceTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(dispatcher = dispatcher) {

    private var errorsCaught = 0
    private var pingsHandled = 0
    private var lastError: String? = null

    init {
        configure {
            onSignal<LabSignal.Explode> { error("Boom #${errorsCaught + 1}") }
            onSignal<LabSignal.Ping> {
                pingsHandled++
                send(ResilienceResult(errorsCaught, pingsHandled, lastError))
            }
            onError { throwable ->
                errorsCaught++
                lastError = throwable.message
            }
        }
    }
}
