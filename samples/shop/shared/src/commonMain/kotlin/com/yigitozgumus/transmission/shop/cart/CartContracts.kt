package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmission.Contracts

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

fun CartState.add(product: Product): CartState {
    val existing = lines.find { it.product.id == product.id }
    return copy(
        lines = if (existing == null) lines + CartLine(product, quantity = 1)
        else lines.map { if (it === existing) it.copy(quantity = it.quantity + 1) else it }
    )
}

fun CartState.changeQuantity(productId: String, delta: Int): CartState = copy(
    lines = lines
        .map { if (it.product.id == productId) it.copy(quantity = it.quantity + delta) else it }
        .filter { it.quantity > 0 }
)

object Cart : Contracts() {
    val state by state<CartState>()

    /** Checkout, in another router, reads the cart through this query. */
    val summary by query<CartState>()

    /** Checkout empties the cart through this command once an order is placed. */
    val clear by command()
}
