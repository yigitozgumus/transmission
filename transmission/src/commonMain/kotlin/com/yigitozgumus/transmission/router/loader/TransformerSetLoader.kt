package com.yigitozgumus.transmission.router.loader

import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.router.TransmissionRouter

interface TransformerSetLoader {
    /**
     * This method loads the transformer set to the [TransmissionRouter]
     */
    suspend fun load(): Set<Transformer>
}
