package com.yigitozgumus.transmission.transformer.checkpoint

import com.yigitozgumus.transmission.InternalTransmissionApi
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tracks handlers suspended on checkpoints.
 *
 * Every checkpoint contract keeps a FIFO queue of waiting handlers. A validation claims the oldest waiter of
 * that contract, so concurrent waiters on the same contract are released one per validation, in arrival order.
 * All state is guarded by a single lock because waiters and validators run on different transformers.
 */
@OptIn(InternalTransmissionApi::class)
internal class CheckpointTracker {
    private val lock = Mutex()
    private val waiters: MutableMap<Contract.Checkpoint, ArrayDeque<String>> = mutableMapOf()
    private val validators: MutableMap<String, CheckpointValidator<*, *>> = mutableMapOf()

    suspend fun register(
        identifier: String,
        contracts: List<Contract.Checkpoint>,
        validator: CheckpointValidator<*, *>,
    ) {
        lock.withLock {
            validators[identifier] = validator
            contracts.forEach { contract ->
                waiters.getOrPut(contract) { ArrayDeque() }.addLast(identifier)
            }
        }
    }

    /**
     * Removes the oldest waiter of [contract] from that contract's queue and returns it with its validator.
     * Returns null when nobody is waiting on [contract].
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun <C : Contract.Checkpoint, A : Any> claim(
        contract: Contract.Checkpoint,
    ): Pair<String, CheckpointValidator<C, A>>? {
        return lock.withLock {
            val queue = waiters[contract] ?: return@withLock null
            while (queue.isNotEmpty()) {
                val identifier = queue.removeFirst()
                val validator = validators[identifier] as? CheckpointValidator<C, A> ?: continue
                if (queue.isEmpty()) waiters.remove(contract)
                return@withLock identifier to validator
            }
            waiters.remove(contract)
            null
        }
    }

    /** Forgets a waiter entirely: after it resumed, or when its handler was cancelled. */
    suspend fun remove(identifier: String) {
        lock.withLock {
            validators.remove(identifier)
            val iterator = waiters.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                entry.value.remove(identifier)
                if (entry.value.isEmpty()) iterator.remove()
            }
        }
    }
}
