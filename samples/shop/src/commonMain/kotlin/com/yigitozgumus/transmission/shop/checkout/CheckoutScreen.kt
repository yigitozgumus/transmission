package com.yigitozgumus.transmission.shop.checkout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yigitozgumus.transmission.shop.data.Address
import com.yigitozgumus.transmission.shop.data.PaymentDetails
import com.yigitozgumus.transmission.shop.data.formatPrice
import com.yigitozgumus.transmission.shop.ui.FeatureNote

@Composable
fun CheckoutScreen(viewModel: CheckoutViewModel) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FeatureNote(
            title = "Checkpoints: a multi-step flow in one handler",
            body = "Checkout is a single handler that waits on an address checkpoint, then a payment checkpoint, " +
                "then places the order. A declined card loops back to payment. Cards ending in 0000 are declined.",
        )
        StepIndicator(state.step)
        state.cart?.let { cart ->
            Text(
                "${cart.itemCount} items · ${cart.totalCents.formatPrice()}",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        state.message?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error)
        }
        when (val step = state.step) {
            CheckoutStep.Idle -> Button(onClick = viewModel::start, modifier = Modifier.fillMaxWidth()) {
                Text("Start checkout")
            }
            CheckoutStep.Address -> AddressForm(onSubmit = viewModel::submitAddress, onCancel = viewModel::cancel)
            CheckoutStep.Payment -> PaymentForm(onSubmit = viewModel::submitPayment, onCancel = viewModel::cancel)
            CheckoutStep.Placing -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text("Placing your order…")
            }
            is CheckoutStep.Confirmed -> Confirmation(step.orderId, state.address, onDone = viewModel::reset)
        }
    }
}

@Composable
private fun StepIndicator(step: CheckoutStep) {
    val current = when (step) {
        CheckoutStep.Idle -> 0
        CheckoutStep.Address -> 1
        CheckoutStep.Payment -> 2
        CheckoutStep.Placing -> 3
        is CheckoutStep.Confirmed -> 4
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Address", "Payment", "Placing", "Done").forEachIndexed { index, label ->
            val reached = current >= index + 1
            Text(
                "${index + 1}. $label",
                color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (current == index + 1) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun AddressForm(onSubmit: (Address) -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf("Ada Lovelace") }
    var street by remember { mutableStateOf("12 Analytical Way") }
    var city by remember { mutableStateOf("London") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Where should we send it?", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(street, { street = it }, label = { Text("Street") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(city, { city = it }, label = { Text("City") }, modifier = Modifier.fillMaxWidth())
            FormButtons(
                submitLabel = "Continue to payment",
                enabled = name.isNotBlank() && street.isNotBlank() && city.isNotBlank(),
                onSubmit = { onSubmit(Address(name, street, city)) },
                onCancel = onCancel,
            )
        }
    }
}

@Composable
private fun PaymentForm(onSubmit: (PaymentDetails) -> Unit, onCancel: () -> Unit) {
    var card by remember { mutableStateOf("4242 4242 4242 4242") }
    var holder by remember { mutableStateOf("Ada Lovelace") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Payment", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(card, { card = it }, label = { Text("Card number") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(holder, { holder = it }, label = { Text("Name on card") }, modifier = Modifier.fillMaxWidth())
            FormButtons(
                submitLabel = "Pay",
                enabled = card.isNotBlank() && holder.isNotBlank(),
                onSubmit = { onSubmit(PaymentDetails(card, holder)) },
                onCancel = onCancel,
            )
        }
    }
}

@Composable
private fun FormButtons(submitLabel: String, enabled: Boolean, onSubmit: () -> Unit, onCancel: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onCancel) { Text("Cancel") }
        Spacer(Modifier.weight(1f))
        Button(onClick = onSubmit, enabled = enabled) { Text(submitLabel) }
    }
}

@Composable
private fun Confirmation(orderId: String, address: Address?, onDone: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(48.dp),
            )
            Text("Order $orderId placed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            address?.let { Text("Shipping to ${it.name}, ${it.street}, ${it.city}") }
            Text(
                "The cart router emptied the cart when checkout ran its clearCart execution.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onDone) { Text("Done") }
        }
    }
}
