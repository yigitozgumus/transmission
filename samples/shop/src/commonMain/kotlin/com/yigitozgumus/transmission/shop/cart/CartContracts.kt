package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmission.transformer.request.Contract

/** Effects other routers publish to change the cart. */
sealed interface CartEffect : Transmission.Effect {
    data class AddItem(val productId: String) : CartEffect
}

sealed interface CartSignal : Transmission.Signal {
    data class ChangeQuantity(val productId: String, val delta: Int) : CartSignal
    data class ApplyPromo(val code: String) : CartSignal
    data object RemovePromo : CartSignal
}

/** Sent by the promotions transformer to the cart only, as targeted effects. */
sealed interface PromoEffect : Transmission.Effect {
    data class Applied(val promo: Promo) : PromoEffect
    data class Rejected(val code: String, val reason: String) : PromoEffect
}

data class Promo(val code: String, val percentOff: Int)

data class CartLine(val product: Product, val quantity: Int) {
    val totalCents: Long get() = product.priceCents * quantity
}

data class CartState(
    val lines: List<CartLine> = emptyList(),
    val promo: Promo? = null,
    val promoError: String? = null,
) : Transmission.Data {
    val itemCount: Int get() = lines.sumOf { it.quantity }
    val subtotalCents: Long get() = lines.sumOf { it.totalCents }
    val discountCents: Long get() = promo?.let { subtotalCents * it.percentOff / 100 } ?: 0
    val totalCents: Long get() = subtotalCents - discountCents
}

object CartContracts {
    val identity = Contract.identity("cart")
    val state = Contract.dataHolder<CartState>("cartState")

    /** Checkout, in another router, reads the cart through this computation. */
    val summary = Contract.computation<CartState>(debugName = "cartSummary")

    /** Checkout empties the cart through this execution once an order is placed. */
    val clear = Contract.execution("clearCart")
}
