package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouterBuilderScope
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamDataAsState
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow

/**
 * Creates a router that lives as long as this scope: it is cleared when the scope is cancelled or completes.
 *
 * ```kotlin
 * class CartViewModel(cart: Transformer) : ViewModel() {
 *     private val router = viewModelScope.router("cart", cart) { global() }
 *     val state = router.state(Cart.state, CartState())
 *     fun applyPromo(code: String) = router.process(CartSignal.ApplyPromo(code))
 * }
 * ```
 *
 * @param name Router name, shown in logs and used for global routing.
 * @param configure Further router options, such as [global] or capacity.
 */
fun CoroutineScope.router(
    name: String,
    vararg transformers: Transformer,
    configure: TransmissionRouterBuilderScope.() -> Unit = {},
): TransmissionRouter {
    val router = TransmissionRouter(Contract.identity(name)) {
        addTransformerSet(transformers.toSet())
        configure()
    }
    val job = coroutineContext[Job]
    requireNotNull(job) { "router(...) needs a scope with a Job, such as viewModelScope, so it can be cleared with it." }
    job.invokeOnCompletion {
        router.clear()
        // The router only clears transformers it has loaded; clear the rest if the scope ended before that.
        transformers.forEach { it.clear() }
    }
    return router
}

/** Joins the global router, so this router exchanges effects and queries with other routers that joined it. */
fun TransmissionRouterBuilderScope.global() = registerToGlobalRouter(true)

/**
 * The state published as [handle], starting from [initial] and then from the holder's current value. Shared for the
 * router's lifetime, so every value is kept even while nobody collects.
 */
fun <T : Transmission.Data?> TransmissionRouter.state(handle: StateHandle<T>, initial: T): StateFlow<T> =
    streamDataAsState(handle.contract, routerScope, initial, SharingStarted.Eagerly)

/** Every value published as [handle], from now on. */
fun <T : Transmission.Data> TransmissionRouter.stream(handle: StateHandle<T>): Flow<T> = streamData(handle.contract)
