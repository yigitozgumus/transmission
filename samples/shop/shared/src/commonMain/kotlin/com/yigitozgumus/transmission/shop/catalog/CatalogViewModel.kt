package com.yigitozgumus.transmission.shop.catalog

import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.shop.inspector.InspectedRouterViewModel
import kotlinx.coroutines.flow.StateFlow

class CatalogViewModel(
    catalogTransformer: Transformer,
) : InspectedRouterViewModel("catalog-router", setOf(catalogTransformer), global = true) {

    val state: StateFlow<CatalogState> = streamDataAsState(Catalog.state.contract, CatalogState())

    init {
        processSignal(CatalogSignal.Load)
    }

    fun search(query: String) = processSignal(CatalogSignal.Search(query))
    fun selectCategory(category: Category?) = processSignal(CatalogSignal.SelectCategory(category))
    fun addToCart(productId: String) = processSignal(CatalogSignal.AddToCart(productId))
}
