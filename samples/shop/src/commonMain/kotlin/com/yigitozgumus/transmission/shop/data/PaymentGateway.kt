package com.yigitozgumus.transmission.shop.data

import kotlinx.coroutines.delay

data class Address(val name: String, val street: String, val city: String)

data class PaymentDetails(val cardNumber: String, val holder: String)

class PaymentDeclinedException(message: String) : Exception(message)

interface PaymentGateway {
    /** Charges [amountCents] and returns an order number, or throws [PaymentDeclinedException]. */
    suspend fun charge(payment: PaymentDetails, amountCents: Long): String
}

/** Declines any card number ending in 0000, so the retry path is easy to try. */
class FakePaymentGateway(private val latencyMillis: Long = 900) : PaymentGateway {
    private var nextOrder = 1001

    override suspend fun charge(payment: PaymentDetails, amountCents: Long): String {
        delay(latencyMillis)
        val digits = payment.cardNumber.filter(Char::isDigit)
        if (digits.length < 12) throw PaymentDeclinedException("Card number is too short")
        if (digits.endsWith("0000")) throw PaymentDeclinedException("Card declined by the bank")
        return "TS-${nextOrder++}"
    }
}
