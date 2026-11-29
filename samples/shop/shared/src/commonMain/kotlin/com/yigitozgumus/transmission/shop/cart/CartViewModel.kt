package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.shop.inspector.InspectedViewModel
import com.yigitozgumus.transmission.state
import com.yigitozgumus.transmission.transformer.Transformer

/** App-wide: the cart badge in the navigation bar and the cart screen share this router. */
class CartViewModel(cart: Transformer, promotions: Transformer) :
    InspectedViewModel("cart-router", global = true, cart, promotions) {

    val state = router.state(Cart.state, CartState())

    fun increase(productId: String) = send(CartSignal.ChangeQuantity(productId, +1))
    fun decrease(productId: String) = send(CartSignal.ChangeQuantity(productId, -1))
    fun applyPromo(code: String) = send(CartSignal.ApplyPromo(code))
    fun removePromo() = send(CartSignal.RemovePromo)
}
