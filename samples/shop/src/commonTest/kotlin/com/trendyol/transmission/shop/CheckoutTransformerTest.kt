@file:OptIn(ExperimentalTransmissionApi::class)

package com.trendyol.transmission.shop

import com.trendyol.transmission.ExperimentalTransmissionApi
import com.trendyol.transmission.shop.cart.CartContracts
import com.trendyol.transmission.shop.cart.CartLine
import com.trendyol.transmission.shop.cart.CartState
import com.trendyol.transmission.shop.checkout.CheckoutContracts
import com.trendyol.transmission.shop.checkout.CheckoutEffect
import com.trendyol.transmission.shop.checkout.CheckoutSignal
import com.trendyol.transmission.shop.checkout.CheckoutState
import com.trendyol.transmission.shop.checkout.CheckoutStep
import com.trendyol.transmission.shop.checkout.CheckoutTransformer
import com.trendyol.transmission.shop.checkout.StepInput
import com.trendyol.transmission.shop.data.Address
import com.trendyol.transmission.shop.data.Category
import com.trendyol.transmission.shop.data.FakePaymentGateway
import com.trendyol.transmission.shop.data.PaymentDetails
import com.trendyol.transmission.shop.data.Product
import com.trendyol.transmissiontest.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

class CheckoutTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private val cart = CartState(lines = listOf(CartLine(Product("mug", "Mug", "🍶", Category.Gear, 1800, ""), 2)))
    private val address = Address("Ada", "12 Analytical Way", "London")
    private val goodCard = PaymentDetails("4242 4242 4242 4242", "Ada")
    private val declinedCard = PaymentDetails("4242 4242 4242 0000", "Ada")

    private fun sut() = CheckoutTransformer(FakePaymentGateway(), dispatcher)

    @Test
    fun `address then payment places the order`() {
        sut().test(dispatcher)
            .computation(CartContracts.summary) { cart }
            .checkpointWithArgs(CheckoutContracts.address, StepInput.Submitted(address))
            .checkpointWithArgs(CheckoutContracts.payment, StepInput.Submitted(goodCard))
            .testSignal(CheckoutSignal.Start) {
                val state = lastData<CheckoutState>()!!
                assertEquals(CheckoutStep.Confirmed("TS-1001"), state.step)
                assertEquals(address, state.address)
                assertEquals(CheckoutEffect.OrderPlaced("TS-1001", 3600), lastEffect())
            }
    }

    @Test
    fun `a declined card returns to the payment step`() {
        sut().test(dispatcher)
            .computation(CartContracts.summary) { cart }
            .checkpointWithArgs(CheckoutContracts.address, StepInput.Submitted(address))
            .checkpointWithArgs(CheckoutContracts.payment, StepInput.Submitted(declinedCard))
            .testSignal(CheckoutSignal.Start) {
                val state = lastData<CheckoutState>()!!
                assertEquals(CheckoutStep.Payment, state.step)
                assertEquals("Card declined by the bank", state.message)
            }
    }

    @Test
    fun `cancelling at the address step ends checkout`() {
        sut().test(dispatcher)
            .computation(CartContracts.summary) { cart }
            .checkpointWithArgs(CheckoutContracts.address, StepInput.Cancelled)
            .testSignal(CheckoutSignal.Start) {
                assertEquals(CheckoutState(message = "Checkout cancelled."), lastData<CheckoutState>())
            }
    }

    @Test
    fun `an empty cart cannot be checked out`() {
        sut().test(dispatcher)
            .computation(CartContracts.summary) { CartState() }
            .testSignal(CheckoutSignal.Start) {
                assertEquals(CheckoutState(message = "Your cart is empty."), lastData<CheckoutState>())
            }
    }
}
