package com.yigitozgumus.transmission.shop.catalog

import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmission.shop.data.ProductRepository
import com.yigitozgumus.transmission.transformer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Loads products and filters them as the user types.
 *
 * Every keystroke is a [CatalogSignal.Search]. Handlers of one transformer run one at a time, in order, so the list
 * always ends up matching the last query typed, and the plain `allProducts` variable needs no locking.
 */
fun catalogTransformer(
    repository: ProductRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) = transformer(Catalog, dispatcher) {
    var allProducts: List<Product> = emptyList()
    val state = state(Catalog.state, CatalogState())

    fun CatalogState.filtered(): CatalogState {
        val terms = query.trim().lowercase()
        return copy(products = allProducts.filter { product ->
            (category == null || product.category == category) &&
                (terms.isEmpty() || terms in product.name.lowercase() || terms in product.description.lowercase())
        })
    }

    answer(Catalog.productById) { id -> repository.product(id) }

    on<CatalogSignal.Load> {
        if (allProducts.isNotEmpty()) return@on
        state.update { it.copy(loading = true) }
        allProducts = repository.products()
        state.update { it.copy(loading = false).filtered() }
    }
    on<CatalogSignal.Search> { signal -> state.update { it.copy(query = signal.query).filtered() } }
    on<CatalogSignal.SelectCategory> { signal -> state.update { it.copy(category = signal.category).filtered() } }

    // A broadcast effect: the cart lives in another router and receives it through the global router.
    on<CatalogSignal.AddToCart> { signal -> publish(CartEffect.AddItem(signal.productId)) }
}
