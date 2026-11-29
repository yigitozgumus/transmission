package com.yigitozgumus.transmission.shop.cart

import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

val PROMO_CODES = mapOf("SAVE10" to 10, "HALFOFF" to 50)

/**
 * Validates promo codes and tells only the cart about the outcome, with a targeted effect
 * (`publish(effect, to = Cart)`) instead of a broadcast.
 */
fun promotionTransformer(dispatcher: CoroutineDispatcher = Dispatchers.Default) =
    transformer("promotions", dispatcher) {
        on<CartSignal.ApplyPromo> { signal ->
            val code = signal.code.trim().uppercase()
            val percentOff = PROMO_CODES[code]
            val outcome = when {
                code.isEmpty() -> PromoEffect.Rejected(signal.code, "enter a code")
                percentOff == null -> PromoEffect.Rejected(code, "unknown code")
                else -> PromoEffect.Applied(Promo(code, percentOff))
            }
            publish(outcome, to = Cart)
        }
    }
