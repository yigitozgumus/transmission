package com.yigitozgumus.transmission.effect

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionEnvelope
import com.yigitozgumus.transmission.transformer.request.Contract

internal data class WrappedEffect(
    val envelope: TransmissionEnvelope<Transmission.Effect>
) {
    constructor(
        effect: Transmission.Effect,
        identity: Contract.Identity? = null
    ) : this(
        TransmissionEnvelope(
            payload = effect,
            target = identity,
        )
    )

    val effect: Transmission.Effect
        get() = envelope.payload

    val identity: Contract.Identity?
        get() = envelope.target
}
