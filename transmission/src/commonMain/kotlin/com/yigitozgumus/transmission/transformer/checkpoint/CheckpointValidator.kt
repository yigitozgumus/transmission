package com.yigitozgumus.transmission.transformer.checkpoint

import com.yigitozgumus.transmission.InternalTransmissionApi
import com.yigitozgumus.transmission.transformer.request.Contract

@InternalTransmissionApi
interface CheckpointValidator<C : Contract.Checkpoint, A : Any> {
    suspend fun validate(contract: C, args: A): Boolean
}