package com.yigitozgumus.transmission.router.builder

import com.yigitozgumus.transmission.router.Capacity
import com.yigitozgumus.transmission.router.TransmissionIdResolver
import com.yigitozgumus.transmission.router.TransmissionRouter.Companion.EMPTY_TRANSFORMER_SET_MESSAGE
import com.yigitozgumus.transmission.router.loader.TransformerSetLoader
import com.yigitozgumus.transmission.transformer.Transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal class TransmissionRouterBuilderScopeImpl internal constructor(
    scope: TransmissionRouterBuilderScope.() -> Unit
) {

    internal var dispatcher: CoroutineDispatcher = Dispatchers.Default
    internal var transformerSetLoader: TransformerSetLoader? = null
    internal var autoInitialization: Boolean = true
    internal var registerToGlobalRouter: Boolean = false
    internal var validateGlobalContracts: Boolean = false
    internal var capacity: Capacity = Capacity.Default
    internal val transmissionIdResolvers: MutableList<TransmissionIdResolver> = mutableListOf()

    private val scopeImpl = object : TransmissionRouterBuilderScope {

        override fun addDispatcher(dispatcher: CoroutineDispatcher) {
            this@TransmissionRouterBuilderScopeImpl.dispatcher = dispatcher
        }

        override fun addTransformerSet(transformerSet: Set<Transformer>) {
            check(transformerSet.isNotEmpty()) {
                EMPTY_TRANSFORMER_SET_MESSAGE
            }
            val loader = object : TransformerSetLoader {
                override suspend fun load(): Set<Transformer> {
                    return transformerSet
                }
            }
            addLoader(loader)
        }

        override fun setCapacity(capacity: Capacity) {
            this@TransmissionRouterBuilderScopeImpl.capacity = capacity
        }

        override fun addLoader(loader: TransformerSetLoader) {
            this@TransmissionRouterBuilderScopeImpl.transformerSetLoader = loader
        }

        override fun registerToGlobalRouter(enabled: Boolean) {
            this@TransmissionRouterBuilderScopeImpl.registerToGlobalRouter = enabled
        }

        override fun validateGlobalContracts(enabled: Boolean) {
            this@TransmissionRouterBuilderScopeImpl.validateGlobalContracts = enabled
        }

        override fun addTransmissionIdResolver(resolver: TransmissionIdResolver) {
            this@TransmissionRouterBuilderScopeImpl.transmissionIdResolvers.add(resolver)
        }

        override fun overrideInitialization() {
            this@TransmissionRouterBuilderScopeImpl.autoInitialization = false
        }
    }

    init {
        scopeImpl.apply(scope)
    }
}
