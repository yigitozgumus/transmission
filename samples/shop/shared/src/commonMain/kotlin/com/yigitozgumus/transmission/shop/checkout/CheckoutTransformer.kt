package com.yigitozgumus.transmission.shop.checkout

import com.yigitozgumus.transmission.ExperimentalTransmissionApi
import com.yigitozgumus.transmission.shop.cart.CartContracts
import com.yigitozgumus.transmission.shop.data.PaymentDeclinedException
import com.yigitozgumus.transmission.shop.data.PaymentGateway
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.configure
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * The whole checkout is one handler that reads top to bottom: it pauses on a checkpoint for the address, then for
 * the payment (again after each declined card), then places the order.
 *
 * While the handler waits it gives up its turn, so this same transformer's [CheckoutSignal.SubmitAddress] and
 * [CheckoutSignal.SubmitPayment] handlers can run and release it.
 */
@OptIn(ExperimentalTransmissionApi::class)
class CheckoutTransformer(
    private val paymentGateway: PaymentGateway,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(identity = CheckoutContracts.identity, dispatcher = dispatcher) {

    private val state = dataHolder(CheckoutState(), CheckoutContracts.state)

    init {
        configure {
            onSignal<CheckoutSignal.Start> {
                if (state.getValue().step != CheckoutStep.Idle) return@onSignal
                // Reads the cart from the cart router.
                val cart = compute(CartContracts.summary)
                if (cart.lines.isEmpty()) {
                    state.update { CheckoutState(message = "Your cart is empty.") }
                    return@onSignal
                }
                state.update { CheckoutState(step = CheckoutStep.Address, cart = cart) }

                val address = when (val input = pauseOn(CheckoutContracts.address)) {
                    is StepInput.Submitted -> input.value
                    StepInput.Cancelled -> return@onSignal state.update { CheckoutState(message = "Checkout cancelled.") }
                }
                state.update { it.copy(step = CheckoutStep.Payment, address = address) }

                while (true) {
                    val payment = when (val input = pauseOn(CheckoutContracts.payment)) {
                        is StepInput.Submitted -> input.value
                        StepInput.Cancelled -> return@onSignal state.update { CheckoutState(message = "Checkout cancelled.") }
                    }
                    state.update { it.copy(step = CheckoutStep.Placing, message = null) }
                    val orderId = try {
                        paymentGateway.charge(payment, cart.totalCents)
                    } catch (declined: PaymentDeclinedException) {
                        state.update { it.copy(step = CheckoutStep.Payment, message = declined.message) }
                        continue
                    }
                    // Empties the cart in the cart router, then tells everyone the order is placed.
                    execute(CartContracts.clear)
                    publish(CheckoutEffect.OrderPlaced(orderId, cart.totalCents))
                    state.update { it.copy(step = CheckoutStep.Confirmed(orderId)) }
                    return@onSignal
                }
            }

            onSignal<CheckoutSignal.SubmitAddress> { signal ->
                validate(CheckoutContracts.address, StepInput.Submitted(signal.address))
            }

            onSignal<CheckoutSignal.SubmitPayment> { signal ->
                validate(CheckoutContracts.payment, StepInput.Submitted(signal.payment))
            }

            onSignal<CheckoutSignal.Cancel> {
                when (state.getValue().step) {
                    CheckoutStep.Address -> validate(CheckoutContracts.address, StepInput.Cancelled)
                    CheckoutStep.Payment -> validate(CheckoutContracts.payment, StepInput.Cancelled)
                    else -> Unit
                }
            }

            onSignal<CheckoutSignal.Reset> {
                val step = state.getValue().step
                if (step is CheckoutStep.Confirmed || step == CheckoutStep.Idle) state.update { CheckoutState() }
            }
        }
    }
}
