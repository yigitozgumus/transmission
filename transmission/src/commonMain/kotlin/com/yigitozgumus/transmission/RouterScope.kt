package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.GlobalTransmissionRouter
import com.yigitozgumus.transmission.router.QueryManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn

import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouterBuilderScope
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
 *     val state = router.state(Cart.state)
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
 * The state published as [handle], wherever its owner is: in this router, or in another router that joined the global
 * router (when this one did too). Starts from the handle's initial value, then follows the owner's current value and
 * every change. If the owner isn't loaded yet, or its router joins later, the state picks it up once it is.
 *
 * Shared for the router's lifetime, so every value is kept even while nobody collects.
 */
fun <T : Transmission.Data?> TransmissionRouter.state(handle: StateHandle<T>): StateFlow<T> =
    holderValues(handle.contract, seedWithCurrent = true).stateIn(routerScope, SharingStarted.Eagerly, handle.initial)

/** Every value published as [handle] from now on, wherever its owner is (see [state]). */
fun <T : Transmission.Data> TransmissionRouter.stream(handle: StateHandle<T>): Flow<T> =
    holderValues(handle.contract, seedWithCurrent = false)

/** The router that owns [contract]: this one, or a global router when this one is global; null if none yet. */
private fun TransmissionRouter.ownerOf(contract: Contract.DataHolder<*>): TransmissionRouter? = when {
    canResolve(QueryManager.Kind.DataHolder, contract.key) -> this
    registerToGlobalRouter -> GlobalTransmissionRouter.resolverFor(this, QueryManager.Kind.DataHolder, contract.key)
    else -> null
}

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("UNCHECKED_CAST")
private fun <T : Transmission.Data?> TransmissionRouter.holderValues(
    contract: Contract.DataHolder<T>,
    seedWithCurrent: Boolean,
): Flow<T> =
    combine(isInitialized, GlobalTransmissionRouter.changes) { _, _ -> ownerOf(contract) }
        .distinctUntilChanged { old, new -> old === new }
        .flatMapLatest { owner ->
            if (owner == null) return@flatMapLatest emptyFlow()
            owner.dataEnvelopeStream
                // Seed with the holder's current value once subscribed, so a value published before this flow
                // started (such as the holder's initial value) is not missed. Later updates follow in publish order.
                .onSubscription { if (seedWithCurrent) owner.currentDataHolderEnvelope(contract)?.let { emit(it) } }
                .filter { it.dataHolder == contract }
                .map { it.payload as T }
        }
