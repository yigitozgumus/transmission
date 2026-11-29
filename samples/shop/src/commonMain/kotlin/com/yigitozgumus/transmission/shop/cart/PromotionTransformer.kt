package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Validates promo codes and tells only the cart about the outcome, using targeted effects
 * (`send(effect, identity)`) instead of broadcasting to every transformer.
 */
class PromotionTransformer(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(identity = Contract.identity("promotions"), dispatcher = dispatcher) {

    init {
        configure {
            onSignal<CartSignal.ApplyPromo> { signal ->
                val code = signal.code.trim().uppercase()
                val percentOff = CODES[code]
                val outcome = when {
                    code.isEmpty() -> PromoEffect.Rejected(signal.code, "enter a code")
                    percentOff == null -> PromoEffect.Rejected(code, "unknown code")
                    else -> PromoEffect.Applied(Promo(code, percentOff))
                }
                send(outcome, CartContracts.identity)
            }
        }
    }

    companion object {
        val CODES = mapOf("SAVE10" to 10, "HALFOFF" to 50)
    }
}
