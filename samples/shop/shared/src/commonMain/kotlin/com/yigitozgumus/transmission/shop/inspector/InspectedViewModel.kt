package com.yigitozgumus.transmission.shop.inspector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.global
import com.yigitozgumus.transmission.router
import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamEffect
import com.yigitozgumus.transmission.shop.lab.Quiet
import com.yigitozgumus.transmission.transformer.Transformer
import kotlinx.coroutines.launch

/**
 * A plain [ViewModel] that owns one named router, cleared with [viewModelScope], and reports what flows through it
 * to [InspectorLog].
 *
 * @param global joins the global router, so this router exchanges effects and queries with the other registered
 * routers. Routers are isolated unless they opt in.
 */
abstract class InspectedViewModel(
    private val routerName: String,
    global: Boolean,
    vararg transformers: Transformer,
) : ViewModel() {

    protected val router: TransmissionRouter = viewModelScope.router(routerName, *transformers) {
        if (global) global()
    }

    init {
        viewModelScope.launch { router.streamData().collect { log(EntryKind.Data, it) } }
        viewModelScope.launch { router.streamEffect().collect { log(EntryKind.Effect, it) } }
    }

    /** Processes [signal] and records it in the inspector. */
    protected fun send(signal: Transmission.Signal) {
        log(EntryKind.Signal, signal)
        router.process(signal)
    }

    /** Processes [effect]; the inspector records it when the router publishes it. */
    protected fun send(effect: Transmission.Effect) = router.process(effect)

    private fun log(kind: EntryKind, transmission: Transmission) {
        if (transmission !is Quiet) InspectorLog.record(routerName, kind, transmission)
    }
}
