package com.yigitozgumus.transmission.shop.lab

import com.yigitozgumus.transmission.Transmission

/** High-volume lab transmissions; the inspector skips them so it stays readable. */
interface Quiet

sealed interface LabSignal : Transmission.Signal {
    /** One of [total] numbered signals sent back to back. */
    data class Tick(val sequence: Int, val total: Int) : LabSignal, Quiet

    data object Increment : LabSignal, Quiet
    data object ReportCount : LabSignal
    data object ResetCount : LabSignal

    data object Explode : LabSignal
    data object Ping : LabSignal
}

data object IncrementEffect : Transmission.Effect, Quiet

data class OrderingResult(val received: Int, val outOfOrder: Int) : Transmission.Data

data class CounterResult(val value: Int) : Transmission.Data

data class ResilienceResult(val errorsCaught: Int, val pingsHandled: Int, val lastError: String?) : Transmission.Data
