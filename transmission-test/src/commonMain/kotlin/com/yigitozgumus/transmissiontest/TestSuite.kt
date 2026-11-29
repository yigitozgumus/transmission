@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.yigitozgumus.transmissiontest

import com.yigitozgumus.transmission.ExperimentalTransmissionApi
import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.router.TransmissionRouter
import com.yigitozgumus.transmission.router.builder.TransmissionRouter
import com.yigitozgumus.transmission.router.streamData
import com.yigitozgumus.transmission.router.streamEffect
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmissiontest.checkpoint.CheckpointTransformer
import com.yigitozgumus.transmissiontest.checkpoint.CheckpointWithArgs
import com.yigitozgumus.transmissiontest.checkpoint.CheckpointWithArgsTransformer
import com.yigitozgumus.transmissiontest.checkpoint.DefaultCheckPoint
import com.yigitozgumus.transmissiontest.computation.ComputationTransformer
import com.yigitozgumus.transmissiontest.computation.ComputationWithArgsTransformer
import com.yigitozgumus.transmissiontest.data.DataTransformer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
@Deprecated(
    message = "Use TransmissionTest instead. See Transformer.test() extension function.",
    replaceWith =
        ReplaceWith(
            "TransmissionTest.forTransformer(transformer)",
            "com.yigitozgumus.transmissiontest.TransmissionTest"
        )
)
class TestSuite {
    private var orderedInitialProcessing: MutableList<Transmission> = mutableListOf()
    private var orderedCheckpoints: MutableList<Contract.Checkpoint> = mutableListOf()
    private var transformer: Transformer? = null
    private lateinit var router: TransmissionRouter
    private val dispatcher = StandardTestDispatcher()
    private val supplementaryTransformerSet: MutableList<Transformer> = mutableListOf()

    @Deprecated(
        message = "Use TransmissionTest.forTransformer() instead",
        replaceWith =
            ReplaceWith(
                "TransmissionTest.forTransformer(transformer)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun initialize(transformer: Transformer): TestSuite {
        this.transformer = transformer
        return this
    }

    @Deprecated(
        message = "Use TransmissionTest.withData() instead",
        replaceWith =
            ReplaceWith(
                "withData(contract, data)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun <D : Transmission.Data?> registerData(
        contract: Contract.DataHolder<D>,
        data: () -> D
    ): TestSuite {
        supplementaryTransformerSet += DataTransformer(contract, data, dispatcher)
        return this
    }

    @Deprecated(
        message = "Use TransmissionTest.withComputation() instead",
        replaceWith =
            ReplaceWith(
                "withComputation(contract, data)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun <D : Any> registerComputation(
        contract: Contract.Computation<D?>,
        data: () -> D?
    ): TestSuite {
        supplementaryTransformerSet += ComputationTransformer(contract, data, dispatcher)
        return this
    }

    @Deprecated(
        message = "Use TransmissionTest.withComputation() instead",
        replaceWith =
            ReplaceWith(
                "withComputation(contract, data)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun <D : Any, A : Any> registerComputation(
        contract: Contract.ComputationWithArgs<A, D?>,
        data: () -> D?
    ): TestSuite {
        supplementaryTransformerSet += ComputationWithArgsTransformer(contract, data, dispatcher)
        return this
    }

    @ExperimentalTransmissionApi
    @Deprecated(
        message = "Use TransmissionTest.withCheckpoint() instead",
        replaceWith =
            ReplaceWith(
                "withCheckpoint(checkpoint, args)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun <A : Any> registerCheckpoint(
        checkpoint: Contract.Checkpoint.WithArgs<A>,
        args: A
    ): TestSuite {
        supplementaryTransformerSet += CheckpointWithArgsTransformer<A>(
            checkpoint,
            { args },
            dispatcher
        )
        orderedCheckpoints.plusAssign(checkpoint)
        return this
    }

    @ExperimentalTransmissionApi
    @Deprecated(
        message = "Use TransmissionTest.withCheckpoint() instead",
        replaceWith =
            ReplaceWith(
                "withCheckpoint(checkpoint)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun registerCheckpoint(checkpoint: Contract.Checkpoint.Default): TestSuite {
        supplementaryTransformerSet += CheckpointTransformer({ checkpoint }, dispatcher)
        orderedCheckpoints.plusAssign(checkpoint)
        return this
    }

    @Deprecated(
        message = "Use TransmissionTest.withInitialProcessing() instead",
        replaceWith =
            ReplaceWith(
                "withInitialProcessing(*transmissions)",
                "com.yigitozgumus.transmissiontest.TransmissionTest"
            )
    )
    fun processBeforeTesting(vararg transmissions: Transmission): TestSuite {
        orderedInitialProcessing += transmissions.toList()
        return this
    }

    @PublishedApi
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun runTest(
        transmission: Transmission,
        scope: suspend TransformerTestScope.(scope: TestScope) -> Unit
    ) {
        router = TransmissionRouter {
            addDispatcher(UnconfinedTestDispatcher())
            this@TestSuite.transformer?.let {
                addTransformerSet((listOf(it) + supplementaryTransformerSet).toSet())
            }
        }

        runTest {
            val dataStream: MutableList<Transmission.Data> = mutableListOf()
            val effectStream: MutableList<Transmission.Effect> = mutableListOf()
            try {
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    router.streamData().toList(dataStream)
                }
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    router.streamEffect().toList(effectStream)
                }
                val testScope =
                    object : TransformerTestScope {
                        override val dataStream: List<Transmission.Data> = dataStream
                        override val effectStream: List<Transmission.Effect> = effectStream
                    }
                orderedInitialProcessing.forEach {
                    when (it) {
                        is Transmission.Data ->
                            throw IllegalArgumentException(
                                "Transmission.Data should not be sent for processing"
                            )

                        is Transmission.Effect -> router.process(it)
                        is Transmission.Signal -> router.process(it)
                    }
                    transformer?.waitProcessingToFinish()
                }
                if (transmission is Transmission.Signal) {
                    router.process(transmission)
                } else if (transmission is Transmission.Effect) {
                    router.process(transmission)
                }
                orderedCheckpoints.forEach {
                    when (it) {
                        is Contract.Checkpoint.Default -> router.process(DefaultCheckPoint)
                        is Contract.Checkpoint.WithArgs<*> -> router.process(CheckpointWithArgs(it))
                    }
                }
                transformer?.waitProcessingToFinish()
                testScope.scope(this)
            } finally {
                advanceUntilIdle()
                router.clear()
            }
        }
    }
}
