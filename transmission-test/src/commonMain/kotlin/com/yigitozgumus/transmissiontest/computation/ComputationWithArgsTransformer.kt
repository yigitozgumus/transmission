package com.yigitozgumus.transmissiontest.computation

import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.computation.Computations
import com.yigitozgumus.transmission.transformer.request.computation.computations
import com.yigitozgumus.transmission.transformer.request.computation.register
import kotlinx.coroutines.CoroutineDispatcher

internal class ComputationWithArgsTransformer<D : Any?, A : Any>(
    contract: Contract.ComputationWithArgs<A, D>, data: () -> D,
    coroutineDispatcher: CoroutineDispatcher,
) : Transformer(dispatcher = coroutineDispatcher) {
    override val computations: Computations = computations {
        register(contract) {
            data()
        }
    }
}
