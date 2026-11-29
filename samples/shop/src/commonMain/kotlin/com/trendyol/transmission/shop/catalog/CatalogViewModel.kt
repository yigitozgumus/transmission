package com.trendyol.transmission.shop.catalog

import com.trendyol.transmission.shop.data.Category
import com.trendyol.transmission.shop.inspector.InspectedRouterViewModel
import kotlinx.coroutines.flow.StateFlow

class CatalogViewModel(
    catalogTransformer: CatalogTransformer,
) : InspectedRouterViewModel("catalog-router", setOf(catalogTransformer), global = true) {

    val state: StateFlow<CatalogState> = streamDataAsState(CatalogContracts.state, CatalogState())

    init {
        processSignal(CatalogSignal.Load)
    }

    fun search(query: String) = processSignal(CatalogSignal.Search(query))
    fun selectCategory(category: Category?) = processSignal(CatalogSignal.SelectCategory(category))
    fun addToCart(productId: String) = processSignal(CatalogSignal.AddToCart(productId))
}
