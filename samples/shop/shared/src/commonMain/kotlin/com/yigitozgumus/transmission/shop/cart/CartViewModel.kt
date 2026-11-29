package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.shop.inspector.InspectedRouterViewModel
import kotlinx.coroutines.flow.StateFlow

/** App-wide: the cart badge in the navigation bar and the cart screen share this router. */
class CartViewModel(
    cartTransformer: CartTransformer,
    promotionTransformer: PromotionTransformer,
) : InspectedRouterViewModel("cart-router", setOf(cartTransformer, promotionTransformer), global = true) {

    val state: StateFlow<CartState> = streamDataAsState(CartContracts.state, CartState())

    fun increase(productId: String) = processSignal(CartSignal.ChangeQuantity(productId, +1))
    fun decrease(productId: String) = processSignal(CartSignal.ChangeQuantity(productId, -1))
    fun applyPromo(code: String) = processSignal(CartSignal.ApplyPromo(code))
    fun removePromo() = processSignal(CartSignal.RemovePromo)
}
