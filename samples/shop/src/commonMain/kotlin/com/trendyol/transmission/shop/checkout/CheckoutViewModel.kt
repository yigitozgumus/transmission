package com.trendyol.transmission.shop.checkout

import com.trendyol.transmission.shop.data.Address
import com.trendyol.transmission.shop.data.PaymentDetails
import com.trendyol.transmission.shop.inspector.InspectedRouterViewModel
import kotlinx.coroutines.flow.StateFlow

class CheckoutViewModel(
    checkoutTransformer: CheckoutTransformer,
) : InspectedRouterViewModel("checkout-router", setOf(checkoutTransformer), global = true) {

    val state: StateFlow<CheckoutState> = streamDataAsState(CheckoutContracts.state, CheckoutState())

    fun start() = processSignal(CheckoutSignal.Start)
    fun submitAddress(address: Address) = processSignal(CheckoutSignal.SubmitAddress(address))
    fun submitPayment(payment: PaymentDetails) = processSignal(CheckoutSignal.SubmitPayment(payment))
    fun cancel() = processSignal(CheckoutSignal.Cancel)
    fun reset() = processSignal(CheckoutSignal.Reset)
}
