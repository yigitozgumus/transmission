package com.trendyol.transmission.shop.checkout

import com.trendyol.transmission.Transmission
import com.trendyol.transmission.shop.cart.CartState
import com.trendyol.transmission.shop.data.Address
import com.trendyol.transmission.shop.data.PaymentDetails
import com.trendyol.transmission.transformer.request.Contract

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

/** What the user hands to a waiting checkout step: their input, or a request to stop. */
sealed interface StepInput<out T : Any> {
    data class Submitted<T : Any>(val value: T) : StepInput<T>
    data object Cancelled : StepInput<Nothing>
}

object CheckoutContracts {
    val identity = Contract.identity("checkout")
    val state = Contract.dataHolder<CheckoutState>("checkoutState")
    val address = Contract.checkpointWithArgs<StepInput<Address>>("address")
    val payment = Contract.checkpointWithArgs<StepInput<PaymentDetails>>("payment")
}
