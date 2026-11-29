package com.yigitozgumus.transmission.router

import com.yigitozgumus.transmission.Transmission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector

/**
 * Router output streams for observers.
 *
 * Publishing never suspends, so a slow or missing observer can never stall a transformer. Until the first
 * subscriber arrives, and whenever observers fall behind, up to [Capacity] items are kept and the oldest are dropped.
 * Transformers never receive effects through this bus: the router delivers them straight into transformer mailboxes.
 */
internal class TransmissionBus(
    scope: CoroutineScope,
    capacity: Capacity,
) {
    private val dataBroadcast = scope.createBroadcast<TransmissionEnvelope<Transmission.Data>>(
        capacity = capacity,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val effectBroadcast = scope.createBroadcast<TransmissionEnvelope<Transmission.Effect>>(
        capacity = capacity,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val dataStream: SharedFlow<TransmissionEnvelope<Transmission.Data>> = dataBroadcast.output
    val effectStream: SharedFlow<TransmissionEnvelope<Transmission.Effect>> = effectBroadcast.output

    // Payload views subscribe straight to the envelope streams. A second shareIn layer would subscribe late, on
    // another thread, and drop items published in between while direct envelope subscribers already received them.
    val dataPayloadStream: SharedFlow<Transmission.Data> = PayloadSharedFlow(dataStream)

    val effectPayloadStream: SharedFlow<Transmission.Effect> = PayloadSharedFlow(effectStream)

    fun publishData(envelope: TransmissionEnvelope<Transmission.Data>) {
        dataBroadcast.producer.trySend(envelope)
    }

    fun publishEffect(envelope: TransmissionEnvelope<Transmission.Effect>) {
        effectBroadcast.producer.trySend(envelope)
    }
}

/** A [SharedFlow] of payloads that is a view over [source]: every collector subscribes directly to [source]. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class PayloadSharedFlow<T : Transmission>(
    private val source: SharedFlow<TransmissionEnvelope<T>>,
) : SharedFlow<T> {
    override val replayCache: List<T> get() = source.replayCache.map { it.payload }

    override suspend fun collect(collector: FlowCollector<T>): Nothing {
        source.collect { envelope -> collector.emit(envelope.payload) }
    }
}
