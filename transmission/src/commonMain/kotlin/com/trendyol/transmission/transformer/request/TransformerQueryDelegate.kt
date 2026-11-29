package com.trendyol.transmission.transformer.request

import com.trendyol.transmission.ExperimentalTransmissionApi
import com.trendyol.transmission.InternalTransmissionApi
import com.trendyol.transmission.Transmission
import com.trendyol.transmission.identifier.IdentifierGenerator
import com.trendyol.transmission.router.Capacity
import com.trendyol.transmission.transformer.checkpoint.CheckpointHandler
import com.trendyol.transmission.transformer.checkpoint.CheckpointTracker
import com.trendyol.transmission.transformer.checkpoint.CheckpointValidator
import com.trendyol.transmission.transformer.HandlerParker
import com.trendyol.transmission.transformer.handler.CommunicationScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(InternalTransmissionApi::class)
@ExperimentalTransmissionApi
internal class TransformerQueryDelegate(
    private val checkpointTrackerProvider: () -> CheckpointTracker?,
    identity: Contract.Identity,
    capacity: Capacity,
    scope: CoroutineScope,
    private val parker: HandlerParker,
) {
    val outGoingQuery: Channel<QueryType> = Channel(capacity = capacity.value)
    private val pendingQueries = mutableMapOf<String, CompletableDeferred<QueryResult>>()
    private val pendingQueriesLock = Mutex()

    suspend fun receiveQueryResult(result: QueryResult) {
        val pendingQuery = pendingQueriesLock.withLock {
            pendingQueries[result.resultIdentifier]
        }
        pendingQuery?.complete(result)
    }

    private suspend fun awaitQueryResult(
        queryIdentifier: String,
        sendQuery: suspend () -> Unit,
    ): QueryResult {
        val result = CompletableDeferred<QueryResult>()
        pendingQueriesLock.withLock {
            pendingQueries[queryIdentifier] = result
        }
        try {
            sendQuery()
            return result.await().also { it.failure?.let { failure -> throw failure } }
        } finally {
            pendingQueriesLock.withLock {
                pendingQueries.remove(queryIdentifier)
            }
        }
    }

    private fun tracker(): CheckpointTracker {
        return checkpointTrackerProvider() ?: error(
            "Checkpoints can only be used after the transformer is bound to a router."
        )
    }

    /**
     * Registers a waiter on [contracts] and suspends until [completion] is completed by a validation.
     * The waiter is always removed afterwards, including when the handler is cancelled.
     */
    private suspend fun <T> awaitCheckpoint(
        contracts: List<Contract.Checkpoint>,
        validator: CheckpointValidator<*, *>,
        completion: CompletableDeferred<T>,
    ): T {
        val identifier = IdentifierGenerator.generateIdentifier()
        val tracker = tracker()
        tracker.register(identifier, contracts, validator)
        try {
            // Waiting on a checkpoint gives up the transformer's turn, so its own later messages can validate it.
            return parker.park(completion)
        } finally {
            withContext(NonCancellable) { tracker.remove(identifier) }
        }
    }

    val checkpointHandler: CheckpointHandler by lazy {
        object : CheckpointHandler {

            @ExperimentalTransmissionApi
            override suspend fun CommunicationScope.pauseOn(contract: Contract.Checkpoint.Default) {
                val completion = CompletableDeferred<Unit>()
                val validator = object : CheckpointValidator<Contract.Checkpoint.Default, Unit> {
                    override suspend fun validate(contract: Contract.Checkpoint.Default, args: Unit): Boolean {
                        completion.complete(Unit)
                        return true
                    }
                }
                awaitCheckpoint(listOf(contract), validator, completion)
            }

            @ExperimentalTransmissionApi
            override suspend fun CommunicationScope.pauseOn(
                vararg contract: Contract.Checkpoint.Default
            ) {
                val contractList = contract.toList()
                check(contractList.isNotEmpty()) {
                    "At least one checkpoint should be provided"
                }
                check(contractList.toSet().size == contractList.size) {
                    "All Checkpoint Contracts should be unique"
                }
                val completion = CompletableDeferred<Unit>()
                val validator = object : CheckpointValidator<Contract.Checkpoint.Default, Unit> {
                    private val lock = Mutex()
                    private val remaining = contractList.toMutableSet()

                    override suspend fun validate(contract: Contract.Checkpoint.Default, args: Unit): Boolean {
                        return lock.withLock {
                            remaining.remove(contract)
                            if (remaining.isEmpty()) {
                                completion.complete(Unit)
                                true
                            } else {
                                false
                            }
                        }
                    }
                }
                awaitCheckpoint(contractList, validator, completion)
            }

            @ExperimentalTransmissionApi
            override suspend fun <A : Any> CommunicationScope.pauseOn(
                contract: Contract.Checkpoint.WithArgs<A>
            ): A {
                val completion = CompletableDeferred<A>()
                val validator = object : CheckpointValidator<Contract.Checkpoint.WithArgs<A>, A> {
                    override suspend fun validate(contract: Contract.Checkpoint.WithArgs<A>, args: A): Boolean {
                        completion.complete(args)
                        return true
                    }
                }
                return awaitCheckpoint(listOf(contract), validator, completion)
            }

            override suspend fun validate(contract: Contract.Checkpoint.Default) {
                val tracker = checkpointTrackerProvider() ?: return
                val (identifier, validator) =
                    tracker.claim<Contract.Checkpoint.Default, Unit>(contract) ?: return
                if (validator.validate(contract, Unit)) {
                    tracker.remove(identifier)
                }
            }

            override suspend fun <A : Any> validate(
                contract: Contract.Checkpoint.WithArgs<A>,
                args: A
            ) {
                val tracker = checkpointTrackerProvider() ?: return
                val (identifier, validator) =
                    tracker.claim<Contract.Checkpoint.WithArgs<A>, A>(contract) ?: return
                if (validator.validate(contract, args)) {
                    tracker.remove(identifier)
                }
            }
        }
    }

    val queryHandler: QueryHandler = object : QueryHandler {

        override suspend fun <D : Transmission.Data?> getData(contract: Contract.DataHolder<D>): D {
            val queryIdentifier = IdentifierGenerator.generateIdentifier()
            val result = awaitQueryResult(queryIdentifier) {
                outGoingQuery.send(
                    QueryType.Data(
                        sender = identity.key,
                        contract = contract,
                        queryIdentifier = queryIdentifier
                    )
                )
            } as QueryResult.Data<D>
            return result.data
        }

        override suspend fun <D : Any?> compute(
            contract: Contract.Computation<D>, invalidate: Boolean
        ): D {
            val queryIdentifier = IdentifierGenerator.generateIdentifier()
            val result = awaitQueryResult(queryIdentifier) {
                outGoingQuery.send(
                    QueryType.Computation(
                        sender = identity.key,
                        contract = contract,
                        invalidate = invalidate,
                        queryIdentifier = queryIdentifier
                    )
                )
            } as QueryResult.Computation<D>
            return result.data
        }

        override suspend fun <A : Any, D : Any?> compute(
            contract: Contract.ComputationWithArgs<A, D>, args: A, invalidate: Boolean
        ): D {
            val queryIdentifier = IdentifierGenerator.generateIdentifier()
            val result = awaitQueryResult(queryIdentifier) {
                outGoingQuery.send(
                    QueryType.ComputationWithArgs(
                        sender = identity.key,
                        contract = contract,
                        args = args,
                        invalidate = invalidate,
                        queryIdentifier = queryIdentifier
                    )
                )
            } as QueryResult.Computation<D>
            return result.data
        }

        override suspend fun execute(contract: Contract.Execution) {
            outGoingQuery.send(
                QueryType.Execution(contract = contract)
            )
        }

        override suspend fun <A : Any> execute(
            contract: Contract.ExecutionWithArgs<A>, args: A
        ) {
            outGoingQuery.send(
                QueryType.ExecutionWithArgs(contract = contract, args = args)
            )
        }
    }
}
