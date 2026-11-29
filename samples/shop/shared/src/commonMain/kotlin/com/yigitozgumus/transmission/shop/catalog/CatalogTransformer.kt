package com.yigitozgumus.transmission.shop.catalog

import com.yigitozgumus.transmission.shop.cart.CartEffect
import com.yigitozgumus.transmission.shop.data.Product
import com.yigitozgumus.transmission.shop.data.ProductRepository
import com.yigitozgumus.transmission.transformer.Transformer
import com.yigitozgumus.transmission.transformer.dataholder.dataHolder
import com.yigitozgumus.transmission.transformer.configure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Loads products and filters them as the user types.
 *
 * Every keystroke is a [CatalogSignal.Search]. Handlers of one transformer run one at a time, in order, so the list
 * always ends up matching the last query typed, and the plain `allProducts` field needs no locking.
 */
class CatalogTransformer(
    private val repository: ProductRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Transformer(identity = CatalogContracts.identity, dispatcher = dispatcher) {

    private var allProducts: List<Product> = emptyList()

    private val state = dataHolder(CatalogState(), CatalogContracts.state)

    init {
        configure {
            computation(CatalogContracts.productById) { id -> repository.product(id) }

            onSignal<CatalogSignal.Load> {
                if (allProducts.isNotEmpty()) return@onSignal
                state.update { it.copy(loading = true) }
                allProducts = repository.products()
                state.update { it.copy(loading = false).filtered() }
            }

            onSignal<CatalogSignal.Search> { signal ->
                state.update { it.copy(query = signal.query).filtered() }
            }

            onSignal<CatalogSignal.SelectCategory> { signal ->
                state.update { it.copy(category = signal.category).filtered() }
            }

            onSignal<CatalogSignal.AddToCart> { signal ->
                // A broadcast effect: the cart lives in another router and receives it through the global router.
                publish(CartEffect.AddItem(signal.productId))
            }
        }
    }

    private fun CatalogState.filtered(): CatalogState {
        val terms = query.trim().lowercase()
        return copy(
            products = allProducts.filter { product ->
                (category == null || product.category == category) &&
                    (terms.isEmpty() || product.name.lowercase().contains(terms) ||
                        product.description.lowercase().contains(terms))
            }
        )
    }
}
