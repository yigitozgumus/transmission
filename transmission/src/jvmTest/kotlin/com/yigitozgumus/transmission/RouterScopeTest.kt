package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.GlobalTransmissionRouter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RouterScopeTest {

    data class Count(val value: Int) : Transmission.Data
    data class Add(val amount: Int) : Transmission.Signal

    object Counter : Contracts() {
        val count by state(Count(0))
    }

    private fun counter(start: Count = Counter.count.initial) = transformer(Counter) {
        val count = state(Counter.count, start)
        on<Add> { signal -> count.update { Count(it.value + signal.amount) } }
    }

    @AfterTest
    fun tearDown() = GlobalTransmissionRouter.clear()

    @Test
    fun `router state starts from the handle's initial value, then the holder's, and follows updates`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val router = scope.router("counter", counter(start = Count(10)))
        val state = router.state(Counter.count)

        assertEquals(Count(10), withTimeout(5_000) { state.first { it.value == 10 } })
        router.process(Add(4))
        assertEquals(Count(14), withTimeout(5_000) { state.first { it.value == 14 } })
        scope.cancel()
    }

    @Test
    fun `router state follows an owner in another global router`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ownerRouter = scope.router("counter", counter()) { global() }
        val viewerRouter = scope.router("viewer", transformer("viewer") {}) { global() }
        val state = viewerRouter.state(Counter.count)

        ownerRouter.process(Add(3))

        assertEquals(Count(3), withTimeout(5_000) { state.first { it.value == 3 } })
        scope.cancel()
    }

    @Test
    fun `router state picks up an owner whose router is created later`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val viewerRouter = scope.router("viewer", transformer("viewer") {}) { global() }
        val state = viewerRouter.state(Counter.count)
        assertEquals(Count(0), state.value)

        val ownerRouter = scope.router("counter", counter(start = Count(7))) { global() }
        assertEquals(Count(7), withTimeout(5_000) { state.first { it.value == 7 } })
        ownerRouter.process(Add(1))
        assertEquals(Count(8), withTimeout(5_000) { state.first { it.value == 8 } })
        scope.cancel()
    }

    @Test
    fun `router stream follows an owner in another global router`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ownerRouter = scope.router("counter", counter()) { global() }
        val viewerRouter = scope.router("viewer", transformer("viewer") {}) { global() }
        val next = scope.async { viewerRouter.stream(Counter.count).first { it.value == 5 } }
        withTimeout(5_000) { ownerRouter.isInitialized.first { it }; viewerRouter.isInitialized.first { it } }
        // Give the stream time to subscribe to the owner before the update.
        delay(100)

        ownerRouter.process(Add(5))

        assertEquals(Count(5), withTimeout(5_000) { next.await() })
        scope.cancel()
    }

    @Test
    fun `an isolated router does not see state owned elsewhere`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ownerRouter = scope.router("counter", counter()) { global() }
        val isolated = scope.router("isolated", transformer("viewer") {})
        val state = isolated.state(Counter.count)

        ownerRouter.process(Add(9))
        withTimeout(5_000) { ownerRouter.state(Counter.count).first { it.value == 9 } }
        delay(100)

        assertEquals(Count(0), state.value)
        scope.cancel()
    }

    @Test
    fun `cancelling the scope clears the router`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val cleared = CompletableDeferred<Unit>()
        scope.router("counter", transformer("t") { onCleared { cleared.complete(Unit) } }) { global() }
        assertEquals(1, GlobalTransmissionRouter.registeredRouterCount)

        scope.cancel()

        withTimeout(3_000) { cleared.await() }
        assertEquals(0, GlobalTransmissionRouter.registeredRouterCount)
    }

    data object Read : Transmission.Signal

    @Test
    fun `routers created in scopes can talk through the global router`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val counterRouter = scope.router("counter", counter()) { global() }
        val seen = CompletableDeferred<Count>()
        val callerRouter = scope.router("caller", transformer("caller") { on<Read> { seen.complete(Counter.count()) } }) {
            global()
        }
        val state = counterRouter.state(Counter.count)
        counterRouter.process(Add(2))
        withTimeout(5_000) { state.first { it.value == 2 } }

        callerRouter.process(Read)

        assertEquals(Count(2), withTimeout(5_000) { seen.await() })
        scope.cancel()
    }
}
