package com.yigitozgumus.transmission.transformer

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** A unit of work in a transformer's mailbox. */
internal sealed interface MailboxItem {

    enum class Kind { Signal, Effect, Execution }

    class Work(val kind: Kind, val block: suspend () -> Unit) : MailboxItem

    /** Wakes an idle mailbox loop so it looks at pending resumes. */
    object Wake : MailboxItem
}

/** Asks the mailbox to hand the turn back to a parked handler; [grant] completes when it does. */
internal class Resume(val turn: HandlerTurn, val grant: CompletableDeferred<Unit>)

/**
 * Context element of a mailbox loop coroutine. Handlers run inline in that coroutine, so [currentTurn] identifies
 * the running handler without a per-message context switch. It is created only when the handler parks.
 */
internal class MailboxLoop : AbstractCoroutineContextElement(MailboxLoop) {
    companion object Key : CoroutineContext.Key<MailboxLoop>

    var currentTurn: HandlerTurn? = null
}

/**
 * Turn of a handler that parked. Once [detached], a new loop coroutine runs the mailbox and waits on [awaitYield]
 * whenever it hands the turn back, which keeps the handlers of one transformer mutually exclusive.
 */
internal class HandlerTurn {
    var detached: Boolean = false

    private val yields = Channel<Unit>(Channel.UNLIMITED)

    fun yieldTurn() {
        yields.trySend(Unit)
    }

    suspend fun awaitYield() {
        yields.receive()
    }
}

/** Lets a handler give up its turn while it waits on something that another handler may have to provide. */
internal interface HandlerParker {
    /**
     * Suspends until [completion] completes, giving up the turn meanwhile. The handler is queued to continue at the
     * moment [completion] completes, ahead of messages that have not started yet.
     */
    suspend fun <T> park(completion: CompletableDeferred<T>): T
}
