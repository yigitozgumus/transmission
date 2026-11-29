package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.catalog.CatalogSignal
import com.yigitozgumus.transmission.shop.catalog.CatalogState
import com.yigitozgumus.transmission.shop.catalog.CatalogTransformer
import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.data.FakeProductRepository
import com.yigitozgumus.transmissiontest.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private fun sut() = CatalogTransformer(FakeProductRepository(), dispatcher)

    @Test
    fun `search keeps only matching products`() {
        sut().test(dispatcher)
            .withInitialProcessing(CatalogSignal.Load)
            .testSignal(CatalogSignal.Search("tea")) {
                val state = lastData<CatalogState>()!!
                assertEquals("tea", state.query)
                assertTrue(state.products.isNotEmpty())
                assertTrue(state.products.all { "tea" in it.name.lowercase() || "tea" in it.description.lowercase() })
            }
    }

    @Test
    fun `the last of many quick searches wins`() {
        sut().test(dispatcher)
            .withInitialProcessing(
                CatalogSignal.Load,
                CatalogSignal.Search("c"),
                CatalogSignal.Search("co"),
                CatalogSignal.Search("coo"),
            )
            .testSignal(CatalogSignal.Search("cookie")) {
                assertEquals(listOf("cookie"), lastData<CatalogState>()!!.products.map { it.id })
            }
    }

    @Test
    fun `category filter combines with the query`() {
        sut().test(dispatcher)
            .withInitialProcessing(CatalogSignal.Load, CatalogSignal.SelectCategory(Category.Gear))
            .testSignal(CatalogSignal.Search("pour")) {
                assertEquals(listOf("kettle"), lastData<CatalogState>()!!.products.map { it.id })
            }
    }

    @Test
    fun `adding to cart publishes an effect for the cart router`() {
        sut().test(dispatcher)
            .testSignal(CatalogSignal.AddToCart("bagel")) {
                assertEquals(CartEffect.AddItem("bagel"), lastEffect())
            }
    }
}
