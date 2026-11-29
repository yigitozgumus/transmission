package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.shop.catalog.Catalog
import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Owns the cart. It lives in its own router, which joins the global router, so:
 * - [CartEffect.AddItem] published by the catalog router arrives here;
 * - prices come from the catalog router through [Catalog.productById];
 * - checkout, in a third router, reads [Cart.summary] and runs [Cart.clear].
 */
fun cartTransformer(dispatcher: CoroutineDispatcher = Dispatchers.Default) = transformer(Cart, dispatcher) {
    val cart = state(Cart.state, CartState())

    on<CartEffect.AddItem> { effect ->
        val product = Catalog.productById(effect.productId) ?: return@on
        cart.update { it.add(product) }
    }
    on<CartSignal.ChangeQuantity> { signal -> cart.update { it.changeQuantity(signal.productId, signal.delta) } }
    on<CartSignal.RemovePromo> { cart.update { it.copy(promo = null, promoError = null) } }
    on<PromoEffect.Applied> { effect -> cart.update { it.copy(promo = effect.promo, promoError = null) } }
    on<PromoEffect.Rejected> { effect -> cart.update { it.copy(promoError = "${effect.code}: ${effect.reason}") } }

    answer(Cart.summary) { cart.value }
    handle(Cart.clear) { cart.value = CartState() }
}
