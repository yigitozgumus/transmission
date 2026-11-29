package com.trendyol.transmission.shop

import com.trendyol.transmission.router.TransmissionRouter
import com.trendyol.transmission.router.builder.TransmissionRouter
import com.trendyol.transmission.shop.cart.CartContracts
import com.trendyol.transmission.shop.cart.CartSignal
import com.trendyol.transmission.shop.cart.CartTransformer
import com.trendyol.transmission.shop.cart.PromotionTransformer
import com.trendyol.transmission.shop.catalog.CatalogSignal
import com.trendyol.transmission.shop.catalog.CatalogTransformer
import com.trendyol.transmission.shop.checkout.CheckoutContracts
import com.trendyol.transmission.shop.checkout.CheckoutSignal
import com.trendyol.transmission.shop.checkout.CheckoutStep
import com.trendyol.transmission.shop.checkout.CheckoutTransformer
import com.trendyol.transmission.shop.data.Address
import com.trendyol.transmission.shop.data.FakePaymentGateway
import com.trendyol.transmission.shop.data.FakeProductRepository
import com.trendyol.transmission.shop.data.PaymentDetails
import com.trendyol.transmission.shop.lab.CounterTransformer
import com.trendyol.transmission.transformer.Transformer
import com.trendyol.transmission.transformer.request.Contract
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The three shop routers working together through the global router, as they do in the app. */
class ShopFlowTest {

    private val dispatcher = StandardTestDispatcher()
    private val routers = mutableListOf<TransmissionRouter>()

    @AfterTest
    fun tearDown() = routers.forEach { it.clear() }

    private fun router(name: String, global: Boolean, vararg transformers: Transformer, dispatcher: TestDispatcher) =
        TransmissionRouter(Contract.identity(name)) {
            addTransformerSet(transformers.toSet())
            addDispatcher(dispatcher)
            registerToGlobalRouter(global)
        }.also { routers += it }

    @Test
    fun `catalog, cart and checkout cooperate across routers`() = runTest(dispatcher) {
        val catalog = router("catalog", true, CatalogTransformer(FakeProductRepository(), dispatcher), dispatcher = dispatcher)
        val cart = router("cart", true, CartTransformer(dispatcher), PromotionTransformer(dispatcher), dispatcher = dispatcher)
        val checkout = router("checkout", true, CheckoutTransformer(FakePaymentGateway(), dispatcher), dispatcher = dispatcher)

        catalog.process(CatalogSignal.Load)
        catalog.process(CatalogSignal.AddToCart("espresso"))
        catalog.process(CatalogSignal.AddToCart("espresso"))
        catalog.process(CatalogSignal.AddToCart("cookie"))
        cart.process(CartSignal.ApplyPromo("SAVE10"))
        advanceUntilIdle()

        val filled = cart.queryHelper.getData(CartContracts.state)!!
        assertEquals(3, filled.itemCount)
        assertEquals((2 * 1450 + 250) * 90 / 100L, filled.totalCents)

        checkout.process(CheckoutSignal.Start)
        advanceUntilIdle()
        checkout.process(CheckoutSignal.SubmitAddress(Address("Ada", "12 Analytical Way", "London")))
        advanceUntilIdle()
        checkout.process(CheckoutSignal.SubmitPayment(PaymentDetails("4242 4242 4242 4242", "Ada")))
        advanceUntilIdle()

        assertEquals(CheckoutStep.Confirmed("TS-1001"), checkout.queryHelper.getData(CheckoutContracts.state)!!.step)
        assertEquals(0, cart.queryHelper.getData(CartContracts.state)!!.itemCount)
    }

    @Test
    fun `an isolated router cannot reach the cart`() = runTest(dispatcher) {
        val cart = router("cart", true, CartTransformer(dispatcher), dispatcher = dispatcher)
        router("catalog", true, CatalogTransformer(FakeProductRepository(), dispatcher), dispatcher = dispatcher)
        val lab = router("lab", false, CounterTransformer(dispatcher), dispatcher = dispatcher)

        lab.process(com.trendyol.transmission.shop.cart.CartEffect.AddItem("espresso"))
        advanceUntilIdle()

        assertEquals(0, cart.queryHelper.getData(CartContracts.state)!!.itemCount)
    }
}
