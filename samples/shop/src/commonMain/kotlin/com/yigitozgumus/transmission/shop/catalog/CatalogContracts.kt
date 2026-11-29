package com.yigitozgumus.transmission.shop.catalog

import com.yigitozgumus.transmission.Transmission
import com.yigitozgumus.transmission.shop.data.Category
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmission.transformer.request.Contract

sealed interface CatalogSignal : Transmission.Signal {
    data object Load : CatalogSignal
    data class Search(val query: String) : CatalogSignal
    data class SelectCategory(val category: Category?) : CatalogSignal
    data class AddToCart(val productId: String) : CatalogSignal
}

data class CatalogState(
    val loading: Boolean = true,
    val query: String = "",
    val category: Category? = null,
    val products: List<Product> = emptyList(),
) : Transmission.Data

/** What the catalog offers to other transformers, in this router or any other globally registered router. */
object CatalogContracts {
    val identity = Contract.identity("catalog")
    val state = Contract.dataHolder<CatalogState>("catalogState")

    /** Cached per product id: the cart resolves prices through it from another router. */
    val productById = Contract.computationWithArgs<String, Product?>(useCache = true, debugName = "productById")
}
