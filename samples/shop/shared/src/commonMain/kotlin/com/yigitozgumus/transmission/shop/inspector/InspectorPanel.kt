package com.yigitozgumus.transmission.shop.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Live, newest-first view of every signal, effect and data item across the app's routers. */
@Composable
fun InspectorPanel(modifier: Modifier = Modifier) {
    val entries by InspectorLog.entries.collectAsState()
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Inspector", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = InspectorLog::clear) { Text("Clear") }
            }
            if (entries.isEmpty()) {
                Text(
                    "Interact with the app to see transmissions flow between routers.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(entries, key = { it.id }) { entry -> EntryRow(entry) }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: InspectorEntry) {
    val (badge, color) = when (entry.kind) {
        EntryKind.Signal -> "SIG" to Color(0xFF3B6FD8)
        EntryKind.Effect -> "EFF" to Color(0xFFB0560F)
        EntryKind.Data -> "DATA" to Color(0xFF2E7D52)
    }
    Row(verticalAlignment = Alignment.Top) {
        Text(
            badge,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(color, RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .width(30.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(entry.router, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(entry.label, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
        }
    }
}
