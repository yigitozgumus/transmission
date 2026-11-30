package com.yigitozgumus.transmission.shop.checkout

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.cart.CartState
import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.Contracts

sealed interface CheckoutSignal : Transmission.Signal {
    data object Start : CheckoutSignal
    data class SubmitAddress(val address: Address) : CheckoutSignal
    data class SubmitPayment(val payment: PaymentDetails) : CheckoutSignal
    data object Cancel : CheckoutSignal
    data object Reset : CheckoutSignal
}

sealed interface CheckoutEffect : Transmission.Effect {
    data class OrderPlaced(val orderId: String, val totalCents: Long) : CheckoutEffect
}

sealed interface CheckoutStep {
    data object Idle : CheckoutStep
    data object Address : CheckoutStep
    data object Payment : CheckoutStep
    data object Placing : CheckoutStep
    data class Confirmed(val orderId: String) : CheckoutStep
}

data class CheckoutState(
    val step: CheckoutStep = CheckoutStep.Idle,
    val cart: CartState? = null,
    val address: Address? = null,
    val message: String? = null,
) : Transmission.Data

object Checkout : Contracts() {
    val state by state(CheckoutState())
}
