package com.yigitozgumus.transmission.shop.checkout

import com.yigitozgumus.transmission.awaitSignal
import com.yigitozgumus.transmission.shop.cart.Cart
import com.yigitozgumus.transmission.shop.data.PaymentDeclinedException
import com.yigitozgumus.transmission.shop.data.PaymentGateway
import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * The whole checkout is one handler that reads top to bottom: it waits for the address, then for the payment (again
 * after each declined card), then places the order.
 *
 * While the handler waits in `awaitSignal`, it gives up its turn, and the next matching message goes straight to it.
 */
fun checkoutTransformer(
    paymentGateway: PaymentGateway,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) = transformer(Checkout, dispatcher) {
    val state = state(Checkout.state, CheckoutState())
    fun cancelled() { state.value = CheckoutState(message = "Checkout cancelled.") }

    accepts<CheckoutSignal.SubmitAddress>()
    accepts<CheckoutSignal.SubmitPayment>()
    accepts<CheckoutSignal.Cancel>()

    on<CheckoutSignal.Start> {
        if (state.value.step != CheckoutStep.Idle) return@on
        val cart = Cart.summary()                               // reads the cart router
        if (cart.lines.isEmpty()) return@on run { state.value = CheckoutState(message = "Your cart is empty.") }
        state.value = CheckoutState(step = CheckoutStep.Address, cart = cart)

        val address = awaitSignal<CheckoutSignal.SubmitAddress>(cancelOn = CheckoutSignal.Cancel::class)
            ?.address ?: return@on cancelled()
        state.update { it.copy(step = CheckoutStep.Payment, address = address) }

        while (true) {
            val payment = awaitSignal<CheckoutSignal.SubmitPayment>(cancelOn = CheckoutSignal.Cancel::class)
                ?.payment ?: return@on cancelled()
            state.update { it.copy(step = CheckoutStep.Placing, message = null) }
            val orderId = try {
                paymentGateway.charge(payment, cart.totalCents)
            } catch (declined: PaymentDeclinedException) {
                state.update { it.copy(step = CheckoutStep.Payment, message = declined.message) }
                continue
            }
            Cart.clear()                                        // empties the cart in the cart router
            publish(CheckoutEffect.OrderPlaced(orderId, cart.totalCents))
            state.update { it.copy(step = CheckoutStep.Confirmed(orderId)) }
            return@on
        }
    }

    on<CheckoutSignal.Reset> {
        val step = state.value.step
        if (step is CheckoutStep.Confirmed || step == CheckoutStep.Idle) state.value = CheckoutState()
    }
}
