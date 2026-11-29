package com.yigitozgumus.transmission.shop.cart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import com.yigitozgumus.transmission.shop.data.formatPrice
import com.yigitozgumus.transmission.shop.ui.FeatureNote

@Composable
fun CartScreen(viewModel: CartViewModel, onCheckout: () -> Unit) {
    val cart by viewModel.state.collectAsState()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            FeatureNote(
                title = "A second router, targeted effects, cross-router queries",
                body = "The cart has its own router and joins the global router. It prices items by querying the " +
                    "catalog's cached productById computation in another router. Promo codes are checked by a " +
                    "separate transformer that answers the cart alone with a targeted effect.",
            )
        }
        if (cart.lines.isEmpty()) {
            item {
                Text(
                    "Your cart is empty. Add something from the catalog.",
                    modifier = Modifier.padding(vertical = 32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(cart.lines, key = { it.product.id }) { line ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(line.product.emoji, fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(line.product.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            line.product.priceCents.formatPrice() + " each",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.decrease(line.product.id) }) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Remove one")
                    }
                    Text("${line.quantity}", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { viewModel.increase(line.product.id) }) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add one")
                    }
                    Text(
                        line.totalCents.formatPrice(),
                        modifier = Modifier.width(72.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (cart.lines.isNotEmpty()) {
            item { PromoCard(cart, onApply = viewModel::applyPromo, onRemove = viewModel::removePromo) }
            item { Totals(cart) }
            item {
                Button(onClick = onCheckout, modifier = Modifier.fillMaxWidth()) {
                    Text("Go to checkout")
                }
            }
        }
    }
}

@Composable
private fun PromoCard(cart: CartState, onApply: (String) -> Unit, onRemove: () -> Unit) {
    var code by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val promo = cart.promo
            if (promo != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${promo.code} applied: ${promo.percentOff}% off",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, contentDescription = "Remove code") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Promo code") },
                        placeholder = { Text("SAVE10 or HALFOFF") },
                        singleLine = true,
                        isError = cart.promoError != null,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { onApply(code) }) { Text("Apply") }
                }
                cart.promoError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Totals(cart: CartState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TotalRow("Subtotal", cart.subtotalCents.formatPrice())
        if (cart.discountCents > 0) TotalRow("Discount", (-cart.discountCents).formatPrice())
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        TotalRow("Total", cart.totalCents.formatPrice(), emphasized = true)
    }
}

@Composable
private fun TotalRow(label: String, value: String, emphasized: Boolean = false) {
    val style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = style, modifier = Modifier.weight(1f))
        Text(value, style = style, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal)
    }
}
