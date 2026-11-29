package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.cart.Cart
import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.cart.CartSignal
import com.yigitozgumus.transmission.shop.cart.Promo
import com.yigitozgumus.transmission.shop.cart.PromoEffect
import com.yigitozgumus.transmission.shop.cart.cartTransformer
import com.yigitozgumus.transmission.shop.cart.promotionTransformer
import com.yigitozgumus.transmission.shop.catalog.Catalog
import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmissiontest.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

class CartTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private val mug = Product("mug", "Mug", "🍶", Category.Gear, 1800, "")

    @Test
    fun `adding the same product twice increases its quantity`() = cartTransformer(dispatcher).test(dispatcher) {
        fake(Catalog.productById) { mug }

        send(CartEffect.AddItem("mug"))
        send(CartEffect.AddItem("mug"))

        val cart = awaitState(Cart.state)
        assertEquals(2, cart.itemCount)
        assertEquals(3600, cart.totalCents)
    }

    @Test
    fun `a promo from the promotions transformer discounts the total`() = cartTransformer(dispatcher).test(dispatcher) {
        fake(Catalog.productById) { mug }

        send(CartEffect.AddItem("mug"))
        send(PromoEffect.Applied(Promo("HALFOFF", 50)))

        assertEquals(900, awaitState(Cart.state).totalCents)
    }

    @Test
    fun `decreasing to zero removes the line`() = cartTransformer(dispatcher).test(dispatcher) {
        fake(Catalog.productById) { mug }

        send(CartEffect.AddItem("mug"))
        send(CartSignal.ChangeQuantity("mug", -1))

        assertEquals(emptyList(), awaitState(Cart.state).lines)
    }

    @Test
    fun `promotions answer with a targeted effect`() = promotionTransformer(dispatcher).test(dispatcher) {
        send(CartSignal.ApplyPromo(" save10 "))
        assertEquals(PromoEffect.Applied(Promo("SAVE10", 10)), awaitEffect<PromoEffect.Applied>())
    }

    @Test
    fun `unknown promo codes are rejected`() = promotionTransformer(dispatcher).test(dispatcher) {
        send(CartSignal.ApplyPromo("FREE"))
        assertEquals(PromoEffect.Rejected("FREE", "unknown code"), awaitEffect<PromoEffect.Rejected>())
    }
}
