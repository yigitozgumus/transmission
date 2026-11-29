package com.yigitozgumus.transmission.transformer

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.effect.RouterEffect
import com.yigitozgumus.transmission.transformer.data.TestData
import com.yigitozgumus.transmission.transformer.data.TestEffect
import com.yigitozgumus.transmission.transformer.data.TestSignal
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import com.yigitozgumus.transmission.transformer.handler.Handlers
import com.yigitozgumus.transmission.transformer.handler.handlers
import com.yigitozgumus.transmission.transformer.handler.onEffect
import com.yigitozgumus.transmission.transformer.handler.onSignal
import kotlinx.coroutines.CoroutineDispatcher

open class FakeTransformer(dispatcher: CoroutineDispatcher) :
    Transformer(dispatcher = dispatcher) {
    val signalList = mutableListOf<Transmission.Signal>()
    val effectList = mutableListOf<Transmission.Effect>()


    private val holder = dataHolder<TestData?>(null)

    override val handlers: Handlers = handlers {
        onSignal<TestSignal> { signal ->
            signalList.add(signal)
            publish(TestEffect)
            publish(RouterEffect(""))
            holder.update { TestData("update with ${this@FakeTransformer::class.simpleName}") }
        }
        onEffect<TestEffect> { effect ->
            effectList.add(effect)
        }
    }
}
