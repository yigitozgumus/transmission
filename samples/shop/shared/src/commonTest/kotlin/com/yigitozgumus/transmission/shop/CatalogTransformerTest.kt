package com.yigitozgumus.transmission.shop

import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.catalog.Catalog
import com.yigitozgumus.transmission.shop.catalog.CatalogSignal
import com.yigitozgumus.transmission.shop.catalog.catalogTransformer
import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.data.FakeProductRepository
import com.yigitozgumus.transmissiontest.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogTransformerTest {

    private val dispatcher = StandardTestDispatcher()
    private fun catalog() = catalogTransformer(FakeProductRepository(), dispatcher)

    @Test
    fun `search keeps only matching products`() = catalog().test(dispatcher) {
        send(CatalogSignal.Load)
        send(CatalogSignal.Search("tea"))

        val state = awaitState(Catalog.state)
        assertEquals("tea", state.query)
        assertTrue(state.products.isNotEmpty())
        assertTrue(state.products.all { "tea" in it.name.lowercase() || "tea" in it.description.lowercase() })
    }

    @Test
    fun `the last of many quick searches wins`() = catalog().test(dispatcher) {
        send(CatalogSignal.Load)
        listOf("c", "co", "coo", "cookie").forEach { send(CatalogSignal.Search(it)) }

        assertEquals(listOf("cookie"), awaitState(Catalog.state).products.map { it.id })
    }

    @Test
    fun `category filter combines with the query`() = catalog().test(dispatcher) {
        send(CatalogSignal.Load)
        send(CatalogSignal.SelectCategory(Category.Gear))
        send(CatalogSignal.Search("pour"))

        assertEquals(listOf("kettle"), awaitState(Catalog.state).products.map { it.id })
    }

    @Test
    fun `adding to cart publishes an effect for the cart router`() = catalog().test(dispatcher) {
        send(CatalogSignal.AddToCart("bagel"))

        assertEquals(CartEffect.AddItem("bagel"), awaitEffect<CartEffect.AddItem>())
    }
}
