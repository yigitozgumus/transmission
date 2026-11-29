package com.yigitozgumus.transmissiontest.data

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.CoroutineDispatcher

class DataTransformer<D : Transmission.Data?>(
    contract: Contract.DataHolder<D>, data: () -> D,
    coroutineDispatcher: CoroutineDispatcher,
) : Transformer(dispatcher = coroutineDispatcher) {

    private val dataHolder = dataHolder(
        initialValue = data(),
        contract = contract,
        publishUpdates = false
    )
}
