package com.yigitozgumus.transmission.shop.catalog

import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.inspector.InspectedViewModel
import com.yigitozgumus.transmission.state
import com.yigitozgumus.transmission.transformer.Transformer

class CatalogViewModel(catalog: Transformer) : InspectedViewModel("catalog-router", global = true, catalog) {

    val state = router.state(Catalog.state, CatalogState())

    init {
        send(CatalogSignal.Load)
    }

    fun search(query: String) = send(CatalogSignal.Search(query))
    fun selectCategory(category: Category?) = send(CatalogSignal.SelectCategory(category))
    fun addToCart(productId: String) = send(CatalogSignal.AddToCart(productId))
}
