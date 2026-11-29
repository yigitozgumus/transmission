package com.yigitozgumus.transmission.shop.inspector

import com.yigitozgumus.transmission.Transmission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class EntryKind { Signal, Effect, Data }

data class InspectorEntry(val id: Long, val router: String, val kind: EntryKind, val label: String)

/** App-wide log of what flows through every router, newest first. */
object InspectorLog {
    private const val MAX_ENTRIES = 300

    private val _entries = MutableStateFlow<List<InspectorEntry>>(emptyList())
    val entries: StateFlow<List<InspectorEntry>> = _entries.asStateFlow()

    fun record(router: String, kind: EntryKind, transmission: Transmission) {
        val label = describe(transmission)
        _entries.update { current ->
            val id = (current.firstOrNull()?.id ?: 0) + 1
            (listOf(InspectorEntry(id, router, kind, label)) + current).take(MAX_ENTRIES)
        }
    }

    fun clear() = _entries.update { emptyList() }

    private fun describe(transmission: Transmission): String {
        val text = transmission.toString()
        return if (text.length <= 90) text else transmission::class.simpleName ?: "Transmission"
    }
}
