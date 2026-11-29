package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.cart.Cart
import com.yigitozgumus.transmission.shop.cart.CartLine
import com.yigitozgumus.transmission.shop.cart.CartState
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

class CheckoutTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private val cart = CartState(lines = listOf(CartLine(Product("mug", "Mug", "🍶", Category.Gear, 1800, ""), 2)))
    private val address = Address("Ada", "12 Analytical Way", "London")
    private val goodCard = PaymentDetails("4242 4242 4242 4242", "Ada")
    private val declinedCard = PaymentDetails("4242 4242 4242 0000", "Ada")

    private fun sut() = checkoutTransformer(FakePaymentGateway(), dispatcher)

    @Test
    fun `address then payment places the order`() {
        sut().test(dispatcher)
            .computation(Cart.summary.contract) { cart }
            .withInitialProcessing(CheckoutSignal.Start, CheckoutSignal.SubmitAddress(address))
            .testSignal(CheckoutSignal.SubmitPayment(goodCard)) {
                val state = lastData<CheckoutState>()!!
                assertEquals(CheckoutStep.Confirmed("TS-1001"), state.step)
                assertEquals(address, state.address)
                assertEquals(CheckoutEffect.OrderPlaced("TS-1001", 3600), lastEffect())
            }
    }

    @Test
    fun `a declined card returns to the payment step`() {
        sut().test(dispatcher)
            .computation(Cart.summary.contract) { cart }
            .withInitialProcessing(CheckoutSignal.Start, CheckoutSignal.SubmitAddress(address))
            .testSignal(CheckoutSignal.SubmitPayment(declinedCard)) {
                val state = lastData<CheckoutState>()!!
                assertEquals(CheckoutStep.Payment, state.step)
                assertEquals("Card declined by the bank", state.message)
            }
    }

    @Test
    fun `a declined card can be retried`() {
        sut().test(dispatcher)
            .computation(Cart.summary.contract) { cart }
            .withInitialProcessing(
                CheckoutSignal.Start,
                CheckoutSignal.SubmitAddress(address),
                CheckoutSignal.SubmitPayment(declinedCard),
            )
            .testSignal(CheckoutSignal.SubmitPayment(goodCard)) {
                assertEquals(CheckoutStep.Confirmed("TS-1001"), lastData<CheckoutState>()!!.step)
            }
    }

    @Test
    fun `cancelling at the address step ends checkout`() {
        sut().test(dispatcher)
            .computation(Cart.summary.contract) { cart }
            .withInitialProcessing(CheckoutSignal.Start)
            .testSignal(CheckoutSignal.Cancel) {
                assertEquals(CheckoutState(message = "Checkout cancelled."), lastData<CheckoutState>())
            }
    }

    @Test
    fun `an empty cart cannot be checked out`() {
        sut().test(dispatcher)
            .computation(Cart.summary.contract) { CartState() }
            .testSignal(CheckoutSignal.Start) {
                assertEquals(CheckoutState(message = "Your cart is empty."), lastData<CheckoutState>())
            }
    }
}
