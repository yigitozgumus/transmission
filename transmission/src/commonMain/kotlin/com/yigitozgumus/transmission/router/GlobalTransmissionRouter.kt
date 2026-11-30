package com.yigitozgumus.transmission.router

import com.yigitozgumus.transmission.Transmission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide registry that bridges globally registered [TransmissionRouter] instances.
 *
 * This coordinator is intentionally lightweight: routers keep their own local buses and lifecycle, while this
 * registry forwards eligible effects between routers.
 */
object GlobalTransmissionRouter {

    private val routers = MutableStateFlow<Map<String, TransmissionRouter>>(emptyMap())

    /** Changes whenever a router registers, unregisters or finishes initializing, so owners can be looked up again. */
    private val _changes = MutableStateFlow(0L)
    internal val changes: StateFlow<Long> = _changes.asStateFlow()

    internal fun notifyChanged() = _changes.update { it + 1 }

    internal val registeredRouterCount: Int
        get() = routers.value.size

    internal fun isRegistered(routerName: String): Boolean {
        return routerName in routers.value
    }

    internal fun register(router: TransmissionRouter) {
        routers.update { current ->
            check(router.routerName !in current || current[router.routerName] === router) {
                "Router with identity ${router.routerName} is already registered."
            }
            current + (router.routerName to router)
        }
        notifyChanged()
    }

    internal fun unregister(router: TransmissionRouter) {
        routers.update { current ->
            if (current[router.routerName] === router) {
                current - router.routerName
            } else {
                current
            }
        }
        notifyChanged()
    }

    internal fun publishEffect(
        sourceRouter: TransmissionRouter,
        envelope: TransmissionEnvelope<Transmission.Effect>,
    ) {
        val originRouter = envelope.originRouter ?: sourceRouter.routerName
        val globalEnvelope = envelope.copy(originRouter = originRouter)

        routers.value.values
            .asSequence()
            .filterNot { router -> router === sourceRouter }
            .filter { router -> globalEnvelope.target == null || router.containsTransformer(globalEnvelope.target) }
            .forEach { router -> router.receiveGlobalEffect(globalEnvelope) }
    }

    internal fun validateContracts(router: TransmissionRouter) {
        val conflicts = routers.value.values
            .asSequence()
            .filterNot { registeredRouter -> registeredRouter === router }
            .flatMap { registeredRouter -> router.contractConflictsWith(registeredRouter).asSequence() }
            .toList()

        check(conflicts.isEmpty()) {
            "Duplicate global router contracts found for ${router.routerName}: ${conflicts.joinToString()}"
        }
    }

    /** The first other registered router, in registration order, that owns [key] for [kind]. */
    internal fun resolverFor(
        sourceRouter: TransmissionRouter,
        kind: QueryManager.Kind,
        key: String,
    ): TransmissionRouter? {
        return routers.value.values
            .asSequence()
            .filterNot { router -> router === sourceRouter }
            .firstOrNull { router -> router.canResolve(kind, key) }
    }

    internal fun clear() {
        routers.update { emptyMap() }
    }
}
