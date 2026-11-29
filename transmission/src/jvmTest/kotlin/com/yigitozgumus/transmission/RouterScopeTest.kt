package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.router.GlobalTransmissionRouter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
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
        val count by state<Count>()
    }

    private fun counter() = transformer(Counter) {
        val count = state(Counter.count, Count(0))
        on<Add> { signal -> count.update { Count(it.value + signal.amount) } }
    }

    @AfterTest
    fun tearDown() = GlobalTransmissionRouter.clear()

    @Test
    fun `router state starts from the holder and follows updates`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val router = scope.router("counter", counter())
        val state = router.state(Counter.count, Count(-1))

        assertEquals(Count(0), withTimeout(5_000) { state.first { it.value >= 0 } })
        router.process(Add(4))
        assertEquals(Count(4), withTimeout(5_000) { state.first { it.value == 4 } })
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
        val state = counterRouter.state(Counter.count, Count(-1))
        counterRouter.process(Add(2))
        withTimeout(5_000) { state.first { it.value == 2 } }

        callerRouter.process(Read)

        assertEquals(Count(2), withTimeout(5_000) { seen.await() })
        scope.cancel()
    }
}
