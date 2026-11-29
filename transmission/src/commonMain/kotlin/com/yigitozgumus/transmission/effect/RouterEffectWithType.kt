package com.yigitozgumus.transmission.effect

import com.yigitozgumus.transmission.Transmission

@PublishedApi
internal data class RouterEffectWithType<T : Any>(val payload: T) : Transmission.Effect