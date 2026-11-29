package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.cart.Cart
import com.yigitozgumus.transmission.shop.cart.CartLine
import com.yigitozgumus.transmission.shop.cart.CartState
import com.yigitozgumus.transmission.shop.checkout.Checkout
import com.yigitozgumus.transmission.shop.checkout.CheckoutEffect
import com.yigitozgumus.transmission.shop.checkout.CheckoutSignal
import com.yigitozgumus.transmission.shop.checkout.CheckoutState
import com.yigitozgumus.transmission.shop.checkout.CheckoutStep
import com.yigitozgumus.transmission.shop.checkout.checkoutTransformer
import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.data.FakePaymentGateway
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmissiontest.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tests read as the user's actions in order: send what they do, then check what checkout produced. */
class CheckoutTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private val cart = CartState(lines = listOf(CartLine(Product("mug", "Mug", "🍶", Category.Gear, 1800, ""), 2)))
    private val address = Address("Ada", "12 Analytical Way", "London")
    private val goodCard = PaymentDetails("4242 4242 4242 4242", "Ada")
    private val declinedCard = PaymentDetails("4242 4242 4242 0000", "Ada")

    private fun sut() = checkoutTransformer(FakePaymentGateway(), dispatcher)

    @Test
    fun `address then payment places the order and empties the cart`() = sut().test(dispatcher) {
        fake(Cart.summary) { cart }
        val clearCart = fake(Cart.clear)

        send(CheckoutSignal.Start)
        send(CheckoutSignal.SubmitAddress(address))
        send(CheckoutSignal.SubmitPayment(goodCard))

        val state = awaitState(Checkout.state)
        assertEquals(CheckoutStep.Confirmed("TS-1001"), state.step)
        assertEquals(address, state.address)
        assertEquals(CheckoutEffect.OrderPlaced("TS-1001", 3600), awaitEffect<CheckoutEffect.OrderPlaced>())
        assertEquals(1, clearCart.calls)
    }

    @Test
    fun `a declined card returns to the payment step, and a retry succeeds`() = sut().test(dispatcher) {
        fake(Cart.summary) { cart }
        fake(Cart.clear)

        send(CheckoutSignal.Start)
        send(CheckoutSignal.SubmitAddress(address))
        send(CheckoutSignal.SubmitPayment(declinedCard))
        val declined = awaitState(Checkout.state)
        assertEquals(CheckoutStep.Payment, declined.step)
        assertEquals("Card declined by the bank", declined.message)

        send(CheckoutSignal.SubmitPayment(goodCard))
        assertEquals(CheckoutStep.Confirmed("TS-1001"), awaitState(Checkout.state).step)
    }

    @Test
    fun `cancelling at the address step ends checkout`() = sut().test(dispatcher) {
        fake(Cart.summary) { cart }

        send(CheckoutSignal.Start)
        send(CheckoutSignal.Cancel)

        assertEquals(CheckoutState(message = "Checkout cancelled."), awaitState(Checkout.state))
        expectNoEffects()
    }

    @Test
    fun `an empty cart cannot be checked out`() = sut().test(dispatcher) {
        fake(Cart.summary) { CartState() }

        send(CheckoutSignal.Start)

        assertEquals(CheckoutState(message = "Your cart is empty."), awaitState(Checkout.state))
    }
}
