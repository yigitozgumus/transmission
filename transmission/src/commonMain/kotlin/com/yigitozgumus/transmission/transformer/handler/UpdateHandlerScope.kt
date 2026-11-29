package com.yigitozgumus.transmission.transformer.handler

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionId
import com.yigitozgumus.transmission.transformer.Transformer

class UpdateHandlerScope internal constructor(val handlerRegistry: HandlerRegistry)

fun Handlers.update(
    transformer: Transformer,
    scope: UpdateHandlerScope.() -> Unit = {}
): Handlers {
    UpdateHandlerScope(transformer.handlerRegistry).apply(scope)
    return Handlers()
}

inline fun <reified T : Transmission.Effect> UpdateHandlerScope.extendEffect(
    noinline lambda: suspend CommunicationScope.(effect: T) -> Unit
) {
    handlerRegistry.extendEffect<T>(lambda)
}

fun <T : Transmission.Effect> UpdateHandlerScope.extendEffect(
    transmissionId: TransmissionId<T>,
    lambda: suspend CommunicationScope.(effect: T) -> Unit,
) {
    handlerRegistry.extendEffect(transmissionId, lambda)
}

inline fun <reified T : Transmission.Signal> UpdateHandlerScope.extendSignal(
    noinline lambda: suspend CommunicationScope.(signal: T) -> Unit
) {
    handlerRegistry.extendSignal<T>(lambda)
}

fun <T : Transmission.Signal> UpdateHandlerScope.extendSignal(
    transmissionId: TransmissionId<T>,
    lambda: suspend CommunicationScope.(signal: T) -> Unit,
) {
    handlerRegistry.extendSignal(transmissionId, lambda)
}

inline fun <reified T : Transmission.Effect> UpdateHandlerScope.overrideEffect(
    noinline lambda: suspend CommunicationScope.(effect: T) -> Unit
) {
    handlerRegistry.effect<T>(lambda)
}

fun <T : Transmission.Effect> UpdateHandlerScope.overrideEffect(
    transmissionId: TransmissionId<T>,
    lambda: suspend CommunicationScope.(effect: T) -> Unit,
) {
    handlerRegistry.effect(transmissionId, lambda)
}

inline fun <reified T : Transmission.Signal> UpdateHandlerScope.overrideSignal(
    noinline lambda: suspend CommunicationScope.(signal: T) -> Unit
) {
    handlerRegistry.signal<T>(lambda)
}

fun <T : Transmission.Signal> UpdateHandlerScope.overrideSignal(
    transmissionId: TransmissionId<T>,
    lambda: suspend CommunicationScope.(signal: T) -> Unit,
) {
    handlerRegistry.signal(transmissionId, lambda)
}
