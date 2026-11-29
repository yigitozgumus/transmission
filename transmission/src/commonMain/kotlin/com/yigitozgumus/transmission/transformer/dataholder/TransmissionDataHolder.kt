package com.yigitozgumus.transmission.transformer.dataholder

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionEnvelope
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

/**
 * Interface for managing mutable state within transformers in a thread-safe manner.
 *
 * TransmissionDataHolder provides state management capabilities for transformers, allowing
 * safe concurrent access and modification of transformer-specific data. The holder automatically
 * handles synchronization and can optionally publish updates to the router's data stream.
 *
 * @param T The type of data being held, must extend [Transmission.Data] or be nullable
 *
 * @see dataHolder for creating instances
 */
interface TransmissionDataHolder<T : Transmission.Data?> {
    /**
     * Gets the current value held by this data holder.
     *
     * This operation is thread-safe and returns the most recent value.
     *
     * @return The current value of type [T]
     *
     * Example usage:
     * ```kotlin
     * val currentUser = userState.getValue()
     * if (currentUser.isLoggedIn) {
     *     // Handle logged in state
     * }
     * ```
     */
    fun getValue(): T

    /**
     * Updates the held value using the provided updater function.
     *
     * This method applies the updater function to the current value and stores the result.
     * The operation is thread-safe and atomic. If `publishUpdates` was enabled during creation,
     * the updated value will be automatically sent to the router's data stream.
     *
     * @param updater Function that takes the current value and returns the new value
     *
     * Example usage:
     * ```kotlin
     * userState.update { currentState ->
     *     currentState.copy(isLoggedIn = true, user = newUser)
     * }
     * ```
     */
    suspend fun update(updater: (T) -> @UnsafeVariance T)

    /**
     * Updates the held value and returns the new value atomically.
     *
     * This method combines [update] and [getValue] operations in a single atomic operation.
     * It applies the updater function and returns the resulting value, ensuring consistency
     * in concurrent scenarios.
     *
     * @param updater Function that takes the current value and returns the new value
     * @return The new value after applying the updater function
     *
     * Example usage:
     * ```kotlin
     * val newUserState = userState.updateAndGet { currentState ->
     *     currentState.copy(loginAttempts = currentState.loginAttempts + 1)
     * }
     *
     * if (newUserState.loginAttempts > maxAttempts) {
     *     // Handle too many login attempts
     * }
     * ```
     */
    suspend fun updateAndGet(updater: (T) -> @UnsafeVariance T): T
}

internal class TransmissionDataHolderImpl<T : Transmission.Data?>(
    private val initialValue: T,
    private val publishUpdates: Boolean,
    private val transformer: Transformer,
    private val contract: Contract.DataHolder<T>
) : TransmissionDataHolder<T>, PublishesInitialValue {

    private val holder = MutableStateFlow(initialValue)

    override fun getValue(): T {
        return holder.value
    }

    override suspend fun updateAndGet(updater: (T) -> T): T {
        return holder.updateAndGet(updater)
    }

    init {
        transformer.run {
            storage.updateHolderDataReferenceToTrack(contract.key, contract.debugName)
            if (initialValue != null) {
                storage.updateHolderData(initialValue, contract.key)
            }
            dataHolders.add(this@TransmissionDataHolderImpl)
        }
    }

    override suspend fun update(updater: (T) -> @UnsafeVariance T) {
        val holderData = holder.updateAndGet(updater) ?: return
        with(transformer) {
            storage.updateHolderData(holderData, contract.key)
            if (publishUpdates) publish(holderData)
        }
    }

    /** Publishes the current value when the transformer binds to a router, before any message is processed. */
    override fun publishCurrentValue() {
        if (!publishUpdates) return
        val current = holder.value ?: return
        publish(current)
    }

    private fun publish(data: Transmission.Data) {
        transformer.emitData(
            TransmissionEnvelope(
                payload = data,
                source = transformer.identity,
                dataHolder = contract,
            )
        )
    }
}

/** State owned by a transformer whose current value is published when the transformer binds to a router. */
internal interface PublishesInitialValue {
    fun publishCurrentValue()
}
