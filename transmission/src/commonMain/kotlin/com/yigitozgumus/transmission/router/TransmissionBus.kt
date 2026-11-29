package com.yigitozgumus.transmission.router

import com.yigitozgumus.transmission.Transmission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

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

    val dataPayloadStream: SharedFlow<Transmission.Data> = dataStream
        .map { it.payload }
        .shareIn(scope, SharingStarted.Lazily)

    val effectPayloadStream: SharedFlow<Transmission.Effect> = effectStream
        .map { it.payload }
        .shareIn(scope, SharingStarted.Lazily)

    fun publishData(envelope: TransmissionEnvelope<Transmission.Data>) {
        dataBroadcast.producer.trySend(envelope)
    }

    fun publishEffect(envelope: TransmissionEnvelope<Transmission.Effect>) {
        effectBroadcast.producer.trySend(envelope)
    }
}
