package com.yigitozgumus.transmission.shop.inspector

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.lab.Quiet
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmissionviewmodel.RouterViewModel
import com.yigitozgumus.transmissionviewmodel.RouterViewModelConfig

/**
 * A [RouterViewModel] that owns one named router and reports its signals, effects and data to [InspectorLog].
 *
 * @param global joins the global router, so this router exchanges effects and queries with the other
 * registered routers. Routers are isolated unless they opt in.
 */
abstract class InspectedRouterViewModel(
    private val routerName: String,
    transformers: Set<Transformer>,
    global: Boolean,
) : RouterViewModel(
    transformerSet = transformers,
    config = RouterViewModelConfig(
        identity = Contract.identity(routerName),
        registerToGlobalRouter = global,
    ),
) {
    override fun onProcessSignal(signal: Transmission.Signal) = log(EntryKind.Signal, signal)

    override fun onEffect(effect: Transmission.Effect) = log(EntryKind.Effect, effect)

    override fun onData(data: Transmission.Data) = log(EntryKind.Data, data)

    private fun log(kind: EntryKind, transmission: Transmission) {
        if (transmission !is Quiet) InspectorLog.record(routerName, kind, transmission)
    }
}
