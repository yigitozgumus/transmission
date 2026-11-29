package com.yigitozgumus.transmissiontest.checkpoint

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.request.Contract

data object DefaultCheckPoint : Transmission.Signal

data class CheckpointWithArgs<A : Any>(
    val checkpoint: Contract.Checkpoint.WithArgs<A>,
) : Transmission.Signal
