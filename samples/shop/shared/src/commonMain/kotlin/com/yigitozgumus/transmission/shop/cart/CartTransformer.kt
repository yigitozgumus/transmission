package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.shop.catalog.CatalogContracts
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Owns the cart. It lives in its own router, which joins the global router, so:
 * - [CartEffect.AddItem] published by the catalog router arrives here;
 * - prices come from the catalog router through the [CatalogContracts.productById] computation;
 * - checkout, in a third router, reads [CartContracts.summary] and runs [CartContracts.clear].
 */
class CartTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(identity = CartContracts.identity, dispatcher = dispatcher) {

    private val state = dataHolder(CartState(), CartContracts.state)

    init {
        configure {
            onEffect<CartEffect.AddItem> { effect ->
                val product = compute(CatalogContracts.productById, effect.productId) ?: return@onEffect
                state.update { cart ->
                    val existing = cart.lines.find { it.product.id == product.id }
                    val lines = if (existing == null) {
                        cart.lines + CartLine(product, quantity = 1)
                    } else {
                        cart.lines.map { if (it === existing) it.copy(quantity = it.quantity + 1) else it }
                    }
                    cart.copy(lines = lines)
                }
            }

            onSignal<CartSignal.ChangeQuantity> { signal ->
                state.update { cart ->
                    cart.copy(
                        lines = cart.lines
                            .map { if (it.product.id == signal.productId) it.copy(quantity = it.quantity + signal.delta) else it }
                            .filter { it.quantity > 0 }
                    )
                }
            }

            onSignal<CartSignal.RemovePromo> {
                state.update { it.copy(promo = null, promoError = null) }
            }

            onEffect<PromoEffect.Applied> { effect ->
                state.update { it.copy(promo = effect.promo, promoError = null) }
            }

            onEffect<PromoEffect.Rejected> { effect ->
                state.update { it.copy(promoError = "${effect.code}: ${effect.reason}") }
            }

            computation(CartContracts.summary) { state.getValue() }

            execution(CartContracts.clear) { state.update { CartState() } }
        }
    }
}
