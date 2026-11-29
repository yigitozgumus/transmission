package com.yigitozgumus.transmissionviewmodel

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.transformer.request.Contract
import com.yigitozgumus.transmission.transformer.transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RouterViewModelStateTest {

    private data class Profile(val name: String) : Transmission.Data
    private data class Result(val text: String) : Transmission.Data
    private data class Rename(val name: String) : Transmission.Signal
    private data object Compute : Transmission.Signal

    private val profile = Contract.dataHolder<Profile>("profile")

    private class SampleViewModel(contract: Contract.DataHolder<Profile>) : RouterViewModel(
        setOf(
            transformer {
                val holder = dataHolder(Profile("initial"), contract)
                onSignal<Rename> { signal -> holder.update { Profile(signal.name) } }
                onSignal<Compute> { send(Result("done")) }
            }
        )
    ) {
        val profileState: StateFlow<Profile> = streamDataAsState(contract, Profile("placeholder"))
        val result: StateFlow<Result?> = streamDataAsState(null)

        fun clearForTest() = onCleared()
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `contract state reflects the holder without the UI collecting`() = runBlocking {
        val viewModel = SampleViewModel(profile)

        assertEquals(Profile("initial"), withTimeout(5_000) { viewModel.profileState.first { it.name != "placeholder" } })
        viewModel.processSignal(Rename("Ada"))
        assertEquals(Profile("Ada"), withTimeout(5_000) { viewModel.profileState.first { it.name == "Ada" } })
        viewModel.clearForTest()
    }

    @Test
    fun `nullable state starts empty and fills once the result is published`() = runBlocking {
        val viewModel = SampleViewModel(profile)

        assertNull(viewModel.result.value)
        viewModel.processSignal(Compute)
        assertEquals(Result("done"), withTimeout(5_000) { viewModel.result.first { it != null } })
        viewModel.clearForTest()
    }
}
