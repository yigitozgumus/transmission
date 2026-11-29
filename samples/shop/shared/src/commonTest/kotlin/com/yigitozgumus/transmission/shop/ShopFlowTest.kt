package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.global
import com.yigitozgumus.transmission.router
import com.yigitozgumus.transmission.state
import com.yigitozgumus.transmission.shop.cart.Cart
import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.cart.CartSignal
import com.yigitozgumus.transmission.shop.cart.CartState
import com.yigitozgumus.transmission.shop.cart.cartTransformer
import com.yigitozgumus.transmission.shop.cart.promotionTransformer
import com.yigitozgumus.transmission.shop.catalog.CatalogSignal
import com.yigitozgumus.transmission.shop.catalog.catalogTransformer
import com.yigitozgumus.transmission.shop.checkout.Checkout
import com.yigitozgumus.transmission.shop.checkout.CheckoutSignal
import com.yigitozgumus.transmission.shop.checkout.CheckoutState
import com.yigitozgumus.transmission.shop.checkout.CheckoutStep
import com.yigitozgumus.transmission.shop.checkout.checkoutTransformer
import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.FakePaymentGateway
import com.yigitozgumus.transmission.shop.data.FakeProductRepository
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.shop.lab.counterTransformer
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The shop routers working together through the global router, as they do in the app. Routers are created from
 * the test's backgroundScope, so they are cleared when the test ends.
 */
class ShopFlowTest {

    private val dispatcher = StandardTestDispatcher()

    @Test
    fun `catalog, cart and checkout cooperate across routers`() = runTest(dispatcher) {
        val catalog = backgroundScope.router("catalog", catalogTransformer(FakeProductRepository(), dispatcher)) {
            global(); addDispatcher(dispatcher)
        }
        val cart = backgroundScope.router("cart", cartTransformer(dispatcher), promotionTransformer(dispatcher)) {
            global(); addDispatcher(dispatcher)
        }
        val checkout = backgroundScope.router("checkout", checkoutTransformer(FakePaymentGateway(), dispatcher)) {
            global(); addDispatcher(dispatcher)
        }
        val cartState = cart.state(Cart.state, CartState())
        val checkoutState = checkout.state(Checkout.state, CheckoutState())

        catalog.process(CatalogSignal.Load)
        catalog.process(CatalogSignal.AddToCart("espresso"))
        catalog.process(CatalogSignal.AddToCart("espresso"))
        catalog.process(CatalogSignal.AddToCart("cookie"))
        cart.process(CartSignal.ApplyPromo("SAVE10"))
        advanceUntilIdle()

        assertEquals(3, cartState.value.itemCount)
        assertEquals((2 * 1450 + 250) * 90 / 100L, cartState.value.totalCents)

        checkout.process(CheckoutSignal.Start)
        checkout.process(CheckoutSignal.SubmitAddress(Address("Ada", "12 Analytical Way", "London")))
        checkout.process(CheckoutSignal.SubmitPayment(PaymentDetails("4242 4242 4242 4242", "Ada")))
        advanceUntilIdle()

        assertEquals(CheckoutStep.Confirmed("TS-1001"), checkoutState.value.step)
        assertEquals(0, cartState.value.itemCount)
    }

    @Test
    fun `an isolated router cannot reach the cart`() = runTest(dispatcher) {
        val cart = backgroundScope.router("cart", cartTransformer(dispatcher)) { global(); addDispatcher(dispatcher) }
        backgroundScope.router("catalog", catalogTransformer(FakeProductRepository(), dispatcher)) {
            global(); addDispatcher(dispatcher)
        }
        val lab = backgroundScope.router("lab", counterTransformer(dispatcher)) { addDispatcher(dispatcher) }
        val cartState = cart.state(Cart.state, CartState())

        lab.process(CartEffect.AddItem("espresso"))
        advanceUntilIdle()

        assertEquals(0, cartState.value.itemCount)
    }
}
