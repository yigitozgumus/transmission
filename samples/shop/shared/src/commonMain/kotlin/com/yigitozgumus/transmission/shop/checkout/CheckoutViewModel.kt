package com.yigitozgumus.transmission.shop.checkout

import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.shop.inspector.InspectedRouterViewModel
import com.yigitozgumus.transmission.transformer.Transformer
import kotlinx.coroutines.flow.StateFlow

class CheckoutViewModel(
    checkoutTransformer: Transformer,
) : InspectedRouterViewModel("checkout-router", setOf(checkoutTransformer), global = true) {

    val state: StateFlow<CheckoutState> = streamDataAsState(Checkout.state.contract, CheckoutState())

    fun start() = processSignal(CheckoutSignal.Start)
    fun submitAddress(address: Address) = processSignal(CheckoutSignal.SubmitAddress(address))
    fun submitPayment(payment: PaymentDetails) = processSignal(CheckoutSignal.SubmitPayment(payment))
    fun cancel() = processSignal(CheckoutSignal.Cancel)
    fun reset() = processSignal(CheckoutSignal.Reset)
}
