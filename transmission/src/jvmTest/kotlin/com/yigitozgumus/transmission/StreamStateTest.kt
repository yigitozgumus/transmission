package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamDataAsState
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class StreamStateTest {

    private data class Count(val value: Int) : Transmission.Data
    private data class Add(val amount: Int) : Transmission.Signal

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val counter = Contract.dataHolder<Count>("count")
    private lateinit var router: TransmissionRouter

    @AfterTest
    fun tearDown() {
        scope.cancel()
        router.clear()
    }

    private fun createRouter() = TransmissionRouter {
        addTransformerSet(setOf(transformer {
            val holder = dataHolder(Count(0), counter)
            onSignal<Add> { signal -> holder.update { Count(it.value + signal.amount) } }
        }))
    }.also { router = it }

    @Test
    fun `contract state created after updates starts from the holder's current value`() = runBlocking {
        createRouter()
        // Another subscriber starts the shared data stream first, as RouterViewModel's own collector does.
        val earlyCollector = scope.launch { router.streamData().collect { } }
        withTimeout(5_000) { router.isInitialized.first { it } }
        router.process(Add(5))
        withTimeout(5_000) { while (router.queryHelper.getData(counter)?.value != 5) delay(5) }

        val state = router.streamDataAsState(counter, scope, Count(-1), SharingStarted.Eagerly)

        assertEquals(Count(5), withTimeout(5_000) { state.first { it.value != -1 } })
        earlyCollector.cancel()
    }

    @Test
    fun `contract state created before initialization receives the initial value and updates`() = runBlocking {
        createRouter()
        val state = router.streamDataAsState(counter, scope, Count(-1), SharingStarted.Eagerly)

        assertEquals(Count(0), withTimeout(5_000) { state.first { it.value != -1 } })
        router.process(Add(2))
        router.process(Add(3))
        assertEquals(Count(5), withTimeout(5_000) { state.first { it.value == 5 } })
    }

    @Test
    fun `a payload subscriber joining after an envelope subscriber sees data published right away`() = runBlocking {
        repeat(300) {
            createRouter()
            withTimeout(5_000) { router.isInitialized.first { it } }
            // A contract-based state subscribes to the envelope stream first and starts it.
            router.streamDataAsState(counter, scope, Count(-1), SharingStarted.Eagerly)
            val received = CompletableDeferred<Count>()
            val payloadCollector = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                router.streamData().collect { if (it is Count && it.value == 1) received.complete(it) }
            }
            router.process(Add(1))

            assertEquals(Count(1), withTimeout(5_000) { received.await() })
            payloadCollector.cancel()
            router.clear()
        }
    }
}
