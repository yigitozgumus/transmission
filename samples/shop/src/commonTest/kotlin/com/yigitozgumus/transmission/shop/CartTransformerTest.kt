package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.cart.CartSignal
import com.yigitozgumus.transmission.shop.cart.CartState
import com.yigitozgumus.transmission.shop.cart.CartTransformer
import com.yigitozgumus.transmission.shop.cart.Promo
import com.yigitozgumus.transmission.shop.cart.PromoEffect
import com.yigitozgumus.transmission.shop.cart.PromotionTransformer
import com.yigitozgumus.transmission.shop.catalog.CatalogContracts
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
    fun `adding the same product twice increases its quantity`() {
        CartTransformer(dispatcher).test(dispatcher)
            .computationWithArgs(CatalogContracts.productById) { mug }
            .withInitialProcessing(CartEffect.AddItem("mug"))
            .testEffect(CartEffect.AddItem("mug")) {
                val cart = lastData<CartState>()!!
                assertEquals(2, cart.itemCount)
                assertEquals(3600, cart.totalCents)
            }
    }

    @Test
    fun `a promo from the promotions transformer discounts the total`() {
        CartTransformer(dispatcher).test(dispatcher)
            .computationWithArgs(CatalogContracts.productById) { mug }
            .withInitialProcessing(CartEffect.AddItem("mug"))
            .testEffect(PromoEffect.Applied(Promo("HALFOFF", 50))) {
                assertEquals(900, lastData<CartState>()!!.totalCents)
            }
    }

    @Test
    fun `decreasing to zero removes the line`() {
        CartTransformer(dispatcher).test(dispatcher)
            .computationWithArgs(CatalogContracts.productById) { mug }
            .withInitialProcessing(CartEffect.AddItem("mug"))
            .testSignal(CartSignal.ChangeQuantity("mug", -1)) {
                assertEquals(emptyList(), lastData<CartState>()!!.lines)
            }
    }

    @Test
    fun `promotions answer with a targeted effect`() {
        PromotionTransformer(dispatcher).test(dispatcher)
            .testSignal(CartSignal.ApplyPromo(" save10 ")) {
                assertEquals(PromoEffect.Applied(Promo("SAVE10", 10)), lastEffect())
            }
    }

    @Test
    fun `unknown promo codes are rejected`() {
        PromotionTransformer(dispatcher).test(dispatcher)
            .testSignal(CartSignal.ApplyPromo("FREE")) {
                assertEquals(PromoEffect.Rejected("FREE", "unknown code"), lastEffect())
            }
    }
}
