package com.yigitozgumus.transmission.shop.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yigitozgumus.transmission.shop.ui.FeatureNote

@Composable
fun LabScreen(viewModel: LabViewModel, cartItemCount: Int) {
    val ordering by viewModel.ordering.collectAsState()
    val counter by viewModel.counter.collectAsState()
    val resilience by viewModel.resilience.collectAsState()
    val leakAttempts by viewModel.leakAttempts.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FeatureNote(
            title = "Guarantees you can poke at",
            body = "These experiments run in a router that stays out of the global router. Each one exercises " +
                "a guarantee the library makes.",
        )

        Experiment(
            title = "Ordering under load",
            description = "Sends 10,000 numbered signals back to back. The transformer counts any that arrive " +
                "out of order.",
            action = "Send 10,000 signals",
            onRun = { viewModel.runOrdering() },
            result = ordering?.let {
                "${it.received} of ${it.sent} received in ${it.millis} ms · ${it.outOfOrder} out of order"
            },
            passed = ordering?.let { it.outOfOrder == 0 && it.received == it.sent },
        )

        Experiment(
            title = "No lost updates",
            description = "A signal handler and an effect handler each increment the same plain Int 5,000 times. " +
                "Handlers of one transformer never overlap, so no locking is needed.",
            action = "Increment 10,000 times",
            onRun = { viewModel.runCounter() },
            result = counter?.let { "Expected ${it.expected}, counted ${it.actual}" },
            passed = counter?.let { it.expected == it.actual },
        )

        Experiment(
            title = "A crash stays contained",
            description = "One handler throws, then a ping follows. The exception goes to onError and the ping " +
                "is still handled.",
            action = "Throw, then ping",
            onRun = { viewModel.explodeThenPing() },
            result = resilience?.let {
                "${plural(it.errorsCaught, "error")} caught by onError · ${plural(it.pingsHandled, "ping")} handled" +
                    (it.lastError?.let { error -> " · last: $error" } ?: "")
            },
            passed = resilience?.let { it.pingsHandled > 0 },
        )

        Experiment(
            title = "Routers are isolated unless they opt in",
            description = "Publishes the same AddItem effect the catalog sends, but from this lab router, which " +
                "did not join the global router. The cart badge should not change.",
            action = "Publish AddItem from the lab",
            onRun = { viewModel.publishToCartFromIsolatedRouter() },
            result = if (leakAttempts > 0) {
                "Published ${plural(leakAttempts, "time")} · items in cart: $cartItemCount"
            } else {
                null
            },
            passed = null,
        )
    }
}

private fun plural(count: Int, noun: String) = "$count $noun" + if (count == 1) "" else "s"

@Composable
private fun Experiment(
    title: String,
    description: String,
    action: String,
    onRun: () -> Unit,
    result: String?,
    passed: Boolean?,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = onRun) { Text(action) }
            if (result != null) {
                val color = when (passed) {
                    true -> MaterialTheme.colorScheme.secondary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurface
                }
                val prefix = when (passed) {
                    true -> "✓ "
                    false -> "✗ "
                    null -> ""
                }
                Text(prefix + result, color = color, fontWeight = FontWeight.Medium)
            }
        }
    }
}
