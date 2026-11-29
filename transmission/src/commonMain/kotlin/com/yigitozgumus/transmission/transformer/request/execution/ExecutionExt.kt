package com.yigitozgumus.transmission.transformer.request.execution

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.QueryHandler

/**
 * Throws [IllegalArgumentException] when multiple executions with the same key
 * are defined inside the [Transformer].
 *
 * Adds a execution to [Transformer] to be queried that returns Unit.
 * Can be queried using [QueryHandler.execute]
 * @param execution execution to get the result [Transmission.Data]
 */
fun ExecutionScope.register(
    contract: Contract.Execution,
    execution: suspend QueryHandler.() -> Unit,
) {
    this.executionRegistry.buildWith(
        key = contract.key,
        debugName = contract.debugName,
        execution = execution,
    )
}

/**
 * Throws [IllegalArgumentException] when multiple executions with the same key
 * are defined inside the [Transformer].
 *
 * Adds a execution to [Transformer] to be queried. This execution accepts any class as Argument
 * that returns Unit.
 * Can be queried using [QueryHandler.execute]
 * @param execution execution to get the result [Transmission.Data]
 */
fun <A : Any> ExecutionScope.register(
    contract: Contract.ExecutionWithArgs<A>,
    execution: suspend QueryHandler.(args: A) -> Unit,
) {
    this.executionRegistry.buildWith(
        key = contract.key,
        debugName = contract.debugName,
        execution = execution,
    )
}
