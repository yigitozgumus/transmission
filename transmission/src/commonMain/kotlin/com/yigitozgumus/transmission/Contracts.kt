package com.yigitozgumus.transmission

import com.yigitozgumus.transmission.identifier.IdentifierGenerator
import com.yigitozgumus.transmission.transformer.request.Contract
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * Groups what one feature offers to the rest of the app: its state, queries and commands.
 *
 * Declare handles as delegated properties; each takes its name from the object and the property, so errors and logs
 * read `Cart.summary` without repeating names:
 *
 * ```kotlin
 * object Cart : Contracts() {
 *     val state by state(CartState())
 *     val summary by query<CartState>()
 *     val quantityOf by queryWith<String, Int>()
 *     val clear by command()
 * }
 * ```
 *
 * Inside a [transformer] handler, handles are called like suspend functions: `Cart.summary()`, `Cart.clear()`.
 * A transformer built with `transformer(Cart) { }` is addressed by this object, as in `publish(effect, to = Cart)`.
 *
 * @param name The feature name; defaults to the object's simple name.
 */
abstract class Contracts(name: String? = null) {

    /** The feature name used as the prefix of every handle name. */
    val name: String = name ?: this::class.simpleName ?: "Contracts"

    /** Identity of the transformer created with `transformer(this) { }`. */
    val identity: Contract.Identity by lazy { Contract.identity(this.name) }

    /**
     * Data published by the feature, readable from other transformers and observable from the UI. [initial] is the
     * value the owner starts from, and the value observers see until the owner has published.
     */
    protected fun <T : Transmission.Data?> state(initial: T): HandleDelegate<StateHandle<T>> =
        HandleDelegate { property -> StateHandle(Contract.dataHolder(qualified(property)), initial) }

    /** A value other transformers can ask for, computed on each call. */
    protected fun <R> query(cached: Boolean = false): HandleDelegate<Query<R>> =
        HandleDelegate { property ->
            Query(Contract.Computation(IdentifierGenerator.generateIdentifier(), cached, qualified(property)))
        }

    /** A value other transformers can ask for, computed from an argument. */
    protected fun <A : Any, R> queryWith(cached: Boolean = false): HandleDelegate<QueryWithArgs<A, R>> =
        HandleDelegate { property ->
            QueryWithArgs(Contract.ComputationWithArgs(IdentifierGenerator.generateIdentifier(), cached, qualified(property)))
        }

    /** An operation other transformers can trigger; it runs in the owning transformer, in call order. */
    protected fun command(): HandleDelegate<Command> =
        HandleDelegate { property -> Command(Contract.execution(qualified(property))) }

    /** An operation with an argument that other transformers can trigger. */
    protected fun <A : Any> commandWith(): HandleDelegate<CommandWithArgs<A>> =
        HandleDelegate { property -> CommandWithArgs(Contract.executionWithArgs(qualified(property))) }

    private fun qualified(property: KProperty<*>): String = "$name.${property.name}"

    override fun toString(): String = name
}

/** Creates a handle once, named after the property it is delegated to. */
class HandleDelegate<H : Any> internal constructor(
    private val create: (KProperty<*>) -> H,
) {
    operator fun provideDelegate(thisRef: Contracts, property: KProperty<*>): ReadOnlyProperty<Contracts, H> {
        val handle = create(property)
        return ReadOnlyProperty { _, _ -> handle }
    }
}

/**
 * Published data of a feature, starting from [initial]. Wraps a [Contract.DataHolder], available as [contract] for the
 * classic API.
 */
class StateHandle<T : Transmission.Data?> internal constructor(
    val contract: Contract.DataHolder<T>,
    val initial: T,
) {
    override fun toString(): String = contract.debugName ?: "StateHandle"
}

/** A query without arguments. Wraps a [Contract.Computation], available as [contract] for the classic API. */
class Query<R> internal constructor(val contract: Contract.Computation<R>) {
    override fun toString(): String = contract.debugName ?: "Query"
}

/** A query with an argument. Wraps a [Contract.ComputationWithArgs], available as [contract]. */
class QueryWithArgs<A : Any, R> internal constructor(val contract: Contract.ComputationWithArgs<A, R>) {
    override fun toString(): String = contract.debugName ?: "QueryWithArgs"
}

/** A command without arguments. Wraps a [Contract.Execution], available as [contract]. */
class Command internal constructor(val contract: Contract.Execution) {
    override fun toString(): String = contract.debugName ?: "Command"
}

/** A command with an argument. Wraps a [Contract.ExecutionWithArgs], available as [contract]. */
class CommandWithArgs<A : Any> internal constructor(val contract: Contract.ExecutionWithArgs<A>) {
    override fun toString(): String = contract.debugName ?: "CommandWithArgs"
}
