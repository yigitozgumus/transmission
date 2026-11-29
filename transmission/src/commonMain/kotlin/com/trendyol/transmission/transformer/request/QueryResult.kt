package com.trendyol.transmission.transformer.request

import com.trendyol.transmission.Transmission

/**
 * Result of a [QueryType].
 *
 * [owner] is the asking transformer's identity key, or the router name for router-level queries.
 * [originRouter] names the router that owns [owner] when the query crossed routers.
 * [failure] is set when the query could not be answered; the asking side rethrows it.
 */
internal sealed class QueryResult(
    open val owner: String,
    open val key: String,
    open val originRouter: String?,
    open val failure: Throwable?,
) {
    abstract val resultIdentifier: String

    class Data<D : Transmission.Data?>(
        override val owner: String,
        override val key: String,
        val data: D,
        override val resultIdentifier: String,
        override val originRouter: String? = null,
        override val failure: Throwable? = null,
    ) : QueryResult(owner, key, originRouter, failure)

    class Computation<D : Any?>(
        override val owner: String,
        override val key: String,
        val data: D,
        override val resultIdentifier: String,
        override val originRouter: String? = null,
        override val failure: Throwable? = null,
    ) : QueryResult(owner, key, originRouter, failure)
}
