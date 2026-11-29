@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.yigitozgumus.transmission.transformer

import com.yigitozgumus.transmission.ExperimentalTransmissionApi
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.effect.RouterEffectWithType
import com.yigitozgumus.transmission.router.TransmissionEnvelope
import com.yigitozgumus.transmission.transformer.handler.CommunicationScope
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.TransformerQueryDelegate

@OptIn(ExperimentalTransmissionApi::class)
internal class CommunicationScopeImpl(
    private val emitData: (TransmissionEnvelope<Transmission.Data>) -> Unit,
    private val emitEffect: (TransmissionEnvelope<Transmission.Effect>) -> Unit,
    private val queryDelegate: TransformerQueryDelegate,
    private val sourceIdentity: Contract.Identity,
) : CommunicationScope {

    override suspend fun <D : Transmission.Data> send(data: D?) {
        data?.let {
            emitData(
                TransmissionEnvelope(
                    payload = it,
                    source = sourceIdentity,
                )
            )
        }
    }

    override suspend fun <D : Any> sendPayload(payload: D) {
        emitEffect(
            TransmissionEnvelope(
                payload = RouterEffectWithType<D>(payload),
                source = sourceIdentity,
            )
        )
    }

    override suspend fun <E : Transmission.Effect> send(
        effect: E,
        identity: Contract.Identity
    ) {
        emitEffect(
            TransmissionEnvelope(
                payload = effect,
                source = sourceIdentity,
                target = identity,
            )
        )
    }

    override suspend fun <E : Transmission.Effect> publish(effect: E) {
        emitEffect(
            TransmissionEnvelope(
                payload = effect,
                source = sourceIdentity,
            )
        )
    }

    override suspend fun <D : Transmission.Data?> getData(contract: Contract.DataHolder<D>): D {
        return queryDelegate.queryHandler.getData(contract)
    }

    override suspend fun <D : Any?> compute(
        contract: Contract.Computation<D>,
        invalidate: Boolean
    ): D {
        return queryDelegate.queryHandler.compute(contract, invalidate)
    }

    override suspend fun <A : Any, D : Any?> compute(
        contract: Contract.ComputationWithArgs<A, D>,
        args: A,
        invalidate: Boolean
    ): D {
        return queryDelegate.queryHandler.compute(contract, args, invalidate)
    }

    override suspend fun execute(contract: Contract.Execution) {
        queryDelegate.queryHandler.execute(contract)
    }

    override suspend fun <A : Any> execute(
        contract: Contract.ExecutionWithArgs<A>,
        args: A
    ) {
        queryDelegate.queryHandler.execute(contract, args)
    }

    @ExperimentalTransmissionApi
    override suspend fun CommunicationScope.pauseOn(
        contract: Contract.Checkpoint.Default
    ) {
        with(queryDelegate.checkpointHandler) {
            pauseOn(contract)
        }
    }

    @ExperimentalTransmissionApi
    override suspend fun CommunicationScope.pauseOn(
        vararg contract: Contract.Checkpoint.Default
    ) {
        with(queryDelegate.checkpointHandler) {
            pauseOn(*contract)
        }
    }

    @ExperimentalTransmissionApi
    override suspend fun <A : Any> CommunicationScope.pauseOn(
        contract: Contract.Checkpoint.WithArgs<A>
    ): A {
        return with(queryDelegate.checkpointHandler) {
            pauseOn(contract)
        }
    }

    override suspend fun validate(contract: Contract.Checkpoint.Default) {
        queryDelegate.checkpointHandler.validate(contract)
    }

    override suspend fun <A : Any> validate(
        contract: Contract.Checkpoint.WithArgs<A>,
        args: A
    ) {
        queryDelegate.checkpointHandler.validate(contract, args)
    }
}
