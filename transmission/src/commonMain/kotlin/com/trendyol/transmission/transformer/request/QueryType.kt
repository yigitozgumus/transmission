package com.trendyol.transmission.transformer.request

/**
 * A query travelling through the router.
 *
 * [originRouter] is set when a query is forwarded to another router through the global router, so the result can be
 * routed back to the router that owns the asking transformer.
 */
internal sealed interface QueryType {

    val originRouter: String?

    /** Returns a copy whose result must be delivered back to [routerName]; keeps an existing origin. */
    fun withOrigin(routerName: String): QueryType

    class Data<D : com.trendyol.transmission.Transmission.Data?>(
        val sender: String,
        val contract: Contract.DataHolder<D>,
        val queryIdentifier: String,
        override val originRouter: String? = null,
    ) : QueryType {
        val key: String = contract.key
        override fun withOrigin(routerName: String) =
            Data(sender, contract, queryIdentifier, originRouter ?: routerName)
    }

    class Computation<D : Any?>(
        val sender: String,
        val contract: Contract.Computation<D>,
        val queryIdentifier: String,
        val invalidate: Boolean = false,
        override val originRouter: String? = null,
    ) : QueryType {
        val key: String = contract.key
        override fun withOrigin(routerName: String) =
            Computation(sender, contract, queryIdentifier, invalidate, originRouter ?: routerName)
    }

    class ComputationWithArgs<A : Any, D : Any?>(
        val sender: String,
        val contract: Contract.ComputationWithArgs<A, D>,
        val args: A,
        val queryIdentifier: String,
        val invalidate: Boolean = false,
        override val originRouter: String? = null,
    ) : QueryType {
        val key: String = contract.key
        override fun withOrigin(routerName: String) =
            ComputationWithArgs(sender, contract, args, queryIdentifier, invalidate, originRouter ?: routerName)
    }

    class Execution(
        val contract: Contract.Execution,
        override val originRouter: String? = null,
    ) : QueryType {
        val key: String = contract.key
        override fun withOrigin(routerName: String) = Execution(contract, originRouter ?: routerName)
    }

    class ExecutionWithArgs<A : Any>(
        val contract: Contract.ExecutionWithArgs<A>,
        val args: A,
        override val originRouter: String? = null,
    ) : QueryType {
        val key: String = contract.key
        override fun withOrigin(routerName: String) = ExecutionWithArgs(contract, args, originRouter ?: routerName)
    }
}
