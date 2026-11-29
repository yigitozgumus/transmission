package com.yigitozgumus.transmission.router

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.request.ContractNotFoundException
import com.yigitozgumus.transmission.transformer.request.QueryHandler
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException

/**
 * Answers queries for a router without messaging.
 *
 * - Data queries read the owner's storage directly.
 * - Computations run in the caller's coroutine, outside the owner's mailbox; they should only read state.
 * - Executions are handed to the owner's mailbox synchronously, so they keep call order and run serialized with
 *   the owner's handlers.
 *
 * Owners are found through an index built at initialization, falling back to a scan for contracts registered later.
 * When no local transformer owns a contract, the first other globally registered router that does answers it.
 */
internal class QueryManager(
    private val routerRef: TransmissionRouter,
) {

    internal enum class Kind(val label: String) {
        DataHolder("dataHolder"),
        Computation("computation"),
        Execution("execution"),
    }

    @Volatile
    private var dataOwners: Map<String, Transformer> = emptyMap()

    @Volatile
    private var computationOwners: Map<String, Transformer> = emptyMap()

    @Volatile
    private var executionOwners: Map<String, Transformer> = emptyMap()

    fun buildOwnerIndex(transformers: Collection<Transformer>) {
        dataOwners = transformers.ownersBy { it.storage.holderKeys() }
        computationOwners = transformers.ownersBy { it.storage.computationKeys() }
        executionOwners = transformers.ownersBy { it.storage.executionKeys() }
    }

    private inline fun Collection<Transformer>.ownersBy(keys: (Transformer) -> Set<String>): Map<String, Transformer> {
        val owners = LinkedHashMap<String, Transformer>()
        forEach { transformer -> keys(transformer).forEach { key -> owners.getOrPut(key) { transformer } } }
        return owners
    }

    internal fun ownerOf(kind: Kind, key: String): Transformer? {
        return when (kind) {
            Kind.DataHolder -> dataOwners[key]
                ?: routerRef.transformerSet.find { it.storage.isHolderDataDefined(key) }

            Kind.Computation -> computationOwners[key]
                ?: routerRef.transformerSet.find { it.storage.hasComputation(key) }

            Kind.Execution -> executionOwners[key]
                ?: routerRef.transformerSet.find { it.storage.hasExecution(key) }
        }
    }

    private fun remoteRouter(kind: Kind, key: String, allowGlobal: Boolean): TransmissionRouter? {
        return if (allowGlobal) GlobalTransmissionRouter.resolverFor(routerRef, kind, key) else null
    }

    private fun notFound(kind: Kind, key: String, debugName: String?) =
        ContractNotFoundException(contractType = kind.label, contractName = debugName?.let { "$it ($key)" } ?: key)

    @Suppress("UNCHECKED_CAST")
    internal fun <D : Transmission.Data?> getData(contract: Contract.DataHolder<D>, allowGlobal: Boolean = true): D {
        val owner = ownerOf(Kind.DataHolder, contract.key)
            ?: return remoteRouter(Kind.DataHolder, contract.key, allowGlobal)
                ?.queryManager?.getData(contract, allowGlobal = false)
                ?: throw notFound(Kind.DataHolder, contract.key, contract.debugName)
        return owner.storage.getHolderDataByKey(contract.key) as D
    }

    @Suppress("UNCHECKED_CAST")
    internal suspend fun <D : Any?> compute(
        contract: Contract.Computation<D>,
        invalidate: Boolean,
        allowGlobal: Boolean = true,
    ): D {
        val owner = ownerOf(Kind.Computation, contract.key)
            ?: return remoteRouter(Kind.Computation, contract.key, allowGlobal)
                ?.queryManager?.compute(contract, invalidate, allowGlobal = false)
                ?: throw notFound(Kind.Computation, contract.key, contract.debugName)
        return owner.runComputation {
            storage.getComputationByKey(contract.key)?.getResult(communicationScope, invalidate)
        } as D
    }

    @Suppress("UNCHECKED_CAST")
    internal suspend fun <A : Any, D : Any?> compute(
        contract: Contract.ComputationWithArgs<A, D>,
        args: A,
        invalidate: Boolean,
        allowGlobal: Boolean = true,
    ): D {
        val owner = ownerOf(Kind.Computation, contract.key)
            ?: return remoteRouter(Kind.Computation, contract.key, allowGlobal)
                ?.queryManager?.compute(contract, args, invalidate, allowGlobal = false)
                ?: throw notFound(Kind.Computation, contract.key, contract.debugName)
        return owner.runComputation {
            storage.getComputationByKey<A>(contract.key)?.getResult(communicationScope, invalidate, args)
        } as D
    }

    /** Runs a computation for its owner; a failure is reported to the owner and rethrown to the caller. */
    private suspend inline fun Transformer.runComputation(block: Transformer.() -> Any?): Any? {
        try {
            return block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            reportError(throwable)
            throw throwable
        }
    }

    internal fun execute(contract: Contract.Execution, allowGlobal: Boolean = true) {
        val owner = ownerOf(Kind.Execution, contract.key)
        if (owner == null) {
            remoteRouter(Kind.Execution, contract.key, allowGlobal)?.queryManager?.execute(contract, allowGlobal = false)
            return
        }
        owner.enqueueExecution {
            owner.storage.getExecutionByKey(contract.key)?.execute(owner.communicationScope)
        }
    }

    internal fun <A : Any> execute(contract: Contract.ExecutionWithArgs<A>, args: A, allowGlobal: Boolean = true) {
        val owner = ownerOf(Kind.Execution, contract.key)
        if (owner == null) {
            remoteRouter(Kind.Execution, contract.key, allowGlobal)
                ?.queryManager?.execute(contract, args, allowGlobal = false)
            return
        }
        owner.enqueueExecution {
            owner.storage.getExecutionByKey<A>(contract.key)?.execute(owner.communicationScope, args)
        }
    }

    /** Query access for code outside transformers, exposed as [TransmissionRouter.queryHelper]. */
    val handler: QueryHandler = object : QueryHandler {
        override suspend fun <D : Transmission.Data?> getData(contract: Contract.DataHolder<D>): D =
            this@QueryManager.getData(contract)

        override suspend fun <D : Any?> compute(contract: Contract.Computation<D>, invalidate: Boolean): D =
            this@QueryManager.compute(contract, invalidate)

        override suspend fun <A : Any, D : Any?> compute(
            contract: Contract.ComputationWithArgs<A, D>,
            args: A,
            invalidate: Boolean,
        ): D = this@QueryManager.compute(contract, args, invalidate)

        override suspend fun execute(contract: Contract.Execution) =
            this@QueryManager.execute(contract)

        override suspend fun <A : Any> execute(contract: Contract.ExecutionWithArgs<A>, args: A) =
            this@QueryManager.execute(contract, args)
    }
}
