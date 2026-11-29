package com.yigitozgumus.transmission.transformer.handler

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionId
import kotlin.reflect.KClass

@PublishedApi
internal class RouteRegistry<T : Transmission> {
    private val ids = mutableMapOf<KClass<out T>, StackedLambda<T>>()
    private val keyedIds = mutableMapOf<TransmissionId<*>, StackedLambda<T>>()

    internal var frozen: Boolean = false

    @PublishedApi
    internal fun checkMutable() {
        check(!frozen) {
            "Handlers cannot be changed after the transformer is bound to a router. " +
                "Register all handlers before the router initializes."
        }
    }

    fun clear() {
        checkMutable()
        ids.clear()
        keyedIds.clear()
    }

    fun registeredTypes(): Set<KClass<out T>> {
        return ids.keys
    }

    fun transmissionIds(): Set<TransmissionId<*>> {
        return keyedIds.keys
    }

    @PublishedApi
    internal fun register(type: KClass<out T>, lambda: TransmissionLambda<T>) {
        checkMutable()
        ids[type] = StackedLambda<T>().also { it.addOperation(lambda) }
    }

    @PublishedApi
    internal fun register(transmissionId: TransmissionId<out T>, lambda: TransmissionLambda<T>) {
        checkMutable()
        keyedIds[transmissionId] = StackedLambda<T>().also { it.addOperation(lambda) }
    }

    @PublishedApi
    internal fun extend(type: KClass<out T>, lambda: TransmissionLambda<T>) {
        checkMutable()
        ids[type] = ids[type]
            ?.also { it.addOperation(lambda) }
            ?: StackedLambda<T>().also { it.addOperation(lambda) }
    }

    @PublishedApi
    internal fun extend(transmissionId: TransmissionId<out T>, lambda: TransmissionLambda<T>) {
        checkMutable()
        keyedIds[transmissionId] = keyedIds[transmissionId]
            ?.also { it.addOperation(lambda) }
            ?: StackedLambda<T>().also { it.addOperation(lambda) }
    }

    suspend fun dispatch(scope: CommunicationScope, transmission: T, transmissionId: TransmissionId<*>? = null) {
        transmissionId?.let { keyedIds[it]?.execute(scope, transmission) }
            ?: ids[transmission::class]?.execute(scope, transmission)
    }
}
