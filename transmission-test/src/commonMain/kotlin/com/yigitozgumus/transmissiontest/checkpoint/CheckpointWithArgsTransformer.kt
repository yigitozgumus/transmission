@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.yigitozgumus.transmissiontest.checkpoint

import com.yigitozgumus.transmission.ExperimentalTransmissionApi
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.handler.Handlers
import com.yigitozgumus.transmission.transformer.handler.handlers
import com.yigitozgumus.transmission.transformer.handler.onSignal
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.CoroutineDispatcher

internal class CheckpointWithArgsTransformer<A : Any>(
    checkpoint: Contract.Checkpoint.WithArgs<A>, args: () -> A,
    coroutineDispatcher: CoroutineDispatcher,
) : Transformer(dispatcher = coroutineDispatcher) {
    @OptIn(ExperimentalTransmissionApi::class)
    override val handlers: Handlers = handlers {
        onSignal<CheckpointWithArgs<A>> { signal ->
            // Every CheckpointWithArgs signal reaches every mock (the type argument is erased): act only on ours.
            if (signal.checkpoint == checkpoint) validate(checkpoint, args())
        }
    }
}
