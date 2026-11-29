package com.yigitozgumus.transmission.router

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.request.Contract

internal data class TransmissionEnvelope<out T : Transmission>(
    val payload: T,
    val source: Contract.Identity? = null,
    val target: Contract.Identity? = null,
    val dataHolder: Contract.DataHolder<*>? = null,
    val transmissionId: TransmissionId<*>? = null,
    val originRouter: String? = null,
)
