package com.yigitozgumus.transmission.shop.checkout

import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.shop.inspector.InspectedViewModel
import com.yigitozgumus.transmission.state
import com.yigitozgumus.transmission.transformer.Transformer

class CheckoutViewModel(checkout: Transformer) : InspectedViewModel("checkout-router", global = true, checkout) {

    val state = router.state(Checkout.state, CheckoutState())

    fun start() = send(CheckoutSignal.Start)
    fun submitAddress(address: Address) = send(CheckoutSignal.SubmitAddress(address))
    fun submitPayment(payment: PaymentDetails) = send(CheckoutSignal.SubmitPayment(payment))
    fun cancel() = send(CheckoutSignal.Cancel)
    fun reset() = send(CheckoutSignal.Reset)
}
